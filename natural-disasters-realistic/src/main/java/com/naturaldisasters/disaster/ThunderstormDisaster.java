package com.naturaldisasters.disaster;

import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.core.AbstractDisaster;
import com.naturaldisasters.core.BlockDestructionQueue;
import com.naturaldisasters.core.DisasterPhase;
import com.naturaldisasters.core.DisasterType;
import com.naturaldisasters.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class ThunderstormDisaster extends AbstractDisaster {
    private BlockPos pendingStrikePos;
    private int strikeCountdown;

    public ThunderstormDisaster(UUID id, BlockPos origin, double intensity, int radius, int durationTicks) {
        super(id, DisasterType.THUNDERSTORM, origin, intensity, radius, durationTicks);
        this.strikeCountdown = 20;
    }

    @Override
    protected void onStart(ServerLevel level) {
        level.setWeatherParameters(0, maxDurationTicks + 200, true, true);
    }

    @Override
    protected void onTickServer(ServerLevel level, BlockDestructionQueue destructionQueue) {
        double strength = getEffectiveStrength();
        int lvl = (int) Math.round(intensity);

        if (elapsedTicks % 100 == 0 && phase != DisasterPhase.DISSIPATION) {
            level.setWeatherParameters(0, Math.max(300, maxDurationTicks - elapsedTicks + 100), true, true);
        }

        // Static electric warning before strike
        if (pendingStrikePos != null) {
            strikeCountdown--;
            if (level.isLoaded(pendingStrikePos)) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        pendingStrikePos.getX() + 0.5D,
                        pendingStrikePos.getY() + 1.0D,
                        pendingStrikePos.getZ() + 0.5D,
                        5, 0.6D, 1.2D, 0.6D, 0.05D);
            }
            if (strikeCountdown <= 0) {
                executeLightningStrike(level, destructionQueue, pendingStrikePos, lvl);
                pendingStrikePos = null;
            }
        }

        // Schedule new strikes preferring elevated terrain
        int interval = Math.max(8, (int) ((38 - lvl * 6) / Math.max(0.35D, getPhaseMultiplier())));
        if (pendingStrikePos == null && elapsedTicks % interval == 0 && phase != DisasterPhase.DISSIPATION) {
            BlockPos bestPos = findHighestTargetPoint(level);
            if (bestPos != null) {
                pendingStrikePos = bestPos;
                strikeCountdown = 8;
            }
        }

        // Rolling distant thunder
        if (elapsedTicks % 55 == 0) {
            level.playSound(null, currentPos.x, currentPos.y + 18.0D, currentPos.z,
                    SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER,
                    (float) (1.2D + strength * 1.4D), 0.75F + random.nextFloat() * 0.25F);
        }
    }

    private BlockPos findHighestTargetPoint(ServerLevel level) {
        BlockPos best = null;
        int bestY = Integer.MIN_VALUE;

        for (int i = 0; i < 4; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0D;
            double dist = random.nextDouble() * radius;
            int x = Mth.floor(currentPos.x + Math.cos(angle) * dist);
            int z = Mth.floor(currentPos.z + Math.sin(angle) * dist);
            BlockPos col = new BlockPos(x, origin.getY(), z);
            if (!level.isLoaded(col)) {
                continue;
            }
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (y > bestY) {
                bestY = y;
                best = new BlockPos(x, y, z);
            }
        }
        return best;
    }

    private void executeLightningStrike(ServerLevel level, BlockDestructionQueue destructionQueue, BlockPos pos, int lvl) {
        if (!level.isLoaded(pos)) {
            return;
        }
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(Vec3.atBottomCenterOf(pos));
            if (!DisasterConfig.COMMON.enableEntityDamage.get()) {
                bolt.setVisualOnly(true);
            }
            level.addFreshEntity(bolt);
        }

        // Additional fire ignition chance on severe storms
        if (DisasterConfig.COMMON.enableBlockDestruction.get() && random.nextFloat() < (0.15F + lvl * 0.10F)) {
            destructionQueue.enqueueIgniteAbove(pos.below());
        }

        for (ServerPlayer player : getNearbyPlayers(level, 32.0D)) {
            double dist = player.position().distanceTo(Vec3.atCenterOf(pos));
            if (dist < 40.0D) {
                float shake = (float) ((1.0D - dist / 40.0D) * (0.30D + lvl * 0.12D));
                ModNetwork.sendCameraShake(player, shake, 10);
            }
        }
    }

    @Override
    protected void onStop(ServerLevel level) {
        level.setWeatherParameters(6000, 0, false, false);
    }
}
