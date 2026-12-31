package com.naturaldisasters.network;

import com.naturaldisasters.client.ClientDisasterState;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public class SyncDisastersPacket {
    private final List<DisasterSyncData> disasters;

    public SyncDisastersPacket(List<DisasterSyncData> disasters) {
        this.disasters = disasters;
    }

    public static void encode(SyncDisastersPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.disasters.size());
        for (DisasterSyncData data : msg.disasters) {
            data.write(buf);
        }
    }

    public static SyncDisastersPacket decode(FriendlyByteBuf buf) {
        int size = buf.readInt();
        List<DisasterSyncData> list = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            list.add(DisasterSyncData.read(buf));
        }
        return new SyncDisastersPacket(list);
    }

    public static void handle(SyncDisastersPacket msg, Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientDisasterState.setActiveDisasters(msg.disasters));
        ctx.get().setPacketHandled(true);
    }
}
