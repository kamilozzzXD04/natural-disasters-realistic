package com.naturaldisasters.core;

import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.network.DisasterSyncData;
import com.naturaldisasters.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public final class DisasterManager {
    private static final Map<ResourceKey<Level>, BlockDestructionQueue> QUEUES = new HashMap<>();
    private static final Map<ResourceKey<Level>, Integer> SYNC_COUNTERS = new HashMap<>();

    private DisasterManager() {
    }

    public record SpawnResult(boolean success, String message, AbstractDisaster disaster) {
    }

    public static BlockDestructionQueue getQueue(ServerLevel level) {
        return QUEUES.computeIfAbsent(level.dimension(), key -> new BlockDestructionQueue());
    }

    public static SpawnResult startDisaster(ServerLevel level, DisasterType type, BlockPos origin, double requestedIntensity) {
        if (!DisasterConfig.isDisasterEnabled(type)) {
            return new SpawnResult(false, "El desastre '" + type.getDisplayName() + "' esta desactivado en la configuracion.", null);
        }

        DisasterSavedData data = DisasterSavedData.get(level);
        List<AbstractDisaster> active = data.getActiveDisasters();
        int maxSimultaneous = DisasterConfig.COMMON.maxSimultaneousDisasters.get();
        if (active.size() >= maxSimultaneous) {
            return new SpawnResult(false,
                    "Limite de desastres simultaneos alcanzado (" + maxSimultaneous + "). Usa /disaster stop antes de activar otro.",
                    null);
        }

        double maxAllowed = Math.min(type.getMaxIntensity(), DisasterConfig.getConfiguredMaxIntensity(type));
        double clampedIntensity = Mth.clamp(requestedIntensity, type.getMinIntensity(), maxAllowed);

        int radius = data.getEffectiveRadius();
        int durationTicks = data.getEffectiveDurationSeconds() * 20;

        AbstractDisaster disaster = DisasterFactory.create(type, origin, clampedIntensity, radius, durationTicks);
        active.add(disaster);
        data.setDirty();
        syncDimension(level);

        String msg = String.format(
                "%s activado (%s) en [%d, %d, %d] | Radio: %d bloques | Duracion: %ds.",
                type.getDisplayName(),
                type.formatIntensity(clampedIntensity),
                origin.getX(), origin.getY(), origin.getZ(),
                radius,
                durationTicks / 20
        );
        return new SpawnResult(true, msg, disaster);
    }

    public static int stopAll(ServerLevel level) {
        DisasterSavedData data = DisasterSavedData.get(level);
        List<AbstractDisaster> active = data.getActiveDisasters();
        int count = active.size();
        for (AbstractDisaster disaster : active) {
            disaster.stop(level);
        }
        active.clear();
        data.setDirty();
        syncDimension(level);
        return count;
    }

    public static int stopByType(ServerLevel level, DisasterType type) {
        DisasterSavedData data = DisasterSavedData.get(level);
        List<AbstractDisaster> active = data.getActiveDisasters();
        int removed = 0;
        Iterator<AbstractDisaster> it = active.iterator();
        while (it.hasNext()) {
            AbstractDisaster disaster = it.next();
            if (disaster.getType() == type) {
                disaster.stop(level);
                it.remove();
                removed++;
            }
        }
        if (removed > 0) {
            data.setDirty();
            syncDimension(level);
        }
        return removed;
    }

    public static int clearAllSafe(ServerLevel level) {
        DisasterSavedData data = DisasterSavedData.get(level);
        List<AbstractDisaster> active = data.getActiveDisasters();
        int count = active.size();
        for (AbstractDisaster disaster : active) {
            disaster.cleanup(level);
        }
        active.clear();
        getQueue(level).clear();
        level.setWeatherParameters(6000, 0, false, false);
        data.setDirty();
        syncDimension(level);
        return count;
    }

    public static void setRadius(ServerLevel level, int radius) {
        DisasterSavedData data = DisasterSavedData.get(level);
        data.setCustomRadius(radius);
        for (AbstractDisaster disaster : data.getActiveDisasters()) {
            disaster.setRadius(radius);
        }
        data.setDirty();
        syncDimension(level);
    }

    public static void setDurationSeconds(ServerLevel level, int seconds) {
        DisasterSavedData data = DisasterSavedData.get(level);
        data.setCustomDurationSeconds(seconds);
        for (AbstractDisaster disaster : data.getActiveDisasters()) {
            disaster.setDurationSeconds(seconds);
        }
        data.setDirty();
        syncDimension(level);
    }

    public static List<AbstractDisaster> getActiveDisasters(ServerLevel level) {
        return List.copyOf(DisasterSavedData.get(level).getActiveDisasters());
    }

    public static void tickLevel(ServerLevel level) {
        BlockDestructionQueue queue = getQueue(level);
        DisasterSavedData data = DisasterSavedData.get(level);
        List<AbstractDisaster> active = data.getActiveDisasters();

        boolean stateChanged = false;
        if (!active.isEmpty()) {
            Iterator<AbstractDisaster> it = active.iterator();
            while (it.hasNext()) {
                AbstractDisaster disaster = it.next();
                disaster.tickServer(level, queue);
                if (disaster.isFinished()) {
                    it.remove();
                    stateChanged = true;
                }
            }
            data.setDirty();
        }

        queue.processTick(level);

        int counter = SYNC_COUNTERS.getOrDefault(level.dimension(), 0) + 1;
        if (stateChanged || (counter >= 10 && !active.isEmpty())) {
            SYNC_COUNTERS.put(level.dimension(), 0);
            syncDimension(level);
        } else {
            SYNC_COUNTERS.put(level.dimension(), counter >= 20 ? 0 : counter);
        }
    }

    public static void syncDimension(ServerLevel level) {
        List<DisasterSyncData> payload = buildSyncPayload(level);
        ModNetwork.sendDisastersToDimension(level, payload);
    }

    public static void syncPlayer(ServerPlayer player) {
        if (player.level() instanceof ServerLevel serverLevel) {
            ModNetwork.sendDisastersToPlayer(player, buildSyncPayload(serverLevel));
        }
    }

    private static List<DisasterSyncData> buildSyncPayload(ServerLevel level) {
        List<AbstractDisaster> active = DisasterSavedData.get(level).getActiveDisasters();
        List<DisasterSyncData> payload = new ArrayList<>(active.size());
        for (AbstractDisaster disaster : active) {
            if (!disaster.isFinished()) {
                payload.add(disaster.toSyncData());
            }
        }
        return payload;
    }

    public static void clearRuntimeCache() {
        QUEUES.clear();
        SYNC_COUNTERS.clear();
    }
}
