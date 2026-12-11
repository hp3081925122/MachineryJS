package com.hp.machineryjs.port;

/**
 * 单个 KubeJS 注册仓室方块的静态规格配置。
 */
public record PortSpec(
        PortRole role,
        int itemSlots,
        int slotLimit,
        boolean worldInteraction,
        ItemDisplaySpec itemDisplay,
        int fluidCapacity,
        int fluidTanks,
        int energyCapacity,
        int maxEnergyTransfer,
        boolean defaultAutoTransfer,
        String tier
) {
    public PortSpec {
        itemSlots = Math.max(1, Math.min(54, itemSlots));
        slotLimit = Math.max(1, Math.min(64, slotLimit));
        itemDisplay = itemDisplay == null ? ItemDisplaySpec.NONE : itemDisplay;
        fluidCapacity = Math.max(1000, fluidCapacity);
        fluidTanks = Math.max(1, Math.min(4, fluidTanks));
        energyCapacity = Math.max(1000, energyCapacity);
        maxEnergyTransfer = Math.max(1, maxEnergyTransfer);
        tier = tier == null ? "" : tier.trim();
    }

    public PortSpec(
            PortRole role,
            int itemSlots,
            int fluidCapacity,
            int fluidTanks,
            int energyCapacity,
            int maxEnergyTransfer,
            boolean defaultAutoTransfer,
            String tier
    ) {
        this(role, itemSlots, 64, false, ItemDisplaySpec.NONE, fluidCapacity, fluidTanks, energyCapacity, maxEnergyTransfer, defaultAutoTransfer, tier);
    }
}
