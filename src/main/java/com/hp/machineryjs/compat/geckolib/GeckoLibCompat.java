package com.hp.machineryjs.compat.geckolib;

import com.hp.machineryjs.block.ControllerBlockEntity;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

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

    @Nullable
    public static BlockEntityRenderer<ControllerBlockEntity> createControllerRenderer(BlockEntityRendererProvider.Context context) {
        return LOADED ? GeckoLibClientBridge.createControllerRenderer(context) : null;
    }
}
