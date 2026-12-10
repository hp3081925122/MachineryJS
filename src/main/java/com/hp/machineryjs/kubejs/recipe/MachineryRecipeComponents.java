package com.hp.machineryjs.kubejs.recipe;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.recipe.ChanceFluidOutput;
import com.hp.machineryjs.recipe.ChanceItemOutput;
import com.hp.machineryjs.recipe.SizedFluidInput;
import com.hp.machineryjs.recipe.SizedItemInput;
import dev.latvian.mods.kubejs.plugin.builtin.wrapper.IngredientWrapper;
import dev.latvian.mods.kubejs.plugin.builtin.wrapper.ItemWrapper;
import dev.latvian.mods.kubejs.recipe.RecipeScriptContext;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponentType;
import dev.latvian.mods.kubejs.recipe.component.SimpleRecipeComponent;
import dev.latvian.mods.kubejs.recipe.filter.RecipeMatchContext;
import dev.latvian.mods.kubejs.recipe.match.FluidMatch;
import dev.latvian.mods.kubejs.recipe.match.ItemMatch;
import dev.latvian.mods.kubejs.recipe.match.ReplacementMatchInfo;
import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.type.TypeInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * MachineryJS 配方组件集合：支持数量前缀、概率简写（"2x mod:item @ 35%"）以及 KubeJS 原生 replaceInput / replaceOutput。
 */
public final class MachineryRecipeComponents {
    private static final Pattern CHANCE_PATTERN = Pattern.compile("^(.+?)\\s+@\\s*(\\d+(?:\\.\\d+)?)\\s*(%?)\\s*$");
    private static final Pattern COUNT_PREFIX_PATTERN = Pattern.compile("^(\\d+)\\s*x\\s+(.+)$");

    public static final RecipeComponentType<SizedItemInput> SIZED_ITEM_INPUT = RecipeComponentType.unit(
            MachineryJS.id("sized_item_input"),
            type -> new SimpleRecipeComponent<>(type, SizedItemInput.CODEC, TypeInfo.of(SizedItemInput.class)) {
                @Override
                public SizedItemInput wrap(RecipeScriptContext cx, Object from) {
                    return parseItemInput(cx.cx(), from, 1.0F);
                }

                @Override
                public boolean matches(RecipeMatchContext cx, SizedItemInput value, ReplacementMatchInfo match) {
                    return match.match() instanceof ItemMatch itemMatch && itemMatch.matches(cx, value.ingredient(), match.exact());
                }

                @Override
                public SizedItemInput replace(RecipeScriptContext cx, SizedItemInput original, ReplacementMatchInfo match, Object with) {
                    if (!matches(cx, original, match)) {
                        return original;
                    }
                    SizedItemInput parsed = parseItemInput(cx.cx(), with, original.chance());
                    return new SizedItemInput(parsed.ingredient(), original.count(), original.chance());
                }
            }
    );

    public static final RecipeComponentType<SizedFluidInput> SIZED_FLUID_INPUT = RecipeComponentType.unit(
            MachineryJS.id("sized_fluid_input"),
            type -> new SimpleRecipeComponent<>(type, SizedFluidInput.CODEC, TypeInfo.of(SizedFluidInput.class)) {
                @Override
                public boolean matches(RecipeMatchContext cx, SizedFluidInput value, ReplacementMatchInfo match) {
                    if (match.match() instanceof FluidMatch fluidMatch) {
                        for (FluidStack fs : value.ingredient().getStacks()) {
                            if (fluidMatch.matches(cx, fs, match.exact())) {
                                return true;
                            }
                        }
                    }
                    return false;
                }
            }
    );

    public static final RecipeComponentType<ChanceItemOutput> CHANCE_ITEM_OUTPUT = RecipeComponentType.unit(
            MachineryJS.id("chance_item_output"),
            type -> new SimpleRecipeComponent<>(type, ChanceItemOutput.CODEC, TypeInfo.of(ChanceItemOutput.class)) {
                @Override
                public ChanceItemOutput wrap(RecipeScriptContext cx, Object from) {
                    return parseItemOutput(cx.cx(), from, null);
                }

                @Override
                public boolean matches(RecipeMatchContext cx, ChanceItemOutput value, ReplacementMatchInfo match) {
                    return match.match() instanceof ItemMatch itemMatch && itemMatch.matches(cx, value.stack(), match.exact());
                }

                @Override
                public ChanceItemOutput replace(RecipeScriptContext cx, ChanceItemOutput original, ReplacementMatchInfo match, Object with) {
                    if (!matches(cx, original, match)) {
                        return original;
                    }
                    ChanceItemOutput parsed = parseItemOutput(cx.cx(), with, original.chance());
                    return new ChanceItemOutput(parsed.stack(), parsed.chance());
                }
            }
    );

    public static final RecipeComponentType<ChanceFluidOutput> CHANCE_FLUID_OUTPUT = RecipeComponentType.unit(
            MachineryJS.id("chance_fluid_output"),
            type -> new SimpleRecipeComponent<>(type, ChanceFluidOutput.CODEC, TypeInfo.of(ChanceFluidOutput.class)) {
                @Override
                public boolean matches(RecipeMatchContext cx, ChanceFluidOutput value, ReplacementMatchInfo match) {
                    return match.match() instanceof FluidMatch fluidMatch && fluidMatch.matches(cx, value.stack(), match.exact());
                }
            }
    );

    private MachineryRecipeComponents() {
    }

    public static SizedItemInput parseItemInput(Context cx, Object raw, float defaultChance) {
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
        }
        Ingredient ingredient = IngredientWrapper.wrap(cx, inner);
        if (ingredient == null || ingredient.isEmpty()) {
            throw new IllegalArgumentException("无效的物品输入原料：" + raw);
        }
        return new SizedItemInput(ingredient, count, chance);
    }

    public static ChanceItemOutput parseItemOutput(Context cx, Object raw, Float fallbackChance) {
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
        ItemStack stack = ItemWrapper.wrap(cx, inner);
        if (stack == null || stack.isEmpty()) {
            throw new IllegalArgumentException("无效的物品输出产物：" + raw);
        }
        return new ChanceItemOutput(stack, chance);
    }

    public static SizedFluidInput parseFluidInput(Object fluidOrTag, int amount, float chance) {
        if (fluidOrTag instanceof SizedFluidInput existing) {
            return existing;
        }
        if (fluidOrTag instanceof FluidStack fs) {
            return new SizedFluidInput(FluidIngredient.single(fs), Math.max(1, amount > 0 ? amount : fs.getAmount()), chance);
        }
        if (fluidOrTag instanceof FluidIngredient fi) {
            return new SizedFluidInput(fi, Math.max(1, amount), chance);
        }
        String text = String.valueOf(fluidOrTag).trim();
        if (text.startsWith("#")) {
            ResourceLocation tagId = ResourceLocation.tryParse(text.substring(1).trim());
            if (tagId == null) {
                throw new IllegalArgumentException("无效的流体标签：" + text);
            }
            return new SizedFluidInput(FluidIngredient.tag(TagKey.create(Registries.FLUID, tagId)), Math.max(1, amount), chance);
        }
        ResourceLocation fluidId = ResourceLocation.tryParse(text);
        if (fluidId == null || !BuiltInRegistries.FLUID.containsKey(fluidId)) {
            throw new IllegalArgumentException("找不到流体 ID：" + text);
        }
        Fluid fluid = BuiltInRegistries.FLUID.get(fluidId);
        if (fluid == Fluids.EMPTY) {
            throw new IllegalArgumentException("流体输入不能为 minecraft:empty");
        }
        return new SizedFluidInput(FluidIngredient.single(fluid), Math.max(1, amount), chance);
    }

    public static ChanceFluidOutput parseFluidOutput(Object fluidOrStack, int amount, float chance) {
        if (fluidOrStack instanceof ChanceFluidOutput existing) {
            return existing;
        }
        if (fluidOrStack instanceof FluidStack fs) {
            return new ChanceFluidOutput(amount > 0 ? fs.copyWithAmount(amount) : fs.copy(), chance);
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

    private static float parseChanceNumber(String numText, boolean percent) {
        double v = Double.parseDouble(numText);
        if (percent) {
            v /= 100.0;
        }
        return (float) Mth.clamp(v, 0.0, 1.0);
    }
}
