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
    private final @Nullable RepeatableLayerSpec repeatableLayer;
    private final EnergyLossPolicy energyLossPolicy;
    private final @Nullable WorkingSoundSpec workingSound;
    private final @Nullable FormedModelSpec formedModel;
    private final @Nullable UiDefinition uiDefinition;
    private final MultiblockHooks hooks;

    private final int minX, maxX, minY, maxY, minZ, maxZ;
    private final int boundsMinY, boundsMaxY;
    private final Map<Integer, List<PatternCell>> cellsByRepeat;
    private final Map<Integer, Map<Direction, List<BlockPos>>> rotatedOffsetsByRepeat;

    public MultiblockDefinition(
            ResourceLocation id,
            ResourceLocation controllerBlockId,
            @Nullable Component customDisplayName,
            List<PatternCell> baseCells,
            Map<PortRole, PortConstraint> portConstraints,
            boolean allowSharedPorts,
            int workingTickInterval,
            int fallbackCheckInterval,
            int baseParallel,
            @Nullable RepeatableLayerSpec repeatableLayer,
            @Nullable EnergyLossPolicy energyLossPolicy,
            @Nullable WorkingSoundSpec workingSound,
            @Nullable FormedModelSpec formedModel,
            @Nullable UiDefinition uiDefinition,
            MultiblockHooks hooks
    ) {
        this.id = id;
        this.controllerBlockId = controllerBlockId;
        this.customDisplayName = customDisplayName;
        Map<PortRole, PortConstraint> constraintsCopy = new EnumMap<>(PortRole.class);
        if (portConstraints != null) {
            constraintsCopy.putAll(portConstraints);
        }
        this.portConstraints = Collections.unmodifiableMap(constraintsCopy);
        this.allowSharedPorts = allowSharedPorts;
        this.workingTickInterval = Math.max(1, workingTickInterval);
        this.fallbackCheckInterval = Math.max(20, fallbackCheckInterval);
        this.baseParallel = Math.max(1, baseParallel);
        this.repeatableLayer = repeatableLayer;
        this.energyLossPolicy = energyLossPolicy == null ? EnergyLossPolicy.PAUSE : energyLossPolicy;
        this.workingSound = workingSound;
        this.formedModel = formedModel;
        this.uiDefinition = uiDefinition;
        this.hooks = hooks == null ? MultiblockHooks.EMPTY : hooks;

        List<PatternCell> immutableBase = List.copyOf(baseCells);
        Map<Integer, List<PatternCell>> byRepeat = new java.util.LinkedHashMap<>();
        Map<Integer, Map<Direction, List<BlockPos>>> offsetsByRepeat = new java.util.LinkedHashMap<>();
        if (repeatableLayer == null) {
            byRepeat.put(1, immutableBase);
            offsetsByRepeat.put(1, buildRotatedMap(immutableBase));
            this.cells = immutableBase;
        } else {
            for (int k = repeatableLayer.minRepeat(); k <= repeatableLayer.maxRepeat(); k++) {
                List<PatternCell> expanded = expandCells(immutableBase, repeatableLayer, k);
                byRepeat.put(k, expanded);
                offsetsByRepeat.put(k, buildRotatedMap(expanded));
            }
            this.cells = byRepeat.get(repeatableLayer.minRepeat());
        }
        this.cellsByRepeat = Collections.unmodifiableMap(byRepeat);
        this.rotatedOffsetsByRepeat = Collections.unmodifiableMap(offsetsByRepeat);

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

        int bMinY = ly;
        int bMaxY = uy;
        if (repeatableLayer != null) {
            for (PatternCell cell : this.cellsByRepeat.get(repeatableLayer.maxRepeat())) {
                bMinY = Math.min(bMinY, cell.relY());
                bMaxY = Math.max(bMaxY, cell.relY());
            }
        }
        this.boundsMinY = bMinY;
        this.boundsMaxY = bMaxY;
    }

    private static List<PatternCell> expandCells(List<PatternCell> baseCells, RepeatableLayerSpec spec, int repeatCount) {
        int extra = repeatCount - 1;
        int targetRelY = spec.layerRelY();
        List<PatternCell> out = new ArrayList<>(baseCells.size() + Math.max(0, extra) * 16);
        if (targetRelY > 0) {
            for (PatternCell cell : baseCells) {
                if (cell.relY() < targetRelY) {
                    out.add(cell);
                } else if (cell.relY() == targetRelY) {
                    for (int copy = 0; copy < repeatCount; copy++) {
                        out.add(new PatternCell(cell.relX(), targetRelY + copy, cell.relZ(), cell.symbol(), cell.controllerCell(), cell.matcher()));
                    }
                } else {
                    out.add(new PatternCell(cell.relX(), cell.relY() + extra, cell.relZ(), cell.symbol(), cell.controllerCell(), cell.matcher()));
                }
            }
        } else {
            for (PatternCell cell : baseCells) {
                if (cell.relY() > targetRelY) {
                    out.add(cell);
                } else if (cell.relY() == targetRelY) {
                    for (int copy = 0; copy < repeatCount; copy++) {
                        out.add(new PatternCell(cell.relX(), targetRelY - copy, cell.relZ(), cell.symbol(), cell.controllerCell(), cell.matcher()));
                    }
                } else {
                    out.add(new PatternCell(cell.relX(), cell.relY() - extra, cell.relZ(), cell.symbol(), cell.controllerCell(), cell.matcher()));
                }
            }
        }
        return List.copyOf(out);
    }

    private static Map<Direction, List<BlockPos>> buildRotatedMap(List<PatternCell> cellList) {
        Map<Direction, List<BlockPos>> map = new EnumMap<>(Direction.class);
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            List<BlockPos> offsets = new ArrayList<>(cellList.size());
            for (PatternCell cell : cellList) {
                offsets.add(PatternCell.toWorldOffset(cell.relX(), cell.relY(), cell.relZ(), dir));
            }
            map.put(dir, List.copyOf(offsets));
        }
        return Collections.unmodifiableMap(map);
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
    public RepeatableLayerSpec getRepeatableLayer() {
        return repeatableLayer;
    }

    public EnergyLossPolicy getEnergyLossPolicy() {
        return energyLossPolicy;
    }

    @Nullable
    public WorkingSoundSpec getWorkingSound() {
        return workingSound;
    }

    @Nullable
    public FormedModelSpec getFormedModel() {
        return formedModel;
    }

    public List<PatternCell> getCellsForRepeat(int repeatCount) {
        return cellsByRepeat.getOrDefault(repeatCount, cells);
    }

    public List<BlockPos> getRotatedOffsetsForRepeat(int repeatCount, Direction facing) {
        Direction horizontal = facing.getAxis().isHorizontal() ? facing : Direction.SOUTH;
        Map<Direction, List<BlockPos>> map = rotatedOffsetsByRepeat.get(repeatCount);
        if (map == null) {
            map = rotatedOffsetsByRepeat.values().iterator().next();
        }
        return map.getOrDefault(horizontal, map.get(Direction.SOUTH));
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
        int defaultKey = repeatableLayer == null ? 1 : repeatableLayer.minRepeat();
        return getRotatedOffsetsForRepeat(defaultKey, facing);
    }

    /**
     * 计算指定控制器位置与朝向对应的世界包围盒端点（包含可变层数最大高度，确保空间索引完整监听叠层变化）。
     */
    public WorldBounds getWorldBounds(BlockPos controllerPos, Direction facing) {
        BlockPos c1 = controllerPos.offset(PatternCell.toWorldOffset(minX, boundsMinY, minZ, facing));
        BlockPos c2 = controllerPos.offset(PatternCell.toWorldOffset(maxX, boundsMaxY, maxZ, facing));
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
