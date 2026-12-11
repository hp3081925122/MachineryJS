package com.hp.machineryjs.kubejs.builder;

import com.hp.machineryjs.block.PortBlock;
import com.hp.machineryjs.port.ItemDisplaySpec;
import com.hp.machineryjs.port.MachineryBlockRegistry;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.port.PortSpec;
import dev.latvian.mods.kubejs.block.BlockBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/**
 * 通用多方块仓室方块构建器：支持物品、流体、FE 能量六类输入/输出仓按需自注册。
 */
public class PortBlockBuilder extends BlockBuilder {
    private final transient PortRole role;
    private transient int itemSlots = 9;
    private transient int slotLimit = 64;
    private transient boolean worldInteraction = false;
    private transient ItemDisplaySpec itemDisplay = ItemDisplaySpec.NONE;
    private transient int fluidCapacity = 16000;
    private transient int fluidTanks = 1;
    private transient int energyCapacity = 100000;
    private transient int maxEnergyTransfer = 4096;
    private transient boolean defaultAutoTransfer = false;
    private transient String portTier = "";

    public PortBlockBuilder(ResourceLocation id, PortRole role) {
        super(id);
        this.role = role;
        this.hardness = 3.0F;
        this.resistance = 6.0F;
    }

    public PortBlockBuilder slots(int slots) {
        this.itemSlots = Math.max(1, Math.min(54, slots));
        return this;
    }

    /**
     * 设置单个物品槽位的最大堆叠上限（如祭坛基座设为 1）。
     */
    public PortBlockBuilder slotLimit(int limit) {
        this.slotLimit = Math.max(1, Math.min(64, limit));
        return this;
    }

    /**
     * 开启世界内直接右键放入/取出物品交互（适合祭坛基座、展示台等无需弹出 UI 的物品仓）。
     */
    public PortBlockBuilder worldInteraction() {
        return worldInteraction(true);
    }

    public PortBlockBuilder worldInteraction(boolean enabled) {
        this.worldInteraction = enabled;
        return this;
    }

    /**
     * 开启方块上方 3D 悬浮物品渲染（原生渲染，无需 GeckoLib）。
     */
    public PortBlockBuilder displayItem() {
        this.itemDisplay = ItemDisplaySpec.DEFAULT;
        return this;
    }

    public PortBlockBuilder displayItem(double offsetX, double offsetY, double offsetZ) {
        this.itemDisplay = ItemDisplaySpec.at(offsetX, offsetY, offsetZ, 0.65D, true, true);
        return this;
    }

    public PortBlockBuilder displayItem(double offsetX, double offsetY, double offsetZ, double scale) {
        this.itemDisplay = ItemDisplaySpec.at(offsetX, offsetY, offsetZ, scale, true, true);
        return this;
    }

    public PortBlockBuilder displayItem(double offsetX, double offsetY, double offsetZ, double scale, boolean rotate, boolean bob) {
        this.itemDisplay = ItemDisplaySpec.at(offsetX, offsetY, offsetZ, scale, rotate, bob);
        return this;
    }

    /**
     * 祭坛基座一键预设：1 槽位、单格上限 1、直接右键存取、上方悬浮旋转展示物品。
     */
    public PortBlockBuilder pedestal() {
        return pedestal(1.15D);
    }

    public PortBlockBuilder pedestal(double offsetY) {
        this.itemSlots = 1;
        this.slotLimit = 1;
        this.worldInteraction = true;
        this.itemDisplay = ItemDisplaySpec.at(0.5D, offsetY, 0.5D, 0.65D, true, true);
        return this;
    }

    public PortBlockBuilder capacity(int capacity) {
        if (role.getCategory() == PortRole.Category.FLUID) {
            this.fluidCapacity = Math.max(1000, capacity);
        } else if (role.getCategory() == PortRole.Category.ENERGY) {
            this.energyCapacity = Math.max(1000, capacity);
        }
        return this;
    }

    public PortBlockBuilder tanks(int tanks) {
        this.fluidTanks = Math.max(1, Math.min(4, tanks));
        return this;
    }

    public PortBlockBuilder maxReceive(int fePerTick) {
        this.maxEnergyTransfer = Math.max(1, fePerTick);
        return this;
    }

    public PortBlockBuilder maxExtract(int fePerTick) {
        this.maxEnergyTransfer = Math.max(1, fePerTick);
        return this;
    }

    public PortBlockBuilder maxTransfer(int fePerTick) {
        this.maxEnergyTransfer = Math.max(1, fePerTick);
        return this;
    }

    public PortBlockBuilder autoPull(boolean enabled) {
        this.defaultAutoTransfer = enabled;
        return this;
    }

    public PortBlockBuilder autoPush(boolean enabled) {
        this.defaultAutoTransfer = enabled;
        return this;
    }

    public PortBlockBuilder autoTransfer(boolean enabled) {
        this.defaultAutoTransfer = enabled;
        return this;
    }

    public PortBlockBuilder portTier(String tier) {
        this.portTier = tier == null ? "" : tier.trim();
        return this;
    }

    public PortSpec buildSpec() {
        return new PortSpec(
                role,
                itemSlots,
                slotLimit,
                worldInteraction,
                itemDisplay,
                fluidCapacity,
                fluidTanks,
                energyCapacity,
                maxEnergyTransfer,
                defaultAutoTransfer,
                portTier
        );
    }

    @Override
    public Block createObject() {
        PortBlock block = new PortBlock(this, buildSpec());
        MachineryBlockRegistry.registerPort(this.id, block);
        return block;
    }
}
