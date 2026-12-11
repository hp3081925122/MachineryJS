package com.hp.machineryjs.kubejs.recipe;

import com.hp.machineryjs.recipe.ChanceFluidOutput;
import com.hp.machineryjs.recipe.ChanceItemOutput;
import com.hp.machineryjs.recipe.ControllerSlotRequirement;
import com.hp.machineryjs.recipe.SizedFluidInput;
import com.hp.machineryjs.recipe.SizedItemInput;
import dev.latvian.mods.kubejs.recipe.RecipeJS;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import net.minecraft.nbt.CompoundTag;

import java.util.Arrays;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * MachineryJS 多方块配方流式 RecipeJS（用于 ServerEvents.recipes 中的 event.recipes.machineryjs.process(machineId)）。
 */
public class MachineryKubeRecipe extends RecipeJS {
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

    public MachineryKubeRecipe itemIn(Object input) {
        return itemIn(input, 1.0F);
    }

    public MachineryKubeRecipe itemIn(Object input, double chance) {
        appendToArray(MachineryRecipeSchema.ITEM_INPUTS, MachineryRecipeComponents.parseItemInput(input, (float) chance), SizedItemInput[]::new);
        return this;
    }

    public MachineryKubeRecipe catalystItem(Object input) {
        return itemIn(input, 0.0);
    }

    public MachineryKubeRecipe fluidIn(Object fluidOrTag, int amount) {
        return fluidIn(fluidOrTag, amount, 1.0);
    }

    public MachineryKubeRecipe fluidIn(Object fluidOrTag, int amount, double chance) {
        appendToArray(MachineryRecipeSchema.FLUID_INPUTS, MachineryRecipeComponents.parseFluidInput(fluidOrTag, amount, (float) chance), SizedFluidInput[]::new);
        return this;
    }

    public MachineryKubeRecipe catalystFluid(Object fluidOrTag, int amount) {
        return fluidIn(fluidOrTag, amount, 0.0);
    }

    public MachineryKubeRecipe itemOut(Object output) {
        appendToArray(MachineryRecipeSchema.ITEM_OUTPUTS, MachineryRecipeComponents.parseItemOutput(output, null), ChanceItemOutput[]::new);
        return this;
    }

    public MachineryKubeRecipe itemOut(Object output, double chance) {
        appendToArray(MachineryRecipeSchema.ITEM_OUTPUTS, MachineryRecipeComponents.parseItemOutput(output, (float) chance), ChanceItemOutput[]::new);
        return this;
    }

    public MachineryKubeRecipe fluidOut(Object fluidOrStack, int amount) {
        return fluidOut(fluidOrStack, amount, 1.0);
    }

    public MachineryKubeRecipe fluidOut(Object fluidOrStack, int amount, double chance) {
        appendToArray(MachineryRecipeSchema.FLUID_OUTPUTS, MachineryRecipeComponents.parseFluidOutput(fluidOrStack, amount, (float) chance), ChanceFluidOutput[]::new);
        return this;
    }

    /**
     * 声明配方运行所需的控制器自带槽位物品/标签（如编程电路、模具、升级卡；自动作为 JEI/EMI 催化剂展示）。
     */
    public MachineryKubeRecipe requireControllerSlot(int slotIndex, Object ingredient) {
        appendToArray(MachineryRecipeSchema.CONTROLLER_SLOTS, MachineryRecipeComponents.parseControllerSlotReq(slotIndex, ingredient), ControllerSlotRequirement[]::new);
        return this;
    }

    /**
     * 向配方附加自定义元数据对象（如 .data({ minTemp: 3600, tier: 'hv' })），可在 beforeRecipe 等钩子中直接读取 ctx.recipeData。
     */
    public MachineryKubeRecipe data(Map<String, Object> map) {
        if (map != null && !map.isEmpty()) {
            CompoundTag current = getValue(MachineryRecipeSchema.CUSTOM_DATA);
            CompoundTag next = current == null ? new CompoundTag() : current.copy();
            MachineryRecipeComponents.mergeMapIntoTag(next, map);
            setValue(MachineryRecipeSchema.CUSTOM_DATA, next);
        }
        return this;
    }

    /**
     * 向配方附加单个自定义元数据键值。
     */
    public MachineryKubeRecipe data(String key, Object value) {
        CompoundTag current = getValue(MachineryRecipeSchema.CUSTOM_DATA);
        CompoundTag next = current == null ? new CompoundTag() : current.copy();
        MachineryRecipeComponents.putValueIntoTag(next, key, value);
        setValue(MachineryRecipeSchema.CUSTOM_DATA, next);
        return this;
    }

    /**
     * 为 JEI / EMI 配方页附加条件说明文本（支持多次链式调用）。
     */
    public MachineryKubeRecipe jeiInfo(String text) {
        if (text != null && !text.isBlank()) {
            appendToArray(MachineryRecipeSchema.INFO_LINES, text.trim(), String[]::new);
        }
        return this;
    }

    public MachineryKubeRecipe info(String text) {
        return jeiInfo(text);
    }

    private <T> void appendToArray(RecipeKey<T[]> key, T element, IntFunction<T[]> factory) {
        T[] current = getValue(key);
        T[] next;
        if (current == null || current.length == 0) {
            next = factory.apply(1);
            next[0] = element;
        } else {
            next = Arrays.copyOf(current, current.length + 1);
            next[current.length] = element;
        }
        setValue(key, next);
    }
}
