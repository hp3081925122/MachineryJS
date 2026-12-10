package com.hp.machineryjs.compat.geckolib;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.blueprint.FormedModelSpec;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/**
 * 动态驱动多方块整体外观的 GeckoLib GeoModel：按每台机器的 FormedModelSpec 实时解析模型、贴图与动画路径。
 */
final class DynamicMultiblockGeoModel extends GeoModel<ControllerGeoAnimatable> {
    private static final ResourceLocation EMPTY_ANIM_FALLBACK = MachineryJS.id("animations/empty.animation.json");

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getModelResource(ControllerGeoAnimatable animatable) {
        FormedModelSpec spec = animatable.getActiveSpec();
        return spec != null ? spec.geoModel() : MachineryJS.id("geo/empty.geo.json");
    }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureResource(ControllerGeoAnimatable animatable) {
        FormedModelSpec spec = animatable.getActiveSpec();
        return spec != null ? spec.texture() : ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    }

    @Override
    public ResourceLocation getAnimationResource(ControllerGeoAnimatable animatable) {
        FormedModelSpec spec = animatable.getActiveSpec();
        return (spec != null && spec.animation() != null) ? spec.animation() : EMPTY_ANIM_FALLBACK;
    }

    @Override
    public RenderType getRenderType(ControllerGeoAnimatable animatable, ResourceLocation texture) {
        return RenderType.entityCutoutNoCull(texture);
    }
}
