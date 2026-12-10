package com.hp.machineryjs.compat.jei;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.compat.Multiblock3DRenderer;
import com.mojang.blaze3d.platform.InputConstants;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.inputs.IJeiInputHandler;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.gui.widgets.IRecipeWidget;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import org.hp.hpslib.jei.compat.AbstractJeiCategory;
import org.hp.hpslib.jei.compat.JeiRecipeKey;
import org.hp.hpslib.jei.compat.JeiSlotCompat;
import org.hp.hpslib.render.PanelRenderer;
import org.hp.hpslib.render.TextWrapUtil;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * JEI 多方块 3D 结构展示分类：
 * 支持鼠标拖拽自由旋转视角、滚轮逐层切片、材料清单槽位以及弹性仓室数量规则展示。
 */
public final class MultiblockStructureJeiCategory extends AbstractJeiCategory<ClientMultiblockSnapshot> {
    public static final JeiRecipeKey<ClientMultiblockSnapshot> KEY =
            JeiRecipeKey.create(MachineryJS.MOD_ID, "multiblock_structure", ClientMultiblockSnapshot.class);

    public static final int WIDTH = 166;
    public static final int HEIGHT = 128;
    private static final int VIEW_X = 4;
    private static final int VIEW_Y = 14;
    private static final int VIEW_W = 94;
    private static final int VIEW_H = 82;

    public MultiblockStructureJeiCategory(IGuiHelper guiHelper) {
        super(
                KEY,
                Component.translatable("jei.category.machineryjs.multiblock_structure"),
                guiHelper.createDrawableItemStack(new ItemStack(Items.CRAFTING_TABLE))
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
    protected @Nullable ResourceLocation getRecipeId(ClientMultiblockSnapshot recipe) {
        return recipe.id();
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ClientMultiblockSnapshot recipe, IFocusGroup focuses) {
        // 控制器作为输出入口（按 R 查控制器即可看到结构搭建方式）
        if (BuiltInRegistries.BLOCK.containsKey(recipe.controllerBlockId())) {
            Block ctrlBlock = BuiltInRegistries.BLOCK.get(recipe.controllerBlockId());
            JeiSlotCompat.addInvisibleItem(builder, RecipeIngredientRole.OUTPUT, new ItemStack(ctrlBlock));
        }

        // 底部横排展示多方块所需材料清单（最多 9 格，多余项加入隐形查询入口）
        Map<ResourceLocation, Integer> materials = recipe.summarizeMaterials();
        int slotIdx = 0;
        List<ItemStack> overflow = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Integer> entry : materials.entrySet()) {
            if (!BuiltInRegistries.BLOCK.containsKey(entry.getKey())) {
                continue;
            }
            ItemStack stack = new ItemStack(BuiltInRegistries.BLOCK.get(entry.getKey()), Math.max(1, entry.getValue()));
            if (stack.isEmpty()) {
                continue;
            }
            if (slotIdx < 9) {
                int sx = 2 + slotIdx * 18;
                int sy = 106;
                JeiSlotCompat.addItem(builder.addSlot(RecipeIngredientRole.INPUT, sx, sy), stack);
                slotIdx++;
            } else {
                overflow.add(stack);
            }
        }
        if (!overflow.isEmpty()) {
            JeiSlotCompat.addInvisibleItems(builder, RecipeIngredientRole.INPUT, overflow);
        }
    }

    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, ClientMultiblockSnapshot recipe, IFocusGroup focuses) {
        PreviewState state = new PreviewState(recipe);
        builder.addWidget(state);
        builder.addInputHandler(state);
    }

    @Override
    public void draw(ClientMultiblockSnapshot recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics, double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        // 顶部多方块标题
        TextWrapUtil.drawWrappedEllipsis(guiGraphics, font, recipe.displayName(), 4, 2, WIDTH - 8, 10, 0x303030, 1);

        // 右侧仓室数量规则与可变叠层摘要
        int rx = VIEW_X + VIEW_W + 4;
        int ry = VIEW_Y;
        int rw = WIDTH - rx - 2;
        PanelRenderer.drawPanel(guiGraphics, rx, ry, rw, VIEW_H);
        int textY = ry + 4;
        if (recipe.maxRepeat() > 1) {
            Component repLine = Component.translatable("machineryjs.structure.repeatable", recipe.minRepeat(), recipe.maxRepeat());
            int lines = TextWrapUtil.drawWrappedEllipsis(guiGraphics, font, repLine, rx + 3, textY, rw - 6, 9, 0x1D5E7A, 2);
            textY += lines * 9 + 2;
        }
        for (ClientMultiblockSnapshot.PortRuleSnapshot rule : recipe.portRules()) {
            if (textY + 18 > ry + VIEW_H) {
                break;
            }
            String maxStr = rule.maxCount() >= 999 ? "+" : String.valueOf(rule.maxCount());
            Component line = Component.literal(rule.role().getDisplayName().getString() + " " + rule.minCount() + "~" + maxStr);
            int lines = TextWrapUtil.drawWrappedEllipsis(guiGraphics, font, line, rx + 3, textY, rw - 6, 9, 0x404040, 2);
            textY += lines * 9 + 2;
        }

        // 底部材料槽位框
        for (int i = 0; i < 9; i++) {
            PanelRenderer.drawSlotFrame(guiGraphics, 1 + i * 18, 105);
        }
    }

    private static final class PreviewState implements IRecipeWidget, IJeiInputHandler {
        private final ClientMultiblockSnapshot snapshot;
        private float yaw = 38.0F;
        private float pitch = 24.0F;
        private int layerIndex = -1;

        PreviewState(ClientMultiblockSnapshot snapshot) {
            this.snapshot = snapshot;
        }

        @Override
        public ScreenPosition getPosition() {
            return new ScreenPosition(VIEW_X, VIEW_Y);
        }

        @Override
        public ScreenRectangle getArea() {
            return new ScreenRectangle(VIEW_X, VIEW_Y, VIEW_W, VIEW_H);
        }

        @Override
        public void drawWidget(GuiGraphics guiGraphics, double mouseX, double mouseY) {
            PanelRenderer.drawPanel(guiGraphics, 0, 0, VIEW_W, VIEW_H);
            Multiblock3DRenderer.render(guiGraphics, snapshot, 2, 2, VIEW_W - 4, VIEW_H - 14, yaw, pitch, layerIndex);
            Font font = Minecraft.getInstance().font;
            Component layerText = layerIndex < 0
                    ? Component.translatable("machineryjs.hologram.layer_all")
                    : Component.translatable("machineryjs.hologram.layer_single", layerIndex + 1, snapshot.layerCount());
            guiGraphics.drawString(font, layerText, 4, VIEW_H - 11, 0x505050, false);
        }

        @Override
        public boolean handleMouseDragged(double mouseX, double mouseY, InputConstants.Key mouseKey, double dragX, double dragY) {
            yaw += (float) dragX * 1.4F;
            pitch = Math.max(-75.0F, Math.min(75.0F, pitch + (float) dragY * 1.4F));
            return true;
        }

        @Override
        public boolean handleMouseScrolled(double mouseX, double mouseY, double scrollDeltaX, double scrollDeltaY) {
            int count = snapshot.layerCount();
            if (count <= 1) {
                return false;
            }
            int delta = scrollDeltaY > 0 ? 1 : -1;
            int span = count + 1;
            layerIndex = Math.floorMod(layerIndex + 1 + delta, span) - 1;
            return true;
        }
    }
}
