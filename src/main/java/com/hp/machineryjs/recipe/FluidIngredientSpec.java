package com.hp.machineryjs.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 1.20.1 流体成分匹配规格：完整替代 NeoForge FluidIngredient，支持精确流体 ID 与流体标签匹配及 JEI/EMI 预览展开。
 */
public final class FluidIngredientSpec {
    private final @Nullable ResourceLocation fluidId;
    private final @Nullable TagKey<Fluid> tag;

    private FluidIngredientSpec(@Nullable ResourceLocation fluidId, @Nullable TagKey<Fluid> tag) {
        this.fluidId = fluidId;
        this.tag = tag;
    }

    public static FluidIngredientSpec ofFluid(Fluid fluid) {
        if (fluid == null || fluid == Fluids.EMPTY) {
            throw new IllegalArgumentException("流体成分不能为空流体");
        }
        ResourceLocation key = BuiltInRegistries.FLUID.getKey(fluid);
        return new FluidIngredientSpec(key, null);
    }

    public static FluidIngredientSpec ofFluidId(ResourceLocation id) {
        if (id == null) {
            throw new IllegalArgumentException("流体 ID 不能为空");
        }
        return new FluidIngredientSpec(id, null);
    }

    public static FluidIngredientSpec ofTag(TagKey<Fluid> tag) {
        if (tag == null) {
            throw new IllegalArgumentException("流体标签不能为空");
        }
        return new FluidIngredientSpec(null, tag);
    }

    public static FluidIngredientSpec parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("流体输入字符串不能为空");
        }
        String s = raw.trim();
        if (s.startsWith("#")) {
            ResourceLocation tagId = ResourceLocation.tryParse(s.substring(1).trim());
            if (tagId == null) {
                throw new IllegalArgumentException("无效的流体标签：" + raw);
            }
            return ofTag(TagKey.create(Registries.FLUID, tagId));
        }
        ResourceLocation id = ResourceLocation.tryParse(s);
        if (id == null) {
            throw new IllegalArgumentException("无效的流体 ID：" + raw);
        }
        return ofFluidId(id);
    }

    @Nullable
    public ResourceLocation getFluidId() {
        return fluidId;
    }

    @Nullable
    public TagKey<Fluid> getTag() {
        return tag;
    }

    public boolean isTag() {
        return tag != null;
    }

    public boolean isEmpty() {
        if (tag != null) {
            return false;
        }
        if (fluidId == null || !BuiltInRegistries.FLUID.containsKey(fluidId)) {
            return true;
        }
        return BuiltInRegistries.FLUID.get(fluidId) == Fluids.EMPTY;
    }

    public boolean test(FluidStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (tag != null) {
            return stack.getFluid().builtInRegistryHolder().is(tag);
        }
        if (fluidId != null) {
            return fluidId.equals(BuiltInRegistries.FLUID.getKey(stack.getFluid()));
        }
        return false;
    }

    /**
     * 展开全部匹配流体（按指定毫升数包装），供 JEI/EMI 流体槽循环展示。
     */
    public FluidStack[] getStacks(int amount) {
        int safeAmount = Math.max(1, amount);
        if (tag != null) {
            List<FluidStack> list = new ArrayList<>();
            Set<ResourceLocation> seen = new LinkedHashSet<>();
            BuiltInRegistries.FLUID.getTag(tag).ifPresent(named -> named.forEach(holder -> {
                Fluid f = holder.value();
                if (f != Fluids.EMPTY) {
                    ResourceLocation id = BuiltInRegistries.FLUID.getKey(f);
                    if (seen.add(id)) {
                        list.add(new FluidStack(f, safeAmount));
                    }
                }
            }));
            return list.toArray(FluidStack[]::new);
        }
        if (fluidId != null && BuiltInRegistries.FLUID.containsKey(fluidId)) {
            Fluid f = BuiltInRegistries.FLUID.get(fluidId);
            if (f != Fluids.EMPTY) {
                return new FluidStack[]{new FluidStack(f, safeAmount)};
            }
        }
        return new FluidStack[0];
    }

    public JsonObject toJson() {
        JsonObject obj = new JsonObject();
        if (tag != null) {
            obj.addProperty("tag", tag.location().toString());
        } else if (fluidId != null) {
            obj.addProperty("fluid", fluidId.toString());
        }
        return obj;
    }

    public static FluidIngredientSpec fromJson(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            throw new JsonSyntaxException("流体成分 JSON 不能为空");
        }
        if (element.isJsonPrimitive()) {
            return parse(element.getAsString());
        }
        if (!element.isJsonObject()) {
            throw new JsonSyntaxException("流体成分必须为对象或字符串：" + element);
        }
        JsonObject obj = element.getAsJsonObject();
        if (obj.has("tag")) {
            String rawTag = obj.get("tag").getAsString().trim();
            if (rawTag.startsWith("#")) {
                rawTag = rawTag.substring(1).trim();
            }
            ResourceLocation id = ResourceLocation.tryParse(rawTag);
            if (id == null) {
                throw new JsonSyntaxException("无效的流体标签：" + rawTag);
            }
            return ofTag(TagKey.create(Registries.FLUID, id));
        }
        if (obj.has("fluidTag") || obj.has("fluid_tag")) {
            String rawTag = (obj.has("fluidTag") ? obj.get("fluidTag") : obj.get("fluid_tag")).getAsString().trim();
            if (rawTag.startsWith("#")) {
                rawTag = rawTag.substring(1).trim();
            }
            ResourceLocation id = ResourceLocation.tryParse(rawTag);
            if (id == null) {
                throw new JsonSyntaxException("无效的流体标签：" + rawTag);
            }
            return ofTag(TagKey.create(Registries.FLUID, id));
        }
        if (obj.has("fluid")) {
            ResourceLocation id = ResourceLocation.tryParse(obj.get("fluid").getAsString().trim());
            if (id == null) {
                throw new JsonSyntaxException("无效的流体 ID：" + obj.get("fluid"));
            }
            return ofFluidId(id);
        }
        throw new JsonSyntaxException("流体成分缺少 fluid 或 tag 字段：" + obj);
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        if (tag != null) {
            buf.writeBoolean(true);
            buf.writeResourceLocation(tag.location());
        } else {
            buf.writeBoolean(false);
            buf.writeResourceLocation(fluidId != null ? fluidId : BuiltInRegistries.FLUID.getKey(Fluids.EMPTY));
        }
    }

    public static FluidIngredientSpec readFromBuf(FriendlyByteBuf buf) {
        boolean isTag = buf.readBoolean();
        ResourceLocation loc = buf.readResourceLocation();
        return isTag ? ofTag(TagKey.create(Registries.FLUID, loc)) : ofFluidId(loc);
    }
}
