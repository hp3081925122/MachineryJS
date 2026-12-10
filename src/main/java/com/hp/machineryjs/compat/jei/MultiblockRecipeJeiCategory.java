package com.hp.machineryjs.compat.jei;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.client.GuiFluidRenderer;
import com.hp.machineryjs.recipe.ChanceFluidOutput;
import com.hp.machineryjs.recipe.ChanceItemOutput;
import com.hp.machineryjs.recipe.MultiblockRecipe;
import com.hp.machineryjs.recipe.SizedFluidInput;
import com.hp.machineryjs.recipe.SizedItemInput;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;
import org.hp.hpslib.jei.compat.AbstractJeiCategory;
import org.hp.hpslib.jei.compat.JeiRecipeKey;
import org.hp.hpslib.jei.compat.JeiSlotCompat;
import org.hp.hpslib.render.PanelRenderer;
import org.hp.hpslib.render.TextWrapUtil;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * JEI 多方块加工配方展示分类：展示物品/流体输入输出、概率与催化剂标注、耗时与 FE 能耗。
 */
public final class MultiblockRecipeJeiCategory extends AbstractJeiCategory<RecipeHolder<MultiblockRecipe>> {
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static final JeiRecipeKey<RecipeHolder<MultiblockRecipe>> KEY =
            (JeiRecipeKey) JeiRecipeKey.create(MachineryJS.MOD_ID, "process", RecipeHolder.class);

    public static final int WIDTH = 166;
    public static final int HEIGHT = 88;

    public MultiblockRecipeJeiCategory(IGuiHelper guiHelper) {
        super(
                KEY,
                Component.translatable("jei.category.machineryjs.process"),
                guiHelper.createDrawableItemStack(new ItemStack(Items.BLAST_FURNACE))
        );
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    protected @Nullable ResourceLocation getRecipeId(RecipeHolder<MultiblockRecipe> recipe) {
        return recipe.id();
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<MultiblockRecipe> holder, IFocusGroup focuses) {
        MultiblockRecipe recipe = holder.value();

        // 将所属机器控制器作为隐形催化剂，确保对控制器按 U 查用途时能直达该机器所有配方
        ClientMultiblockSnapshot snap = MultiblockRegistry.getClientById(recipe.machineId());
        ResourceLocation ctrlId = snap != null ? snap.controllerBlockId() : recipe.machineId();
        if (BuiltInRegistries.BLOCK.containsKey(ctrlId)) {
            JeiSlotCompat.addInvisibleItem(builder, RecipeIngredientRole.CATALYST, new ItemStack(BuiltInRegistries.BLOCK.get(ctrlId)));
        }

        // 左侧输入区（最多 3×3 槽位）
        int inIdx = 0;
        for (SizedItemInput itemIn : recipe.itemInputs()) {
            if (inIdx >= 9) {
                break;
            }
            int sx = 4 + (inIdx % 3) * 18;
            int sy = 16 + (inIdx / 3) * 18;
            List<ItemStack> stacks = new ArrayList<>();
            for (ItemStack raw : itemIn.ingredient().getItems()) {
                stacks.add(raw.copyWithCount(itemIn.count()));
            }
            IRecipeSlotBuilder slot = JeiSlotCompat.addItems(builder.addSlot(RecipeIngredientRole.INPUT, sx, sy), stacks);
            if (itemIn.isCatalyst()) {
                slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("machineryjs.tooltip.catalyst")));
            } else if (itemIn.chance() < 1.0F) {
                int pct = Math.round(itemIn.chance() * 100.0F);
                slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("machineryjs.tooltip.chance", pct)));
            }
            inIdx++;
        }
        for (SizedFluidInput fluidIn : recipe.fluidInputs()) {
            if (inIdx >= 9) {
                break;
            }
            int sx = 4 + (inIdx % 3) * 18;
            int sy = 16 + (inIdx / 3) * 18;
            List<FluidStack> stacks = new ArrayList<>();
            for (FluidStack raw : fluidIn.ingredient().getStacks()) {
                stacks.add(raw.copyWithAmount(fluidIn.amount()));
            }
            IRecipeSlotBuilder slot = builder.addSlot(RecipeIngredientRole.INPUT, sx, sy)
                    .addIngredients(NeoForgeTypes.FLUID_STACK, stacks)
                    .setFluidRenderer(Math.max(1000, fluidIn.amount()), false, 16, 16);
            if (fluidIn.isCatalyst()) {
                slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("machineryjs.tooltip.catalyst")));
            }
            inIdx++;
        }

        // 右侧输出区（最多 3×3 槽位）
        int outIdx = 0;
        for (ChanceItemOutput itemOut : recipe.itemOutputs()) {
            if (outIdx >= 9) {
                break;
            }
            int sx = 108 + (outIdx % 3) * 18;
            int sy = 16 + (outIdx / 3) * 18;
            IRecipeSlotBuilder slot = JeiSlotCompat.addItem(builder.addSlot(RecipeIngredientRole.OUTPUT, sx, sy), itemOut.stack().copy());
            if (itemOut.chance() < 1.0F) {
                int pct = Math.round(itemOut.chance() * 100.0F);
                slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("machineryjs.tooltip.chance", pct)));
            }
            outIdx++;
        }
        for (ChanceFluidOutput fluidOut : recipe.fluidOutputs()) {
            if (outIdx >= 9) {
                break;
            }
            int sx = 108 + (outIdx % 3) * 18;
            int sy = 16 + (outIdx / 3) * 18;
            IRecipeSlotBuilder slot = builder.addSlot(RecipeIngredientRole.OUTPUT, sx, sy)
                    .addIngredient(NeoForgeTypes.FLUID_STACK, fluidOut.stack().copy())
                    .setFluidRenderer(Math.max(1000, fluidOut.stack().getAmount()), false, 16, 16);
            if (fluidOut.chance() < 1.0F) {
                int pct = Math.round(fluidOut.chance() * 100.0F);
                slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable("machineryjs.tooltip.chance", pct)));
            }
            outIdx++;
        }
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, RecipeHolder<MultiblockRecipe> holder, IFocusGroup focuses) {
        builder.addAnimatedRecipeArrowWidget(holder.value().duration()).setPosition(70, 34);
    }

    @Override
    public void draw(RecipeHolder<MultiblockRecipe> holder, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics, double mouseX, double mouseY) {
        MultiblockRecipe recipe = holder.value();
        Font font = Minecraft.getInstance().font;

        // 顶部显示所属多方块机器名称
        ClientMultiblockSnapshot snap = MultiblockRegistry.getClientById(recipe.machineId());
        Component title = snap != null ? snap.displayName() : Component.literal(recipe.machineId().getPath());
        TextWrapUtil.drawWrappedEllipsis(guiGraphics, font, title, 4, 3, WIDTH - 8, 10, 0x303030, 1);

        // 左右输入输出槽位框
        for (int i = 0; i < 9; i++) {
            PanelRenderer.drawSlotFrame(guiGraphics, 3 + (i % 3) * 18, 15 + (i / 3) * 18);
            PanelRenderer.drawSlotFrame(guiGraphics, 107 + (i % 3) * 18, 15 + (i / 3) * 18);
        }

        // 底部耗时与能量摘要
        String sec = String.format("%.1fs", recipe.duration() / 20.0);
        StringBuilder info = new StringBuilder(sec);
        if (recipe.energyPerTick() > 0) {
            info.append(" | -").append(GuiFluidRenderer.formatFe(recipe.energyPerTick())).append("/t");
        } else if (recipe.energyPerTick() < 0) {
            info.append(" | +").append(GuiFluidRenderer.formatFe(-recipe.energyPerTick())).append("/t");
        }
        if (recipe.energyTotal() > 0) {
            info.append(" | ").append(GuiFluidRenderer.formatFe(recipe.energyTotal()));
        }
        guiGraphics.drawString(font, info.toString(), 4, 74, 0x505050, false);
    }
}
