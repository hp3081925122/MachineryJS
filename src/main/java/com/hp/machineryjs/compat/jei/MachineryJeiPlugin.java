package com.hp.machineryjs.compat.jei;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.block.ControllerBlock;
import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.port.MachineryBlockRegistry;
import com.hp.machineryjs.recipe.MultiblockRecipe;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.hp.hpslib.jei.runtime.RuntimeRecipeSync;

import java.util.ArrayList;
import java.util.List;

/**
 * MachineryJS 可选 JEI 插件：复用 HPSlib 的 RuntimeRecipeSync，实现 /reload 后多方块结构页热同步。
 */
@JeiPlugin
public final class MachineryJeiPlugin implements IModPlugin {
    private static final ResourceLocation UID = MachineryJS.id("jei_plugin");
    private static final RuntimeRecipeSync<ClientMultiblockSnapshot> STRUCTURE_SYNC =
            new RuntimeRecipeSync<>(MultiblockStructureJeiCategory.KEY);

    static {
        MultiblockRegistry.addClientSyncListener(() ->
                STRUCTURE_SYNC.replaceRecipes(new ArrayList<>(MultiblockRegistry.getAllClientSnapshots())));
    }

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var guiHelper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new MultiblockStructureJeiCategory(guiHelper),
                new MultiblockRecipeJeiCategory(guiHelper)
        );
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        List<ClientMultiblockSnapshot> structures = new ArrayList<>(MultiblockRegistry.getAllClientSnapshots());
        MultiblockStructureJeiCategory.KEY.registerRecipes(registration, structures);
        STRUCTURE_SYNC.markRegistered(structures);

        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            List<RecipeHolder<MultiblockRecipe>> recipes =
                    mc.level.getRecipeManager().getAllRecipesFor(MachineryRegistries.MULTIBLOCK_RECIPE_TYPE.get());
            MultiblockRecipeJeiCategory.KEY.registerRecipes(registration, recipes);
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (ControllerBlock controller : MachineryBlockRegistry.getControllers()) {
            ItemStack stack = new ItemStack(controller);
            MultiblockStructureJeiCategory.KEY.registerCatalyst(registration, stack);
            MultiblockRecipeJeiCategory.KEY.registerCatalyst(registration, stack);
        }
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        STRUCTURE_SYNC.onRuntimeAvailable(jeiRuntime);
        STRUCTURE_SYNC.addRecipesIfEmpty(new ArrayList<>(MultiblockRegistry.getAllClientSnapshots()));
    }

    @Override
    public void onRuntimeUnavailable() {
        STRUCTURE_SYNC.onRuntimeUnavailable();
    }
}
