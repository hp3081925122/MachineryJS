package com.hp.machineryjs.kubejs.builder;

import com.hp.machineryjs.block.PortBlock;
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
