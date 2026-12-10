package com.hp.machineryjs.compat.emi;

import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.client.GuiFluidRenderer;
import com.hp.machineryjs.recipe.ChanceFluidOutput;
import com.hp.machineryjs.recipe.ChanceItemOutput;
import com.hp.machineryjs.recipe.ControllerSlotRequirement;
import com.hp.machineryjs.recipe.MultiblockRecipe;
import com.hp.machineryjs.recipe.SizedFluidInput;
import com.hp.machineryjs.recipe.SizedItemInput;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;
import org.hp.hpslib.render.TextWrapUtil;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 原生 EMI 多方块加工配方展示页。
 */
public final class MultiblockProcessEmiRecipe implements EmiRecipe {
    private static final int WIDTH = 166;
    private static final int BASE_HEIGHT = 80;
    private static final int INFO_HEIGHT = 98;

    private final EmiRecipeCategory category;
    private final RecipeHolder<MultiblockRecipe> holder;
    private final List<EmiIngredient> inputs = new ArrayList<>();
    private final List<EmiIngredient> catalysts = new ArrayList<>();
    private final List<EmiStack> outputs = new ArrayList<>();

    public MultiblockProcessEmiRecipe(EmiRecipeCategory category, RecipeHolder<MultiblockRecipe> holder) {
        this.category = category;
        this.holder = holder;
        MultiblockRecipe recipe = holder.value();

        ClientMultiblockSnapshot snap = MultiblockRegistry.getClientById(recipe.machineId());
        ResourceLocation ctrlId = snap != null ? snap.controllerBlockId() : recipe.machineId();
        if (BuiltInRegistries.BLOCK.containsKey(ctrlId)) {
            catalysts.add(EmiStack.of(new ItemStack(BuiltInRegistries.BLOCK.get(ctrlId))));
        }

        for (ControllerSlotRequirement req : recipe.controllerSlots()) {
            catalysts.add(EmiIngredient.of(req.ingredient(), req.count()));
        }

        for (SizedItemInput in : recipe.itemInputs()) {
            EmiIngredient ing = EmiIngredient.of(in.ingredient(), in.count());
            if (in.isCatalyst()) {
                catalysts.add(ing);
            } else {
                inputs.add(ing);
            }
        }
        for (SizedFluidInput in : recipe.fluidInputs()) {
            List<EmiStack> fsList = new ArrayList<>();
            for (FluidStack fs : in.ingredient().getStacks()) {
                fsList.add(EmiStack.of(fs.getFluid(), in.amount()));
            }
            EmiIngredient ing = EmiIngredient.of(fsList, in.amount());
            if (in.isCatalyst()) {
                catalysts.add(ing);
            } else {
                inputs.add(ing);
            }
        }
        for (ChanceItemOutput out : recipe.itemOutputs()) {
            outputs.add(EmiStack.of(out.stack()).setChance(out.chance()));
        }
        for (ChanceFluidOutput out : recipe.fluidOutputs()) {
            outputs.add(EmiStack.of(out.stack().getFluid(), out.stack().getAmount()).setChance(out.chance()));
        }
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return category;
    }

    @Override
    public @Nullable ResourceLocation getId() {
        return holder.id();
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return inputs;
    }

    @Override
    public List<EmiIngredient> getCatalysts() {
        return catalysts;
    }

    @Override
    public List<EmiStack> getOutputs() {
        return outputs;
    }

    @Override
    public int getDisplayWidth() {
        return WIDTH;
    }

    @Override
    public int getDisplayHeight() {
        return holder.value().infoLines().isEmpty() ? BASE_HEIGHT : INFO_HEIGHT;
    }

    @Override
    public RecipeHolder<?> getBackingRecipe() {
        return holder;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        MultiblockRecipe recipe = holder.value();
        ClientMultiblockSnapshot snap = MultiblockRegistry.getClientById(recipe.machineId());
        Component title = snap != null ? snap.displayName() : Component.literal(recipe.machineId().getPath());
        widgets.addText(title, 4, 1, 0x303030, false);

        List<EmiIngredient> displayInputs = new ArrayList<>();
        for (SizedItemInput in : recipe.itemInputs()) {
            displayInputs.add(EmiIngredient.of(in.ingredient(), in.count()));
        }
        for (SizedFluidInput in : recipe.fluidInputs()) {
            List<EmiStack> fsList = new ArrayList<>();
            for (FluidStack fs : in.ingredient().getStacks()) {
                fsList.add(EmiStack.of(fs.getFluid(), in.amount()));
            }
            displayInputs.add(EmiIngredient.of(fsList, in.amount()));
        }

        for (int i = 0; i < Math.min(9, displayInputs.size()); i++) {
            widgets.addSlot(displayInputs.get(i), 3 + (i % 3) * 18, 12 + (i / 3) * 18);
        }

        // 控制器槽位催化剂展示在进度箭头上方
        List<ControllerSlotRequirement> ctrlSlots = recipe.controllerSlots();
        int visibleCtrl = Math.min(2, ctrlSlots.size());
        for (int i = 0; i < visibleCtrl; i++) {
            ControllerSlotRequirement req = ctrlSlots.get(i);
            int sx = visibleCtrl == 1 ? 73 : (64 + i * 18);
            widgets.addSlot(EmiIngredient.of(req.ingredient(), req.count()), sx, 12)
                    .catalyst(true)
                    .appendTooltip(Component.translatable("machineryjs.tooltip.controller_slot", req.slotIndex()));
        }

        widgets.addFillingArrow(70, 35, recipe.duration() * 50);

        for (int i = 0; i < Math.min(9, outputs.size()); i++) {
            widgets.addSlot(outputs.get(i), 107 + (i % 3) * 18, 12 + (i / 3) * 18).recipeContext(this);
        }

        StringBuilder info = new StringBuilder(String.format("%.1fs", recipe.duration() / 20.0));
        if (recipe.energyPerTick() > 0) {
            info.append(" | -").append(GuiFluidRenderer.formatFe(recipe.energyPerTick())).append("/t");
        } else if (recipe.energyPerTick() < 0) {
            info.append(" | +").append(GuiFluidRenderer.formatFe(-recipe.energyPerTick())).append("/t");
        }
        if (recipe.energyTotal() > 0) {
            info.append(" | ").append(GuiFluidRenderer.formatFe(recipe.energyTotal()));
        }
        widgets.addText(Component.literal(info.toString()), 4, 68, 0x505050, false);

        if (!recipe.infoLines().isEmpty()) {
            List<String> lines = recipe.infoLines();
            widgets.add(new Widget() {
                @Override
                public Bounds getBounds() {
                    return new Bounds(4, 79, WIDTH - 8, 19);
                }

                @Override
                public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
                    Font font = Minecraft.getInstance().font;
                    int remaining = 2;
                    int iy = 79;
                    for (String line : lines) {
                        if (remaining <= 0) {
                            break;
                        }
                        int drawn = TextWrapUtil.drawWrappedEllipsis(
                                guiGraphics, font, Component.literal(line), 4, iy, WIDTH - 8, 9, 0x7A4B10, remaining
                        );
                        iy += drawn * 9;
                        remaining -= drawn;
                    }
                }
            });
        }
    }
}
