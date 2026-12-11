package com.hp.machineryjs.compat.geckolib;

import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.blueprint.FormedModelSpec;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.util.GeckoLibUtil;
import software.bernie.geckolib.util.RenderUtils;

/**
 * 控制器客户端 GeckoLib 动画适配器：
 * 通过组合方式挂接在 ControllerBlockEntity 的 clientGeoAdapter 槽上，避免核心方块实体直接实现 GeckoLib 接口导致软依赖崩溃。
 */
public final class ControllerGeoAnimatable implements GeoAnimatable {
    private final ControllerBlockEntity controller;
    private final AnimatableInstanceCache cache;
    private @Nullable FormedModelSpec activeSpec;

    public ControllerGeoAnimatable(ControllerBlockEntity controller) {
        this.controller = controller;
        this.cache = GeckoLibUtil.createInstanceCache(this, false);
    }

    public ControllerBlockEntity getController() {
        return controller;
    }

    @Nullable
    public FormedModelSpec getActiveSpec() {
        return activeSpec;
    }

    public void setActiveSpec(@Nullable FormedModelSpec activeSpec) {
        this.activeSpec = activeSpec;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "machinery_state", 4, state -> {
            FormedModelSpec spec = activeSpec;
            if (spec == null || spec.animation() == null) {
                return PlayState.STOP;
            }
            BakedAnimations baked = GeckoLibCache.getBakedAnimations().get(spec.animation());
            if (baked == null) {
                return PlayState.STOP;
            }
            String desired = controller.isClientWorking() ? spec.workingAnimation() : spec.idleAnimation();
            if (desired.isEmpty() || baked.getAnimation(desired) == null) {
                desired = spec.idleAnimation();
            }
            if (desired.isEmpty() || baked.getAnimation(desired) == null) {
                return PlayState.STOP;
            }
            return state.setAndContinue(RawAnimation.begin().thenLoop(desired));
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public double getTick(Object object) {
        return RenderUtils.getCurrentTick();
    }
}
