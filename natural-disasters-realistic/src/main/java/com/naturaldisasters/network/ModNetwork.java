package com.naturaldisasters.network;

import com.naturaldisasters.NaturalDisastersMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.List;

public class ModNetwork {
    private static final String PROTOCOL_VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(NaturalDisastersMod.MOD_ID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static int packetId = 0;

    public static void register() {
        CHANNEL.messageBuilder(SyncDisastersPacket.class, packetId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncDisastersPacket::encode)
                .decoder(SyncDisastersPacket::decode)
                .consumerMainThread(SyncDisastersPacket::handle)
                .add();

        CHANNEL.messageBuilder(CameraShakePacket.class, packetId++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CameraShakePacket::encode)
                .decoder(CameraShakePacket::decode)
                .consumerMainThread(CameraShakePacket::handle)
                .add();
    }

    public static void sendDisastersToDimension(ServerLevel level, List<DisasterSyncData> disasters) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), new SyncDisastersPacket(disasters));
    }

    public static void sendDisastersToPlayer(ServerPlayer player, List<DisasterSyncData> disasters) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new SyncDisastersPacket(disasters));
    }

    public static void sendCameraShake(ServerPlayer player, float intensity, int durationTicks) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CameraShakePacket(intensity, durationTicks));
    }
}
