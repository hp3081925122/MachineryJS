package com.hp.machineryjs.compat;

import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.client.GuiFluidRenderer;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;

/**
 * JEI 与 EMI 共用的 GUI 内 3D 可旋转多方块结构渲染器：支持姿态感知裁剪视口、自动居中缩放、自由旋转与逐层切片。
 */
public final class Multiblock3DRenderer {
    private Multiblock3DRenderer() {
    }

    public static void render(
            GuiGraphics guiGraphics,
            ClientMultiblockSnapshot snapshot,
            int x,
            int y,
            int width,
            int height,
            float yawDeg,
            float pitchDeg,
            int layerFilter
    ) {
        Minecraft mc = Minecraft.getInstance();
        long tick = mc.level != null ? mc.level.getGameTime() : (System.currentTimeMillis() / 50L);

        int sizeX = Math.max(1, snapshot.maxX() - snapshot.minX() + 1);
        int sizeY = Math.max(1, snapshot.maxY() - snapshot.minY() + 1);
        int sizeZ = Math.max(1, snapshot.maxZ() - snapshot.minZ() + 1);
        float maxDim = (float) Math.sqrt(sizeX * sizeX + sizeY * sizeY + sizeZ * sizeZ);
        float scale = Math.min(width, height) * 0.72F / Math.max(1.5F, maxDim);

        float centerX = (snapshot.minX() + snapshot.maxX() + 1) * 0.5F;
        float centerY = (snapshot.minY() + snapshot.maxY() + 1) * 0.5F;
        float centerZ = (snapshot.minZ() + snapshot.maxZ() + 1) * 0.5F;
        int targetRelY = snapshot.minY() + layerFilter;

        // 先刷新待提交的 2D 批次，再按当前 PoseStack 矩阵变换到屏幕 GUI 坐标后开启 Scissor（兼容 JEI/EMI 与任意 GUI Scale）
        guiGraphics.flush();
        GuiFluidRenderer.enableTransformedScissor(guiGraphics, x, y, width, height);
        PoseStack pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(x + width * 0.5F, y + height * 0.52F, 150.0F);
        pose.scale(scale, -scale, scale);
        pose.mulPose(Axis.XP.rotationDegrees(pitchDeg));
        pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
        pose.translate(-centerX, -centerY, -centerZ);

        RenderSystem.enableDepthTest();
        Lighting.setupFor3DItems();
        BlockRenderDispatcher dispatcher = mc.getBlockRenderer();
        MultiBufferSource.BufferSource buffers = guiGraphics.bufferSource();

        for (ClientMultiblockSnapshot.CellSnapshot cell : snapshot.cells()) {
            if (cell.airRequired()) {
                continue;
            }
            if (layerFilter >= 0 && cell.relY() != targetRelY) {
                continue;
            }
            BlockState state = cell.pickRenderState(tick);
            if (state.isAir()) {
                continue;
            }
            pose.pushPose();
            pose.translate(cell.relX(), cell.relY(), cell.relZ());
            dispatcher.renderSingleBlock(state, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }

        buffers.endBatch();
        RenderSystem.disableDepthTest();
        Lighting.setupFor3DItems();
        pose.popPose();
        guiGraphics.disableScissor();
    }
}
