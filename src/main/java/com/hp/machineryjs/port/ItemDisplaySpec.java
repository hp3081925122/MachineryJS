package com.hp.machineryjs.port;

/**
 * 祭坛/基座方块的世界内悬浮物品渲染规格（原生渲染，无需 GeckoLib 前置）。
 */
public record ItemDisplaySpec(
        boolean enabled,
        float offsetX,
        float offsetY,
        float offsetZ,
        float scale,
        boolean rotate,
        boolean bob
) {
    public static final ItemDisplaySpec NONE = new ItemDisplaySpec(false, 0.5F, 1.15F, 0.5F, 0.65F, true, true);
    public static final ItemDisplaySpec DEFAULT = new ItemDisplaySpec(true, 0.5F, 1.15F, 0.5F, 0.65F, true, true);

    public ItemDisplaySpec {
        scale = scale <= 0.05F ? 0.65F : Math.min(4.0F, scale);
    }

    public static ItemDisplaySpec at(double offsetX, double offsetY, double offsetZ, double scale, boolean rotate, boolean bob) {
        return new ItemDisplaySpec(true, (float) offsetX, (float) offsetY, (float) offsetZ, (float) scale, rotate, bob);
    }
}
