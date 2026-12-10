package com.hp.machineryjs.kubejs.recipe;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.recipe.ChanceFluidOutput;
import com.hp.machineryjs.recipe.ChanceItemOutput;
import com.hp.machineryjs.recipe.SizedFluidInput;
import com.hp.machineryjs.recipe.SizedItemInput;
import dev.latvian.mods.kubejs.recipe.KubeRecipe;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.schema.KubeRecipeFactory;
import dev.latvian.mods.rhino.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * MachineryJS 多方块配方流式 KubeRecipe（用于 ServerEvents.recipes 中的 event.recipes.machineryjs.process(machineId)）。
 */
public class MachineryKubeRecipe extends KubeRecipe {
    public static final KubeRecipeFactory FACTORY = new KubeRecipeFactory(
            MachineryJS.id("process"),
            MachineryKubeRecipe.class,
            MachineryKubeRecipe::new
    );

    public MachineryKubeRecipe duration(int ticks) {
        setValue(MachineryRecipeSchema.DURATION, Math.max(1, ticks));
        return this;
    }

    public MachineryKubeRecipe energyPerTick(int fePerTick) {
        setValue(MachineryRecipeSchema.ENERGY_PER_TICK, fePerTick);
        return this;
    }

    public MachineryKubeRecipe generateEnergyPerTick(int fePerTick) {
        setValue(MachineryRecipeSchema.ENERGY_PER_TICK, -Math.abs(fePerTick));
        return this;
    }

    public MachineryKubeRecipe energyTotal(int totalFe) {
        setValue(MachineryRecipeSchema.ENERGY_TOTAL, Math.max(0, totalFe));
        return this;
    }

    public MachineryKubeRecipe priority(int priority) {
        setValue(MachineryRecipeSchema.PRIORITY, priority);
        return this;
    }

    public MachineryKubeRecipe itemIn(Context cx, Object input) {
        return itemIn(cx, input, 1.0F);
    }

    public MachineryKubeRecipe itemIn(Context cx, Object input, double chance) {
        appendToList(MachineryRecipeSchema.ITEM_INPUTS, MachineryRecipeComponents.parseItemInput(cx, input, (float) chance));
        return this;
    }

    public MachineryKubeRecipe catalystItem(Context cx, Object input) {
        return itemIn(cx, input, 0.0);
    }

    public MachineryKubeRecipe fluidIn(Object fluidOrTag, int amount) {
        return fluidIn(fluidOrTag, amount, 1.0);
    }

    public MachineryKubeRecipe fluidIn(Object fluidOrTag, int amount, double chance) {
        appendToList(MachineryRecipeSchema.FLUID_INPUTS, MachineryRecipeComponents.parseFluidInput(fluidOrTag, amount, (float) chance));
        return this;
    }

    public MachineryKubeRecipe catalystFluid(Object fluidOrTag, int amount) {
        return fluidIn(fluidOrTag, amount, 0.0);
    }

    public MachineryKubeRecipe itemOut(Context cx, Object output) {
        appendToList(MachineryRecipeSchema.ITEM_OUTPUTS, MachineryRecipeComponents.parseItemOutput(cx, output, null));
        return this;
    }

    public MachineryKubeRecipe itemOut(Context cx, Object output, double chance) {
        appendToList(MachineryRecipeSchema.ITEM_OUTPUTS, MachineryRecipeComponents.parseItemOutput(cx, output, (float) chance));
        return this;
    }

    public MachineryKubeRecipe fluidOut(Object fluidOrStack, int amount) {
        return fluidOut(fluidOrStack, amount, 1.0);
    }

    public MachineryKubeRecipe fluidOut(Object fluidOrStack, int amount, double chance) {
        appendToList(MachineryRecipeSchema.FLUID_OUTPUTS, MachineryRecipeComponents.parseFluidOutput(fluidOrStack, amount, (float) chance));
        return this;
    }

    private <T> void appendToList(RecipeKey<List<T>> key, T element) {
        List<T> current = getValue(key);
        List<T> next = current == null ? new ArrayList<>() : new ArrayList<>(current);
        next.add(element);
        setValue(key, next);
    }
}
