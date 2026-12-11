package com.hp.machineryjs.kubejs.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.hp.machineryjs.recipe.ChanceFluidOutput;
import com.hp.machineryjs.recipe.ChanceItemOutput;
import com.hp.machineryjs.recipe.ControllerSlotRequirement;
import com.hp.machineryjs.recipe.FluidIngredientSpec;
import com.hp.machineryjs.recipe.SizedFluidInput;
import com.hp.machineryjs.recipe.SizedItemInput;
import com.mojang.serialization.JsonOps;
import dev.latvian.mods.kubejs.fluid.FluidStackJS;
import dev.latvian.mods.kubejs.fluid.InputFluid;
import dev.latvian.mods.kubejs.fluid.OutputFluid;
import dev.latvian.mods.kubejs.item.InputItem;
import dev.latvian.mods.kubejs.item.OutputItem;
import dev.latvian.mods.kubejs.recipe.InputReplacement;
import dev.latvian.mods.kubejs.recipe.ItemMatch;
import dev.latvian.mods.kubejs.recipe.OutputReplacement;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.ReplacementMatch;
import dev.latvian.mods.kubejs.recipe.component.ComponentRole;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * MachineryJS 配方组件集合（KubeJS 6）：
 * 支持数量前缀、概率简写（"2x mod:item @ 35%"）、流体与流体标签、控制器槽位要求、自定义数据以及 replaceInput / replaceOutput。
 */
public final class MachineryRecipeComponents {
    private static final Pattern CHANCE_PATTERN = Pattern.compile("^(.+?)\\s+@\\s*(\\d+(?:\\.\\d+)?)\\s*(%?)\\s*$");
    private static final Pattern COUNT_PREFIX_PATTERN = Pattern.compile("^(\\d+)\\s*x\\s+(.+)$");

    public static final RecipeComponent<SizedItemInput> SIZED_ITEM_INPUT = new RecipeComponent<>() {
        @Override
        public ComponentRole role() {
            return ComponentRole.INPUT;
        }

        @Override
        public String componentType() {
            return "machineryjs:sized_item_input";
        }

        @Override
        public Class<?> componentClass() {
            return SizedItemInput.class;
        }

        @Override
        public JsonElement write(RecipeJS recipe, SizedItemInput value) {
            return value == null ? new JsonObject() : value.toJson();
        }

        @Override
        public SizedItemInput read(RecipeJS recipe, Object from) {
            if (from instanceof JsonElement je) {
                return SizedItemInput.fromJson(je);
            }
            return parseItemInput(from, 1.0F);
        }

        @Override
        public boolean isInput(RecipeJS recipe, SizedItemInput value, ReplacementMatch match) {
            return value != null && match instanceof ItemMatch itemMatch && itemMatch.contains(value.ingredient());
        }

        @Override
        public SizedItemInput replaceInput(RecipeJS recipe, SizedItemInput original, ReplacementMatch match, InputReplacement with) {
            if (!isInput(recipe, original, match)) {
                return original;
            }
            SizedItemInput parsed = parseItemInput(with, original.chance());
            return new SizedItemInput(parsed.ingredient(), original.count(), original.chance());
        }
    };

    public static final RecipeComponent<SizedFluidInput> SIZED_FLUID_INPUT = new RecipeComponent<>() {
        @Override
        public ComponentRole role() {
            return ComponentRole.INPUT;
        }

        @Override
        public String componentType() {
            return "machineryjs:sized_fluid_input";
        }

        @Override
        public Class<?> componentClass() {
            return SizedFluidInput.class;
        }

        @Override
        public JsonElement write(RecipeJS recipe, SizedFluidInput value) {
            return value == null ? new JsonObject() : value.toJson();
        }

        @Override
        public SizedFluidInput read(RecipeJS recipe, Object from) {
            if (from instanceof SizedFluidInput existing) {
                return existing;
            }
            if (from instanceof JsonElement je) {
                return SizedFluidInput.fromJson(je);
            }
            return parseFluidInput(from, 1000, 1.0F);
        }
    };

    public static final RecipeComponent<ChanceItemOutput> CHANCE_ITEM_OUTPUT = new RecipeComponent<>() {
        @Override
        public ComponentRole role() {
            return ComponentRole.OUTPUT;
        }

        @Override
        public String componentType() {
            return "machineryjs:chance_item_output";
        }

        @Override
        public Class<?> componentClass() {
            return ChanceItemOutput.class;
        }

        @Override
        public JsonElement write(RecipeJS recipe, ChanceItemOutput value) {
            return value == null ? new JsonObject() : value.toJson();
        }

        @Override
        public ChanceItemOutput read(RecipeJS recipe, Object from) {
            if (from instanceof JsonElement je) {
                return ChanceItemOutput.fromJson(je);
            }
            return parseItemOutput(from, null);
        }

        @Override
        public boolean isOutput(RecipeJS recipe, ChanceItemOutput value, ReplacementMatch match) {
            return value != null && match instanceof ItemMatch itemMatch && itemMatch.contains(value.stack());
        }

        @Override
        public ChanceItemOutput replaceOutput(RecipeJS recipe, ChanceItemOutput original, ReplacementMatch match, OutputReplacement with) {
            if (!isOutput(recipe, original, match)) {
                return original;
            }
            ChanceItemOutput parsed = parseItemOutput(with, original.chance());
            return new ChanceItemOutput(parsed.stack(), parsed.chance());
        }
    };

    public static final RecipeComponent<ChanceFluidOutput> CHANCE_FLUID_OUTPUT = new RecipeComponent<>() {
        @Override
        public ComponentRole role() {
            return ComponentRole.OUTPUT;
        }

        @Override
        public String componentType() {
            return "machineryjs:chance_fluid_output";
        }

        @Override
        public Class<?> componentClass() {
            return ChanceFluidOutput.class;
        }

        @Override
        public JsonElement write(RecipeJS recipe, ChanceFluidOutput value) {
            return value == null ? new JsonObject() : value.toJson();
        }

        @Override
        public ChanceFluidOutput read(RecipeJS recipe, Object from) {
            if (from instanceof ChanceFluidOutput existing) {
                return existing;
            }
            if (from instanceof JsonElement je) {
                return ChanceFluidOutput.fromJson(je);
            }
            return parseFluidOutput(from, 1000, 1.0F);
        }
    };

    public static final RecipeComponent<ControllerSlotRequirement> CONTROLLER_SLOT_REQ = new RecipeComponent<>() {
        @Override
        public ComponentRole role() {
            return ComponentRole.INPUT;
        }

        @Override
        public String componentType() {
            return "machineryjs:controller_slot_requirement";
        }

        @Override
        public Class<?> componentClass() {
            return ControllerSlotRequirement.class;
        }

        @Override
        public JsonElement write(RecipeJS recipe, ControllerSlotRequirement value) {
            return value == null ? new JsonObject() : value.toJson();
        }

        @Override
        public ControllerSlotRequirement read(RecipeJS recipe, Object from) {
            if (from instanceof ControllerSlotRequirement existing) {
                return existing;
            }
            if (from instanceof JsonElement je) {
                return ControllerSlotRequirement.fromJson(je);
            }
            return parseControllerSlotReq(0, from);
        }

        @Override
        public boolean isInput(RecipeJS recipe, ControllerSlotRequirement value, ReplacementMatch match) {
            return value != null && match instanceof ItemMatch itemMatch && itemMatch.contains(value.ingredient());
        }

        @Override
        public ControllerSlotRequirement replaceInput(RecipeJS recipe, ControllerSlotRequirement original, ReplacementMatch match, InputReplacement with) {
            if (!isInput(recipe, original, match)) {
                return original;
            }
            SizedItemInput parsed = parseItemInput(with, 0.0F);
            return new ControllerSlotRequirement(original.slotIndex(), parsed.ingredient(), original.count());
        }
    };

    public static final RecipeComponent<CompoundTag> CUSTOM_DATA = new RecipeComponent<>() {
        @Override
        public String componentType() {
            return "machineryjs:custom_data";
        }

        @Override
        public Class<?> componentClass() {
            return CompoundTag.class;
        }

        @Override
        public JsonElement write(RecipeJS recipe, CompoundTag value) {
            if (value == null || value.isEmpty()) {
                return new JsonObject();
            }
            return CompoundTag.CODEC.encodeStart(JsonOps.INSTANCE, value)
                    .result()
                    .orElseGet(JsonObject::new);
        }

        @Override
        public CompoundTag read(RecipeJS recipe, Object from) {
            if (from instanceof JsonElement je) {
                if (je.isJsonPrimitive() && je.getAsJsonPrimitive().isString()) {
                    try {
                        return TagParser.parseTag(je.getAsString());
                    } catch (Exception ignored) {
                        return new CompoundTag();
                    }
                }
                return CompoundTag.CODEC.parse(JsonOps.INSTANCE, je).result().orElseGet(CompoundTag::new);
            }
            return toCompoundTag(from);
        }
    };

    private MachineryRecipeComponents() {
    }

    public static SizedItemInput parseItemInput(Object raw, float defaultChance) {
        if (raw instanceof SizedItemInput existing) {
            return existing;
        }
        float chance = Mth.clamp(defaultChance, 0.0F, 1.0F);
        int count = 1;
        Object inner = raw;
        if (raw instanceof CharSequence cs) {
            String text = cs.toString().trim();
            Matcher chMatcher = CHANCE_PATTERN.matcher(text);
            if (chMatcher.matches()) {
                text = chMatcher.group(1).trim();
                chance = parseChanceNumber(chMatcher.group(2), "%".equals(chMatcher.group(3)));
            }
            Matcher cntMatcher = COUNT_PREFIX_PATTERN.matcher(text);
            if (cntMatcher.matches()) {
                count = Math.max(1, Integer.parseInt(cntMatcher.group(1)));
                text = cntMatcher.group(2).trim();
            }
            inner = text;
        } else if (raw instanceof ItemStack stack) {
            count = Math.max(1, stack.getCount());
            inner = stack.copyWithCount(1);
        } else if (raw instanceof InputItem inputItem) {
            count = Math.max(1, inputItem.count);
            inner = inputItem.ingredient;
        }
        InputItem wrapped = InputItem.of(inner);
        Ingredient ingredient = wrapped.ingredient;
        if (count == 1 && wrapped.count > 1) {
            count = wrapped.count;
        }
        if (ingredient == null || ingredient.isEmpty()) {
            throw new IllegalArgumentException("无效的物品输入原料：" + raw);
        }
        return new SizedItemInput(ingredient, count, chance);
    }

    public static ControllerSlotRequirement parseControllerSlotReq(int slotIndex, Object raw) {
        SizedItemInput parsed = parseItemInput(raw, 0.0F);
        return new ControllerSlotRequirement(slotIndex, parsed.ingredient(), parsed.count());
    }

    public static ChanceItemOutput parseItemOutput(Object raw, @Nullable Float fallbackChance) {
        if (raw instanceof ChanceItemOutput existing) {
            return existing;
        }
        float chance = fallbackChance != null ? Mth.clamp(fallbackChance, 0.0F, 1.0F) : 1.0F;
        Object inner = raw;
        if (raw instanceof CharSequence cs) {
            String text = cs.toString().trim();
            Matcher chMatcher = CHANCE_PATTERN.matcher(text);
            if (chMatcher.matches()) {
                text = chMatcher.group(1).trim();
                chance = parseChanceNumber(chMatcher.group(2), "%".equals(chMatcher.group(3)));
            }
            inner = text;
        }
        OutputItem output = OutputItem.of(inner);
        if (output == null || output.item == null || output.item.isEmpty()) {
            throw new IllegalArgumentException("无效的物品输出产物：" + raw);
        }
        if (fallbackChance == null && output.hasChance() && !Double.isNaN(output.getChance())) {
            chance = (float) Mth.clamp(output.getChance(), 0.0, 1.0);
        }
        return new ChanceItemOutput(output.item.copy(), chance);
    }

    public static SizedFluidInput parseFluidInput(Object fluidOrTag, int amount, float chance) {
        if (fluidOrTag instanceof SizedFluidInput existing) {
            return existing;
        }
        if (fluidOrTag instanceof FluidStack fs) {
            return new SizedFluidInput(FluidIngredientSpec.ofFluid(fs.getFluid()), Math.max(1, amount > 0 ? amount : fs.getAmount()), chance);
        }
        if (fluidOrTag instanceof FluidStackJS fsJs) {
            int resolved = amount > 0 ? amount : (int) Math.max(1L, fsJs.getAmount());
            return new SizedFluidInput(FluidIngredientSpec.ofFluid(fsJs.getFluid()), resolved, chance);
        }
        if (fluidOrTag instanceof InputFluid inFluid) {
            FluidStackJS fsJs = FluidStackJS.of(inFluid);
            int resolved = amount > 0 ? amount : (int) Math.max(1L, fsJs.getAmount());
            return new SizedFluidInput(FluidIngredientSpec.ofFluid(fsJs.getFluid()), resolved, chance);
        }
        if (fluidOrTag instanceof FluidIngredientSpec spec) {
            return new SizedFluidInput(spec, Math.max(1, amount), chance);
        }
        String text = String.valueOf(fluidOrTag).trim();
        if (text.startsWith("#")) {
            ResourceLocation tagId = ResourceLocation.tryParse(text.substring(1).trim());
            if (tagId == null) {
                throw new IllegalArgumentException("无效的流体标签：" + text);
            }
            return new SizedFluidInput(FluidIngredientSpec.ofTag(TagKey.create(Registries.FLUID, tagId)), Math.max(1, amount), chance);
        }
        ResourceLocation fluidId = ResourceLocation.tryParse(text);
        if (fluidId == null || !BuiltInRegistries.FLUID.containsKey(fluidId)) {
            throw new IllegalArgumentException("找不到流体 ID：" + text);
        }
        Fluid fluid = BuiltInRegistries.FLUID.get(fluidId);
        if (fluid == Fluids.EMPTY) {
            throw new IllegalArgumentException("流体输入不能为 minecraft:empty");
        }
        return new SizedFluidInput(FluidIngredientSpec.ofFluid(fluid), Math.max(1, amount), chance);
    }

    public static ChanceFluidOutput parseFluidOutput(Object fluidOrStack, int amount, float chance) {
        if (fluidOrStack instanceof ChanceFluidOutput existing) {
            return existing;
        }
        if (fluidOrStack instanceof FluidStack fs) {
            return new ChanceFluidOutput(amount > 0 ? new FluidStack(fs, amount) : fs.copy(), chance);
        }
        if (fluidOrStack instanceof FluidStackJS fsJs) {
            int resolved = amount > 0 ? amount : (int) Math.max(1L, fsJs.getAmount());
            return new ChanceFluidOutput(new FluidStack(fsJs.getFluid(), resolved, fsJs.getNbt()), chance);
        }
        if (fluidOrStack instanceof OutputFluid outFluid) {
            FluidStackJS fsJs = FluidStackJS.of(outFluid);
            int resolved = amount > 0 ? amount : (int) Math.max(1L, fsJs.getAmount());
            return new ChanceFluidOutput(new FluidStack(fsJs.getFluid(), resolved, fsJs.getNbt()), chance);
        }
        String text = String.valueOf(fluidOrStack).trim();
        ResourceLocation fluidId = ResourceLocation.tryParse(text);
        if (fluidId == null || !BuiltInRegistries.FLUID.containsKey(fluidId)) {
            throw new IllegalArgumentException("找不到输出流体 ID：" + text);
        }
        Fluid fluid = BuiltInRegistries.FLUID.get(fluidId);
        if (fluid == Fluids.EMPTY) {
            throw new IllegalArgumentException("流体输出不能为 minecraft:empty");
        }
        return new ChanceFluidOutput(new FluidStack(fluid, Math.max(1, amount)), chance);
    }

    public static CompoundTag toCompoundTag(Object raw) {
        if (raw instanceof CompoundTag tag) {
            return tag.copy();
        }
        CompoundTag out = new CompoundTag();
        if (raw instanceof Map<?, ?> map) {
            mergeMapIntoTag(out, map);
        }
        return out;
    }

    public static void mergeMapIntoTag(CompoundTag target, Map<?, ?> map) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            putValueIntoTag(target, String.valueOf(entry.getKey()), entry.getValue());
        }
    }

    public static void putValueIntoTag(CompoundTag target, String key, Object val) {
        if (key == null || key.isEmpty() || val == null) {
            return;
        }
        if (val instanceof Boolean b) {
            target.putBoolean(key, b);
        } else if (val instanceof Integer i) {
            target.putInt(key, i);
        } else if (val instanceof Long l) {
            target.putLong(key, l);
        } else if (val instanceof Number n) {
            double d = n.doubleValue();
            if (d == Math.rint(d) && d >= Integer.MIN_VALUE && d <= Integer.MAX_VALUE) {
                target.putInt(key, (int) d);
            } else {
                target.putDouble(key, d);
            }
        } else {
            target.putString(key, String.valueOf(val));
        }
    }

    private static float parseChanceNumber(String numText, boolean percent) {
        double v = Double.parseDouble(numText);
        if (percent) {
            v /= 100.0;
        }
        return (float) Mth.clamp(v, 0.0, 1.0);
    }
}
