package com.naturaldisasters.disaster;

import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.core.AbstractDisaster;
import com.naturaldisasters.core.BlockDestructionQueue;
import com.naturaldisasters.core.DisasterPhase;
import com.naturaldisasters.core.DisasterType;
import com.naturaldisasters.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class VolcanoDisaster extends AbstractDisaster {
    private boolean craterFormed;
    private double lavaFlowRadius;

    public VolcanoDisaster(UUID id, BlockPos origin, double intensity, int radius, int durationTicks) {
        super(id, DisasterType.VOLCANO, origin, intensity, radius, durationTicks);
        this.craterFormed = false;
        this.lavaFlowRadius = 3.0D;
    }

    @Override
    protected void onStart(ServerLevel level) {
        int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, origin.getX(), origin.getZ());
        this.origin = new BlockPos(origin.getX(), surfaceY, origin.getZ());
        this.currentPos = Vec3.atBottomCenterOf(this.origin);
    }

    @Override
    protected void onTickServer(ServerLevel level, BlockDestructionQueue destructionQueue) {
        double strength = getEffectiveStrength();
        int craterRadius = (int) Math.min(8, 2 + intensity);

        // 1. Form active volcanic vent & magma rim during formation
        if (!craterFormed && DisasterConfig.COMMON.enableBlockDestruction.get()) {
            craterFormed = true;
            for (int dx = -craterRadius; dx <= craterRadius; dx++) {
                for (int dz = -craterRadius; dz <= craterRadius; dz++) {
                    double d = Math.hypot(dx, dz);
                    if (d > craterRadius) {
                        continue;
                    }
                    int bx = origin.getX() + dx;
                    int bz = origin.getZ() + dz;
                    int gy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
                    BlockPos pos = new BlockPos(bx, gy - 1, bz);
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    if (d <= craterRadius * 0.45D) {
                        destructionQueue.enqueueReplace(pos, Blocks.LAVA.defaultBlockState());
                        destructionQueue.enqueueReplace(pos.above(), Blocks.AIR.defaultBlockState());
                    } else if (d <= craterRadius * 0.80D) {
                        destructionQueue.enqueueReplace(pos, Blocks.MAGMA_BLOCK.defaultBlockState());
                    } else {
                        destructionQueue.enqueueReplace(pos, Blocks.BASALT.defaultBlockState());
                    }
                }
            }
        }

        // 2. Periodic volcanic explosions & ballistic material projection
        int eruptionInterval = Math.max(12, (int) (46 - intensity * 6));
        if (elapsedTicks % eruptionInterval == 0 && phase != DisasterPhase.DISSIPATION) {
            level.playSound(null, currentPos.x, currentPos.y + 4.0D, currentPos.z,
                    SoundEvents.GENERIC_EXPLODE, SoundSource.WEATHER, (float) (1.2D + intensity * 0.35D), 0.55F);

            level.sendParticles(ParticleTypes.EXPLOSION, currentPos.x, currentPos.y + 3.0D, currentPos.z,
                    4, 2.0D, 1.5D, 2.0D, 0.05D);

            if (DisasterConfig.COMMON.enableBlockDestruction.get() && phase == DisasterPhase.INTENSIFICATION && random.nextFloat() < 0.35F) {
                level.explode(null, currentPos.x, currentPos.y + 1.5D, currentPos.z,
                        (float) (1.5D + intensity * 0.55D), Level.ExplosionInteraction.TNT);
            }

            int projectiles = Math.max(2, (int) ((2 + intensity * 1.6D) * strength));
            for (int i = 0; i < projectiles; i++) {
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double horizSpeed = (0.35D + random.nextDouble() * (0.45D + intensity * 0.14D)) * strength;
                double upSpeed = 0.75D + random.nextDouble() * (0.55D + intensity * 0.12D);

                if (random.nextFloat() < 0.65F && DisasterConfig.COMMON.enableBlockDestruction.get()) {
                    BlockPos spawnAt = origin.above(3);
                    if (level.isLoaded(spawnAt) && level.getBlockState(spawnAt).isAir()) {
                        BlockState bombBlock = random.nextFloat() < 0.65F
                                ? Blocks.MAGMA_BLOCK.defaultBlockState()
                                : Blocks.BASALT.defaultBlockState();
                        FallingBlockEntity bomb = FallingBlockEntity.fall(level, spawnAt, bombBlock);
                        bomb.setDeltaMovement(Math.cos(angle) * horizSpeed, upSpeed, Math.sin(angle) * horizSpeed);
                        bomb.dropItem = false;
                        bomb.setHurtsEntities(2.5F, 18);
                    }
                } else {
                    SmallFireball fireball = new SmallFireball(
                            level,
                            currentPos.x,
                            currentPos.y + 4.0D,
                            currentPos.z,
                            Math.cos(angle) * horizSpeed * 0.35D,
                            -0.04D,
                            Math.sin(angle) * horizSpeed * 0.35D
                    );
                    fireball.setDeltaMovement(Math.cos(angle) * horizSpeed, upSpeed * 0.55D, Math.sin(angle) * horizSpeed);
                    level.addFreshEntity(fireball);
                }
            }

            for (ServerPlayer player : getNearbyPlayers(level, 48.0D)) {
                double dist = player.position().distanceTo(currentPos);
                double factor = Mth.clamp(1.0D - dist / (radius + 48.0D), 0.0D, 1.0D);
                float shake = (float) (factor * (0.45D + intensity * 0.22D) * strength);
                if (shake > 0.08F) {
                    ModNetwork.sendCameraShake(player, shake, 22);
                }
            }
        }

        // 3. Expanding lava flows & ashfall across surrounding terrain
        if (DisasterConfig.COMMON.enableBlockDestruction.get() && elapsedTicks % 10 == 0 && phase != DisasterPhase.DISSIPATION) {
            double maxLavaR = Math.min(radius * 0.65D, 8.0D + intensity * 6.0D);
            lavaFlowRadius = Math.min(maxLavaR, lavaFlowRadius + 0.16D * strength);

            int lavaSamples = Math.max(1, (int) (intensity * strength));
            for (int i = 0; i < lavaSamples; i++) {
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double dist = craterRadius + random.nextDouble() * Math.max(1.0D, lavaFlowRadius - craterRadius);
                int bx = Mth.floor(currentPos.x + Math.cos(angle) * dist);
                int bz = Mth.floor(currentPos.z + Math.sin(angle) * dist);
                BlockPos colCheck = new BlockPos(bx, origin.getY(), bz);
                if (!level.isLoaded(colCheck)) {
                    continue;
                }
                int gy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
                BlockPos surf = new BlockPos(bx, gy, bz);
                if (level.isInWorldBounds(surf) && level.getBlockState(surf).isAir()) {
                    BlockState below = level.getBlockState(surf.below());
                    if (!destructionQueue.isProtected(level, surf.below(), below)) {
                        if (dist < lavaFlowRadius * 0.65D) {
                            destructionQueue.enqueueReplace(surf, Blocks.LAVA.defaultBlockState());
                        } else if (random.nextFloat() < 0.35F) {
                            destructionQueue.enqueueIgniteAbove(surf.below());
                        }
                    }
                }
            }

            // Ash deposit in wider radius
            if (elapsedTicks % 20 == 0) {
                int ashSamples = Math.max(2, (int) (intensity * 2));
                for (int i = 0; i < ashSamples; i++) {
                    double angle = random.nextDouble() * Math.PI * 2.0D;
                    double dist = craterRadius + 4.0D + random.nextDouble() * Math.max(4.0D, radius - craterRadius - 4.0D);
                    int bx = Mth.floor(currentPos.x + Math.cos(angle) * dist);
                    int bz = Mth.floor(currentPos.z + Math.sin(angle) * dist);
                    BlockPos colCheck = new BlockPos(bx, origin.getY(), bz);
                    if (!level.isLoaded(colCheck)) {
                        continue;
                    }
                    int gy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
                    BlockPos surf = new BlockPos(bx, gy, bz);
                    BlockState below = level.getBlockState(surf.below());
                    if (level.getBlockState(surf).isAir() && below.isSolidRender(level, surf.below()) && !destructionQueue.isProtected(level, surf.below(), below)) {
                        if (random.nextFloat() < 0.25F) {
                            destructionQueue.enqueueReplace(surf, Blocks.GRAY_CONCRETE_POWDER.defaultBlockState());
                        }
                    }
                }
            }
        }

        // 4. Thermal heat damage near the crater
        if (DisasterConfig.COMMON.enableEntityDamage.get() && elapsedTicks % 20 == 0) {
            double heatRadius = Math.min(radius, 10.0D + intensity * 4.5D);
            AABB heatBox = new AABB(
                    currentPos.x - heatRadius, currentPos.y - 8.0D, currentPos.z - heatRadius,
                    currentPos.x + heatRadius, currentPos.y + 18.0D, currentPos.z + heatRadius
            );
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, heatBox, LivingEntity::isAlive)) {
                if (entity instanceof Player p && p.getAbilities().invulnerable) {
                    continue;
                }
                double dist = entity.position().distanceTo(currentPos);
                if (dist <= heatRadius) {
                    double heatFactor = (1.0D - dist / heatRadius) * strength;
                    if (heatFactor > 0.35D) {
                        entity.setSecondsOnFire(3);
                        entity.hurt(level.damageSources().onFire(), (float) (0.8D + intensity * 0.4D * heatFactor));
                    }
                }
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        tag.putBoolean("CraterFormed", craterFormed);
        tag.putDouble("LavaFlowRadius", lavaFlowRadius);
    }

    @Override
    protected void loadAdditional(CompoundTag tag) {
        this.craterFormed = tag.getBoolean("CraterFormed");
        this.lavaFlowRadius = tag.contains("LavaFlowRadius") ? tag.getDouble("LavaFlowRadius") : 3.0D;
    }
}
