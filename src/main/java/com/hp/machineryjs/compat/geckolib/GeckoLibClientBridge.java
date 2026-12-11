package com.hp.machineryjs.compat.geckolib;

import com.hp.machineryjs.block.ControllerBlockEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

/**
 * 仅在检测到 GeckoLib 已加载时由 GeckoLibCompat 延迟调用的客户端渲染器构造桥接类。
 */
final class GeckoLibClientBridge {
    private GeckoLibClientBridge() {
    }

    static BlockEntityRenderer<ControllerBlockEntity> createControllerRenderer(BlockEntityRendererProvider.Context context) {
        return new ControllerGeoBlockEntityRenderer(context);
    }
}
