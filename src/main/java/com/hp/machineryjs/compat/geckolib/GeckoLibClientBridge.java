package com.hp.machineryjs.compat.geckolib;

import com.hp.machineryjs.MachineryRegistries;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * 仅在检测到 GeckoLib 已加载时由 GeckoLibCompat 延迟调用的客户端渲染器注册桥接类。
 */
final class GeckoLibClientBridge {
    private GeckoLibClientBridge() {
    }

    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(MachineryRegistries.CONTROLLER_BE.get(), ControllerGeoBlockEntityRenderer::new);
    }
}
