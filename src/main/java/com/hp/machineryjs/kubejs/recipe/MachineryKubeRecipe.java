package com.hp.machineryjs.kubejs.recipe;

import com.hp.machineryjs.MachineryJS;
import dev.latvian.mods.kubejs.recipe.KubeRecipe;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.schema.KubeRecipeFactory;
import dev.latvian.mods.rhino.Context;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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

    /**
     * 声明配方运行所需的控制器自带槽位物品/标签（如编程电路、模具、升级卡；自动作为 JEI/EMI 催化剂展示）。
     */
    public MachineryKubeRecipe requireControllerSlot(Context cx, int slotIndex, Object ingredient) {
        appendToList(MachineryRecipeSchema.CONTROLLER_SLOTS, MachineryRecipeComponents.parseControllerSlotReq(cx, slotIndex, ingredient));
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
            appendToList(MachineryRecipeSchema.INFO_LINES, text.trim());
        }
        return this;
    }

    public MachineryKubeRecipe info(String text) {
        return jeiInfo(text);
    }

    private <T> void appendToList(RecipeKey<List<T>> key, T element) {
        List<T> current = getValue(key);
        List<T> next = current == null ? new ArrayList<>() : new ArrayList<>(current);
        next.add(element);
        setValue(key, next);
    }
}
