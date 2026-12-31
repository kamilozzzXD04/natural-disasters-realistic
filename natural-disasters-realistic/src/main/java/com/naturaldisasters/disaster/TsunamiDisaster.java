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
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;

public class TsunamiDisaster extends AbstractDisaster {
    private double waveDistance;
    private double baseWaterY;
    private double peakWaveHeight;
    private double energyFactor = 1.0D;
    private final Deque<BlockPos> placedWaveBlocks = new ArrayDeque<>();
    private static final int MAX_TRACKED_WATER = 2048;

    public TsunamiDisaster(UUID id, BlockPos origin, double intensity, int radius, int durationTicks) {
        super(id, DisasterType.TSUNAMI, origin, intensity, radius, durationTicks);
        this.baseWaterY = origin.getY();
        this.peakWaveHeight = 4.0D + intensity * 2.8D;
        this.waveDistance = -radius * 0.70D;
    }

    @Override
    protected void onStart(ServerLevel level) {
        // Detect nearest water body so the tsunami advances from ocean/coast toward land
        int bestWaterScore = 0;
        double bestDirX = windX;
        double bestDirZ = windZ;

        for (int i = 0; i < 8; i++) {
            double angle = i * (Math.PI / 4.0D);
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            int score = 0;
            for (int dist = 8; dist <= Math.min(48, radius); dist += 8) {
                int sx = origin.getX() + Mth.floor(dx * dist);
                int sz = origin.getZ() + Mth.floor(dz * dist);
                BlockPos col = new BlockPos(sx, origin.getY(), sz);
                if (!level.isLoaded(col)) {
                    continue;
                }
                int surfY = level.getHeight(Heightmap.Types.WORLD_SURFACE, sx, sz) - 1;
                if (level.getFluidState(new BlockPos(sx, surfY, sz)).is(FluidTags.WATER)) {
                    score++;
                }
            }
            if (score > bestWaterScore) {
                bestWaterScore = score;
                // Wave moves FROM water TOWARD land (opposite vector)
                bestDirX = -dx;
                bestDirZ = -dz;
            }
        }

        this.windX = bestDirX;
        this.windZ = bestDirZ;
        this.baseWaterY = Math.max(level.getSeaLevel(), origin.getY() - 1);
        this.waveDistance = -radius * 0.70D;
        updateWaveCenter();
    }

    private void updateWaveCenter() {
        this.currentPos = new Vec3(
                origin.getX() + 0.5D + windX * waveDistance,
                baseWaterY,
                origin.getZ() + 0.5D + windZ * waveDistance
        );
    }

    @Override
    protected void onTickServer(ServerLevel level, BlockDestructionQueue destructionQueue) {
        double strength = getEffectiveStrength();
        double waveSpeed = (0.14D + intensity * 0.055D) * (0.45D + 0.55D * energyFactor);
        double maxTravel = radius * 0.90D;

        if (phase != DisasterPhase.DISSIPATION && waveDistance < maxTravel) {
            waveDistance += waveSpeed;
        } else if (phase == DisasterPhase.DISSIPATION) {
            // Gradual draining of tracked crest water during dissipation
            drainOldWater(level, destructionQueue, 12);
        }

        updateWaveCenter();

        double perpX = -windZ;
        double perpZ = windX;
        int halfWidth = Math.min(radius, (int) (18 + intensity * 6));
        double currentHeight = peakWaveHeight * strength * energyFactor;

        // 1. Advance water wall & adapt to terrain elevation
        if (DisasterConfig.COMMON.enableBlockDestruction.get() && elapsedTicks % 3 == 0 && phase != DisasterPhase.DISSIPATION) {
            int highGroundHits = 0;
            int samples = Math.max(8, halfWidth);
            for (int i = 0; i < samples; i++) {
                double lateral = (random.nextDouble() * 2.0D - 1.0D) * halfWidth;
                double depthOffset = (random.nextDouble() - 0.3D) * 4.5D;
                int bx = Mth.floor(currentPos.x + perpX * lateral + windX * depthOffset);
                int bz = Mth.floor(currentPos.z + perpZ * lateral + windZ * depthOffset);
                BlockPos colCheck = new BlockPos(bx, (int) baseWaterY, bz);
                if (!level.isLoaded(colCheck)) {
                    continue;
                }

                int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
                double elevationAboveSea = groundY - baseWaterY;
                if (elevationAboveSea > currentHeight + 2.0D) {
                    highGroundHits++;
                    continue;
                }

                int waterTopY = Mth.floor(baseWaterY + Math.max(1.0D, currentHeight - Math.max(0.0D, elevationAboveSea * 0.45D)));
                int startY = Math.max(level.getMinBuildHeight() + 1, groundY);
                int layers = Math.min(4, Math.max(1, waterTopY - startY + 1));

                for (int dy = 0; dy < layers; dy++) {
                    BlockPos placePos = new BlockPos(bx, startY + dy, bz);
                    if (!level.isInWorldBounds(placePos)) {
                        continue;
                    }
                    BlockState existing = level.getBlockState(placePos);
                    if (existing.isAir() || existing.canBeReplaced() || existing.is(BlockTags.FLOWERS) || existing.is(BlockTags.CROPS)) {
                        BlockState waterState = (dy == 0)
                                ? Blocks.WATER.defaultBlockState()
                                : Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, Math.min(6, dy + 1));
                        destructionQueue.enqueueReplace(placePos, waterState);
                        trackWater(placePos);
                    } else if (intensity >= 3.0D && destructionQueue.canAffectBlock(level, placePos, existing, (float) (intensity * 0.65D))) {
                        destructionQueue.enqueueBreakWithDrop(placePos);
                    }
                }
            }

            if (highGroundHits > samples / 2) {
                energyFactor = Math.max(0.25D, energyFactor - 0.025D);
            }

            // Keep wave traveling instead of flooding infinitely
            if (placedWaveBlocks.size() > MAX_TRACKED_WATER * 0.75D) {
                drainOldWater(level, destructionQueue, 10);
            }
        }

        // 2. Drag entities & items inland
        AABB waveBox = new AABB(
                currentPos.x - halfWidth, baseWaterY - 4.0D, currentPos.z - halfWidth,
                currentPos.x + halfWidth, baseWaterY + currentHeight + 4.0D, currentPos.z + halfWidth
        );
        for (Entity entity : level.getEntitiesOfClass(Entity.class, waveBox, e -> e.isAlive() && !e.isSpectator())) {
            if (entity instanceof Player player && player.getAbilities().invulnerable) {
                continue;
            }
            // Project entity position relative to wave line
            double relX = entity.getX() - currentPos.x;
            double relZ = entity.getZ() - currentPos.z;
            double alongWave = relX * windX + relZ * windZ;
            double acrossWave = Math.abs(relX * perpX + relZ * perpZ);
            if (Math.abs(alongWave) > 10.0D || acrossWave > halfWidth) {
                continue;
            }
            if (entity.getY() > baseWaterY + currentHeight + 2.0D) {
                continue;
            }

            double push = (0.18D + intensity * 0.075D) * strength * energyFactor;
            Vec3 newVel = entity.getDeltaMovement().add(windX * push, 0.08D * strength, windZ * push);
            entity.setDeltaMovement(newVel);
            entity.hurtMarked = true;

            if (DisasterConfig.COMMON.enableEntityDamage.get()
                    && entity instanceof LivingEntity living
                    && elapsedTicks % 25 == 0
                    && intensity >= 2.0D) {
                living.hurt(level.damageSources().drown(), (float) (0.8D + intensity * 0.45D * strength));
            }
        }

        // 3. Subtle rumble on wave impact
        if (elapsedTicks % 20 == 0 && phase != DisasterPhase.DISSIPATION) {
            for (ServerPlayer player : getNearbyPlayers(level, 24.0D)) {
                double dist = player.position().distanceTo(currentPos);
                double proximity = Mth.clamp(1.0D - dist / (radius + 24.0D), 0.0D, 1.0D);
                float shake = (float) (proximity * 0.35D * strength);
                if (shake > 0.08F) {
                    ModNetwork.sendCameraShake(player, shake, 20);
                }
            }
        }
    }

    private void trackWater(BlockPos pos) {
        if (placedWaveBlocks.size() >= MAX_TRACKED_WATER) {
            placedWaveBlocks.pollFirst();
        }
        placedWaveBlocks.addLast(pos.immutable());
    }

    private void drainOldWater(ServerLevel level, BlockDestructionQueue queue, int count) {
        int drained = 0;
        while (drained < count && !placedWaveBlocks.isEmpty()) {
            BlockPos pos = placedWaveBlocks.pollFirst();
            if (pos != null && level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.WATER)) {
                queue.enqueueReplace(pos, Blocks.AIR.defaultBlockState());
                drained++;
            }
        }
    }

    @Override
    protected void onCleanup(ServerLevel level) {
        int limit = 600;
        while (limit-- > 0 && !placedWaveBlocks.isEmpty()) {
            BlockPos pos = placedWaveBlocks.pollFirst();
            if (pos != null && level.isLoaded(pos) && level.getBlockState(pos).is(Blocks.WATER)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
        }
        placedWaveBlocks.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        tag.putDouble("WaveDistance", waveDistance);
        tag.putDouble("BaseWaterY", baseWaterY);
        tag.putDouble("EnergyFactor", energyFactor);
    }

    @Override
    protected void loadAdditional(CompoundTag tag) {
        this.waveDistance = tag.getDouble("WaveDistance");
        this.baseWaterY = tag.getDouble("BaseWaterY");
        this.energyFactor = tag.contains("EnergyFactor") ? tag.getDouble("EnergyFactor") : 1.0D;
    }
}
