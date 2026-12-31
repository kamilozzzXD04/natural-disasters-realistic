package com.naturaldisasters.disaster;

import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.core.AbstractDisaster;
import com.naturaldisasters.core.BlockDestructionQueue;
import com.naturaldisasters.core.DisasterType;
import com.naturaldisasters.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

public class TornadoDisaster extends AbstractDisaster {
    private double headingAngle;
    private double angularDrift;

    public TornadoDisaster(UUID id, BlockPos origin, double intensity, int radius, int durationTicks) {
        super(id, DisasterType.TORNADO, origin, intensity, radius, durationTicks);
        this.headingAngle = this.random.nextDouble() * Math.PI * 2.0D;
        this.angularDrift = (this.random.nextDouble() - 0.5D) * 0.02D;
    }

    @Override
    protected void onTickServer(ServerLevel level, BlockDestructionQueue destructionQueue) {
        double strength = getEffectiveStrength();
        int ef = (int) Math.round(intensity);

        // 1. Progressive movement & realistic path curvature
        if (elapsedTicks % 40 == 0) {
            angularDrift = Mth.clamp(angularDrift + (random.nextDouble() - 0.5D) * 0.025D, -0.04D, 0.04D);
        }
        headingAngle += angularDrift;
        windX = Math.cos(headingAngle);
        windZ = Math.sin(headingAngle);

        double speed = (0.09D + ef * 0.032D) * (0.45D + 0.55D * getPhaseMultiplier());
        double nextX = currentPos.x + windX * speed;
        double nextZ = currentPos.z + windZ * speed;
        BlockPos checkPos = BlockPos.containing(nextX, currentPos.y, nextZ);
        if (level.isLoaded(checkPos)) {
            int groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, checkPos.getX(), checkPos.getZ());
            double smoothY = Mth.lerp(0.25D, currentPos.y, groundY);
            currentPos = new Vec3(nextX, smoothY, nextZ);
        }

        // 2. Vortex suction, tangential wind & lifting of entities/items/falling debris
        double funnelCoreRadius = 3.5D + ef * 2.1D;
        double suctionRadius = Math.min(radius, 12.0D + ef * 7.5D);
        double funnelHeight = 22.0D + ef * 9.0D;

        AABB box = new AABB(
                currentPos.x - suctionRadius, currentPos.y - 6.0D, currentPos.z - suctionRadius,
                currentPos.x + suctionRadius, currentPos.y + funnelHeight, currentPos.z + suctionRadius
        );

        List<Entity> entities = level.getEntitiesOfClass(Entity.class, box, e -> e.isAlive() && !e.isSpectator());
        for (Entity entity : entities) {
            if (entity instanceof Player player && player.getAbilities().invulnerable) {
                continue;
            }
            double dx = currentPos.x - entity.getX();
            double dz = currentPos.z - entity.getZ();
            double horizDist = Math.hypot(dx, dz);
            if (horizDist > suctionRadius) {
                continue;
            }

            double proximity = 1.0D - (horizDist / suctionRadius);
            double normX = horizDist > 0.05D ? dx / horizDist : 0.0D;
            double normZ = horizDist > 0.05D ? dz / horizDist : 0.0D;
            double tangentX = -normZ;
            double tangentZ = normX;

            double pullForce = (0.06D + ef * 0.045D) * proximity * strength;
            double swirlForce = (0.08D + ef * 0.055D) * proximity * strength;
            double heightRatio = Mth.clamp((entity.getY() - currentPos.y) / funnelHeight, 0.0D, 1.0D);
            double liftForce = horizDist < funnelCoreRadius * 1.4D
                    ? (0.09D + ef * 0.042D) * (1.0D - heightRatio * 0.75D) * strength
                    : 0.0D;

            // Eject entities near top of funnel
            if (heightRatio > 0.85D) {
                pullForce = -pullForce * 1.3D;
                liftForce = 0.02D;
            }

            Vec3 vel = entity.getDeltaMovement().add(
                    normX * pullForce + tangentX * swirlForce,
                    liftForce,
                    normZ * pullForce + tangentZ * swirlForce
            );
            double maxVel = 0.85D + ef * 0.22D;
            if (vel.length() > maxVel) {
                vel = vel.normalize().scale(maxVel);
            }
            entity.setDeltaMovement(vel);
            entity.hurtMarked = true;

            if (entity instanceof FallingBlockEntity falling) {
                falling.time = Math.min(falling.time, 200);
            }

            if (DisasterConfig.COMMON.enableEntityDamage.get()
                    && entity instanceof LivingEntity living
                    && horizDist < funnelCoreRadius
                    && elapsedTicks % 20 == 0
                    && ef >= 2) {
                living.hurt(level.damageSources().flyIntoWall(), (float) ((ef - 1) * 1.25D * strength));
            }
        }

        // 3. Controlled block lifting and progressive structure destruction
        if (DisasterConfig.COMMON.enableBlockDestruction.get() && elapsedTicks % 2 == 0) {
            float maxHardness = switch (ef) {
                case 0 -> 0.5F;
                case 1 -> 1.2F;
                case 2 -> 2.2F;
                case 3 -> 3.5F;
                case 4 -> 5.5F;
                default -> 8.5F;
            };

            int attempts = Math.max(2, (int) ((3 + ef * 4) * strength));
            for (int i = 0; i < attempts; i++) {
                double r = random.nextDouble() * (funnelCoreRadius * 1.35D);
                double a = random.nextDouble() * Math.PI * 2.0D;
                int bx = Mth.floor(currentPos.x + Math.cos(a) * r);
                int bz = Mth.floor(currentPos.z + Math.sin(a) * r);
                BlockPos colCheck = new BlockPos(bx, (int) currentPos.y, bz);
                if (!level.isLoaded(colCheck)) {
                    continue;
                }
                int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
                int sampleY = topY - random.nextInt(Math.max(1, 2 + ef));
                BlockPos targetPos = new BlockPos(bx, sampleY, bz);
                if (!level.isInWorldBounds(targetPos)) {
                    continue;
                }

                BlockState state = level.getBlockState(targetPos);
                if (!destructionQueue.canAffectBlock(level, targetPos, state, maxHardness)) {
                    continue;
                }

                if (state.is(BlockTags.LEAVES) || state.is(BlockTags.FLOWERS) || state.is(BlockTags.CROPS)) {
                    destructionQueue.enqueueBreakWithDrop(targetPos);
                } else if (random.nextFloat() < 0.35F) {
                    Vec3 launch = new Vec3(
                            -Math.sin(a) * (0.35D + ef * 0.08D),
                            0.55D + random.nextDouble() * (0.35D + ef * 0.08D),
                            Math.cos(a) * (0.35D + ef * 0.08D)
                    );
                    destructionQueue.enqueueLaunchFallingBlock(targetPos, launch, random.nextFloat() < 0.25F);
                } else {
                    destructionQueue.enqueueBreakWithDrop(targetPos);
                }
            }
        }

        // 4. Camera rumble for nearby players
        if (elapsedTicks % 15 == 0) {
            for (ServerPlayer player : getNearbyPlayers(level, 28.0D)) {
                double dist = player.position().distanceTo(currentPos);
                double factor = Mth.clamp(1.0D - dist / (radius + 28.0D), 0.0D, 1.0D);
                float shake = (float) (factor * (0.25D + ef * 0.16D) * strength);
                if (shake > 0.08F) {
                    ModNetwork.sendCameraShake(player, shake, 18);
                }
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        tag.putDouble("HeadingAngle", headingAngle);
        tag.putDouble("AngularDrift", angularDrift);
    }

    @Override
    protected void loadAdditional(CompoundTag tag) {
        this.headingAngle = tag.getDouble("HeadingAngle");
        this.angularDrift = tag.getDouble("AngularDrift");
    }
}
