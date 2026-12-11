package com.hp.machineryjs.blueprint;

import com.hp.machineryjs.block.ControllerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 按维度与区块分桶的多方块空间索引：
 * 方块发生放置/破坏时在 O(1) 时间内定位可能受影响的控制器并标记 structureDirty，彻底避免每 tick 扫描 3D 矩阵。
 */
public final class MultiblockSpatialIndex {
    private static final Map<ResourceKey<Level>, DimensionIndex> DIMENSIONS = new ConcurrentHashMap<>();

    private MultiblockSpatialIndex() {
    }

    public static void register(Level level, BlockPos controllerPos, MultiblockDefinition.WorldBounds bounds) {
        if (level.isClientSide) {
            return;
        }
        DimensionIndex dim = DIMENSIONS.computeIfAbsent(level.dimension(), k -> new DimensionIndex());
        dim.register(controllerPos.immutable(), bounds);
    }

    public static void unregister(Level level, BlockPos controllerPos) {
        if (level.isClientSide) {
            return;
        }
        DimensionIndex dim = DIMENSIONS.get(level.dimension());
        if (dim != null) {
            dim.unregister(controllerPos);
        }
    }

    /**
     * 响应世界内任意方块变化：按原始长整型区块键 O(1) 查询，非多方块所在区块零额外分配。
     */
    public static void onBlockChanged(Level level, BlockPos changedPos) {
        if (level.isClientSide) {
            return;
        }
        DimensionIndex dim = DIMENSIONS.get(level.dimension());
        if (dim == null) {
            return;
        }
        Set<BlockPos> candidates = dim.getControllersInChunkRaw(ChunkPos.asLong(changedPos));
        if (candidates == null || candidates.isEmpty()) {
            return;
        }
        for (BlockPos ctrlPos : candidates) {
            MultiblockDefinition.WorldBounds bounds = dim.getBounds(ctrlPos);
            if (bounds != null && bounds.contains(changedPos) && level.isLoaded(ctrlPos)) {
                if (level.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity controller) {
                    controller.markStructureDirty();
                }
            }
        }
    }

    /**
     * 响应区块加载：通知覆盖该区块的控制器及时恢复校验。
     */
    public static void onChunkStateChanged(Level level, ChunkPos chunkPos) {
        if (level.isClientSide) {
            return;
        }
        DimensionIndex dim = DIMENSIONS.get(level.dimension());
        if (dim == null) {
            return;
        }
        Set<BlockPos> candidates = dim.getControllersInChunkRaw(chunkPos.toLong());
        if (candidates == null || candidates.isEmpty()) {
            return;
        }
        for (BlockPos ctrlPos : candidates) {
            if (level.isLoaded(ctrlPos) && level.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity controller) {
                controller.markStructureDirty();
            }
        }
    }

    /**
     * 响应区块卸载：即使控制器所在区块本身处于非 tick 边界态，也立即将已成型多方块切入 SUSPENDED 冻结保护。
     */
    public static void onChunkUnloaded(Level level, ChunkPos chunkPos) {
        if (level.isClientSide) {
            return;
        }
        DimensionIndex dim = DIMENSIONS.get(level.dimension());
        if (dim == null) {
            return;
        }
        Set<BlockPos> candidates = dim.getControllersInChunkRaw(chunkPos.toLong());
        if (candidates == null || candidates.isEmpty()) {
            return;
        }
        for (BlockPos ctrlPos : candidates) {
            if (level.isLoaded(ctrlPos) && level.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity controller) {
                controller.onStructureChunkUnloaded();
            }
        }
    }

    /**
     * 在 /reload 刷新多方块定义后，通知当前已追踪的全部控制器重新绑定蓝图与校验。
     */
    public static void markAllDirtyOnReload(ServerLevel level) {
        DimensionIndex dim = DIMENSIONS.get(level.dimension());
        if (dim == null) {
            return;
        }
        for (BlockPos ctrlPos : dim.allControllers()) {
            if (level.isLoaded(ctrlPos) && level.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity controller) {
                controller.onDefinitionsReloaded();
            }
        }
    }

    public static void clearDimension(ResourceKey<Level> dimension) {
        DIMENSIONS.remove(dimension);
    }

    public static void clearAll() {
        DIMENSIONS.clear();
    }

    private static final class DimensionIndex {
        private final Map<Long, Set<BlockPos>> chunkToControllers = new ConcurrentHashMap<>();
        private final Map<BlockPos, MultiblockDefinition.WorldBounds> controllerBounds = new ConcurrentHashMap<>();
        private final Map<BlockPos, Set<Long>> controllerChunks = new ConcurrentHashMap<>();

        synchronized void register(BlockPos controllerPos, MultiblockDefinition.WorldBounds bounds) {
            unregister(controllerPos);
            controllerBounds.put(controllerPos, bounds);
            Set<Long> covered = new HashSet<>();
            int minCx = bounds.minX() >> 4;
            int maxCx = bounds.maxX() >> 4;
            int minCz = bounds.minZ() >> 4;
            int maxCz = bounds.maxZ() >> 4;
            for (int cx = minCx; cx <= maxCx; cx++) {
                for (int cz = minCz; cz <= maxCz; cz++) {
                    long key = ChunkPos.asLong(cx, cz);
                    covered.add(key);
                    chunkToControllers.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(controllerPos);
                }
            }
            controllerChunks.put(controllerPos, covered);
        }

        synchronized void unregister(BlockPos controllerPos) {
            controllerBounds.remove(controllerPos);
            Set<Long> prev = controllerChunks.remove(controllerPos);
            if (prev != null) {
                for (Long key : prev) {
                    Set<BlockPos> set = chunkToControllers.get(key);
                    if (set != null) {
                        set.remove(controllerPos);
                        if (set.isEmpty()) {
                            chunkToControllers.remove(key);
                        }
                    }
                }
            }
        }

        Set<BlockPos> getControllersInChunkRaw(long chunkKey) {
            return chunkToControllers.get(chunkKey);
        }

        MultiblockDefinition.WorldBounds getBounds(BlockPos controllerPos) {
            return controllerBounds.get(controllerPos);
        }

        Set<BlockPos> allControllers() {
            return Collections.unmodifiableSet(new HashSet<>(controllerBounds.keySet()));
        }
    }
}
