package com.hp.machineryjs.kubejs.recipe;

import com.hp.machineryjs.recipe.ChanceFluidOutput;
import com.hp.machineryjs.recipe.ChanceItemOutput;
import com.hp.machineryjs.recipe.SizedFluidInput;
import com.hp.machineryjs.recipe.SizedItemInput;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.NumberComponent;
import dev.latvian.mods.kubejs.recipe.component.StringComponent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchema;
import dev.latvian.mods.kubejs.util.IntBounds;

import java.util.List;

/**
 * 多方块加工配方 KubeJS 7 Schema（machineryjs:process）。
 */
public final class MachineryRecipeSchema {
    public static final RecipeKey<String> MACHINE = StringComponent.ID.instance().otherKey("machine");
    public static final RecipeKey<Integer> DURATION = NumberComponent.POSITIVE_INT.instance().otherKey("duration").optional(100);
    public static final RecipeKey<Integer> ENERGY_PER_TICK = NumberComponent.INT.otherKey("energy_per_tick").optional(0);
    public static final RecipeKey<Integer> ENERGY_TOTAL = NumberComponent.NON_NEGATIVE_INT.instance().otherKey("energy_total").optional(0);
    public static final RecipeKey<Integer> PRIORITY = NumberComponent.INT.otherKey("priority").optional(0);

    public static final RecipeKey<List<SizedItemInput>> ITEM_INPUTS =
            MachineryRecipeComponents.SIZED_ITEM_INPUT.instance().asList().withBounds(IntBounds.OPTIONAL).inputKey("item_inputs").optional(List.of());
    public static final RecipeKey<List<SizedFluidInput>> FLUID_INPUTS =
            MachineryRecipeComponents.SIZED_FLUID_INPUT.instance().asList().withBounds(IntBounds.OPTIONAL).inputKey("fluid_inputs").optional(List.of());
    public static final RecipeKey<List<ChanceItemOutput>> ITEM_OUTPUTS =
            MachineryRecipeComponents.CHANCE_ITEM_OUTPUT.instance().asList().withBounds(IntBounds.OPTIONAL).outputKey("item_outputs").optional(List.of());
    public static final RecipeKey<List<ChanceFluidOutput>> FLUID_OUTPUTS =
            MachineryRecipeComponents.CHANCE_FLUID_OUTPUT.instance().asList().withBounds(IntBounds.OPTIONAL).outputKey("fluid_outputs").optional(List.of());

    public static final RecipeSchema SCHEMA = new RecipeSchema(
            MACHINE,
            DURATION,
            ENERGY_PER_TICK,
            ENERGY_TOTAL,
            PRIORITY,
            ITEM_INPUTS,
            FLUID_INPUTS,
            ITEM_OUTPUTS,
            FLUID_OUTPUTS
    ).factory(MachineryKubeRecipe.FACTORY)
            .constructor(MACHINE)
            .uniqueId(MACHINE);

    private MachineryRecipeSchema() {
    }
}
