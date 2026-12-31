package com.naturaldisasters.client;

import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.network.DisasterSyncData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;

public final class ClientDisasterEffects {
    private static final Random RANDOM = new Random();
    private static final BlockParticleOption DIRT_DEBRIS = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState());
    private static final BlockParticleOption STONE_DEBRIS = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState());

    private ClientDisasterEffects() {
    }

    public static void tickClientEffects(Minecraft mc) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null || mc.isPaused()) {
            return;
        }

        List<DisasterSyncData> disasters = ClientDisasterState.getActiveDisasters();
        if (disasters.isEmpty()) {
            return;
        }

        double qualityScale = DisasterConfig.CLIENT.visualQuality.get().getParticleScale()
                * DisasterConfig.CLIENT.particleFrequencyMultiplier.get();
        int tick = ClientDisasterState.getClientTickCounter();
        Vec3 playerPos = player.position();

        for (DisasterSyncData disaster : disasters) {
            double dist = playerPos.distanceTo(new Vec3(disaster.x(), disaster.y(), disaster.z()));
            double visualRange = disaster.radius() + 72.0D;
            if (dist > visualRange) {
                continue;
            }

            double proximity = Mth.clamp(1.0D - (dist / visualRange), 0.15D, 1.0D);
            double strength = disaster.effectiveStrength();

            switch (disaster.type()) {
                case TORNADO -> renderTornado(level, disaster, strength, qualityScale, tick, proximity);
                case TSUNAMI -> renderTsunami(level, playerPos, disaster, strength, qualityScale, tick, proximity);
                case VOLCANO -> renderVolcano(level, playerPos, disaster, strength, qualityScale, tick, proximity);
                case EARTHQUAKE -> renderEarthquake(level, playerPos, strength, qualityScale, tick, proximity);
                case HURRICANE -> renderHurricane(level, playerPos, disaster, strength, qualityScale, tick, proximity);
                case THUNDERSTORM -> renderThunderstorm(level, playerPos, strength, qualityScale, tick, proximity);
                case BLIZZARD -> renderBlizzard(level, playerPos, disaster, strength, qualityScale, tick, proximity);
                case WILDFIRE -> renderWildfire(level, playerPos, disaster, strength, qualityScale, tick, proximity);
            }
        }
    }

    private static void renderTornado(ClientLevel level, DisasterSyncData d, double strength,
                                      double qualityScale, int tick, double proximity) {
        double funnelHeight = 24.0D + d.intensity() * 9.0D;
        double baseRadius = 2.2D + d.intensity() * 1.1D;
        double topRadius = baseRadius * 3.4D;
        int particles = Math.max(8, (int) ((26 + d.intensity() * 10) * strength * qualityScale));
        double baseAngle = tick * (0.28D + d.intensity() * 0.06D);

        for (int i = 0; i < particles; i++) {
            double hRatio = RANDOM.nextDouble();
            double y = d.y() + hRatio * funnelHeight;
            double r = Mth.lerp(hRatio * hRatio, baseRadius, topRadius) * (0.75D + RANDOM.nextDouble() * 0.45D);
            double angle = baseAngle + hRatio * 10.0D + RANDOM.nextDouble() * Math.PI * 2.0D;
            double px = d.x() + Math.cos(angle) * r;
            double pz = d.z() + Math.sin(angle) * r;

            double tangentX = -Math.sin(angle) * (0.35D + d.intensity() * 0.08D);
            double tangentZ = Math.cos(angle) * (0.35D + d.intensity() * 0.08D);
            double vy = 0.25D + strength * 0.35D;

            if (hRatio < 0.25D && RANDOM.nextFloat() < 0.45F) {
                level.addParticle(DIRT_DEBRIS, px, y, pz, tangentX, vy, tangentZ);
            } else if (RANDOM.nextFloat() < 0.55F) {
                level.addParticle(ParticleTypes.CLOUD, px, y, pz, tangentX * 0.5D, vy * 0.6D, tangentZ * 0.5D);
            } else {
                level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, px, y, pz, tangentX * 0.35D, vy * 0.45D, tangentZ * 0.35D);
            }
        }

        if (DisasterConfig.CLIENT.enableAmbientSounds.get() && tick % 25 == 0) {
            float vol = (float) Mth.clamp(proximity * (0.5F + strength * 0.9F), 0.1F, 1.4F);
            level.playLocalSound(d.x(), d.y() + 6.0D, d.z(), SoundEvents.ELYTRA_FLYING, SoundSource.WEATHER, vol, 0.55F, false);
        }
    }

    private static void renderTsunami(ClientLevel level, Vec3 playerPos, DisasterSyncData d,
                                      double strength, double qualityScale, int tick, double proximity) {
        int count = Math.max(6, (int) (24 * strength * qualityScale));
        double perpX = -d.windZ();
        double perpZ = d.windX();
        double halfWidth = Math.min(d.radius(), 40.0D);
        double crestHeight = 4.0D + d.intensity() * 2.6D * strength;

        for (int i = 0; i < count; i++) {
            double lateral = (RANDOM.nextDouble() * 2.0D - 1.0D) * halfWidth;
            double depth = (RANDOM.nextDouble() - 0.5D) * 6.0D;
            double px = d.x() + perpX * lateral + d.windX() * depth;
            double pz = d.z() + perpZ * lateral + d.windZ() * depth;
            double py = d.y() + RANDOM.nextDouble() * crestHeight;

            if (RANDOM.nextFloat() < 0.5F) {
                level.addParticle(ParticleTypes.SPLASH, px, py, pz, d.windX() * 0.5D, 0.25D, d.windZ() * 0.5D);
            } else {
                level.addParticle(ParticleTypes.CLOUD, px, py + 1.0D, pz, d.windX() * 0.35D, 0.12D, d.windZ() * 0.35D);
            }
        }

        if (DisasterConfig.CLIENT.enableAmbientSounds.get() && tick % 20 == 0) {
            float vol = (float) Mth.clamp(proximity * (0.6F + strength * 0.8F), 0.1F, 1.3F);
            level.playLocalSound(playerPos.x, playerPos.y, playerPos.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.WEATHER, vol, 0.65F, false);
        }
    }

    private static void renderVolcano(ClientLevel level, Vec3 playerPos, DisasterSyncData d,
                                      double strength, double qualityScale, int tick, double proximity) {
        int plumeCount = Math.max(6, (int) (22 * strength * qualityScale));
        for (int i = 0; i < plumeCount; i++) {
            double h = RANDOM.nextDouble() * (22.0D + d.intensity() * 8.0D);
            double spread = 2.0D + h * 0.22D;
            double px = d.x() + (RANDOM.nextDouble() - 0.5D) * spread;
            double pz = d.z() + (RANDOM.nextDouble() - 0.5D) * spread;
            double py = d.y() + 2.0D + h;

            if (h < 10.0D && RANDOM.nextFloat() < 0.35F) {
                level.addParticle(ParticleTypes.LAVA, px, py, pz, 0.0D, 0.45D, 0.0D);
            } else {
                level.addParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, px, py, pz, d.windX() * 0.08D, 0.22D, d.windZ() * 0.08D);
            }
        }

        int ashCount = Math.max(4, (int) (18 * strength * qualityScale));
        for (int i = 0; i < ashCount; i++) {
            double ax = playerPos.x + (RANDOM.nextDouble() - 0.5D) * 26.0D;
            double ay = playerPos.y + 4.0D + RANDOM.nextDouble() * 12.0D;
            double az = playerPos.z + (RANDOM.nextDouble() - 0.5D) * 26.0D;
            level.addParticle(ParticleTypes.ASH, ax, ay, az, d.windX() * 0.05D, -0.06D, d.windZ() * 0.05D);
        }

        if (DisasterConfig.CLIENT.enableAmbientSounds.get() && tick % 35 == 0) {
            float vol = (float) Mth.clamp(proximity * (0.5F + strength * 0.8F), 0.1F, 1.3F);
            level.playLocalSound(d.x(), d.y() + 3.0D, d.z(), SoundEvents.LAVA_AMBIENT, SoundSource.AMBIENT, vol, 0.6F, false);
        }
    }

    private static void renderEarthquake(ClientLevel level, Vec3 playerPos, double strength,
                                         double qualityScale, int tick, double proximity) {
        int dustCount = Math.max(4, (int) (14 * strength * qualityScale));
        for (int i = 0; i < dustCount; i++) {
            double px = playerPos.x + (RANDOM.nextDouble() - 0.5D) * 18.0D;
            double pz = playerPos.z + (RANDOM.nextDouble() - 0.5D) * 18.0D;
            double py = playerPos.y + 0.2D + RANDOM.nextDouble() * 1.2D;
            level.addParticle(STONE_DEBRIS, px, py, pz, 0.0D, 0.18D, 0.0D);
        }

        if (DisasterConfig.CLIENT.enableAmbientSounds.get() && tick % 18 == 0) {
            float vol = (float) Mth.clamp(proximity * (0.4F + strength * 0.8F), 0.1F, 1.2F);
            level.playLocalSound(playerPos.x, playerPos.y - 1.0D, playerPos.z, SoundEvents.GRAVEL_BREAK, SoundSource.AMBIENT, vol, 0.5F, false);
        }
    }

    private static void renderHurricane(ClientLevel level, Vec3 playerPos, DisasterSyncData d,
                                        double strength, double qualityScale, int tick, double proximity) {
        int rainDebris = Math.max(8, (int) (32 * strength * qualityScale));
        double dx = playerPos.x - d.x();
        double dz = playerPos.z - d.z();
        double len = Math.max(1.0D, Math.hypot(dx, dz));
        double tx = -dz / len;
        double tz = dx / len;

        for (int i = 0; i < rainDebris; i++) {
            double px = playerPos.x + (RANDOM.nextDouble() - 0.5D) * 24.0D;
            double py = playerPos.y + RANDOM.nextDouble() * 10.0D;
            double pz = playerPos.z + (RANDOM.nextDouble() - 0.5D) * 24.0D;
            if (RANDOM.nextFloat() < 0.72F) {
                level.addParticle(ParticleTypes.RAIN, px, py, pz, tx * 0.8D, -0.5D, tz * 0.8D);
            } else {
                level.addParticle(ParticleTypes.CLOUD, px, py, pz, tx * 0.45D, 0.05D, tz * 0.45D);
            }
        }

        if (DisasterConfig.CLIENT.enableAmbientSounds.get() && tick % 22 == 0) {
            float vol = (float) Mth.clamp(proximity * (0.5F + strength * 0.7F), 0.15F, 1.25F);
            level.playLocalSound(playerPos.x, playerPos.y + 4.0D, playerPos.z, SoundEvents.WEATHER_RAIN_ABOVE, SoundSource.WEATHER, vol, 0.7F, false);
        }
    }

    private static void renderThunderstorm(ClientLevel level, Vec3 playerPos, double strength,
                                           double qualityScale, int tick, double proximity) {
        int count = Math.max(6, (int) (22 * strength * qualityScale));
        for (int i = 0; i < count; i++) {
            double px = playerPos.x + (RANDOM.nextDouble() - 0.5D) * 24.0D;
            double py = playerPos.y + 2.0D + RANDOM.nextDouble() * 10.0D;
            double pz = playerPos.z + (RANDOM.nextDouble() - 0.5D) * 24.0D;
            if (RANDOM.nextFloat() < 0.12F) {
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, px, py, pz, 0.0D, -0.1D, 0.0D);
            } else {
                level.addParticle(ParticleTypes.RAIN, px, py, pz, 0.0D, -0.8D, 0.0D);
            }
        }

        if (DisasterConfig.CLIENT.enableAmbientSounds.get() && tick % 40 == 0) {
            float vol = (float) Mth.clamp(proximity * (0.4F + strength * 0.6F), 0.1F, 1.1F);
            level.playLocalSound(playerPos.x, playerPos.y + 8.0D, playerPos.z, SoundEvents.WEATHER_RAIN, SoundSource.WEATHER, vol, 0.85F, false);
        }
    }

    private static void renderBlizzard(ClientLevel level, Vec3 playerPos, DisasterSyncData d,
                                       double strength, double qualityScale, int tick, double proximity) {
        int snowCount = Math.max(10, (int) (38 * strength * qualityScale));
        for (int i = 0; i < snowCount; i++) {
            double px = playerPos.x + (RANDOM.nextDouble() - 0.5D) * 22.0D;
            double py = playerPos.y + RANDOM.nextDouble() * 10.0D;
            double pz = playerPos.z + (RANDOM.nextDouble() - 0.5D) * 22.0D;
            double vx = d.windX() * (0.35D + strength * 0.35D);
            double vz = d.windZ() * (0.35D + strength * 0.35D);
            if (RANDOM.nextFloat() < 0.78F) {
                level.addParticle(ParticleTypes.SNOWFLAKE, px, py, pz, vx, -0.14D, vz);
            } else {
                level.addParticle(ParticleTypes.WHITE_ASH, px, py, pz, vx * 1.2D, -0.08D, vz * 1.2D);
            }
        }

        if (DisasterConfig.CLIENT.enableAmbientSounds.get() && tick % 28 == 0) {
            float vol = (float) Mth.clamp(proximity * (0.45F + strength * 0.65F), 0.1F, 1.15F);
            level.playLocalSound(playerPos.x, playerPos.y + 2.0D, playerPos.z, SoundEvents.ELYTRA_FLYING, SoundSource.WEATHER, vol, 1.15F, false);
        }
    }

    private static void renderWildfire(ClientLevel level, Vec3 playerPos, DisasterSyncData d,
                                       double strength, double qualityScale, int tick, double proximity) {
        int count = Math.max(6, (int) (20 * strength * qualityScale));
        for (int i = 0; i < count; i++) {
            double px = playerPos.x + (RANDOM.nextDouble() - 0.5D) * 26.0D;
            double py = playerPos.y + RANDOM.nextDouble() * 9.0D;
            double pz = playerPos.z + (RANDOM.nextDouble() - 0.5D) * 26.0D;
            double vx = d.windX() * 0.14D;
            double vz = d.windZ() * 0.14D;
            float roll = RANDOM.nextFloat();
            if (roll < 0.45F) {
                level.addParticle(ParticleTypes.ASH, px, py, pz, vx, 0.05D, vz);
            } else if (roll < 0.80F) {
                level.addParticle(ParticleTypes.LARGE_SMOKE, px, py, pz, vx * 0.7D, 0.10D, vz * 0.7D);
            } else {
                level.addParticle(ParticleTypes.FLAME, px, py, pz, vx * 1.2D, 0.08D, vz * 1.2D);
            }
        }

        if (DisasterConfig.CLIENT.enableAmbientSounds.get() && tick % 30 == 0) {
            float vol = (float) Mth.clamp(proximity * (0.45F + strength * 0.6F), 0.1F, 1.1F);
            level.playLocalSound(playerPos.x, playerPos.y, playerPos.z, SoundEvents.FIRE_AMBIENT, SoundSource.AMBIENT, vol, 0.9F, false);
        }
    }
}
