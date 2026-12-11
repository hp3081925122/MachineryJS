package com.hp.machineryjs.port;

/**
 * 单个 KubeJS 注册多方块控制器的静态规格配置。
 */
public record ControllerSpec(
        boolean workingBlockState,
        int controllerSlots,
        boolean horizontalFacing,
        int slotLimit,
        boolean worldInteraction,
        ItemDisplaySpec itemDisplay
) {
    public ControllerSpec {
        controllerSlots = Math.max(0, Math.min(27, controllerSlots));
        slotLimit = Math.max(1, Math.min(64, slotLimit));
        itemDisplay = itemDisplay == null ? ItemDisplaySpec.NONE : itemDisplay;
    }

    public ControllerSpec(boolean workingBlockState, int controllerSlots, boolean horizontalFacing) {
        this(workingBlockState, controllerSlots, horizontalFacing, 64, false, ItemDisplaySpec.NONE);
    }
}
