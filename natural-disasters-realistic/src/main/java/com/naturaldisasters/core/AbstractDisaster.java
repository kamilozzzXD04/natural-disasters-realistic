package com.naturaldisasters.core;

import com.naturaldisasters.config.DisasterConfig;
import com.naturaldisasters.network.DisasterSyncData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Random;
import java.util.UUID;

public abstract class AbstractDisaster {
    protected final UUID id;
    protected final DisasterType type;
    protected BlockPos origin;
    protected Vec3 currentPos;
    protected double intensity;
    protected int radius;
    protected int maxDurationTicks;
    protected int elapsedTicks;
    protected DisasterPhase phase;
    protected boolean started;
    protected boolean finished;
    protected double windX;
    protected double windZ;
    protected final Random random;

    protected AbstractDisaster(UUID id, DisasterType type, BlockPos origin, double intensity, int radius, int durationTicks) {
        this.id = id;
        this.type = type;
        this.origin = origin.immutable();
        this.currentPos = Vec3.atBottomCenterOf(origin);
        this.intensity = Mth.clamp(intensity, type.getMinIntensity(), type.getMaxIntensity());
        this.radius = Math.max(12, radius);
        this.maxDurationTicks = Math.max(200, durationTicks);
        this.elapsedTicks = 0;
        this.phase = DisasterPhase.FORMATION;
        this.started = false;
        this.finished = false;
        this.random = new Random(id.getMostSignificantBits() ^ origin.asLong());

        double angle = this.random.nextDouble() * Math.PI * 2.0D;
        this.windX = Math.cos(angle);
        this.windZ = Math.sin(angle);
    }

    public final void tickServer(ServerLevel level, BlockDestructionQueue destructionQueue) {
        if (finished) {
            return;
        }

        if (!started) {
            started = true;
            onStart(level);
            notifyNearby(level, Component.literal("[Alerta] ")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                    .append(Component.literal(type.getDisplayName() + " (" + type.formatIntensity(intensity) + ") en formacion.")
                            .withStyle(ChatFormatting.YELLOW)));
        }

        if (!isNearAnyPlayer(level)) {
            elapsedTicks++;
            if (elapsedTicks >= maxDurationTicks) {
                stop(level);
            }
            return;
        }

        DisasterPhase newPhase = computePhase();
        if (newPhase != this.phase) {
            DisasterPhase oldPhase = this.phase;
            this.phase = newPhase;
            onPhaseChanged(level, oldPhase, newPhase);
            notifyNearby(level, Component.literal("[Desastre] ")
                    .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.BOLD)
                    .append(Component.literal(type.getDisplayName() + " ha entrado en etapa de " + newPhase.getDisplayName() + ".")
                            .withStyle(ChatFormatting.GRAY)));
        }

        onTickServer(level, destructionQueue);

        elapsedTicks++;
        if (elapsedTicks >= maxDurationTicks) {
            stop(level);
        }
    }

    protected void notifyNearby(ServerLevel level, Component message) {
        if (!DisasterConfig.COMMON.broadcastDisasterMessages.get()) {
            return;
        }
        for (ServerPlayer player : getNearbyPlayers(level, 64.0D)) {
            player.sendSystemMessage(message);
        }
    }

    protected boolean isNearAnyPlayer(ServerLevel level) {
        double maxDist = DisasterConfig.COMMON.maxSimulationDistance.get() + radius;
        double maxDistSq = maxDist * maxDist;
        for (ServerPlayer player : level.players()) {
            if (player.position().distanceToSqr(currentPos) <= maxDistSq) {
                return true;
            }
        }
        return false;
    }

    protected DisasterPhase computePhase() {
        double progress = getProgress();
        if (progress < 0.20D) {
            return DisasterPhase.FORMATION;
        } else if (progress < 0.78D) {
            return DisasterPhase.INTENSIFICATION;
        } else {
            return DisasterPhase.DISSIPATION;
        }
    }

    public double getProgress() {
        return Mth.clamp((double) elapsedTicks / (double) maxDurationTicks, 0.0D, 1.0D);
    }

    public double getNormalizedIntensity() {
        double range = type.getMaxIntensity() - type.getMinIntensity();
        if (range <= 0.0D) {
            return 1.0D;
        }
        double norm = (intensity - type.getMinIntensity()) / range;
        return Mth.clamp(0.25D + norm * 0.75D, 0.25D, 1.0D);
    }

    public double getPhaseMultiplier() {
        double p = getProgress();
        if (p < 0.20D) {
            return Mth.lerp(p / 0.20D, 0.20D, 0.65D);
        } else if (p < 0.45D) {
            return Mth.lerp((p - 0.20D) / 0.25D, 0.65D, 1.00D);
        } else if (p < 0.78D) {
            return 1.00D;
        } else {
            return Mth.lerp((p - 0.78D) / 0.22D, 1.00D, 0.05D);
        }
    }

    public double getEffectiveStrength() {
        return getNormalizedIntensity() * getPhaseMultiplier();
    }

    public void stop(ServerLevel level) {
        if (!finished) {
            finished = true;
            onStop(level);
            notifyNearby(level, Component.literal("[Finalizado] ")
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD)
                    .append(Component.literal(type.getDisplayName() + " se ha disipado.")
                            .withStyle(ChatFormatting.WHITE)));
        }
    }

    public void cleanup(ServerLevel level) {
        onCleanup(level);
        if (!finished) {
            finished = true;
            onStop(level);
        }
    }

    public void setRadius(int newRadius) {
        this.radius = Mth.clamp(newRadius, 12, 160);
    }

    public void setDurationSeconds(int seconds) {
        int ticks = Mth.clamp(seconds, 20, 1200) * 20;
        this.maxDurationTicks = Math.max(this.elapsedTicks + 40, ticks);
    }

    protected AABB getAffectedBox(double verticalRange) {
        return new AABB(
                currentPos.x - radius, currentPos.y - verticalRange, currentPos.z - radius,
                currentPos.x + radius, currentPos.y + verticalRange, currentPos.z + radius
        );
    }

    protected List<ServerPlayer> getNearbyPlayers(ServerLevel level, double extraDistance) {
        double maxDist = radius + extraDistance;
        double maxDistSq = maxDist * maxDist;
        return level.getPlayers(player -> player.position().distanceToSqr(currentPos) <= maxDistSq);
    }

    protected void onStart(ServerLevel level) {
    }

    protected void onPhaseChanged(ServerLevel level, DisasterPhase oldPhase, DisasterPhase newPhase) {
    }

    protected abstract void onTickServer(ServerLevel level, BlockDestructionQueue destructionQueue);

    protected void onStop(ServerLevel level) {
    }

    protected void onCleanup(ServerLevel level) {
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Id", id);
        tag.putString("Type", type.getId());
        tag.putLong("Origin", origin.asLong());
        tag.putDouble("PosX", currentPos.x);
        tag.putDouble("PosY", currentPos.y);
        tag.putDouble("PosZ", currentPos.z);
        tag.putDouble("Intensity", intensity);
        tag.putInt("Radius", radius);
        tag.putInt("MaxDuration", maxDurationTicks);
        tag.putInt("Elapsed", elapsedTicks);
        tag.putBoolean("Started", started);
        tag.putBoolean("Finished", finished);
        tag.putDouble("WindX", windX);
        tag.putDouble("WindZ", windZ);
        saveAdditional(tag);
        return tag;
    }

    public void loadCommon(CompoundTag tag) {
        this.currentPos = new Vec3(tag.getDouble("PosX"), tag.getDouble("PosY"), tag.getDouble("PosZ"));
        this.elapsedTicks = tag.getInt("Elapsed");
        this.started = tag.getBoolean("Started");
        this.finished = tag.getBoolean("Finished");
        this.windX = tag.getDouble("WindX");
        this.windZ = tag.getDouble("WindZ");
        this.phase = computePhase();
        loadAdditional(tag);
    }

    protected void saveAdditional(CompoundTag tag) {
    }

    protected void loadAdditional(CompoundTag tag) {
    }

    public DisasterSyncData toSyncData() {
        return new DisasterSyncData(
                id,
                type,
                currentPos.x,
                currentPos.y,
                currentPos.z,
                intensity,
                radius,
                phase,
                getEffectiveStrength(),
                getProgress(),
                windX,
                windZ
        );
    }

    public UUID getId() {
        return id;
    }

    public DisasterType getType() {
        return type;
    }

    public BlockPos getOrigin() {
        return origin;
    }

    public Vec3 getCurrentPos() {
        return currentPos;
    }

    public double getIntensity() {
        return intensity;
    }

    public int getRadius() {
        return radius;
    }

    public int getRemainingSeconds() {
        return Math.max(0, (maxDurationTicks - elapsedTicks) / 20);
    }

    public DisasterPhase getPhase() {
        return phase;
    }

    public boolean isFinished() {
        return finished;
    }
}
