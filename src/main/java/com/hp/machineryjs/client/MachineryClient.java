package com.hp.machineryjs.client;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.compat.geckolib.GeckoLibCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * MachineryJS 客户端入口：注册菜单屏幕、世界全息投影渲染、潜行滚轮切层与登出清理。
 */
public final class MachineryClient {
    private MachineryClient() {
    }

    @EventBusSubscriber(modid = MachineryJS.MOD_ID, value = Dist.CLIENT)
    public static final class ClientEvents {
        @SubscribeEvent
        public static void onRegisterScreens(RegisterMenuScreensEvent event) {
            event.register(MachineryRegistries.CONTROLLER_MENU.get(), ControllerScreen::new);
            event.register(MachineryRegistries.ITEM_PORT_MENU.get(), PortScreens.ItemPortScreen::new);
            event.register(MachineryRegistries.FLUID_PORT_MENU.get(), PortScreens.FluidPortScreen::new);
            event.register(MachineryRegistries.ENERGY_PORT_MENU.get(), PortScreens.EnergyPortScreen::new);
        }

        @SubscribeEvent
        public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            // 仅在安装了可选软依赖 GeckoLib 时注册控制器整体模型渲染器
            GeckoLibCompat.registerClientRenderers(event);
        }

        @SubscribeEvent
        public static void onRenderLevelStage(RenderLevelStageEvent event) {
            HologramRenderer.onRenderLevel(event);
        }

        @SubscribeEvent
        public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen != null || mc.player == null || !mc.player.isShiftKeyDown()) {
                return;
            }
            if (HologramManager.getAll().isEmpty()) {
                return;
            }
            HologramManager.ActiveHologram nearest = HologramManager.findNearest(mc.player.blockPosition());
            if (nearest == null) {
                return;
            }
            ClientMultiblockSnapshot snap = HologramManager.resolveSnapshot(nearest);
            if (snap == null || snap.layerCount() <= 1) {
                return;
            }
            int delta = event.getScrollDeltaY() > 0 ? 1 : -1;
            nearest.cycleLayer(delta, snap.layerCount());
            int layer = nearest.getLayerIndex();
            Component msg = layer < 0
                    ? Component.translatable("machineryjs.hologram.layer_all")
                    : Component.translatable("machineryjs.hologram.layer_single", layer + 1, snap.layerCount());
            mc.player.displayClientMessage(msg, true);
            event.setCanceled(true);
        }

        @SubscribeEvent
        public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            HologramManager.clearAll();
            MultiblockRegistry.clearClientSnapshots();
        }
    }
}
