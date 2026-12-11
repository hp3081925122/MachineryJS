package com.hp.machineryjs.client;

import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端多方块世界内全息投影管理器：
 * 支持多控制器独立开关、逐层切片切换（-1 表示全部图层，0..N-1 表示单层）与断线自动清理。
 */
public final class HologramManager {
    public static final class ActiveHologram {
        private final BlockPos controllerPos;
        private final ResourceLocation machineId;
        private final Direction facing;
        private int layerIndex = -1;

        public ActiveHologram(BlockPos controllerPos, ResourceLocation machineId, Direction facing) {
            this.controllerPos = controllerPos.immutable();
            this.machineId = machineId;
            this.facing = facing;
        }

        public BlockPos getControllerPos() {
            return controllerPos;
        }

        public ResourceLocation getMachineId() {
            return machineId;
        }

        public Direction getFacing() {
            return facing;
        }

        public int getLayerIndex() {
            return layerIndex;
        }

        public void cycleLayer(int delta, int layerCount) {
            if (layerCount <= 1) {
                layerIndex = -1;
                return;
            }
            int span = layerCount + 1;
            int shifted = layerIndex + 1;
            int next = Math.floorMod(shifted + delta, span);
            layerIndex = next - 1;
        }
    }

    private static final Map<BlockPos, ActiveHologram> ACTIVE = new ConcurrentHashMap<>();

    private HologramManager() {
    }

    public static boolean toggle(BlockPos controllerPos, ResourceLocation machineId, Direction facing) {
        BlockPos key = controllerPos.immutable();
        if (ACTIVE.remove(key) != null) {
            return false;
        }
        ACTIVE.put(key, new ActiveHologram(key, machineId, facing));
        return true;
    }

    public static boolean isActive(BlockPos controllerPos) {
        return ACTIVE.containsKey(controllerPos);
    }

    public static void remove(BlockPos controllerPos) {
        ACTIVE.remove(controllerPos);
    }

    public static void clearAll() {
        ACTIVE.clear();
    }

    public static Collection<ActiveHologram> getAll() {
        return Collections.unmodifiableCollection(ACTIVE.values());
    }

    /**
     * 查找距离玩家最近的已开启全息投影（在 24 格内），供潜行滚轮切层使用。
     */
    @Nullable
    public static ActiveHologram findNearest(BlockPos playerPos) {
        ActiveHologram nearest = null;
        double bestDistSq = 24.0 * 24.0;
        for (ActiveHologram h : ACTIVE.values()) {
            double dSq = h.controllerPos.distSqr(playerPos);
            if (dSq < bestDistSq) {
                bestDistSq = dSq;
                nearest = h;
            }
        }
        return nearest;
    }

    @Nullable
    public static ClientMultiblockSnapshot resolveSnapshot(ActiveHologram hologram) {
        ClientMultiblockSnapshot snap = MultiblockRegistry.getClientById(hologram.machineId);
        if (snap == null) {
            snap = MultiblockRegistry.getClientByController(hologram.machineId);
        }
        return snap;
    }
}
