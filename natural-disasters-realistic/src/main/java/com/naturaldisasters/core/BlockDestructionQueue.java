package com.naturaldisasters.core;

import com.naturaldisasters.config.DisasterConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;

public class BlockDestructionQueue {
    public enum ActionType {
        BREAK_TO_AIR,
        BREAK_WITH_DROP,
        REPLACE_STATE,
        LAUNCH_FALLING_BLOCK,
        IGNITE_ABOVE
    }

    public record QueuedMutation(
            BlockPos pos,
            ActionType action,
            BlockState targetState,
            Vec3 velocity,
            boolean dropItem
    ) {}

    private static final int MAX_QUEUE_CAPACITY = 4096;
    private final Deque<QueuedMutation> queue = new ArrayDeque<>();

    public void enqueueBreakToAir(BlockPos pos) {
        enqueue(new QueuedMutation(pos.immutable(), ActionType.BREAK_TO_AIR, Blocks.AIR.defaultBlockState(), Vec3.ZERO, false));
    }

    public void enqueueBreakWithDrop(BlockPos pos) {
        enqueue(new QueuedMutation(pos.immutable(), ActionType.BREAK_WITH_DROP, Blocks.AIR.defaultBlockState(), Vec3.ZERO, true));
    }

    public void enqueueReplace(BlockPos pos, BlockState newState) {
        enqueue(new QueuedMutation(pos.immutable(), ActionType.REPLACE_STATE, newState, Vec3.ZERO, false));
    }

    public void enqueueLaunchFallingBlock(BlockPos pos, Vec3 velocity, boolean dropItem) {
        enqueue(new QueuedMutation(pos.immutable(), ActionType.LAUNCH_FALLING_BLOCK, Blocks.AIR.defaultBlockState(), velocity, dropItem));
    }

    public void enqueueIgniteAbove(BlockPos pos) {
        enqueue(new QueuedMutation(pos.immutable(), ActionType.IGNITE_ABOVE, Blocks.FIRE.defaultBlockState(), Vec3.ZERO, false));
    }

    private void enqueue(QueuedMutation mutation) {
        if (!DisasterConfig.COMMON.enableBlockDestruction.get()) {
            return;
        }
        if (queue.size() >= MAX_QUEUE_CAPACITY) {
            return;
        }
        queue.addLast(mutation);
    }

    public void processTick(ServerLevel level) {
        if (queue.isEmpty()) {
            return;
        }
        if (!DisasterConfig.COMMON.enableBlockDestruction.get()) {
            queue.clear();
            return;
        }

        int budget = DisasterConfig.COMMON.maxBlocksPerTick.get();
        int processed = 0;

        while (processed < budget && !queue.isEmpty()) {
            QueuedMutation mutation = queue.pollFirst();
            if (mutation == null) {
                break;
            }
            BlockPos pos = mutation.pos();
            if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) {
                continue;
            }

            if (mutation.action() == ActionType.IGNITE_ABOVE) {
                BlockPos above = pos.above();
                if (level.isInWorldBounds(above) && level.isLoaded(above) && level.getBlockState(above).isAir()) {
                    BlockState baseState = level.getBlockState(pos);
                    if (!isProtected(level, pos, baseState) && baseState.isSolidRender(level, pos)) {
                        level.setBlock(above, Blocks.FIRE.defaultBlockState(), 3);
                        processed++;
                    }
                }
                continue;
            }

            BlockState current = level.getBlockState(pos);

            if (mutation.action() == ActionType.REPLACE_STATE) {
                if (!current.isAir() && isProtected(level, pos, current)) {
                    continue;
                }
                if (!current.equals(mutation.targetState())) {
                    level.setBlock(pos, mutation.targetState(), 3);
                    processed++;
                }
                continue;
            }

            if (current.isAir() || isProtected(level, pos, current)) {
                continue;
            }

            switch (mutation.action()) {
                case BREAK_TO_AIR -> {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    processed++;
                }
                case BREAK_WITH_DROP -> {
                    level.destroyBlock(pos, true);
                    processed++;
                }
                case LAUNCH_FALLING_BLOCK -> {
                    if (current.getFluidState().isEmpty()) {
                        FallingBlockEntity falling = FallingBlockEntity.fall(level, pos, current);
                        falling.setDeltaMovement(mutation.velocity());
                        falling.dropItem = mutation.dropItem();
                        falling.setHurtsEntities(1.5F, 12);
                        processed++;
                    }
                }
                default -> {
                }
            }
        }
    }

    public boolean isProtected(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getDestroySpeed(level, pos) < 0.0F) {
            return true;
        }
        if (DisasterConfig.isProtectedBlockId(state)) {
            return true;
        }
        if (DisasterConfig.COMMON.protectStructures.get()) {
            if (level.getBlockEntity(pos) != null) {
                return true;
            }
            if (state.is(BlockTags.BEDS) || state.is(BlockTags.PORTALS) || state.is(Blocks.RESPAWN_ANCHOR)) {
                return true;
            }
        }
        return false;
    }

    public boolean canAffectBlock(ServerLevel level, BlockPos pos, BlockState state, float maxHardness) {
        if (state.isAir() || isProtected(level, pos, state)) {
            return false;
        }
        if (DisasterConfig.isExplicitlyVulnerable(state)) {
            return true;
        }
        float hardness = state.getDestroySpeed(level, pos);
        return hardness >= 0.0F && hardness <= maxHardness;
    }

    public void clear() {
        queue.clear();
    }

    public int getPendingCount() {
        return queue.size();
    }
}
