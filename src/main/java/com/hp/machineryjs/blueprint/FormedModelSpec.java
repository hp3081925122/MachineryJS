package com.hp.machineryjs.blueprint;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 多方块成型后的整体 GeckoLib 模型规格：
 * 声明 .geo.json 模型、贴图、可选 .animation.json 动画、朝向同步偏移缩放、发光层及代理隐藏符号集合。
 */
public record FormedModelSpec(
        ResourceLocation geoModel,
        ResourceLocation texture,
        @Nullable ResourceLocation animation,
        String idleAnimation,
        String workingAnimation,
        float offsetX,
        float offsetY,
        float offsetZ,
        float scale,
        boolean hideController,
        boolean autoGlowing,
        Set<Character> hideSymbols
) {
    public FormedModelSpec {
        if (geoModel == null) {
            throw new IllegalArgumentException("整体模型 geo 路径不能为空");
        }
        if (texture == null) {
            throw new IllegalArgumentException("整体模型贴图路径不能为空");
        }
        idleAnimation = idleAnimation == null ? "" : idleAnimation.trim();
        workingAnimation = workingAnimation == null ? "" : workingAnimation.trim();
        scale = scale <= 0.01F ? 1.0F : Math.min(32.0F, scale);
        hideSymbols = hideSymbols == null || hideSymbols.isEmpty()
                ? Set.of()
                : Collections.unmodifiableSet(new LinkedHashSet<>(hideSymbols));
    }

    /**
     * 判断指定蓝图符号的普通结构方块在成型时是否应替换为透明代理占位方块。
     * 若 hideSymbols 为空，默认隐藏全部普通结构方块（不含控制器与仓室）。
     */
    public boolean shouldHideSymbol(char symbol) {
        return hideSymbols.isEmpty() || hideSymbols.contains(symbol);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, FormedModelSpec> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public FormedModelSpec decode(RegistryFriendlyByteBuf buf) {
            ResourceLocation geo = buf.readResourceLocation();
            ResourceLocation tex = buf.readResourceLocation();
            ResourceLocation anim = buf.readBoolean() ? buf.readResourceLocation() : null;
            String idle = buf.readUtf();
            String working = buf.readUtf();
            float ox = buf.readFloat();
            float oy = buf.readFloat();
            float oz = buf.readFloat();
            float scale = buf.readFloat();
            boolean hideCtrl = buf.readBoolean();
            boolean glow = buf.readBoolean();
            int symCount = buf.readVarInt();
            Set<Character> syms = new LinkedHashSet<>(symCount);
            for (int i = 0; i < symCount; i++) {
                syms.add(buf.readChar());
            }
            return new FormedModelSpec(geo, tex, anim, idle, working, ox, oy, oz, scale, hideCtrl, glow, syms);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, FormedModelSpec spec) {
            buf.writeResourceLocation(spec.geoModel());
            buf.writeResourceLocation(spec.texture());
            if (spec.animation() != null) {
                buf.writeBoolean(true);
                buf.writeResourceLocation(spec.animation());
            } else {
                buf.writeBoolean(false);
            }
            buf.writeUtf(spec.idleAnimation());
            buf.writeUtf(spec.workingAnimation());
            buf.writeFloat(spec.offsetX());
            buf.writeFloat(spec.offsetY());
            buf.writeFloat(spec.offsetZ());
            buf.writeFloat(spec.scale());
            buf.writeBoolean(spec.hideController());
            buf.writeBoolean(spec.autoGlowing());
            buf.writeVarInt(spec.hideSymbols().size());
            for (Character ch : spec.hideSymbols()) {
                buf.writeChar(ch);
            }
        }
    };

    /**
     * 规范化 GeckoLib 模型路径：支持传入完整路径（kubejs:geo/ebf.geo.json）或简写（kubejs:ebf）。
     */
    public static ResourceLocation parseGeoPath(String raw) {
        ResourceLocation parsed = parseNonEmpty(raw, "Geo 模型路径");
        String path = parsed.getPath();
        if (!path.startsWith("geo/")) {
            path = "geo/" + path;
        }
        if (!path.endsWith(".json")) {
            path = path + ".geo.json";
        }
        return ResourceLocation.fromNamespaceAndPath(parsed.getNamespace(), path);
    }

    /**
     * 规范化贴图路径：支持传入完整路径（kubejs:textures/block/ebf.png）或简写（kubejs:block/ebf）。
     */
    public static ResourceLocation parseTexturePath(String raw) {
        ResourceLocation parsed = parseNonEmpty(raw, "模型贴图路径");
        String path = parsed.getPath();
        if (!path.startsWith("textures/")) {
            path = "textures/" + path;
        }
        if (!path.endsWith(".png")) {
            path = path + ".png";
        }
        return ResourceLocation.fromNamespaceAndPath(parsed.getNamespace(), path);
    }

    /**
     * 规范化 GeckoLib 动画路径：支持完整路径（kubejs:animations/ebf.animation.json）或简写（kubejs:ebf）。
     */
    @Nullable
    public static ResourceLocation parseAnimationPath(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        ResourceLocation parsed = parseNonEmpty(raw, "Geo 动画路径");
        String path = parsed.getPath();
        if (!path.startsWith("animations/")) {
            path = "animations/" + path;
        }
        if (!path.endsWith(".json")) {
            path = path + ".animation.json";
        }
        return ResourceLocation.fromNamespaceAndPath(parsed.getNamespace(), path);
    }

    private static ResourceLocation parseNonEmpty(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(label + "不能为空");
        }
        ResourceLocation loc = ResourceLocation.tryParse(raw.trim());
        if (loc == null) {
            throw new IllegalArgumentException("无效的" + label + "：" + raw);
        }
        return loc;
    }
}
