package com.hp.machineryjs.client;

import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.block.ItemPortBlockEntity;
import com.hp.machineryjs.compat.geckolib.GeckoLibCompat;
import com.hp.machineryjs.port.ItemDisplaySpec;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * 祭坛与基座专用原生 3D 悬浮物品渲染器（零 GeckoLib 前置）：
 * - PortItemRenderer：渲染开启 displayItem / pedestal 的物品输入/输出基座上方悬浮物品；
 * - UnifiedControllerRenderer：统一负责控制器悬浮物品渲染，并在安装 GeckoLib 时无缝串联成型整体模型渲染。
 */
public final class AltarItemRenderer {
    private AltarItemRenderer() {
    }

    public static void renderFloatingItem(
            ItemStack stack,
            ItemDisplaySpec display,
            @Nullable Level level,
            BlockPos pos,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight
    ) {
        if (stack.isEmpty() || !display.enabled()) {
            return;
        }
        int light = sampleBrightLight(level, pos, packedLight);
        double tick = (level != null ? level.getGameTime() : 0L) + partialTick;
        double phase = ((pos.getX() * 13L + pos.getZ() * 31L) & 255L) * 0.05D;
        double bobY = display.bob() ? Math.sin(tick * 0.1D + phase) * 0.06D : 0.0D;
        float spinDeg = display.rotate() ? (float) ((tick * 2.5D + phase * 20.0D) % 360.0D) : 0.0F;

        poseStack.pushPose();
        // 使用 FIXED 展示上下文保持 2D 物品与 3D 方块尺寸比例饱满，同时按缩放量抬升中心避免贴近或穿入基座顶面
        double visualCenterLift = 0.22D * display.scale();
        poseStack.translate(display.offsetX(), display.offsetY() + visualCenterLift + bobY, display.offsetZ());
        if (display.rotate()) {
            poseStack.mulPose(Axis.YP.rotationDegrees(spinDeg));
        }
        poseStack.scale(display.scale(), display.scale(), display.scale());
        Minecraft.getInstance().getItemRenderer().renderStatic(
                stack,
                ItemDisplayContext.FIXED,
                light,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                bufferSource,
                level,
                (int) pos.asLong()
        );
        poseStack.popPose();
    }

    private static int sampleBrightLight(@Nullable Level level, BlockPos pos, int fallback) {
        if (level == null) {
            return fallback;
        }
        BlockPos above = pos.above();
        if (!level.isLoaded(above)) {
            return fallback;
        }
        int aboveLight = LevelRenderer.getLightColor(level, above);
        int block = Math.max(LightTexture.block(fallback), LightTexture.block(aboveLight));
        int sky = Math.max(LightTexture.sky(fallback), LightTexture.sky(aboveLight));
        return LightTexture.pack(block, sky);
    }

    /**
     * 物品输入/输出基座渲染器（未开启 displayItem 时首行直接短路，对普通工业总线零开销）。
     */
    public static final class PortItemRenderer implements BlockEntityRenderer<ItemPortBlockEntity> {
        public PortItemRenderer(BlockEntityRendererProvider.Context context) {
        }

        @Override
        public void render(
                ItemPortBlockEntity be,
                float partialTick,
                PoseStack poseStack,
                MultiBufferSource bufferSource,
                int packedLight,
                int packedOverlay
        ) {
            ItemDisplaySpec display = be.getSpec().itemDisplay();
            if (!display.enabled()) {
                return;
            }
            ItemStack stack = be.getDisplayStack();
            if (!stack.isEmpty()) {
                renderFloatingItem(stack, display, be.getLevel(), be.getBlockPos(), partialTick, poseStack, bufferSource, packedLight);
            }
        }

        @Override
        public AABB getRenderBoundingBox(ItemPortBlockEntity be) {
            if (!be.getSpec().itemDisplay().enabled()) {
                return BlockEntityRenderer.super.getRenderBoundingBox(be);
            }
            return new AABB(be.getBlockPos()).expandTowards(0.0D, 1.5D, 0.0D);
        }
    }

    /**
     * 控制器统一渲染入口：同时兼容中央祭坛悬浮物品展示与可选 GeckoLib 成型整体大模型。
     */
    public static final class UnifiedControllerRenderer implements BlockEntityRenderer<ControllerBlockEntity> {
        private final @Nullable BlockEntityRenderer<ControllerBlockEntity> geoDelegate;

        public UnifiedControllerRenderer(BlockEntityRendererProvider.Context context) {
            this.geoDelegate = GeckoLibCompat.createControllerRenderer(context);
        }

        @Override
        public void render(
                ControllerBlockEntity be,
                float partialTick,
                PoseStack poseStack,
                MultiBufferSource bufferSource,
                int packedLight,
                int packedOverlay
        ) {
            if (geoDelegate != null) {
                geoDelegate.render(be, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
            }
            ItemDisplaySpec display = be.getSpec().itemDisplay();
            if (display.enabled()) {
                ItemStack stack = be.getClientDisplayItem();
                if (!stack.isEmpty()) {
                    renderFloatingItem(stack, display, be.getLevel(), be.getBlockPos(), partialTick, poseStack, bufferSource, packedLight);
                }
            }
        }

        @Override
        public AABB getRenderBoundingBox(ControllerBlockEntity be) {
            AABB box = geoDelegate != null
                    ? geoDelegate.getRenderBoundingBox(be)
                    : BlockEntityRenderer.super.getRenderBoundingBox(be);
            if (be.getSpec().itemDisplay().enabled()) {
                // 安装 GeckoLib 时若控制器同时或单独启用了悬浮物品展示，合并上方包围盒防止视角边缘裁剪
                AABB itemBox = new AABB(be.getBlockPos()).expandTowards(0.0D, 1.8D, 0.0D);
                return box.minmax(itemBox);
            }
            return box;
        }

        @Override
        public int getViewDistance() {
            return geoDelegate != null ? geoDelegate.getViewDistance() : BlockEntityRenderer.super.getViewDistance();
        }
    }
}
