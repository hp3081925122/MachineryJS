package com.hp.machineryjs.compat.emi;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.compat.Multiblock3DRenderer;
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
import org.hp.hpslib.render.PanelRenderer;
import org.hp.hpslib.render.TextWrapUtil;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 原生 EMI 多方块 3D 结构展示页（合成路径以 / 开头并关闭配方树，避免干扰材料计算）。
 */
public final class MultiblockStructureEmiRecipe implements EmiRecipe {
    private static final int WIDTH = 166;
    private static final int HEIGHT = 100;

    private final EmiRecipeCategory category;
    private final ClientMultiblockSnapshot snapshot;
    private final ResourceLocation syntheticId;
    private final List<EmiIngredient> inputs;
    private final List<EmiStack> outputs;

    public MultiblockStructureEmiRecipe(EmiRecipeCategory category, ClientMultiblockSnapshot snapshot) {
        this.category = category;
        this.snapshot = snapshot;
        this.syntheticId = ResourceLocation.fromNamespaceAndPath(
                MachineryJS.MOD_ID,
                "/structure/" + snapshot.id().getNamespace() + "/" + snapshot.id().getPath()
        );

        List<EmiIngredient> in = new ArrayList<>();
        for (Map.Entry<ResourceLocation, Integer> entry : snapshot.summarizeMaterials().entrySet()) {
            if (BuiltInRegistries.BLOCK.containsKey(entry.getKey())) {
                in.add(EmiStack.of(new ItemStack(BuiltInRegistries.BLOCK.get(entry.getKey()), Math.max(1, entry.getValue()))));
            }
        }
        this.inputs = List.copyOf(in);

        List<EmiStack> out = new ArrayList<>();
        if (BuiltInRegistries.BLOCK.containsKey(snapshot.controllerBlockId())) {
            out.add(EmiStack.of(new ItemStack(BuiltInRegistries.BLOCK.get(snapshot.controllerBlockId()))));
        }
        this.outputs = List.copyOf(out);
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return category;
    }

    @Override
    public @Nullable ResourceLocation getId() {
        return syntheticId;
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return inputs;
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
        return HEIGHT;
    }

    @Override
    public boolean supportsRecipeTree() {
        return false;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        widgets.add(new StructurePreviewWidget(snapshot));

        int maxSlots = Math.min(9, inputs.size());
        for (int i = 0; i < maxSlots; i++) {
            widgets.addSlot(inputs.get(i), 2 + i * 18, 81);
        }
    }

    private static final class StructurePreviewWidget extends Widget {
        private final ClientMultiblockSnapshot snapshot;
        private float yaw = 38.0F;
        private final float pitch = 24.0F;
        private int layerIndex = -1;

        StructurePreviewWidget(ClientMultiblockSnapshot snapshot) {
            this.snapshot = snapshot;
        }

        @Override
        public Bounds getBounds() {
            return new Bounds(0, 0, WIDTH, 80);
        }

        @Override
        public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float delta) {
            Font font = Minecraft.getInstance().font;
            TextWrapUtil.drawWrappedEllipsis(guiGraphics, font, snapshot.displayName(), 4, 1, WIDTH - 8, 9, 0x303030, 1);

            int vx = 2, vy = 11, vw = 94, vh = 67;
            PanelRenderer.drawPanel(guiGraphics, vx, vy, vw, vh);
            yaw = (yaw + delta * 0.45F) % 360.0F;
            Multiblock3DRenderer.render(guiGraphics, snapshot, vx + 2, vy + 2, vw - 4, vh - 13, yaw, pitch, layerIndex);

            Component layerText = layerIndex < 0
                    ? Component.translatable("machineryjs.hologram.layer_all")
                    : Component.translatable("machineryjs.hologram.layer_single", layerIndex + 1, snapshot.layerCount());
            guiGraphics.drawString(font, layerText, vx + 4, vy + vh - 10, 0x505050, false);

            int rx = vx + vw + 4;
            int rw = WIDTH - rx - 2;
            PanelRenderer.drawPanel(guiGraphics, rx, vy, rw, vh);
            int ty = vy + 3;
            if (snapshot.maxRepeat() > 1) {
                Component repLine = Component.translatable("machineryjs.structure.repeatable", snapshot.minRepeat(), snapshot.maxRepeat());
                int lines = TextWrapUtil.drawWrappedEllipsis(guiGraphics, font, repLine, rx + 3, ty, rw - 6, 9, 0x1D5E7A, 2);
                ty += lines * 9 + 1;
            }
            for (ClientMultiblockSnapshot.PortRuleSnapshot rule : snapshot.portRules()) {
                if (ty + 17 > vy + vh) {
                    break;
                }
                String maxStr = rule.maxCount() >= 999 ? "+" : String.valueOf(rule.maxCount());
                Component line = Component.literal(rule.role().getDisplayName().getString() + " " + rule.minCount() + "~" + maxStr);
                int lines = TextWrapUtil.drawWrappedEllipsis(guiGraphics, font, line, rx + 3, ty, rw - 6, 9, 0x404040, 2);
                ty += lines * 9 + 1;
            }
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (mouseX >= 2 && mouseX < 96 && mouseY >= 11 && mouseY < 78 && snapshot.layerCount() > 1) {
                int delta = button == 1 ? -1 : 1;
                layerIndex = Math.floorMod(layerIndex + 1 + delta, snapshot.layerCount() + 1) - 1;
                return true;
            }
            return false;
        }
    }
}
