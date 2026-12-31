package com.naturaldisasters.core;

import com.naturaldisasters.disaster.BlizzardDisaster;
import com.naturaldisasters.disaster.EarthquakeDisaster;
import com.naturaldisasters.disaster.HurricaneDisaster;
import com.naturaldisasters.disaster.ThunderstormDisaster;
import com.naturaldisasters.disaster.TornadoDisaster;
import com.naturaldisasters.disaster.TsunamiDisaster;
import com.naturaldisasters.disaster.VolcanoDisaster;
import com.naturaldisasters.disaster.WildfireDisaster;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;
import java.util.UUID;

public final class DisasterFactory {
    private DisasterFactory() {
    }

    public static AbstractDisaster create(DisasterType type, BlockPos origin, double intensity, int radius, int durationTicks) {
        return instantiate(UUID.randomUUID(), type, origin, intensity, radius, durationTicks);
    }

    @Nullable
    public static AbstractDisaster fromNbt(CompoundTag tag) {
        if (!tag.hasUUID("Id") || !tag.contains("Type")) {
            return null;
        }
        DisasterType type = DisasterType.byId(tag.getString("Type"));
        if (type == null) {
            return null;
        }
        UUID id = tag.getUUID("Id");
        BlockPos origin = BlockPos.of(tag.getLong("Origin"));
        double intensity = tag.getDouble("Intensity");
        int radius = tag.getInt("Radius");
        int maxDuration = tag.getInt("MaxDuration");

        AbstractDisaster disaster = instantiate(id, type, origin, intensity, radius, maxDuration);
        disaster.loadCommon(tag);
        return disaster;
    }

    private static AbstractDisaster instantiate(UUID id, DisasterType type, BlockPos origin,
                                                double intensity, int radius, int durationTicks) {
        return switch (type) {
            case TORNADO -> new TornadoDisaster(id, origin, intensity, radius, durationTicks);
            case TSUNAMI -> new TsunamiDisaster(id, origin, intensity, radius, durationTicks);
            case VOLCANO -> new VolcanoDisaster(id, origin, intensity, radius, durationTicks);
            case EARTHQUAKE -> new EarthquakeDisaster(id, origin, intensity, radius, durationTicks);
            case HURRICANE -> new HurricaneDisaster(id, origin, intensity, radius, durationTicks);
            case THUNDERSTORM -> new ThunderstormDisaster(id, origin, intensity, radius, durationTicks);
            case BLIZZARD -> new BlizzardDisaster(id, origin, intensity, radius, durationTicks);
            case WILDFIRE -> new WildfireDisaster(id, origin, intensity, radius, durationTicks);
        };
    }
}
