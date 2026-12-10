package com.hp.machineryjs.client;

import com.hp.machineryjs.block.FormedProxyBlockEntity;
import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/**
 * 客户端世界内多方块全息投影渲染器（兼容 Iris / Oculus 光影包）：
 * - 缺块位置：渲染居中微缩幽灵方块 + 浅青提示外框；
 * - 错块位置：使用粒子着色器 + PARTICLES_TARGET 渲染半透明红色预警盒，确保在 BSL / Complementary 等光影下不发白不丢失。
 */
public final class HologramRenderer {
    private static final ResourceLocation WHITE_TEX = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final double MAX_RENDER_DIST_SQ = 48.0 * 48.0;

    // 严格遵守光影兼容规范：使用粒子着色器 + DefaultVertexFormat.PARTICLE + LIGHTMAP + PARTICLES_TARGET
    private static final RenderType SHADER_SAFE_BOX = RenderTypeAccess.createShaderSafeBox();

    private HologramRenderer() {
    }

    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (HologramManager.getAll().isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null) {
            return;
        }

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        BlockRenderDispatcher blockRenderer = mc.getBlockRenderer();
        long gameTick = level.getGameTime();

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        for (HologramManager.ActiveHologram hologram : HologramManager.getAll()) {
            BlockPos ctrlPos = hologram.getControllerPos();
            if (ctrlPos.distToCenterSqr(cam.x, cam.y, cam.z) > MAX_RENDER_DIST_SQ) {
                continue;
            }
            if (!level.isLoaded(ctrlPos)) {
                continue;
            }
            ClientMultiblockSnapshot snap = HologramManager.resolveSnapshot(hologram);
            if (snap == null) {
                continue;
            }

            int layerFilter = hologram.getLayerIndex();
            int targetRelY = snap.minY() + layerFilter;

            for (ClientMultiblockSnapshot.CellSnapshot cell : snap.cells()) {
                if (cell.controllerCell()) {
                    continue;
                }
                if (layerFilter >= 0 && cell.relY() != targetRelY) {
                    continue;
                }
                BlockPos worldPos = cell.toWorldPos(ctrlPos, hologram.getFacing());
                if (!level.isLoaded(worldPos)) {
                    continue;
                }
                BlockState actual = FormedProxyBlockEntity.getEffectiveState(level, worldPos);
                if (cell.matchesClient(actual)) {
                    continue;
                }

                if (!cell.airRequired() && actual.isAir()) {
                    // 缺块：绘制微缩预览方块 + 淡青色高亮外盒
                    BlockState preview = cell.pickRenderState(gameTick);
                    if (!preview.isAir()) {
                        poseStack.pushPose();
                        poseStack.translate(worldPos.getX() + 0.15, worldPos.getY() + 0.15, worldPos.getZ() + 0.15);
                        poseStack.scale(0.70F, 0.70F, 0.70F);
                        blockRenderer.renderSingleBlock(
                                preview,
                                poseStack,
                                buffers,
                                LightTexture.FULL_BRIGHT,
                                OverlayTexture.NO_OVERLAY,
                                ModelData.EMPTY,
                                RenderType.translucent()
                        );
                        poseStack.popPose();
                    }
                    drawTranslucentBox(poseStack, buffers, worldPos, 0.04F, 0.25F, 0.85F, 0.95F, 0.22F);
                } else {
                    // 错块（含要求空气但摆了方块）：渲染脉冲半透明红色警告外盒
                    float pulse = 0.42F + 0.14F * (float) Math.sin((gameTick + event.getPartialTick().getGameTimeDeltaPartialTick(false)) * 0.25);
                    drawTranslucentBox(poseStack, buffers, worldPos, -0.012F, 0.98F, 0.14F, 0.14F, pulse);
                }
            }
        }

        buffers.endBatch(SHADER_SAFE_BOX);
        poseStack.popPose();
    }

    private static void drawTranslucentBox(
            PoseStack poseStack,
            MultiBufferSource buffers,
            BlockPos pos,
            float inset,
            float r,
            float g,
            float b,
            float a
    ) {
        VertexConsumer vc = buffers.getBuffer(SHADER_SAFE_BOX);
        Matrix4f mat = poseStack.last().pose();
        float x0 = pos.getX() + inset;
        float y0 = pos.getY() + inset;
        float z0 = pos.getZ() + inset;
        float x1 = pos.getX() + 1.0F - inset;
        float y1 = pos.getY() + 1.0F - inset;
        float z1 = pos.getZ() + 1.0F - inset;

        // 底部 (Y = y0)
        quad(vc, mat, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a);
        // 顶部 (Y = y1)
        quad(vc, mat, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, r, g, b, a);
        // 北面 (Z = z0)
        quad(vc, mat, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, b, a);
        // 南面 (Z = z1)
        quad(vc, mat, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1, r, g, b, a);
        // 西面 (X = x0)
        quad(vc, mat, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, r, g, b, a);
        // 东面 (X = x1)
        quad(vc, mat, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, b, a);
    }

    private static void quad(
            VertexConsumer vc,
            Matrix4f mat,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float r, float g, float b, float a
    ) {
        vc.addVertex(mat, x0, y0, z0).setUv(0.0F, 0.0F).setColor(r, g, b, a).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x1, y1, z1).setUv(1.0F, 0.0F).setColor(r, g, b, a).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x2, y2, z2).setUv(1.0F, 1.0F).setColor(r, g, b, a).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x3, y3, z3).setUv(0.0F, 1.0F).setColor(r, g, b, a).setLight(LightTexture.FULL_BRIGHT);
    }

    private static final class RenderTypeAccess extends RenderType {
        private RenderTypeAccess(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize,
                                 boolean affectsCrumbling, boolean sortOnUpload, Runnable setupState, Runnable clearState) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setupState, clearState);
        }

        static RenderType createShaderSafeBox() {
            return create(
                    "machineryjs_hologram_box",
                    DefaultVertexFormat.PARTICLE,
                    VertexFormat.Mode.QUADS,
                    TRANSIENT_BUFFER_SIZE,
                    false,
                    true,
                    CompositeState.builder()
                            .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getParticleShader))
                            .setTextureState(new RenderStateShard.TextureStateShard(WHITE_TEX, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setLightmapState(LIGHTMAP)
                            .setCullState(NO_CULL)
                            .setWriteMaskState(COLOR_WRITE)
                            .setDepthTestState(LEQUAL_DEPTH_TEST)
                            .setOutputState(PARTICLES_TARGET)
                            .createCompositeState(false)
            );
        }
    }
}
