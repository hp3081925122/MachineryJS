package com.hp.machineryjs.compat.geckolib;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * GeckoLib 可选软依赖安全探测入口（零 GeckoLib 类引用，未安装 GeckoLib 时绝不触发 ClassNotFoundException）。
 */
public final class GeckoLibCompat {
    private static final boolean LOADED = ModList.get().isLoaded("geckolib");

    private GeckoLibCompat() {
    }

    public static boolean isLoaded() {
        return LOADED;
    }

    public static void registerClientRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (LOADED) {
            GeckoLibClientBridge.registerRenderers(event);
        }
    }
}
