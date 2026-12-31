package com.naturaldisasters.disaster;

import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.core.AbstractDisaster;
import com.naturaldisasters.core.BlockDestructionQueue;
import com.naturaldisasters.core.DisasterPhase;
import com.naturaldisasters.core.DisasterType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class BlizzardDisaster extends AbstractDisaster {
    public BlizzardDisaster(UUID id, BlockPos origin, double intensity, int radius, int durationTicks) {
        super(id, DisasterType.BLIZZARD, origin, intensity, radius, durationTicks);
    }

    @Override
    protected void onStart(ServerLevel level) {
        level.setWeatherParameters(0, maxDurationTicks + 200, true, false);
    }

    @Override
    protected void onTickServer(ServerLevel level, BlockDestructionQueue destructionQueue) {
        double strength = getEffectiveStrength();
        int lvl = (int) Math.round(intensity);

        if (elapsedTicks % 100 == 0 && phase != DisasterPhase.DISSIPATION) {
            level.setWeatherParameters(0, Math.max(300, maxDurationTicks - elapsedTicks + 100), true, false);
        }

        // Slowly shifting icy wind gusts
        if (elapsedTicks % 60 == 0) {
            double angle = Math.atan2(windZ, windX) + (random.nextDouble() - 0.5D) * 0.25D;
            windX = Math.cos(angle);
            windZ = Math.sin(angle);
        }

        // 1. Freezing winds & hypothermia effects on exposed entities
        AABB box = getAffectedBox(28.0D);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator())) {
            if (entity instanceof Player p && p.getAbilities().invulnerable) {
                continue;
            }
            BlockPos pos = entity.blockPosition();
            if (!level.canSeeSky(pos.above())) {
                continue; // Sheltered under a roof
            }

            // Heat sources (fire, lava, torches, campfires) protect against hypothermia
            int blockLight = level.getBrightness(LightLayer.BLOCK, pos);
            boolean warmShelter = blockLight >= 10;

            double windPush = (0.025D + lvl * 0.014D) * strength;
            Vec3 vel = entity.getDeltaMovement().add(windX * windPush, 0.0D, windZ * windPush);
            entity.setDeltaMovement(vel);
            entity.hurtMarked = true;

            if (!warmShelter && entity instanceof LivingEntity living) {
                int freezeTarget = Math.min(living.getTicksRequiredToFreeze() + 40, living.getTicksFrozen() + 2 + lvl);
                living.setTicksFrozen(freezeTarget);

                if (elapsedTicks % 30 == 0) {
                    int slowAmp = lvl >= 4 ? 1 : 0;
                    living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, slowAmp, false, false));
                }

                if (DisasterConfig.COMMON.enableEntityDamage.get()
                        && elapsedTicks % 40 == 0
                        && living.getTicksFrozen() >= living.getTicksRequiredToFreeze()
                        && lvl >= 2) {
                    living.hurt(level.damageSources().freeze(), (float) (0.7D + (lvl - 1) * 0.4D * strength));
                }
            }
        }

        // 2. Progressive snow accumulation & water freezing
        if (DisasterConfig.COMMON.enableBlockDestruction.get() && elapsedTicks % 3 == 0 && phase != DisasterPhase.DISSIPATION) {
            int samples = Math.max(4, (int) ((6 + lvl * 5) * strength));
            int maxLayers = Math.min(8, 2 + lvl);

            for (int i = 0; i < samples; i++) {
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double dist = random.nextDouble() * radius;
                int bx = Mth.floor(currentPos.x + Math.cos(angle) * dist);
                int bz = Mth.floor(currentPos.z + Math.sin(angle) * dist);
                BlockPos colCheck = new BlockPos(bx, origin.getY(), bz);
                if (!level.isLoaded(colCheck)) {
                    continue;
                }

                int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
                BlockPos surfacePos = new BlockPos(bx, topY, bz);
                BlockPos belowPos = surfacePos.below();
                if (!level.isInWorldBounds(surfacePos) || !level.isInWorldBounds(belowPos)) {
                    continue;
                }

                // Skip areas near heat/block light
                if (level.getBrightness(LightLayer.BLOCK, surfacePos) >= 11) {
                    continue;
                }

                BlockState belowState = level.getBlockState(belowPos);
                BlockState surfaceState = level.getBlockState(surfacePos);

                if (belowState.is(Blocks.WATER) && belowState.getFluidState().isSource()) {
                    destructionQueue.enqueueReplace(belowPos, Blocks.ICE.defaultBlockState());
                } else if (surfaceState.is(Blocks.SNOW)) {
                    int layers = surfaceState.getValue(SnowLayerBlock.LAYERS);
                    if (layers < maxLayers) {
                        destructionQueue.enqueueReplace(surfacePos,
                                Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers + 1));
                    }
                } else if (surfaceState.isAir()
                        && belowState.isSolidRender(level, belowPos)
                        && !belowState.is(Blocks.ICE)
                        && !belowState.is(Blocks.PACKED_ICE)
                        && !destructionQueue.isProtected(level, belowPos, belowState)) {
                    destructionQueue.enqueueReplace(surfacePos, Blocks.SNOW.defaultBlockState());
                }
            }
        }
    }

    @Override
    protected void onStop(ServerLevel level) {
        level.setWeatherParameters(6000, 0, false, false);
    }
}
