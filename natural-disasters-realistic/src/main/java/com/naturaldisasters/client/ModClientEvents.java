package com.naturaldisasters.client;

import com.naturaldisasters.NaturalDisastersMod;
import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.network.DisasterSyncData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;

@Mod.EventBusSubscriber(modid = NaturalDisastersMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ModClientEvents {

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        ClientDisasterState.tick();
        ClientDisasterEffects.tickClientEffects(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientDisasterState.clear();
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!DisasterConfig.CLIENT.enableCameraShake.get()) {
            return;
        }
        float shake = ClientDisasterState.getCurrentShakeAmount() * DisasterConfig.CLIENT.cameraShakeStrength.get().floatValue();
        if (shake <= 0.001F) {
            return;
        }
        double t = ClientDisasterState.getClientTickCounter() + event.getPartialTick();
        float yawOffset = (float) (Math.sin(t * 1.9D) * shake * 1.4F);
        float pitchOffset = (float) (Math.cos(t * 2.3D) * shake * 1.1F);
        float rollOffset = (float) (Math.sin(t * 2.7D) * shake * 1.6F);

        event.setYaw(event.getYaw() + yawOffset);
        event.setPitch(event.getPitch() + pitchOffset);
        event.setRoll(event.getRoll() + rollOffset);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (!DisasterConfig.CLIENT.enableAtmosphericEffects.get()) {
            return;
        }
        DisasterSyncData dominant = findDominantNearbyDisaster();
        if (dominant == null) {
            return;
        }
        float influence = computeProximityWeight(dominant);
        if (influence <= 0.01F) {
            return;
        }

        float targetR;
        float targetG;
        float targetB;
        switch (dominant.type()) {
            case VOLCANO -> { targetR = 0.24F; targetG = 0.14F; targetB = 0.12F; }
            case BLIZZARD -> { targetR = 0.82F; targetG = 0.87F; targetB = 0.93F; }
            case WILDFIRE -> { targetR = 0.45F; targetG = 0.26F; targetB = 0.14F; }
            case HURRICANE, THUNDERSTORM -> { targetR = 0.14F; targetG = 0.17F; targetB = 0.22F; }
            case TORNADO -> { targetR = 0.26F; targetG = 0.29F; targetB = 0.25F; }
            case TSUNAMI -> { targetR = 0.18F; targetG = 0.30F; targetB = 0.38F; }
            default -> { return; }
        }

        event.setRed(Mth.lerp(influence, event.getRed(), targetR));
        event.setGreen(Mth.lerp(influence, event.getGreen(), targetG));
        event.setBlue(Mth.lerp(influence, event.getBlue(), targetB));
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (!DisasterConfig.CLIENT.enableAtmosphericEffects.get()) {
            return;
        }
        DisasterSyncData dominant = findDominantNearbyDisaster();
        if (dominant == null) {
            return;
        }
        float influence = computeProximityWeight(dominant);
        if (influence <= 0.05F) {
            return;
        }

        float minFar;
        switch (dominant.type()) {
            case BLIZZARD -> minFar = 14.0F;
            case VOLCANO, WILDFIRE -> minFar = 26.0F;
            case HURRICANE, TORNADO -> minFar = 34.0F;
            case THUNDERSTORM -> minFar = 44.0F;
            default -> { return; }
        }

        float currentFar = event.getFarPlaneDistance();
        float targetFar = Mth.lerp(influence, currentFar, Math.min(currentFar, minFar));
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), targetFar * 0.15F));
        event.setFarPlaneDistance(targetFar);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiOverlayEvent.Post event) {
        if (!DisasterConfig.CLIENT.enableHudIndicator.get()) {
            return;
        }
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.HOTBAR.id())) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            return;
        }

        DisasterSyncData dominant = findDominantNearbyDisaster();
        if (dominant == null) {
            return;
        }

        GuiGraphics gui = event.getGuiGraphics();
        String title = dominant.type().getDisplayName() + " [" + dominant.type().formatIntensity(dominant.intensity()) + "]";
        String detail = "Fase: " + dominant.phase().getDisplayName()
                + " | Fuerza: " + (int) Math.round(dominant.effectiveStrength() * 100.0D) + "%";

        int width = Math.max(mc.font.width(title), mc.font.width(detail)) + 14;
        int x = 10;
        int y = 10;

        gui.fill(x, y, x + width, y + 30, 0xA0101418);
        gui.fill(x, y, x + 3, y + 30, 0xFFFF8800);
        gui.drawString(mc.font, title, x + 7, y + 5, 0xFFFFC857, true);
        gui.drawString(mc.font, detail, x + 7, y + 17, 0xFFE0E6ED, true);
    }

    @Nullable
    private static DisasterSyncData findDominantNearbyDisaster() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return null;
        }
        List<DisasterSyncData> active = ClientDisasterState.getActiveDisasters();
        if (active.isEmpty()) {
            return null;
        }
        Vec3 pos = player.position();
        DisasterSyncData best = null;
        double bestScore = 0.0D;

        for (DisasterSyncData data : active) {
            double dist = pos.distanceTo(new Vec3(data.x(), data.y(), data.z()));
            double range = data.radius() + 64.0D;
            if (dist <= range) {
                double score = (1.0D - dist / range) * data.effectiveStrength();
                if (score > bestScore) {
                    bestScore = score;
                    best = data;
                }
            }
        }
        return best;
    }

    private static float computeProximityWeight(DisasterSyncData data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return 0.0F;
        }
        double dist = mc.player.position().distanceTo(new Vec3(data.x(), data.y(), data.z()));
        double range = data.radius() + 64.0D;
        double proximity = Mth.clamp(1.0D - (dist / range), 0.0D, 1.0D);
        return (float) Mth.clamp(proximity * data.effectiveStrength() * 0.92D, 0.0D, 0.92D);
    }
}
