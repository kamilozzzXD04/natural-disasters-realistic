package com.naturaldisasters.core;

import com.naturaldisasters.config.DisasterConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

public class DisasterSavedData extends SavedData {
    private static final String DATA_NAME = "naturaldisasters_world_data";

    private final List<AbstractDisaster> activeDisasters = new ArrayList<>();
    private int customRadius = -1;
    private int customDurationSeconds = -1;

    public static DisasterSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(DisasterSavedData::load, DisasterSavedData::new, DATA_NAME);
    }

    public static DisasterSavedData load(CompoundTag tag) {
        DisasterSavedData data = new DisasterSavedData();
        if (tag.contains("CustomRadius")) {
            data.customRadius = tag.getInt("CustomRadius");
        }
        if (tag.contains("CustomDuration")) {
            data.customDurationSeconds = tag.getInt("CustomDuration");
        }
        ListTag list = tag.getList("Disasters", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            AbstractDisaster disaster = DisasterFactory.fromNbt(list.getCompound(i));
            if (disaster != null && !disaster.isFinished()) {
                data.activeDisasters.add(disaster);
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("CustomRadius", customRadius);
        tag.putInt("CustomDuration", customDurationSeconds);
        ListTag list = new ListTag();
        for (AbstractDisaster disaster : activeDisasters) {
            if (!disaster.isFinished()) {
                list.add(disaster.save());
            }
        }
        tag.put("Disasters", list);
        return tag;
    }

    public List<AbstractDisaster> getActiveDisasters() {
        return activeDisasters;
    }

    public int getEffectiveRadius() {
        return customRadius > 0 ? customRadius : DisasterConfig.COMMON.defaultRadius.get();
    }

    public int getEffectiveDurationSeconds() {
        return customDurationSeconds > 0 ? customDurationSeconds : DisasterConfig.COMMON.defaultDurationSeconds.get();
    }

    public void setCustomRadius(int radius) {
        this.customRadius = radius;
        setDirty();
    }

    public void setCustomDurationSeconds(int seconds) {
        this.customDurationSeconds = seconds;
        setDirty();
    }
}
