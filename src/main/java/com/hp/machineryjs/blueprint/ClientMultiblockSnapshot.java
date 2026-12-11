package com.hp.machineryjs.blueprint;

import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.ui.UiDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 同步到客户端的多方块轻量快照：用于客户端全息投影、错块对比、控制器界面与 JEI/EMI 3D 结构预览。
 */
public record ClientMultiblockSnapshot(
        ResourceLocation id,
        ResourceLocation controllerBlockId,
        Component displayName,
        int minX, int maxX,
        int minY, int maxY,
        int minZ, int maxZ,
        int minRepeat,
        int maxRepeat,
        List<CellSnapshot> cells,
        List<PortRuleSnapshot> portRules,
        @Nullable UiDefinition uiDefinition,
        @Nullable FormedModelSpec formedModel
) {
    /**
     * 单个非任意格的客户端展示与核验快照。
     */
    public record CellSnapshot(
            int relX,
            int relY,
            int relZ,
            boolean controllerCell,
            boolean airRequired,
            List<ResourceLocation> displayBlocks,
            List<PortRole> allowedPorts,
            List<String> allowedPortTiers,
            Component description
    ) {
        public void writeToBuf(FriendlyByteBuf buf) {
            buf.writeVarInt(relX);
            buf.writeVarInt(relY);
            buf.writeVarInt(relZ);
            buf.writeBoolean(controllerCell);
            buf.writeBoolean(airRequired);
            buf.writeVarInt(displayBlocks.size());
            for (ResourceLocation loc : displayBlocks) {
                buf.writeResourceLocation(loc);
            }
            buf.writeVarInt(allowedPorts.size());
            for (PortRole role : allowedPorts) {
                role.writeToBuf(buf);
            }
            buf.writeVarInt(allowedPortTiers.size());
            for (String tier : allowedPortTiers) {
                buf.writeUtf(tier);
            }
            buf.writeComponent(description);
        }

        public static CellSnapshot readFromBuf(FriendlyByteBuf buf) {
            int rx = buf.readVarInt();
            int ry = buf.readVarInt();
            int rz = buf.readVarInt();
            boolean ctrl = buf.readBoolean();
            boolean air = buf.readBoolean();
            int bCount = buf.readVarInt();
            List<ResourceLocation> blocks = new ArrayList<>(bCount);
            for (int i = 0; i < bCount; i++) {
                blocks.add(buf.readResourceLocation());
            }
            int pCount = buf.readVarInt();
            List<PortRole> ports = new ArrayList<>(pCount);
            for (int i = 0; i < pCount; i++) {
                ports.add(PortRole.readFromBuf(buf));
            }
            int tCount = buf.readVarInt();
            List<String> tiers = new ArrayList<>(tCount);
            for (int i = 0; i < tCount; i++) {
                tiers.add(buf.readUtf());
            }
            Component desc = buf.readComponent();
            return new CellSnapshot(rx, ry, rz, ctrl, air, List.copyOf(blocks), List.copyOf(ports), List.copyOf(tiers), desc);
        }

        public BlockPos toWorldPos(BlockPos controllerPos, Direction facing) {
            return controllerPos.offset(PatternCell.toWorldOffset(relX, relY, relZ, facing));
        }

        /**
         * 客户端本地近似校验方块是否匹配（用于全息投影实时标红错块，零额外发包开销）。
         */
        public boolean matchesClient(BlockState state) {
            if (airRequired) {
                return state.isAir();
            }
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (displayBlocks.contains(id)) {
                return true;
            }
            if (!allowedPorts.isEmpty() && state.getBlock() instanceof com.hp.machineryjs.block.PortBlock portBlock) {
                if (allowedPorts.contains(portBlock.getPortSpec().role())) {
                    return allowedPortTiers.isEmpty() || allowedPortTiers.contains(portBlock.getPortSpec().tier());
                }
            }
            return false;
        }

        public BlockState pickRenderState(long gameTick) {
            if (airRequired || displayBlocks.isEmpty()) {
                return Blocks.AIR.defaultBlockState();
            }
            int idx = (int) ((gameTick / 30L) % displayBlocks.size());
            ResourceLocation blockId = displayBlocks.get(idx);
            Block block = BuiltInRegistries.BLOCK.get(blockId);
            return block.defaultBlockState();
        }
    }

    public record PortRuleSnapshot(
            PortRole role,
            int minCount,
            int maxCount
    ) {
        public void writeToBuf(FriendlyByteBuf buf) {
            role.writeToBuf(buf);
            buf.writeVarInt(minCount);
            buf.writeVarInt(maxCount);
        }

        public static PortRuleSnapshot readFromBuf(FriendlyByteBuf buf) {
            PortRole role = PortRole.readFromBuf(buf);
            int min = buf.readVarInt();
            int max = buf.readVarInt();
            return new PortRuleSnapshot(role, min, max);
        }
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        buf.writeResourceLocation(id);
        buf.writeResourceLocation(controllerBlockId);
        buf.writeComponent(displayName);
        buf.writeVarInt(minX);
        buf.writeVarInt(maxX);
        buf.writeVarInt(minY);
        buf.writeVarInt(maxY);
        buf.writeVarInt(minZ);
        buf.writeVarInt(maxZ);
        buf.writeVarInt(minRepeat);
        buf.writeVarInt(maxRepeat);
        buf.writeVarInt(cells.size());
        for (CellSnapshot cell : cells) {
            cell.writeToBuf(buf);
        }
        buf.writeVarInt(portRules.size());
        for (PortRuleSnapshot rule : portRules) {
            rule.writeToBuf(buf);
        }
        if (uiDefinition != null) {
            buf.writeBoolean(true);
            uiDefinition.writeToBuf(buf);
        } else {
            buf.writeBoolean(false);
        }
        if (formedModel != null) {
            buf.writeBoolean(true);
            formedModel.writeToBuf(buf);
        } else {
            buf.writeBoolean(false);
        }
    }

    public static ClientMultiblockSnapshot readFromBuf(FriendlyByteBuf buf) {
        ResourceLocation id = buf.readResourceLocation();
        ResourceLocation ctrlId = buf.readResourceLocation();
        Component name = buf.readComponent();
        int minX = buf.readVarInt();
        int maxX = buf.readVarInt();
        int minY = buf.readVarInt();
        int maxY = buf.readVarInt();
        int minZ = buf.readVarInt();
        int maxZ = buf.readVarInt();
        int minRepeat = buf.readVarInt();
        int maxRepeat = buf.readVarInt();
        int cellCount = buf.readVarInt();
        List<CellSnapshot> cells = new ArrayList<>(cellCount);
        for (int i = 0; i < cellCount; i++) {
            cells.add(CellSnapshot.readFromBuf(buf));
        }
        int ruleCount = buf.readVarInt();
        List<PortRuleSnapshot> rules = new ArrayList<>(ruleCount);
        for (int i = 0; i < ruleCount; i++) {
            rules.add(PortRuleSnapshot.readFromBuf(buf));
        }
        UiDefinition ui = buf.readBoolean() ? UiDefinition.readFromBuf(buf) : null;
        FormedModelSpec formedModel = buf.readBoolean() ? FormedModelSpec.readFromBuf(buf) : null;
        return new ClientMultiblockSnapshot(
                id, ctrlId, name, minX, maxX, minY, maxY, minZ, maxZ,
                minRepeat, maxRepeat, List.copyOf(cells), List.copyOf(rules), ui, formedModel
        );
    }

    public int layerCount() {
        return maxY - minY + 1;
    }

    /**
     * 汇总多方块材料清单（供 JEI/EMI 结构展示页统计每个候选方块所需数量）。
     */
    public Map<ResourceLocation, Integer> summarizeMaterials() {
        Map<ResourceLocation, Integer> counts = new LinkedHashMap<>();
        counts.merge(controllerBlockId, 1, Integer::sum);
        for (CellSnapshot cell : cells) {
            if (cell.controllerCell() || cell.airRequired() || cell.displayBlocks().isEmpty()) {
                continue;
            }
            counts.merge(cell.displayBlocks().get(0), 1, Integer::sum);
        }
        return counts;
    }

    public static ClientMultiblockSnapshot fromDefinition(MultiblockDefinition def) {
        List<CellSnapshot> cellSnaps = new ArrayList<>();
        for (PatternCell cell : def.getCells()) {
            if (!cell.controllerCell() && cell.matcher().isAny()) {
                continue;
            }
            List<ResourceLocation> displayBlocks = new ArrayList<>();
            if (cell.controllerCell()) {
                displayBlocks.add(def.getControllerBlockId());
            } else {
                for (BlockState st : cell.matcher().getDisplayStates()) {
                    displayBlocks.add(BuiltInRegistries.BLOCK.getKey(st.getBlock()));
                }
            }
            cellSnaps.add(new CellSnapshot(
                    cell.relX(),
                    cell.relY(),
                    cell.relZ(),
                    cell.controllerCell(),
                    !cell.controllerCell() && cell.matcher().isAir(),
                    List.copyOf(displayBlocks),
                    List.copyOf(cell.matcher().getAllowedPorts()),
                    List.copyOf(cell.matcher().getAllowedPortTiers()),
                    cell.controllerCell() ? def.getDisplayName() : cell.matcher().describe()
            ));
        }

        List<PortRuleSnapshot> ruleSnaps = new ArrayList<>();
        for (PortConstraint c : def.getPortConstraints().values()) {
            ruleSnaps.add(new PortRuleSnapshot(c.role(), c.minCount(), c.maxCount()));
        }

        RepeatableLayerSpec rep = def.getRepeatableLayer();
        int minRep = rep == null ? 1 : rep.minRepeat();
        int maxRep = rep == null ? 1 : rep.maxRepeat();
        return new ClientMultiblockSnapshot(
                def.getId(),
                def.getControllerBlockId(),
                def.getDisplayName(),
                def.getMinX(), def.getMaxX(),
                def.getMinY(), def.getMaxY(),
                def.getMinZ(), def.getMaxZ(),
                minRep, maxRep,
                List.copyOf(cellSnaps),
                List.copyOf(ruleSnaps),
                def.getUiDefinition(),
                def.getFormedModel()
        );
    }
}
