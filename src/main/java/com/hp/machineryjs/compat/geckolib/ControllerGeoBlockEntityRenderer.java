package com.hp.machineryjs.compat.geckolib;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.blueprint.FormedModelSpec;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.blueprint.PatternCell;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 可选 GeckoLib 多方块整体渲染器：
 * - 仅在控制器已成型且配置了 formedGeoModel 时渲染完整 .geo.json 模型与待机/运行动画；
 * - 扩展 getRenderBoundingBox 覆盖完整多方块世界包围盒，彻底防止视角离开控制器单格时大模型闪烁消失；
 * - 采样结构外侧与顶部的综合光照，防止被代理块包围导致整体模型发黑；
 * - 缺失模型文件时仅告警一次并安全跳过，绝不崩溃渲染线程。
 */
public final class ControllerGeoBlockEntityRenderer implements BlockEntityRenderer<ControllerBlockEntity> {
    private static final Set<ResourceLocation> WARNED_MISSING_MODELS = ConcurrentHashMap.newKeySet();
    private final Map<String, MultiblockGeoObjectRenderer> rendererCache = new HashMap<>();

    public ControllerGeoBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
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
        if (!be.isClientFormed()) {
            return;
        }
        ClientMultiblockSnapshot snap = MultiblockRegistry.getClientByController(be.getControllerBlockId());
        if (snap == null || snap.formedModel() == null) {
            return;
        }
        FormedModelSpec spec = snap.formedModel();
        if (!GeckoLibCache.getBakedModels().containsKey(spec.geoModel())) {
            if (WARNED_MISSING_MODELS.add(spec.geoModel())) {
                MachineryJS.LOGGER.warn("[MachineryJS] Missing GeckoLib model resource '{}' for machine '{}'", spec.geoModel(), snap.id());
            }
            return;
        }

        ControllerGeoAnimatable animatable = getOrCreateAnimatable(be);
        animatable.setActiveSpec(spec);

        String cacheKey = spec.geoModel() + "|" + spec.autoGlowing();
        MultiblockGeoObjectRenderer geoRenderer = rendererCache.computeIfAbsent(cacheKey, k -> {
            MultiblockGeoObjectRenderer r = new MultiblockGeoObjectRenderer();
            if (spec.autoGlowing()) {
                r.addRenderLayer(new AutoGlowingGeoLayer<>(r));
            }
            return r;
        });

        int light = computeBrightSafeLight(be, snap, packedLight);

        poseStack.pushPose();
        // 与标准 GeoBlockRenderer 对齐：平移至方块底部中心并按控制器朝向旋转，再叠加脚本局部偏移与缩放
        poseStack.translate(0.5D, 0.0D, 0.5D);
        rotateByFacing(be.getFacing(), poseStack);
        poseStack.translate(spec.offsetX(), spec.offsetY(), spec.offsetZ());
        if (spec.scale() != 1.0F) {
            poseStack.scale(spec.scale(), spec.scale(), spec.scale());
        }
        geoRenderer.renderMultiblock(poseStack, animatable, bufferSource, light, partialTick);
        poseStack.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(ControllerBlockEntity be) {
        ClientMultiblockSnapshot snap = MultiblockRegistry.getClientByController(be.getControllerBlockId());
        if (snap == null || snap.formedModel() == null) {
            return BlockEntityRenderer.super.getRenderBoundingBox(be);
        }
        BlockPos origin = be.getBlockPos();
        Direction facing = be.getFacing();
        int extraY = Math.max(0, snap.maxRepeat() - snap.minRepeat());
        BlockPos c1 = origin.offset(PatternCell.toWorldOffset(snap.minX(), snap.minY() - extraY, snap.minZ(), facing));
        BlockPos c2 = origin.offset(PatternCell.toWorldOffset(snap.maxX(), snap.maxY() + extraY, snap.maxZ(), facing));
        return new AABB(
                Math.min(c1.getX(), c2.getX()),
                Math.min(c1.getY(), c2.getY()),
                Math.min(c1.getZ(), c2.getZ()),
                Math.max(c1.getX(), c2.getX()) + 1.0D,
                Math.max(c1.getY(), c2.getY()) + 1.0D,
                Math.max(c1.getZ(), c2.getZ()) + 1.0D
        ).inflate(1.5D);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    private static ControllerGeoAnimatable getOrCreateAnimatable(ControllerBlockEntity be) {
        Object existing = be.getClientGeoAdapter();
        if (existing instanceof ControllerGeoAnimatable anim) {
            return anim;
        }
        ControllerGeoAnimatable created = new ControllerGeoAnimatable(be);
        be.setClientGeoAdapter(created);
        return created;
    }

    private static void rotateByFacing(Direction facing, PoseStack poseStack) {
        switch (facing) {
            case SOUTH -> poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            case WEST -> poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
            case EAST -> poseStack.mulPose(Axis.YP.rotationDegrees(270.0F));
            default -> {
            }
        }
    }

    /**
     * 综合采样控制器自身、控制器正面外侧与多方块顶部的光照，避免内部方块遮挡导致整体模型发黑。
     */
    private static int computeBrightSafeLight(ControllerBlockEntity be, ClientMultiblockSnapshot snap, int fallbackLight) {
        Level level = be.getLevel();
        if (level == null) {
            return fallbackLight;
        }
        int bestBlock = LightTexture.block(fallbackLight);
        int bestSky = LightTexture.sky(fallbackLight);

        BlockPos frontPos = be.getBlockPos().relative(be.getFacing());
        if (level.isLoaded(frontPos)) {
            int l = LevelRenderer.getLightColor(level, frontPos);
            bestBlock = Math.max(bestBlock, LightTexture.block(l));
            bestSky = Math.max(bestSky, LightTexture.sky(l));
        }
        BlockPos topPos = be.getBlockPos().above(Math.max(1, snap.maxY() + 1));
        if (level.isLoaded(topPos)) {
            int l = LevelRenderer.getLightColor(level, topPos);
            bestBlock = Math.max(bestBlock, LightTexture.block(l));
            bestSky = Math.max(bestSky, LightTexture.sky(l));
        }
        return LightTexture.pack(bestBlock, bestSky);
    }

    private static final class MultiblockGeoObjectRenderer extends GeoObjectRenderer<ControllerGeoAnimatable> {
        MultiblockGeoObjectRenderer() {
            super(new DynamicMultiblockGeoModel());
        }

        @Override
        public long getInstanceId(ControllerGeoAnimatable animatable) {
            return animatable.getController().getBlockPos().asLong();
        }

        @Override
        public void preRender(
                PoseStack poseStack,
                ControllerGeoAnimatable animatable,
                BakedGeoModel model,
                @Nullable MultiBufferSource bufferSource,
                @Nullable VertexConsumer buffer,
                boolean isReRender,
                float partialTick,
                int packedLight,
                int packedOverlay,
                int colour
        ) {
            // 覆盖 GeoObjectRenderer 默认的 (0.5, 0.51, 0.5) 偏移，防止大模型浮空 0.01 格
            this.objectRenderTranslations = new Matrix4f(poseStack.last().pose());
            scaleModelForRender(this.scaleWidth, this.scaleHeight, poseStack, animatable, model, isReRender, partialTick, packedLight, packedOverlay);
        }

        void renderMultiblock(
                PoseStack poseStack,
                ControllerGeoAnimatable animatable,
                MultiBufferSource bufferSource,
                int packedLight,
                float partialTick
        ) {
            this.animatable = animatable;
            ResourceLocation tex = getTextureLocation(animatable);
            RenderType renderType = getRenderType(animatable, tex, bufferSource, partialTick);
            VertexConsumer buffer = renderType != null ? bufferSource.getBuffer(renderType) : null;
            defaultRender(poseStack, animatable, bufferSource, renderType, buffer, 0.0F, partialTick, packedLight);
        }
    }
}
