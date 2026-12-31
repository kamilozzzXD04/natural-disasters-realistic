package com.naturaldisasters.disaster;

import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.core.AbstractDisaster;
import com.naturaldisasters.core.BlockDestructionQueue;
import com.naturaldisasters.core.DisasterPhase;
import com.naturaldisasters.core.DisasterType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class WildfireDisaster extends AbstractDisaster {
    private final Deque<BlockPos> activeFront = new ArrayDeque<>();
    private final Set<BlockPos> visited = new HashSet<>();
    private static final int MAX_FRONT_SIZE = 512;
    private static final int MAX_VISITED_SIZE = 4096;
    private int dryTicksWithoutFuel = 0;

    public WildfireDisaster(UUID id, BlockPos origin, double intensity, int radius, int durationTicks) {
        super(id, DisasterType.WILDFIRE, origin, intensity, radius, durationTicks);
    }

    @Override
    protected void onStart(ServerLevel level) {
        int gy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, origin.getX(), origin.getZ());
        BlockPos start = new BlockPos(origin.getX(), gy, origin.getZ());
        this.origin = start;
        this.activeFront.add(start);
        this.visited.add(start);
    }

    @Override
    protected void onTickServer(ServerLevel level, BlockDestructionQueue destructionQueue) {
        double strength = getEffectiveStrength();
        int lvl = (int) Math.round(intensity);

        // Wind slowly shifts, steering fire propagation
        if (elapsedTicks % 90 == 0) {
            double angle = Math.atan2(windZ, windX) + (random.nextDouble() - 0.5D) * 0.35D;
            windX = Math.cos(angle);
            windZ = Math.sin(angle);
        }

        // Natural suppression when raining
        boolean raining = level.isRaining();
        if (raining && elapsedTicks % 15 == 0) {
            extinguishSample(level, destructionQueue, 8);
            if (activeFront.isEmpty() && phase != DisasterPhase.FORMATION) {
                stop(level);
                return;
            }
        }

        // During dissipation, gradually extinguish outer fire front naturally
        if (phase == DisasterPhase.DISSIPATION) {
            if (elapsedTicks % 6 == 0) {
                extinguishSample(level, destructionQueue, 10);
            }
            return;
        }

        // 1. Seed initial vegetation ignition if front ran dry during formation
        if (activeFront.isEmpty()) {
            dryTicksWithoutFuel++;
            if (dryTicksWithoutFuel > 120) {
                stop(level);
                return;
            }
            seedNearbyFuel(level);
        }

        // 2. Wind-driven spread across trees, foliage & flammable blocks
        if (DisasterConfig.COMMON.enableBlockDestruction.get() && elapsedTicks % 4 == 0 && !raining) {
            int spreadSteps = Math.max(2, (int) ((2 + lvl * 2.2D) * strength));
            for (int step = 0; step < spreadSteps && !activeFront.isEmpty(); step++) {
                BlockPos source = activeFront.pollFirst();
                if (source == null || !level.isLoaded(source)) {
                    continue;
                }

                // Emit rising smoke from active flame
                if (random.nextFloat() < 0.35F) {
                    level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                            source.getX() + 0.5D, source.getY() + 1.2D, source.getZ() + 0.5D,
                            1, 0.3D, 0.5D, 0.3D, 0.03D);
                }

                int branches = 2 + (lvl >= 3 ? 2 : 1);
                boolean spreadSuccess = false;
                for (int b = 0; b < branches; b++) {
                    double windBias = 1.2D + lvl * 0.45D;
                    int dx = Mth.floor(windX * windBias + (random.nextDouble() - 0.5D) * 4.5D);
                    int dz = Mth.floor(windZ * windBias + (random.nextDouble() - 0.5D) * 4.5D);
                    if (dx == 0 && dz == 0) {
                        dx = random.nextBoolean() ? 1 : -1;
                    }
                    int nx = source.getX() + dx;
                    int nz = source.getZ() + dz;

                    if (Math.hypot(nx - origin.getX(), nz - origin.getZ()) > radius) {
                        continue;
                    }
                    BlockPos colCheck = new BlockPos(nx, source.getY(), nz);
                    if (!level.isLoaded(colCheck)) {
                        continue;
                    }

                    BlockPos fuelPos = findFlammableInColumn(level, nx, nz);
                    if (fuelPos == null || visited.contains(fuelPos)) {
                        continue;
                    }

                    BlockState fuelState = level.getBlockState(fuelPos);
                    if (destructionQueue.isProtected(level, fuelPos, fuelState)) {
                        continue;
                    }

                    BlockPos firePos = fuelPos.above();
                    if (level.isInWorldBounds(firePos) && level.getBlockState(firePos).isAir()) {
                        destructionQueue.enqueueReplace(firePos, Blocks.FIRE.defaultBlockState());
                        if (fuelState.is(BlockTags.LEAVES) && random.nextFloat() < 0.40F) {
                            destructionQueue.enqueueBreakToAir(fuelPos);
                        }
                        if (visited.size() < MAX_VISITED_SIZE) {
                            visited.add(fuelPos.immutable());
                        }
                        if (activeFront.size() < MAX_FRONT_SIZE) {
                            activeFront.addLast(fuelPos.immutable());
                        }
                        spreadSuccess = true;
                        dryTicksWithoutFuel = 0;
                    }
                }

                // Keep active embers alive briefly for multi-direction spread
                if (spreadSuccess && activeFront.size() < MAX_FRONT_SIZE && random.nextFloat() < 0.40F) {
                    activeFront.addLast(source);
                }
            }
        }

        // 3. Heat & smoke inhalation damage for entities inside burning zone
        if (DisasterConfig.COMMON.enableEntityDamage.get() && elapsedTicks % 25 == 0) {
            AABB box = getAffectedBox(16.0D);
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
                if (entity instanceof Player p && p.getAbilities().invulnerable) {
                    continue;
                }
                BlockPos ePos = entity.blockPosition();
                if (hasNearbyFire(level, ePos)) {
                    entity.setSecondsOnFire(3 + lvl);
                    entity.hurt(level.damageSources().inFire(), (float) (0.7D + lvl * 0.35D * strength));
                    entity.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0, false, false));
                }
            }
        }
    }

    private void seedNearbyFuel(ServerLevel level) {
        for (int i = 0; i < 12; i++) {
            double a = random.nextDouble() * Math.PI * 2.0D;
            double d = random.nextDouble() * Math.min(20.0D, radius);
            int x = Mth.floor(origin.getX() + Math.cos(a) * d);
            int z = Mth.floor(origin.getZ() + Math.sin(a) * d);
            BlockPos col = new BlockPos(x, origin.getY(), z);
            if (!level.isLoaded(col)) {
                continue;
            }
            BlockPos fuel = findFlammableInColumn(level, x, z);
            if (fuel != null && !visited.contains(fuel)) {
                activeFront.addLast(fuel.immutable());
                visited.add(fuel.immutable());
                return;
            }
        }
    }

    private BlockPos findFlammableInColumn(ServerLevel level, int x, int z) {
        int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        for (int dy = 0; dy <= 6; dy++) {
            BlockPos p = new BlockPos(x, topY - dy, z);
            if (!level.isInWorldBounds(p)) {
                continue;
            }
            BlockState state = level.getBlockState(p);
            if (state.isAir()) {
                continue;
            }
            boolean isVegOrWood = state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)
                    || state.is(BlockTags.PLANKS) || state.is(BlockTags.WOOL)
                    || state.is(BlockTags.WOODEN_FENCES) || state.is(Blocks.GRASS_BLOCK)
                    || state.isFlammable(level, p, Direction.UP);
            if (isVegOrWood) {
                return p;
            }
            if (state.isSolidRender(level, p)) {
                return null;
            }
        }
        return null;
    }

    private boolean hasNearbyFire(ServerLevel level, BlockPos center) {
        for (int dx = -3; dx <= 3; dx += 2) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz += 2) {
                    BlockPos p = center.offset(dx, dy, dz);
                    if (level.isLoaded(p) && level.getBlockState(p).is(Blocks.FIRE)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void extinguishSample(ServerLevel level, BlockDestructionQueue queue, int count) {
        int extinguished = 0;
        while (extinguished < count && !activeFront.isEmpty()) {
            BlockPos pos = activeFront.pollFirst();
            if (pos != null && level.isLoaded(pos)) {
                BlockPos above = pos.above();
                if (level.getBlockState(above).is(Blocks.FIRE)) {
                    queue.enqueueReplace(above, Blocks.AIR.defaultBlockState());
                    extinguished++;
                }
            }
        }
    }

    @Override
    protected void onCleanup(ServerLevel level) {
        int limit = 400;
        for (BlockPos pos : visited) {
            if (limit-- <= 0) {
                break;
            }
            BlockPos above = pos.above();
            if (level.isLoaded(above) && level.getBlockState(above).is(Blocks.FIRE)) {
                level.setBlock(above, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        activeFront.clear();
        visited.clear();
    }
}
