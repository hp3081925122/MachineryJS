package com.hp.machineryjs.client;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * MachineryJS 客户端入口（1.20.1 Forge）：注册菜单屏幕、方块实体渲染器、世界全息投影、潜行滚轮切层与登出清理。
 */
public final class MachineryClient {
    private MachineryClient() {
    }

    @Mod.EventBusSubscriber(modid = MachineryJS.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModClientEvents {
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                MenuScreens.register(MachineryRegistries.CONTROLLER_MENU.get(), ControllerScreen::new);
                MenuScreens.register(MachineryRegistries.ITEM_PORT_MENU.get(), PortScreens.ItemPortScreen::new);
                MenuScreens.register(MachineryRegistries.FLUID_PORT_MENU.get(), PortScreens.FluidPortScreen::new);
                MenuScreens.register(MachineryRegistries.ENERGY_PORT_MENU.get(), PortScreens.EnergyPortScreen::new);
            });
        }

        @SubscribeEvent
        public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            // 统一注册控制器渲染器（兼顾祭坛悬浮物品与可选 GeckoLib 整体模型）以及基座悬浮物品渲染器
            event.registerBlockEntityRenderer(MachineryRegistries.CONTROLLER_BE.get(), AltarItemRenderer.UnifiedControllerRenderer::new);
            event.registerBlockEntityRenderer(MachineryRegistries.ITEM_INPUT_PORT_BE.get(), AltarItemRenderer.PortItemRenderer::new);
            event.registerBlockEntityRenderer(MachineryRegistries.ITEM_OUTPUT_PORT_BE.get(), AltarItemRenderer.PortItemRenderer::new);
        }
    }

    @Mod.EventBusSubscriber(modid = MachineryJS.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeClientEvents {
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
            int delta = event.getScrollDelta() > 0 ? 1 : -1;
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
