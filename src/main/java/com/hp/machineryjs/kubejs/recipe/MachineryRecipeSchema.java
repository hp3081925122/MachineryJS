package com.hp.machineryjs.kubejs.recipe;

import com.hp.machineryjs.recipe.ChanceFluidOutput;
import com.hp.machineryjs.recipe.ChanceItemOutput;
import com.hp.machineryjs.recipe.ControllerSlotRequirement;
import com.hp.machineryjs.recipe.SizedFluidInput;
import com.hp.machineryjs.recipe.SizedItemInput;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.NumberComponent;
import dev.latvian.mods.kubejs.recipe.component.StringComponent;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchema;
import net.minecraft.nbt.CompoundTag;

/**
 * 多方块加工配方 KubeJS 6 Schema（machineryjs:process）。
 */
public final class MachineryRecipeSchema {
    public static final RecipeKey<String> MACHINE = StringComponent.ID.key("machine");
    public static final RecipeKey<Integer> DURATION = NumberComponent.intRange(1, Integer.MAX_VALUE).key("duration").optional(100);
    public static final RecipeKey<Integer> ENERGY_PER_TICK = NumberComponent.ANY_INT.key("energy_per_tick").optional(0);
    public static final RecipeKey<Integer> ENERGY_TOTAL = NumberComponent.INT.key("energy_total").optional(0);
    public static final RecipeKey<Integer> PRIORITY = NumberComponent.ANY_INT.key("priority").optional(0);

    public static final RecipeKey<SizedItemInput[]> ITEM_INPUTS =
            MachineryRecipeComponents.SIZED_ITEM_INPUT.asArray().key("item_inputs").optional(new SizedItemInput[0]);
    public static final RecipeKey<SizedFluidInput[]> FLUID_INPUTS =
            MachineryRecipeComponents.SIZED_FLUID_INPUT.asArray().key("fluid_inputs").optional(new SizedFluidInput[0]);
    public static final RecipeKey<ChanceItemOutput[]> ITEM_OUTPUTS =
            MachineryRecipeComponents.CHANCE_ITEM_OUTPUT.asArray().key("item_outputs").optional(new ChanceItemOutput[0]);
    public static final RecipeKey<ChanceFluidOutput[]> FLUID_OUTPUTS =
            MachineryRecipeComponents.CHANCE_FLUID_OUTPUT.asArray().key("fluid_outputs").optional(new ChanceFluidOutput[0]);
    public static final RecipeKey<ControllerSlotRequirement[]> CONTROLLER_SLOTS =
            MachineryRecipeComponents.CONTROLLER_SLOT_REQ.asArray().key("controller_slots").optional(new ControllerSlotRequirement[0]);
    public static final RecipeKey<CompoundTag> CUSTOM_DATA =
            MachineryRecipeComponents.CUSTOM_DATA.key("data").optional(type -> new CompoundTag());
    public static final RecipeKey<String[]> INFO_LINES =
            StringComponent.ANY.asArray().key("info_lines").optional(new String[0]);

    public static final RecipeSchema SCHEMA = new RecipeSchema(
            MachineryKubeRecipe.class,
            MachineryKubeRecipe::new,
            MACHINE,
            DURATION,
            ENERGY_PER_TICK,
            ENERGY_TOTAL,
            PRIORITY,
            ITEM_INPUTS,
            FLUID_INPUTS,
            ITEM_OUTPUTS,
            FLUID_OUTPUTS,
            CONTROLLER_SLOTS,
            CUSTOM_DATA,
            INFO_LINES
    ).constructor(MACHINE)
            .constructor(MACHINE, DURATION)
            .uniqueId(r -> {
                String machine = r.getValue(MACHINE);
                return machine == null ? "process" : machine.replace(':', '_');
            });

    private MachineryRecipeSchema() {
    }
}
