package com.naturaldisasters.disaster;

import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.core.AbstractDisaster;
import com.naturaldisasters.core.BlockDestructionQueue;
import com.naturaldisasters.core.DisasterPhase;
import com.naturaldisasters.core.DisasterType;
import com.naturaldisasters.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;

public class HurricaneDisaster extends AbstractDisaster {
    private double travelAngle;
    private final Deque<BlockPos> floodBlocks = new ArrayDeque<>();
    private static final int MAX_FLOOD_BLOCKS = 1024;

    public HurricaneDisaster(UUID id, BlockPos origin, double intensity, int radius, int durationTicks) {
        super(id, DisasterType.HURRICANE, origin, intensity, radius, durationTicks);
        this.travelAngle = this.random.nextDouble() * Math.PI * 2.0D;
        this.windX = Math.cos(travelAngle);
        this.windZ = Math.sin(travelAngle);
    }

    @Override
    protected void onStart(ServerLevel level) {
        level.setWeatherParameters(0, maxDurationTicks + 200, true, true);
    }

    @Override
    protected void onTickServer(ServerLevel level, BlockDestructionQueue destructionQueue) {
        double strength = getEffectiveStrength();
        int category = (int) Math.round(intensity);

        // Keep torrential storm active
        if (elapsedTicks % 100 == 0 && phase != DisasterPhase.DISSIPATION) {
            level.setWeatherParameters(0, Math.max(400, maxDurationTicks - elapsedTicks + 100), true, true);
        }

        // 1. Progressive movement of the hurricane system
        if (elapsedTicks % 80 == 0) {
            travelAngle += (random.nextDouble() - 0.5D) * 0.18D;
            windX = Math.cos(travelAngle);
            windZ = Math.sin(travelAngle);
        }
        double moveSpeed = (0.04D + category * 0.012D) * getPhaseMultiplier();
        double nx = currentPos.x + windX * moveSpeed;
        double nz = currentPos.z + windZ * moveSpeed;
        BlockPos checkPos = BlockPos.containing(nx, currentPos.y, nz);
        if (level.isLoaded(checkPos)) {
            int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, checkPos.getX(), checkPos.getZ());
            currentPos = new Vec3(nx, Mth.lerp(0.15D, currentPos.y, groundY), nz);
        }

        // 2. Cyclonic rotating winds (calm eye at center, extreme eyewall outside)
        double eyeRadius = Math.max(5.0D, radius * 0.16D);
        AABB box = getAffectedBox(32.0D);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator())) {
            if (entity instanceof Player p && p.getAbilities().invulnerable) {
                continue;
            }
            BlockPos ePos = entity.blockPosition();
            if (!level.canSeeSky(ePos.above())) {
                continue; // Sheltered indoors
            }
            double dx = entity.getX() - currentPos.x;
            double dz = entity.getZ() - currentPos.z;
            double dist = Math.hypot(dx, dz);
            if (dist < eyeRadius || dist > radius) {
                continue;
            }

            // Peak wind at eyewall, tapering toward outer edge
            double wallFactor = 1.0D - Math.abs((dist - eyeRadius * 1.6D) / Math.max(1.0D, radius - eyeRadius));
            wallFactor = Mth.clamp(wallFactor, 0.25D, 1.0D);

            double nxVec = dx / Math.max(0.05D, dist);
            double nzVec = dz / Math.max(0.05D, dist);
            // Counter-clockwise tangential wind + slight inward pull
            double tx = -nzVec;
            double tz = nxVec;

            double force = (0.045D + category * 0.025D) * wallFactor * strength;
            Vec3 vel = entity.getDeltaMovement().add(
                    (tx * 0.85D - nxVec * 0.15D) * force,
                    category >= 4 && random.nextFloat() < 0.15F ? 0.05D * strength : 0.0D,
                    (tz * 0.85D - nzVec * 0.15D) * force
            );
            entity.setDeltaMovement(vel);
            entity.hurtMarked = true;

            if (DisasterConfig.COMMON.enableEntityDamage.get()
                    && entity instanceof LivingEntity living
                    && category >= 4
                    && elapsedTicks % 40 == 0
                    && random.nextFloat() < 0.20F) {
                living.hurt(level.damageSources().flyIntoWall(), (float) ((category - 3) * 1.0D * strength));
            }
        }

        // 3. Lightning strikes in outer rainbands
        int strikeInterval = Math.max(18, 70 - category * 10);
        if (elapsedTicks % strikeInterval == 0 && phase != DisasterPhase.DISSIPATION) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double dist = eyeRadius + random.nextDouble() * Math.max(4.0D, radius - eyeRadius);
            int lx = Mth.floor(currentPos.x + Math.cos(angle) * dist);
            int lz = Mth.floor(currentPos.z + Math.sin(angle) * dist);
            BlockPos colCheck = new BlockPos(lx, origin.getY(), lz);
            if (level.isLoaded(colCheck)) {
                int ly = level.getHeight(Heightmap.Types.MOTION_BLOCKING, lx, lz);
                LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
                if (bolt != null) {
                    bolt.moveTo(Vec3.atBottomCenterOf(new BlockPos(lx, ly, lz)));
                    level.addFreshEntity(bolt);
                }
            }
        }

        // 4. Wind damage to trees, vegetation & roofs + localized flooding
        if (DisasterConfig.COMMON.enableBlockDestruction.get() && elapsedTicks % 3 == 0 && phase != DisasterPhase.DISSIPATION) {
            float maxHardness = switch (category) {
                case 1 -> 0.6F;
                case 2 -> 1.1F;
                case 3 -> 1.8F;
                case 4 -> 2.6F;
                default -> 3.6F;
            };
            int attempts = Math.max(2, (int) ((2 + category * 2.5D) * strength));
            for (int i = 0; i < attempts; i++) {
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double dist = eyeRadius + random.nextDouble() * Math.max(4.0D, radius - eyeRadius);
                int bx = Mth.floor(currentPos.x + Math.cos(angle) * dist);
                int bz = Mth.floor(currentPos.z + Math.sin(angle) * dist);
                BlockPos colCheck = new BlockPos(bx, origin.getY(), bz);
                if (!level.isLoaded(colCheck)) {
                    continue;
                }
                int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
                BlockPos targetPos = new BlockPos(bx, topY, bz);
                if (!level.isInWorldBounds(targetPos)) {
                    continue;
                }

                BlockState state = level.getBlockState(targetPos);
                boolean isFoliage = state.is(BlockTags.LEAVES) || state.is(BlockTags.SAPLINGS)
                        || state.is(BlockTags.FLOWERS) || state.is(BlockTags.CROPS);
                boolean isExposedWood = state.is(BlockTags.WOODEN_FENCES) || state.is(BlockTags.PLANKS)
                        || state.is(BlockTags.LOGS);

                if (isFoliage && !destructionQueue.isProtected(level, targetPos, state)) {
                    destructionQueue.enqueueBreakWithDrop(targetPos);
                } else if (category >= 3 && isExposedWood && destructionQueue.canAffectBlock(level, targetPos, state, maxHardness)
                        && random.nextFloat() < 0.25F) {
                    destructionQueue.enqueueBreakWithDrop(targetPos);
                } else if (category >= 2 && random.nextFloat() < 0.12F) {
                    // Flash flood puddles in low terrain
                    BlockPos above = targetPos.above();
                    if (level.isInWorldBounds(above) && level.getBlockState(above).isAir()
                            && state.isSolidRender(level, targetPos)
                            && targetPos.getY() <= origin.getY() + 1) {
                        destructionQueue.enqueueReplace(above, Blocks.WATER.defaultBlockState());
                        trackFlood(above);
                    }
                }
            }
        }

        // 5. Wind gust camera vibration
        if (elapsedTicks % 25 == 0 && category >= 3) {
            for (ServerPlayer player : getNearbyPlayers(level, 20.0D)) {
                if (level.canSeeSky(player.blockPosition().above())) {
                    ModNetwork.sendCameraShake(player, (float) (0.20D * (category - 2) * strength), 20);
                }
            }
        }
    }

    private void trackFlood(BlockPos pos) {
        if (floodBlocks.size() >= MAX_FLOOD_BLOCKS) {
            floodBlocks.pollFirst();
        }
        floodBlocks.addLast(pos.immutable());
    }

    @Override
    protected void onStop(ServerLevel level) {
        level.setWeatherParameters(6000, 0, false, false);
    }

    @Override
    protected void onCleanup(ServerLevel level) {
        int limit = 400;
        while (limit-- > 0 && !floodBlocks.isEmpty()) {
            BlockPos pos = floodBlocks.pollFirst();
            if (pos != null && level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.WATER)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        floodBlocks.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        tag.putDouble("TravelAngle", travelAngle);
    }

    @Override
    protected void loadAdditional(CompoundTag tag) {
        this.travelAngle = tag.getDouble("TravelAngle");
    }
}
