package com.hp.machineryjs.blueprint;

import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.ui.UiDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
        public static final StreamCodec<RegistryFriendlyByteBuf, CellSnapshot> STREAM_CODEC = new StreamCodec<>() {
            @Override
            public CellSnapshot decode(RegistryFriendlyByteBuf buf) {
                int rx = buf.readVarInt();
                int ry = buf.readVarInt();
                int rz = buf.readVarInt();
                boolean ctrl = buf.readBoolean();
                boolean air = buf.readBoolean();
                List<ResourceLocation> blocks = ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
                List<PortRole> ports = PortRole.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
                List<String> tiers = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).decode(buf);
                Component desc = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
                return new CellSnapshot(rx, ry, rz, ctrl, air, blocks, ports, tiers, desc);
            }

            @Override
            public void encode(RegistryFriendlyByteBuf buf, CellSnapshot cell) {
                buf.writeVarInt(cell.relX());
                buf.writeVarInt(cell.relY());
                buf.writeVarInt(cell.relZ());
                buf.writeBoolean(cell.controllerCell());
                buf.writeBoolean(cell.airRequired());
                ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, cell.displayBlocks());
                PortRole.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, cell.allowedPorts());
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).encode(buf, cell.allowedPortTiers());
                ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, cell.description());
            }
        };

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
        public static final StreamCodec<RegistryFriendlyByteBuf, PortRuleSnapshot> STREAM_CODEC = StreamCodec.composite(
                PortRole.STREAM_CODEC, PortRuleSnapshot::role,
                ByteBufCodecs.VAR_INT, PortRuleSnapshot::minCount,
                ByteBufCodecs.VAR_INT, PortRuleSnapshot::maxCount,
                PortRuleSnapshot::new
        );
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, ClientMultiblockSnapshot> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ClientMultiblockSnapshot decode(RegistryFriendlyByteBuf buf) {
            ResourceLocation id = buf.readResourceLocation();
            ResourceLocation ctrlId = buf.readResourceLocation();
            Component name = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
            int minX = buf.readVarInt();
            int maxX = buf.readVarInt();
            int minY = buf.readVarInt();
            int maxY = buf.readVarInt();
            int minZ = buf.readVarInt();
            int maxZ = buf.readVarInt();
            int minRepeat = buf.readVarInt();
            int maxRepeat = buf.readVarInt();
            List<CellSnapshot> cells = CellSnapshot.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            List<PortRuleSnapshot> rules = PortRuleSnapshot.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            UiDefinition ui = ByteBufCodecs.optional(UiDefinition.STREAM_CODEC).decode(buf).orElse(null);
            FormedModelSpec formedModel = ByteBufCodecs.optional(FormedModelSpec.STREAM_CODEC).decode(buf).orElse(null);
            return new ClientMultiblockSnapshot(id, ctrlId, name, minX, maxX, minY, maxY, minZ, maxZ, minRepeat, maxRepeat, cells, rules, ui, formedModel);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, ClientMultiblockSnapshot snap) {
            buf.writeResourceLocation(snap.id());
            buf.writeResourceLocation(snap.controllerBlockId());
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, snap.displayName());
            buf.writeVarInt(snap.minX());
            buf.writeVarInt(snap.maxX());
            buf.writeVarInt(snap.minY());
            buf.writeVarInt(snap.maxY());
            buf.writeVarInt(snap.minZ());
            buf.writeVarInt(snap.maxZ());
            buf.writeVarInt(snap.minRepeat());
            buf.writeVarInt(snap.maxRepeat());
            CellSnapshot.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, snap.cells());
            PortRuleSnapshot.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, snap.portRules());
            ByteBufCodecs.optional(UiDefinition.STREAM_CODEC).encode(buf, Optional.ofNullable(snap.uiDefinition()));
            ByteBufCodecs.optional(FormedModelSpec.STREAM_CODEC).encode(buf, Optional.ofNullable(snap.formedModel()));
        }
    };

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
