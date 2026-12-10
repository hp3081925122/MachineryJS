package com.hp.machineryjs.blueprint;

import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.ui.UiDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 完整的不可变多方块机器定义：封装蓝图格、弹性仓室约束、包围盒、自定义 UI 与脚本生命周期钩子。
 */
public final class MultiblockDefinition {
    private final ResourceLocation id;
    private final ResourceLocation controllerBlockId;
    private final @Nullable Component customDisplayName;
    private final List<PatternCell> cells;
    private final Map<PortRole, PortConstraint> portConstraints;
    private final boolean allowSharedPorts;
    private final int workingTickInterval;
    private final int fallbackCheckInterval;
    private final int baseParallel;
    private final @Nullable UiDefinition uiDefinition;
    private final MultiblockHooks hooks;

    private final int minX, maxX, minY, maxY, minZ, maxZ;
    private final Map<Direction, List<BlockPos>> rotatedOffsets;

    public MultiblockDefinition(
            ResourceLocation id,
            ResourceLocation controllerBlockId,
            @Nullable Component customDisplayName,
            List<PatternCell> cells,
            Map<PortRole, PortConstraint> portConstraints,
            boolean allowSharedPorts,
            int workingTickInterval,
            int fallbackCheckInterval,
            int baseParallel,
            @Nullable UiDefinition uiDefinition,
            MultiblockHooks hooks
    ) {
        this.id = id;
        this.controllerBlockId = controllerBlockId;
        this.customDisplayName = customDisplayName;
        this.cells = List.copyOf(cells);
        Map<PortRole, PortConstraint> constraintsCopy = new EnumMap<>(PortRole.class);
        if (portConstraints != null) {
            constraintsCopy.putAll(portConstraints);
        }
        this.portConstraints = Collections.unmodifiableMap(constraintsCopy);
        this.allowSharedPorts = allowSharedPorts;
        this.workingTickInterval = Math.max(1, workingTickInterval);
        this.fallbackCheckInterval = Math.max(20, fallbackCheckInterval);
        this.baseParallel = Math.max(1, baseParallel);
        this.uiDefinition = uiDefinition;
        this.hooks = hooks == null ? MultiblockHooks.EMPTY : hooks;

        int lx = 0, ux = 0, ly = 0, uy = 0, lz = 0, uz = 0;
        for (PatternCell cell : this.cells) {
            lx = Math.min(lx, cell.relX());
            ux = Math.max(ux, cell.relX());
            ly = Math.min(ly, cell.relY());
            uy = Math.max(uy, cell.relY());
            lz = Math.min(lz, cell.relZ());
            uz = Math.max(uz, cell.relZ());
        }
        this.minX = lx;
        this.maxX = ux;
        this.minY = ly;
        this.maxY = uy;
        this.minZ = lz;
        this.maxZ = uz;

        Map<Direction, List<BlockPos>> map = new EnumMap<>(Direction.class);
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            List<BlockPos> offsets = new ArrayList<>(this.cells.size());
            for (PatternCell cell : this.cells) {
                offsets.add(PatternCell.toWorldOffset(cell.relX(), cell.relY(), cell.relZ(), dir));
            }
            map.put(dir, List.copyOf(offsets));
        }
        this.rotatedOffsets = Collections.unmodifiableMap(map);
    }

    public ResourceLocation getId() {
        return id;
    }

    public ResourceLocation getControllerBlockId() {
        return controllerBlockId;
    }

    public Component getDisplayName() {
        if (customDisplayName != null) {
            return customDisplayName;
        }
        if (BuiltInRegistries.BLOCK.containsKey(controllerBlockId)) {
            Block block = BuiltInRegistries.BLOCK.get(controllerBlockId);
            return block.getName();
        }
        return Component.literal(id.getPath());
    }

    public List<PatternCell> getCells() {
        return cells;
    }

    public Map<PortRole, PortConstraint> getPortConstraints() {
        return portConstraints;
    }

    public boolean isAllowSharedPorts() {
        return allowSharedPorts;
    }

    public int getWorkingTickInterval() {
        return workingTickInterval;
    }

    public int getFallbackCheckInterval() {
        return fallbackCheckInterval;
    }

    public int getBaseParallel() {
        return baseParallel;
    }

    @Nullable
    public UiDefinition getUiDefinition() {
        return uiDefinition;
    }

    public MultiblockHooks getHooks() {
        return hooks;
    }

    public int getMinX() {
        return minX;
    }

    public int getMaxX() {
        return maxX;
    }

    public int getMinY() {
        return minY;
    }

    public int getMaxY() {
        return maxY;
    }

    public int getMinZ() {
        return minZ;
    }

    public int getMaxZ() {
        return maxZ;
    }

    public int getLayerCount() {
        return maxY - minY + 1;
    }

    public List<BlockPos> getRotatedOffsets(Direction facing) {
        Direction horizontal = facing.getAxis().isHorizontal() ? facing : Direction.SOUTH;
        return rotatedOffsets.getOrDefault(horizontal, rotatedOffsets.get(Direction.SOUTH));
    }

    /**
     * 计算指定控制器位置与朝向对应的世界包围盒端点（minPos, maxPos）。
     */
    public WorldBounds getWorldBounds(BlockPos controllerPos, Direction facing) {
        BlockPos c1 = controllerPos.offset(PatternCell.toWorldOffset(minX, minY, minZ, facing));
        BlockPos c2 = controllerPos.offset(PatternCell.toWorldOffset(maxX, maxY, maxZ, facing));
        return new WorldBounds(
                Math.min(c1.getX(), c2.getX()),
                Math.min(c1.getY(), c2.getY()),
                Math.min(c1.getZ(), c2.getZ()),
                Math.max(c1.getX(), c2.getX()),
                Math.max(c1.getY(), c2.getY()),
                Math.max(c1.getZ(), c2.getZ())
        );
    }

    public record WorldBounds(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public boolean contains(BlockPos pos) {
            return pos.getX() >= minX && pos.getX() <= maxX
                    && pos.getY() >= minY && pos.getY() <= maxY
                    && pos.getZ() >= minZ && pos.getZ() <= maxZ;
        }
    }
}
