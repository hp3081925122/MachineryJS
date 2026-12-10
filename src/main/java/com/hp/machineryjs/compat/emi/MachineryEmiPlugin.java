package com.hp.machineryjs.compat.emi;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.block.ControllerBlock;
import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.port.MachineryBlockRegistry;
import com.hp.machineryjs.recipe.MultiblockRecipe;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * MachineryJS 可选原生 EMI 插件（仅在安装 EMI 时由 EMI 扫描加载）。
 */
@EmiEntrypoint
public final class MachineryEmiPlugin implements EmiPlugin {
    public static final EmiRecipeCategory STRUCTURE_CATEGORY = new EmiRecipeCategory(
            MachineryJS.id("multiblock_structure"),
            EmiStack.of(Items.CRAFTING_TABLE)
    );

    public static final EmiRecipeCategory PROCESS_CATEGORY = new EmiRecipeCategory(
            MachineryJS.id("process"),
            EmiStack.of(Items.BLAST_FURNACE)
    );

    @Override
    public void register(EmiRegistry registry) {
        registry.addCategory(STRUCTURE_CATEGORY);
        registry.addCategory(PROCESS_CATEGORY);

        for (ControllerBlock controller : MachineryBlockRegistry.getControllers()) {
            EmiStack stack = EmiStack.of(new ItemStack(controller));
            registry.addWorkstation(STRUCTURE_CATEGORY, stack);
            registry.addWorkstation(PROCESS_CATEGORY, stack);
        }

        // 多方块结构定义经服务端同步抵达，使用延迟注册以兼容同步时序
        registry.addDeferredRecipes(consumer -> {
            for (ClientMultiblockSnapshot snap : MultiblockRegistry.getAllClientSnapshots()) {
                consumer.accept(new MultiblockStructureEmiRecipe(STRUCTURE_CATEGORY, snap));
            }
        });

        for (RecipeHolder<MultiblockRecipe> holder : registry.getRecipeManager().getAllRecipesFor(MachineryRegistries.MULTIBLOCK_RECIPE_TYPE.get())) {
            registry.addRecipe(new MultiblockProcessEmiRecipe(PROCESS_CATEGORY, holder));
        }
    }
}
