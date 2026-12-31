package com.naturaldisasters.client;

import com.naturaldisasters.network.DisasterSyncData;

import java.util.Collections;
import java.util.List;

public final class ClientDisasterState {
    private static volatile List<DisasterSyncData> activeDisasters = Collections.emptyList();
    private static float shakeIntensity = 0.0F;
    private static int shakeTicksRemaining = 0;
    private static int shakeMaxTicks = 1;
    private static int clientTickCounter = 0;

    private ClientDisasterState() {
    }

    public static void setActiveDisasters(List<DisasterSyncData> disasters) {
        activeDisasters = List.copyOf(disasters);
    }

    public static List<DisasterSyncData> getActiveDisasters() {
        return activeDisasters;
    }

    public static void triggerCameraShake(float intensity, int durationTicks) {
        if (intensity >= shakeIntensity || shakeTicksRemaining <= 0) {
            shakeIntensity = Math.min(intensity, 3.5F);
            shakeTicksRemaining = Math.max(1, durationTicks);
            shakeMaxTicks = shakeTicksRemaining;
        }
    }

    public static void tick() {
        clientTickCounter++;
        if (shakeTicksRemaining > 0) {
            shakeTicksRemaining--;
            if (shakeTicksRemaining <= 0) {
                shakeIntensity = 0.0F;
            }
        }
    }

    public static float getCurrentShakeAmount() {
        if (shakeTicksRemaining <= 0 || shakeIntensity <= 0.0F) {
            return 0.0F;
        }
        float ratio = (float) shakeTicksRemaining / (float) Math.max(1, shakeMaxTicks);
        return shakeIntensity * ratio;
    }

    public static int getClientTickCounter() {
        return clientTickCounter;
    }

    public static void clear() {
        activeDisasters = Collections.emptyList();
        shakeIntensity = 0.0F;
        shakeTicksRemaining = 0;
    }
}
