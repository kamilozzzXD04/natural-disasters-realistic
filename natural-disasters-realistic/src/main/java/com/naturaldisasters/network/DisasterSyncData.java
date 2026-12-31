package com.naturaldisasters.network;

import com.naturaldisasters.core.DisasterPhase;
import com.naturaldisasters.core.DisasterType;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

public record DisasterSyncData(
        UUID id,
        DisasterType type,
        double x,
        double y,
        double z,
        double intensity,
        int radius,
        DisasterPhase phase,
        double effectiveStrength,
        double progress,
        double windX,
        double windZ
) {
    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(id);
        buf.writeEnum(type);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeDouble(intensity);
        buf.writeInt(radius);
        buf.writeEnum(phase);
        buf.writeDouble(effectiveStrength);
        buf.writeDouble(progress);
        buf.writeDouble(windX);
        buf.writeDouble(windZ);
    }

    public static DisasterSyncData read(FriendlyByteBuf buf) {
        return new DisasterSyncData(
                buf.readUUID(),
                buf.readEnum(DisasterType.class),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readInt(),
                buf.readEnum(DisasterPhase.class),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble()
        );
    }
}
