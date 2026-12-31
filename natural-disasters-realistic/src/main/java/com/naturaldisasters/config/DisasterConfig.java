package com.naturaldisasters.config;

import com.naturaldisasters.core.DisasterType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.commons.lang3.tuple.Pair;

import java.util.Arrays;
import java.util.List;

public class DisasterConfig {
    public static final Common COMMON;
    public static final ForgeConfigSpec COMMON_SPEC;
    public static final Client CLIENT;
    public static final ForgeConfigSpec CLIENT_SPEC;

    static {
        Pair<Common, ForgeConfigSpec> commonPair = new ForgeConfigSpec.Builder().configure(Common::new);
        COMMON = commonPair.getLeft();
        COMMON_SPEC = commonPair.getRight();

        Pair<Client, ForgeConfigSpec> clientPair = new ForgeConfigSpec.Builder().configure(Client::new);
        CLIENT = clientPair.getLeft();
        CLIENT_SPEC = clientPair.getRight();
    }

    public enum VisualQuality {
        LOW(0.35D),
        MEDIUM(0.70D),
        HIGH(1.00D);

        private final double particleScale;

        VisualQuality(double particleScale) {
            this.particleScale = particleScale;
        }

        public double getParticleScale() {
            return particleScale;
        }
    }

    public static class Common {
        public final ForgeConfigSpec.BooleanValue enableTornado;
        public final ForgeConfigSpec.BooleanValue enableTsunami;
        public final ForgeConfigSpec.BooleanValue enableVolcano;
        public final ForgeConfigSpec.BooleanValue enableEarthquake;
        public final ForgeConfigSpec.BooleanValue enableHurricane;
        public final ForgeConfigSpec.BooleanValue enableThunderstorm;
        public final ForgeConfigSpec.BooleanValue enableBlizzard;
        public final ForgeConfigSpec.BooleanValue enableWildfire;

        public final ForgeConfigSpec.DoubleValue maxTornadoIntensity;
        public final ForgeConfigSpec.DoubleValue maxTsunamiIntensity;
        public final ForgeConfigSpec.DoubleValue maxVolcanoIntensity;
        public final ForgeConfigSpec.DoubleValue maxEarthquakeMagnitude;
        public final ForgeConfigSpec.DoubleValue maxHurricaneCategory;
        public final ForgeConfigSpec.DoubleValue maxThunderstormIntensity;
        public final ForgeConfigSpec.DoubleValue maxBlizzardIntensity;
        public final ForgeConfigSpec.DoubleValue maxWildfireIntensity;

        public final ForgeConfigSpec.IntValue defaultRadius;
        public final ForgeConfigSpec.IntValue defaultDurationSeconds;
        public final ForgeConfigSpec.IntValue maxSimultaneousDisasters;
        public final ForgeConfigSpec.IntValue maxSimulationDistance;
        public final ForgeConfigSpec.IntValue maxBlocksPerTick;

        public final ForgeConfigSpec.BooleanValue enableBlockDestruction;
        public final ForgeConfigSpec.BooleanValue enableEntityDamage;
        public final ForgeConfigSpec.BooleanValue protectStructures;
        public final ForgeConfigSpec.BooleanValue broadcastDisasterMessages;

        public final ForgeConfigSpec.ConfigValue<List<? extends String>> protectedBlocks;
        public final ForgeConfigSpec.ConfigValue<List<? extends String>> vulnerableBlocks;

        public Common(ForgeConfigSpec.Builder builder) {
            builder.push("disasters_enabled");
            enableTornado = builder.define("enableTornado", true);
            enableTsunami = builder.define("enableTsunami", true);
            enableVolcano = builder.define("enableVolcano", true);
            enableEarthquake = builder.define("enableEarthquake", true);
            enableHurricane = builder.define("enableHurricane", true);
            enableThunderstorm = builder.define("enableThunderstorm", true);
            enableBlizzard = builder.define("enableBlizzard", true);
            enableWildfire = builder.define("enableWildfire", true);
            builder.pop();

            builder.push("max_intensities");
            maxTornadoIntensity = builder.comment("Escala EF (0 a 5)").defineInRange("maxTornadoIntensity", 5.0D, 0.0D, 5.0D);
            maxTsunamiIntensity = builder.comment("Intensidad de tsunami (1 a 5)").defineInRange("maxTsunamiIntensity", 5.0D, 1.0D, 5.0D);
            maxVolcanoIntensity = builder.comment("Intensidad volcanica (1 a 5)").defineInRange("maxVolcanoIntensity", 5.0D, 1.0D, 5.0D);
            maxEarthquakeMagnitude = builder.comment("Magnitud sismica (3.0 a 9.5)").defineInRange("maxEarthquakeMagnitude", 9.5D, 3.0D, 9.5D);
            maxHurricaneCategory = builder.comment("Categoria de huracan (1 a 5)").defineInRange("maxHurricaneCategory", 5.0D, 1.0D, 5.0D);
            maxThunderstormIntensity = builder.comment("Intensidad de tormenta electrica (1 a 5)").defineInRange("maxThunderstormIntensity", 5.0D, 1.0D, 5.0D);
            maxBlizzardIntensity = builder.comment("Intensidad de ventisca (1 a 5)").defineInRange("maxBlizzardIntensity", 5.0D, 1.0D, 5.0D);
            maxWildfireIntensity = builder.comment("Intensidad de incendio forestal (1 a 5)").defineInRange("maxWildfireIntensity", 5.0D, 1.0D, 5.0D);
            builder.pop();

            builder.push("simulation_and_performance");
            defaultRadius = builder.comment("Radio de afectacion por defecto en bloques")
                    .defineInRange("defaultRadius", 48, 12, 160);
            defaultDurationSeconds = builder.comment("Duracion por defecto de un desastre en segundos")
                    .defineInRange("defaultDurationSeconds", 120, 20, 1200);
            maxSimultaneousDisasters = builder.comment("Maximo de desastres activos al mismo tiempo por dimension")
                    .defineInRange("maxSimultaneousDisasters", 3, 1, 10);
            maxSimulationDistance = builder.comment("Distancia maxima respecto al jugador mas cercano para simular destruccion")
                    .defineInRange("maxSimulationDistance", 192, 48, 512);
            maxBlocksPerTick = builder.comment("Limite estricto de modificaciones de bloques por tick del servidor")
                    .defineInRange("maxBlocksPerTick", 64, 5, 512);
            broadcastDisasterMessages = builder.comment("Enviar avisos de inicio, fase y fin a jugadores cercanos")
                    .define("broadcastDisasterMessages", true);
            builder.pop();

            builder.push("destruction_and_protection");
            enableBlockDestruction = builder.comment("Permitir destruccion y alteracion de bloques del entorno")
                    .define("enableBlockDestruction", true);
            enableEntityDamage = builder.comment("Permitir dano fisico/ambiental a entidades")
                    .define("enableEntityDamage", true);
            protectStructures = builder.comment("Proteger bloques con inventario/BlockEntity (cofres, hornos, faros), camas y portales")
                    .define("protectStructures", true);
            protectedBlocks = builder.comment("Lista de IDs de bloques inmunes a todos los desastres")
                    .defineList("protectedBlocks", Arrays.asList(
                            "minecraft:bedrock",
                            "minecraft:barrier",
                            "minecraft:command_block",
                            "minecraft:repeating_command_block",
                            "minecraft:chain_command_block",
                            "minecraft:obsidian",
                            "minecraft:crying_obsidian",
                            "minecraft:reinforced_deepslate",
                            "minecraft:end_portal_frame",
                            "minecraft:beacon",
                            "minecraft:spawner"
                    ), entry -> entry instanceof String);
            vulnerableBlocks = builder.comment("Bloques adicionales considerados vulnerables incluso en desastres de baja intensidad")
                    .defineList("vulnerableBlocks", Arrays.asList(
                            "minecraft:glass",
                            "minecraft:glass_pane",
                            "minecraft:sand",
                            "minecraft:gravel",
                            "minecraft:dirt",
                            "minecraft:grass_block"
                    ), entry -> entry instanceof String);
            builder.pop();
        }
    }

    public static class Client {
        public final ForgeConfigSpec.EnumValue<VisualQuality> visualQuality;
        public final ForgeConfigSpec.DoubleValue particleFrequencyMultiplier;
        public final ForgeConfigSpec.BooleanValue enableCameraShake;
        public final ForgeConfigSpec.DoubleValue cameraShakeStrength;
        public final ForgeConfigSpec.BooleanValue enableAtmosphericEffects;
        public final ForgeConfigSpec.BooleanValue enableAmbientSounds;
        public final ForgeConfigSpec.BooleanValue enableHudIndicator;

        public Client(ForgeConfigSpec.Builder builder) {
            builder.push("visuals_and_audio");
            visualQuality = builder.comment("Calidad visual: LOW, MEDIUM, HIGH")
                    .defineEnum("visualQuality", VisualQuality.MEDIUM);
            particleFrequencyMultiplier = builder.comment("Multiplicador adicional de densidad de particulas")
                    .defineInRange("particleFrequencyMultiplier", 1.0D, 0.1D, 2.0D);
            enableCameraShake = builder.comment("Habilitar vibracion de camara en terremotos, tornados y erupciones")
                    .define("enableCameraShake", true);
            cameraShakeStrength = builder.comment("Multiplicador de intensidad de sacudida de camara")
                    .defineInRange("cameraShakeStrength", 1.0D, 0.0D, 2.0D);
            enableAtmosphericEffects = builder.comment("Oscurecimiento del cielo, niebla densa y cambios atmosfericos")
                    .define("enableAtmosphericEffects", true);
            enableAmbientSounds = builder.comment("Sonidos ambientales dinamicos de los desastres")
                    .define("enableAmbientSounds", true);
            enableHudIndicator = builder.comment("Mostrar indicador de desastre activo, fase e intensidad en pantalla")
                    .define("enableHudIndicator", true);
            builder.pop();
        }
    }

    public static boolean isDisasterEnabled(DisasterType type) {
        return switch (type) {
            case TORNADO -> COMMON.enableTornado.get();
            case TSUNAMI -> COMMON.enableTsunami.get();
            case VOLCANO -> COMMON.enableVolcano.get();
            case EARTHQUAKE -> COMMON.enableEarthquake.get();
            case HURRICANE -> COMMON.enableHurricane.get();
            case THUNDERSTORM -> COMMON.enableThunderstorm.get();
            case BLIZZARD -> COMMON.enableBlizzard.get();
            case WILDFIRE -> COMMON.enableWildfire.get();
        };
    }

    public static double getConfiguredMaxIntensity(DisasterType type) {
        return switch (type) {
            case TORNADO -> COMMON.maxTornadoIntensity.get();
            case TSUNAMI -> COMMON.maxTsunamiIntensity.get();
            case VOLCANO -> COMMON.maxVolcanoIntensity.get();
            case EARTHQUAKE -> COMMON.maxEarthquakeMagnitude.get();
            case HURRICANE -> COMMON.maxHurricaneCategory.get();
            case THUNDERSTORM -> COMMON.maxThunderstormIntensity.get();
            case BLIZZARD -> COMMON.maxBlizzardIntensity.get();
            case WILDFIRE -> COMMON.maxWildfireIntensity.get();
        };
    }

    public static boolean isProtectedBlockId(BlockState state) {
        ResourceLocation key = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (key == null) {
            return false;
        }
        return COMMON.protectedBlocks.get().contains(key.toString());
    }

    public static boolean isExplicitlyVulnerable(BlockState state) {
        ResourceLocation key = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (key == null) {
            return false;
        }
        return COMMON.vulnerableBlocks.get().contains(key.toString());
    }
}
