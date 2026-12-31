package com.naturaldisasters.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.core.AbstractDisaster;
import com.naturaldisasters.core.DisasterManager;
import com.naturaldisasters.core.DisasterSavedData;
import com.naturaldisasters.core.DisasterType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

public final class DisasterCommand {
    private static final SuggestionProvider<CommandSourceStack> DISASTER_TYPE_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(Arrays.stream(DisasterType.values()).map(DisasterType::getId), builder);

    private static final SuggestionProvider<CommandSourceStack> TORNADO_SCALE_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("EF0", "EF1", "EF2", "EF3", "EF4", "EF5", "0", "1", "2", "3", "4", "5"), builder);

    private static final SuggestionProvider<CommandSourceStack> LEVEL_1_TO_5_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("1", "2", "3", "4", "5"), builder);

    private static final SuggestionProvider<CommandSourceStack> EARTHQUAKE_MAG_SUGGESTIONS = (context, builder) ->
            SharedSuggestionProvider.suggest(List.of("3.5", "5.0", "6.5", "7.8", "9.0"), builder);

    private DisasterCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("disaster")
                .then(Commands.literal("tornado")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.TORNADO, DisasterType.TORNADO.getDefaultIntensity()))
                        .then(Commands.argument("intensidad", StringArgumentType.word())
                                .suggests(TORNADO_SCALE_SUGGESTIONS)
                                .executes(ctx -> {
                                    String raw = StringArgumentType.getString(ctx, "intensidad");
                                    double parsed = parseTornadoIntensity(raw);
                                    if (Double.isNaN(parsed)) {
                                        ctx.getSource().sendFailure(Component.literal(
                                                "Intensidad de tornado invalida: '" + raw + "'. Usa EF0-EF5 o un numero entre 0 y 5."));
                                        return 0;
                                    }
                                    return spawnDisaster(ctx.getSource(), DisasterType.TORNADO, parsed);
                                })))

                .then(Commands.literal("tsunami")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.TSUNAMI, DisasterType.TSUNAMI.getDefaultIntensity()))
                        .then(Commands.argument("intensidad", IntegerArgumentType.integer(1, 5))
                                .suggests(LEVEL_1_TO_5_SUGGESTIONS)
                                .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.TSUNAMI,
                                        IntegerArgumentType.getInteger(ctx, "intensidad")))))

                .then(Commands.literal("volcano")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.VOLCANO, DisasterType.VOLCANO.getDefaultIntensity()))
                        .then(Commands.argument("intensidad", IntegerArgumentType.integer(1, 5))
                                .suggests(LEVEL_1_TO_5_SUGGESTIONS)
                                .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.VOLCANO,
                                        IntegerArgumentType.getInteger(ctx, "intensidad")))))

                .then(Commands.literal("earthquake")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.EARTHQUAKE, DisasterType.EARTHQUAKE.getDefaultIntensity()))
                        .then(Commands.argument("magnitud", DoubleArgumentType.doubleArg(3.0D, 9.5D))
                                .suggests(EARTHQUAKE_MAG_SUGGESTIONS)
                                .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.EARTHQUAKE,
                                        DoubleArgumentType.getDouble(ctx, "magnitud")))))

                .then(Commands.literal("hurricane")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.HURRICANE, DisasterType.HURRICANE.getDefaultIntensity()))
                        .then(Commands.argument("categoria", IntegerArgumentType.integer(1, 5))
                                .suggests(LEVEL_1_TO_5_SUGGESTIONS)
                                .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.HURRICANE,
                                        IntegerArgumentType.getInteger(ctx, "categoria")))))

                .then(Commands.literal("thunderstorm")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.THUNDERSTORM, DisasterType.THUNDERSTORM.getDefaultIntensity()))
                        .then(Commands.argument("intensidad", IntegerArgumentType.integer(1, 5))
                                .suggests(LEVEL_1_TO_5_SUGGESTIONS)
                                .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.THUNDERSTORM,
                                        IntegerArgumentType.getInteger(ctx, "intensidad")))))

                .then(Commands.literal("blizzard")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.BLIZZARD, DisasterType.BLIZZARD.getDefaultIntensity()))
                        .then(Commands.argument("intensidad", IntegerArgumentType.integer(1, 5))
                                .suggests(LEVEL_1_TO_5_SUGGESTIONS)
                                .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.BLIZZARD,
                                        IntegerArgumentType.getInteger(ctx, "intensidad")))))

                .then(Commands.literal("wildfire")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.WILDFIRE, DisasterType.WILDFIRE.getDefaultIntensity()))
                        .then(Commands.argument("intensidad", IntegerArgumentType.integer(1, 5))
                                .suggests(LEVEL_1_TO_5_SUGGESTIONS)
                                .executes(ctx -> spawnDisaster(ctx.getSource(), DisasterType.WILDFIRE,
                                        IntegerArgumentType.getInteger(ctx, "intensidad")))))

                .then(Commands.literal("stop")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> stopAllDisasters(ctx.getSource()))
                        .then(Commands.argument("tipo", StringArgumentType.word())
                                .suggests(DISASTER_TYPE_SUGGESTIONS)
                                .executes(ctx -> stopSpecificDisaster(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "tipo")))))

                .then(Commands.literal("list")
                        .executes(ctx -> listDisasters(ctx.getSource())))

                .then(Commands.literal("info")
                        .then(Commands.argument("tipo", StringArgumentType.word())
                                .suggests(DISASTER_TYPE_SUGGESTIONS)
                                .executes(ctx -> infoDisaster(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "tipo")))))

                .then(Commands.literal("status")
                        .executes(ctx -> statusDisasters(ctx.getSource())))

                .then(Commands.literal("radius")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("bloques", IntegerArgumentType.integer(12, 160))
                                .executes(ctx -> setRadius(ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx, "bloques")))))

                .then(Commands.literal("duration")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.argument("segundos", IntegerArgumentType.integer(20, 1200))
                                .executes(ctx -> setDuration(ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx, "segundos")))))

                .then(Commands.literal("random")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> spawnRandomDisaster(ctx.getSource())))

                .then(Commands.literal("clear")
                        .requires(src -> src.hasPermission(2))
                        .executes(ctx -> clearDisasters(ctx.getSource())))
        );
    }

    private static double parseTornadoIntensity(String raw) {
        String clean = raw.trim().toUpperCase(Locale.ROOT);
        if (clean.startsWith("EF")) {
            clean = clean.substring(2);
        }
        try {
            double val = Double.parseDouble(clean);
            if (val < 0.0D || val > 5.0D) {
                return Double.NaN;
            }
            return val;
        } catch (NumberFormatException ex) {
            return Double.NaN;
        }
    }

    private static int spawnDisaster(CommandSourceStack source, DisasterType type, double intensity) {
        ServerLevel level = source.getLevel();
        BlockPos basePos = BlockPos.containing(source.getPosition());
        int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, basePos.getX(), basePos.getZ());
        BlockPos spawnPos = new BlockPos(basePos.getX(), Math.max(level.getMinBuildHeight() + 5, surfaceY), basePos.getZ());

        DisasterManager.SpawnResult result = DisasterManager.startDisaster(level, type, spawnPos, intensity);
        if (!result.success()) {
            source.sendFailure(Component.literal(result.message()));
            return 0;
        }

        source.sendSuccess(() -> Component.literal("[NaturalDisasters] ")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal(result.message()).withStyle(ChatFormatting.WHITE)), true);
        return 1;
    }

    private static int stopAllDisasters(CommandSourceStack source) {
        int stopped = DisasterManager.stopAll(source.getLevel());
        if (stopped == 0) {
            source.sendSuccess(() -> Component.literal("No hay desastres activos para detener.")
                    .withStyle(ChatFormatting.GRAY), false);
        } else {
            source.sendSuccess(() -> Component.literal("Se detuvieron " + stopped + " desastre(s) activo(s).")
                    .withStyle(ChatFormatting.GREEN), true);
        }
        return stopped;
    }

    private static int stopSpecificDisaster(CommandSourceStack source, String typeId) {
        DisasterType type = DisasterType.byId(typeId);
        if (type == null) {
            source.sendFailure(Component.literal("Tipo de desastre desconocido: '" + typeId + "'. Usa /disaster list."));
            return 0;
        }
        int stopped = DisasterManager.stopByType(source.getLevel(), type);
        if (stopped == 0) {
            source.sendSuccess(() -> Component.literal("No habia ningun " + type.getDisplayName() + " activo.")
                    .withStyle(ChatFormatting.GRAY), false);
        } else {
            source.sendSuccess(() -> Component.literal("Se detuvieron " + stopped + " instancia(s) de " + type.getDisplayName() + ".")
                    .withStyle(ChatFormatting.GREEN), true);
        }
        return stopped;
    }

    private static int listDisasters(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("=== Desastres Disponibles ===").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        for (DisasterType type : DisasterType.values()) {
            boolean enabled = DisasterConfig.isDisasterEnabled(type);
            ChatFormatting statusColor = enabled ? ChatFormatting.GREEN : ChatFormatting.RED;
            String statusText = enabled ? "Habilitado" : "Deshabilitado";
            source.sendSuccess(() -> Component.literal(" - " + type.getId())
                    .withStyle(ChatFormatting.AQUA)
                    .append(Component.literal(" (" + type.getDisplayName() + ", " + type.getScaleLabel() + ") [")
                            .withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(statusText).withStyle(statusColor))
                    .append(Component.literal("]").withStyle(ChatFormatting.WHITE)), false);
        }
        return 1;
    }

    private static int infoDisaster(CommandSourceStack source, String typeId) {
        DisasterType type = DisasterType.byId(typeId);
        if (type == null) {
            source.sendFailure(Component.literal("Desastre desconocido: '" + typeId + "'. Usa /disaster list."));
            return 0;
        }
        boolean enabled = DisasterConfig.isDisasterEnabled(type);
        double maxConf = DisasterConfig.getConfiguredMaxIntensity(type);

        source.sendSuccess(() -> Component.literal("=== " + type.getDisplayName() + " (" + type.getId() + ") ===")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        source.sendSuccess(() -> Component.literal("Descripcion: ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(type.getDescription()).withStyle(ChatFormatting.WHITE)), false);
        source.sendSuccess(() -> Component.literal("Escala: ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(type.getScaleLabel() + " | Maximo configurado: " + type.formatIntensity(maxConf))
                        .withStyle(ChatFormatting.WHITE)), false);
        source.sendSuccess(() -> Component.literal("Estado: ").withStyle(ChatFormatting.YELLOW)
                .append(Component.literal(enabled ? "Habilitado" : "Deshabilitado")
                        .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED)), false);
        return 1;
    }

    private static int statusDisasters(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        List<AbstractDisaster> active = DisasterManager.getActiveDisasters(level);
        DisasterSavedData data = DisasterSavedData.get(level);

        source.sendSuccess(() -> Component.literal("=== Estado de Desastres ===").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        source.sendSuccess(() -> Component.literal(String.format(
                "Radio activo: %d bloques | Duracion configurada: %ds | Cola bloques pendientes: %d",
                data.getEffectiveRadius(),
                data.getEffectiveDurationSeconds(),
                DisasterManager.getQueue(level).getPendingCount()
        )).withStyle(ChatFormatting.GRAY), false);

        if (active.isEmpty()) {
            source.sendSuccess(() -> Component.literal("No hay desastres activos en esta dimension.")
                    .withStyle(ChatFormatting.GREEN), false);
            return 1;
        }

        for (AbstractDisaster disaster : active) {
            source.sendSuccess(() -> Component.literal(String.format(
                    " - %s (%s) | Fase: %s | Restante: %ds | Radio: %d | Pos: [%.0f, %.0f, %.0f]",
                    disaster.getType().getDisplayName(),
                    disaster.getType().formatIntensity(disaster.getIntensity()),
                    disaster.getPhase().getDisplayName(),
                    disaster.getRemainingSeconds(),
                    disaster.getRadius(),
                    disaster.getCurrentPos().x,
                    disaster.getCurrentPos().y,
                    disaster.getCurrentPos().z
            )).withStyle(ChatFormatting.YELLOW), false);
        }
        return active.size();
    }

    private static int setRadius(CommandSourceStack source, int radius) {
        DisasterManager.setRadius(source.getLevel(), radius);
        source.sendSuccess(() -> Component.literal("Radio de afectacion actualizado a " + radius + " bloques (aplicado a desastres activos y futuros).")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int setDuration(CommandSourceStack source, int seconds) {
        DisasterManager.setDurationSeconds(source.getLevel(), seconds);
        source.sendSuccess(() -> Component.literal("Duracion actualizada a " + seconds + " segundos (aplicado a desastres activos y futuros).")
                .withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int spawnRandomDisaster(CommandSourceStack source) {
        List<DisasterType> enabled = Arrays.stream(DisasterType.values())
                .filter(DisasterConfig::isDisasterEnabled)
                .toList();
        if (enabled.isEmpty()) {
            source.sendFailure(Component.literal("Todos los desastres estan deshabilitados en la configuracion."));
            return 0;
        }
        Random rand = new Random();
        DisasterType chosen = enabled.get(rand.nextInt(enabled.size()));
        double min = chosen.getMinIntensity();
        double max = Math.min(chosen.getMaxIntensity(), DisasterConfig.getConfiguredMaxIntensity(chosen));
        double intensity;
        if (chosen == DisasterType.EARTHQUAKE) {
            intensity = Math.round((min + rand.nextDouble() * (max - min)) * 10.0D) / 10.0D;
        } else {
            int minInt = (int) Math.ceil(min);
            int maxInt = Math.max(minInt, (int) Math.floor(max));
            intensity = minInt + rand.nextInt(maxInt - minInt + 1);
        }
        return spawnDisaster(source, chosen, intensity);
    }

    private static int clearDisasters(CommandSourceStack source) {
        int cleared = DisasterManager.clearAllSafe(source.getLevel());
        source.sendSuccess(() -> Component.literal(
                "Limpieza segura completada: " + cleared + " desastre(s) finalizado(s), cola de destruccion vaciada y clima restaurado.")
                .withStyle(ChatFormatting.AQUA), true);
        return 1;
    }
}
