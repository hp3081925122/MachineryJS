package com.hp.machineryjs.blueprint;

import net.minecraft.resources.ResourceLocation;

/**
 * 多方块运行期间自动循环播放的工作音效规格。
 */
public record WorkingSoundSpec(
        ResourceLocation soundId,
        float volume,
        float pitch,
        int intervalTicks
) {
    public WorkingSoundSpec {
        volume = Math.max(0.05F, Math.min(4.0F, volume));
        pitch = Math.max(0.25F, Math.min(2.0F, pitch));
        intervalTicks = Math.max(1, intervalTicks);
    }
}
