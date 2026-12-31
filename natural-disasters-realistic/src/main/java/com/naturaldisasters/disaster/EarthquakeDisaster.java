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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class EarthquakeDisaster extends AbstractDisaster {
    private double faultAngle;
    private double fissureProgress;

    public EarthquakeDisaster(UUID id, BlockPos origin, double intensity, int radius, int durationTicks) {
        super(id, DisasterType.EARTHQUAKE, origin, intensity, radius, durationTicks);
        this.faultAngle = this.random.nextDouble() * Math.PI;
        this.fissureProgress = 0.0D;
    }

    @Override
    protected void onTickServer(ServerLevel level, BlockDestructionQueue destructionQueue) {
        double magNorm = Mth.clamp((intensity - 3.0D) / 6.5D, 0.05D, 1.0D);
        double strength = magNorm * getPhaseMultiplier();

        // Seismic wave modulation (alternating stronger shocks and brief aftershocks)
        double seismicPulse = 0.65D + 0.35D * Math.sin(elapsedTicks * 0.22D);
        double shockStrength = strength * seismicPulse;

        // 1. Camera shaking & deep ground sounds for players
        if (elapsedTicks % 8 == 0) {
            for (ServerPlayer player : getNearbyPlayers(level, 40.0D)) {
                double dist = player.position().distanceTo(currentPos);
                double falloff = Mth.clamp(1.0D - dist / (radius + 40.0D), 0.0D, 1.0D);
                float shake = (float) (falloff * (0.25D + magNorm * 2.4D) * shockStrength);
                if (shake > 0.05F) {
                    ModNetwork.sendCameraShake(player, shake, 12);
                }
            }
        }

        if (elapsedTicks % 24 == 0 && shockStrength > 0.15D) {
            level.playSound(null, currentPos.x, currentPos.y, currentPos.z,
                    SoundEvents.WITHER_BREAK_BLOCK, SoundSource.AMBIENT,
                    (float) (0.7D + magNorm * 1.1D), 0.45F);
        }

        // 2. Ground vibration impulses on entities
        if (elapsedTicks % 4 == 0) {
            AABB box = getAffectedBox(24.0D);
            for (Entity entity : level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator())) {
                if (entity instanceof Player p && p.getAbilities().invulnerable) {
                    continue;
                }
                if (entity.onGround()) {
                    double dist = entity.position().distanceTo(currentPos);
                    if (dist <= radius) {
                        double factor = (1.0D - dist / radius) * shockStrength;
                        double jx = (random.nextDouble() - 0.5D) * 0.38D * factor;
                        double jz = (random.nextDouble() - 0.5D) * 0.38D * factor;
                        double jy = factor > 0.35D ? 0.14D * factor : 0.03D * factor;
                        entity.setDeltaMovement(entity.getDeltaMovement().add(jx, jy, jz));
                        entity.hurtMarked = true;

                        if (DisasterConfig.COMMON.enableEntityDamage.get()
                                && entity instanceof LivingEntity living
                                && intensity >= 7.0D
                                && elapsedTicks % 32 == 0
                                && random.nextFloat() < 0.25F) {
                            living.hurt(level.damageSources().fallingStalactite(), (float) ((intensity - 6.0D) * 0.55D * strength));
                        }
                    }
                }
            }
        }

        // 3. Surface fissures & cracks along fault line (M >= 5.0)
        if (DisasterConfig.COMMON.enableBlockDestruction.get() && phase != DisasterPhase.DISSIPATION) {
            if (intensity >= 5.0D && elapsedTicks % 4 == 0) {
                fissureProgress = Math.min(radius * 0.85D, fissureProgress + 0.45D * (0.4D + magNorm));
                double fx = Math.cos(faultAngle);
                double fz = Math.sin(faultAngle);
                double px = -fz;
                double pz = fx;

                int cracks = Math.max(1, (int) (1 + magNorm * 4));
                for (int i = 0; i < cracks; i++) {
                    double along = (random.nextDouble() * 2.0D - 1.0D) * fissureProgress;
                    double jitter = (random.nextDouble() - 0.5D) * (2.0D + magNorm * 3.0D);
                    int bx = Mth.floor(currentPos.x + fx * along + px * jitter);
                    int bz = Mth.floor(currentPos.z + fz * along + pz * jitter);
                    BlockPos colCheck = new BlockPos(bx, origin.getY(), bz);
                    if (!level.isLoaded(colCheck)) {
                        continue;
                    }
                    int surfY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz) - 1;
                    int depth = intensity >= 6.5D ? 1 + random.nextInt((int) Math.max(1, (intensity - 5.5D))) : 1;

                    for (int d = 0; d < depth; d++) {
                        BlockPos pos = new BlockPos(bx, surfY - d, bz);
                        if (!level.isInWorldBounds(pos)) {
                            continue;
                        }
                        BlockState state = level.getBlockState(pos);
                        if (!destructionQueue.canAffectBlock(level, pos, state, (float) (2.0D + magNorm * 4.0D))) {
                            continue;
                        }
                        if (intensity >= 6.2D && d == 0 && random.nextFloat() < 0.55F) {
                            destructionQueue.enqueueBreakToAir(pos);
                        } else if (state.is(Blocks.STONE) || state.is(Blocks.STONE_BRICKS)) {
                            destructionQueue.enqueueReplace(pos, Blocks.COBBLESTONE.defaultBlockState());
                        } else if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT)) {
                            destructionQueue.enqueueReplace(pos, Blocks.COARSE_DIRT.defaultBlockState());
                        } else if (intensity >= 7.5D) {
                            destructionQueue.enqueueBreakToAir(pos);
                        }
                    }
                }
            }

            // 4. Structural damage & partial collapses (vulnerable blocks and overhangs)
            if (elapsedTicks % 3 == 0 && intensity >= 4.2D) {
                float maxHardness = (float) (0.8D + magNorm * 4.2D);
                int samples = Math.max(2, (int) (3 + magNorm * 10 * strength));
                for (int i = 0; i < samples; i++) {
                    double angle = random.nextDouble() * Math.PI * 2.0D;
                    double dist = random.nextDouble() * radius;
                    int bx = Mth.floor(currentPos.x + Math.cos(angle) * dist);
                    int bz = Mth.floor(currentPos.z + Math.sin(angle) * dist);
                    BlockPos colCheck = new BlockPos(bx, origin.getY(), bz);
                    if (!level.isLoaded(colCheck)) {
                        continue;
                    }
                    int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
                    int by = topY - random.nextInt(Math.max(1, 10));
                    BlockPos pos = new BlockPos(bx, by, bz);
                    if (!level.isInWorldBounds(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (!destructionQueue.canAffectBlock(level, pos, state, maxHardness)) {
                        continue;
                    }

                    boolean unsupported = level.getBlockState(pos.below()).isAir();
                    boolean fragile = state.is(Blocks.GLASS) || state.is(Blocks.GLASS_PANE)
                            || state.is(BlockTags.CROPS) || state.is(BlockTags.FLOWERS)
                            || state.is(Blocks.SAND) || state.is(Blocks.GRAVEL);

                    if (fragile) {
                        destructionQueue.enqueueBreakWithDrop(pos);
                    } else if (unsupported && intensity >= 5.2D) {
                        destructionQueue.enqueueLaunchFallingBlock(pos, new Vec3(0.0D, -0.05D, 0.0D), true);
                    } else if (intensity >= 7.2D && state.is(Blocks.STONE_BRICKS)) {
                        destructionQueue.enqueueReplace(pos, Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
                    }
                }
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        tag.putDouble("FaultAngle", faultAngle);
        tag.putDouble("FissureProgress", fissureProgress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag) {
        this.faultAngle = tag.getDouble("FaultAngle");
        this.fissureProgress = tag.getDouble("FissureProgress");
    }
}
