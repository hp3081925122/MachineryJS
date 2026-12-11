package com.hp.machineryjs.client;

import com.hp.machineryjs.network.MachineryNetwork;
import com.hp.machineryjs.ui.PortMenus;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.fluids.FluidStack;
import org.hp.hpslib.render.PanelRenderer;

import java.util.List;

/**
 * 物品、流体、FE 能量三类仓室的内置客户端界面（复用 HPSlib 九宫格面板与槽位材质）。
 */
public final class PortScreens {
    private PortScreens() {
    }

    public static class ItemPortScreen extends AbstractContainerScreen<PortMenus.ItemPortMenu> {
        private Button autoBtn;

        public ItemPortScreen(PortMenus.ItemPortMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 176;
            this.imageHeight = menu.getPlayerInvY() + 84;
            this.inventoryLabelY = menu.getPlayerInvY() - 11;
        }

        @Override
        protected void init() {
            super.init();
            this.autoBtn = addRenderableWidget(Button.builder(
                    autoLabel(menu.isAutoTransferEnabled()),
                    btn -> MachineryNetwork.sendPortAction(menu.getPos(), MachineryNetwork.C2SPortActionPayload.ACTION_TOGGLE_AUTO, 0)
            ).bounds(leftPos + imageWidth - 54, topPos + 4, 46, 14).build());
        }

        @Override
        protected void containerTick() {
            super.containerTick();
            if (autoBtn != null) {
                autoBtn.setMessage(autoLabel(menu.isAutoTransferEnabled()));
            }
        }

        @Override
        protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
            GuiFluidRenderer.drawWindowBackground(guiGraphics, leftPos, topPos, imageWidth, imageHeight);
            int cols = menu.getColumns();
            int startX = leftPos + 8 + (162 - cols * 18) / 2;
            int startY = topPos + 22;
            for (int i = 0; i < menu.getPortSlots(); i++) {
                PanelRenderer.drawSlotFrame(guiGraphics, startX + (i % cols) * 18, startY + (i / cols) * 18);
            }
            drawPlayerInvSlots(guiGraphics, leftPos + 8, topPos + menu.getPlayerInvY());
        }

        @Override
        public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(guiGraphics);
            super.render(guiGraphics, mouseX, mouseY, partialTick);
            renderTooltip(guiGraphics, mouseX, mouseY);
        }
    }

    public static class FluidPortScreen extends AbstractContainerScreen<PortMenus.FluidPortMenu> {
        private Button autoBtn;

        public FluidPortScreen(PortMenus.FluidPortMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 176;
            this.imageHeight = 176;
            this.inventoryLabelY = 81;
        }

        @Override
        protected void init() {
            super.init();
            this.autoBtn = addRenderableWidget(Button.builder(
                    autoLabel(menu.isAutoTransferEnabled()),
                    btn -> MachineryNetwork.sendPortAction(menu.getPos(), MachineryNetwork.C2SPortActionPayload.ACTION_TOGGLE_AUTO, 0)
            ).bounds(leftPos + imageWidth - 54, topPos + 4, 46, 14).build());

            int count = menu.getTankCount();
            int spacing = 36;
            int startX = leftPos + (imageWidth - (count * 22 + (count - 1) * (spacing - 22))) / 2;
            for (int i = 0; i < count; i++) {
                int idx = i;
                int tx = startX + i * spacing;
                addRenderableWidget(Button.builder(
                        Component.literal("×"),
                        btn -> MachineryNetwork.sendPortAction(menu.getPos(), MachineryNetwork.C2SPortActionPayload.ACTION_CLEAR_TANK, idx)
                ).bounds(tx + 3, topPos + 68, 16, 12).build());
            }
        }

        @Override
        protected void containerTick() {
            super.containerTick();
            if (autoBtn != null) {
                autoBtn.setMessage(autoLabel(menu.isAutoTransferEnabled()));
            }
        }

        @Override
        protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
            GuiFluidRenderer.drawWindowBackground(guiGraphics, leftPos, topPos, imageWidth, imageHeight);
            int count = menu.getTankCount();
            int spacing = 36;
            int startX = leftPos + (imageWidth - (count * 22 + (count - 1) * (spacing - 22))) / 2;
            for (int i = 0; i < count; i++) {
                int tx = startX + i * spacing;
                int ty = topPos + 20;
                PanelRenderer.drawPanel(guiGraphics, tx, ty, 22, 46);
                GuiFluidRenderer.drawFluidBar(guiGraphics, menu.getTankFluid(i), menu.getTankCapacity(i), tx + 1, ty + 1, 20, 44);
            }
            drawPlayerInvSlots(guiGraphics, leftPos + 8, topPos + 92);
        }

        @Override
        public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(guiGraphics);
            super.render(guiGraphics, mouseX, mouseY, partialTick);
            renderTooltip(guiGraphics, mouseX, mouseY);
            int count = menu.getTankCount();
            int spacing = 36;
            int startX = leftPos + (imageWidth - (count * 22 + (count - 1) * (spacing - 22))) / 2;
            for (int i = 0; i < count; i++) {
                int tx = startX + i * spacing;
                int ty = topPos + 20;
                if (mouseX >= tx && mouseX < tx + 22 && mouseY >= ty && mouseY < ty + 46) {
                    FluidStack fs = menu.getTankFluid(i);
                    if (fs.isEmpty()) {
                        guiGraphics.renderTooltip(font, Component.translatable("machineryjs.tooltip.fluid_empty"), mouseX, mouseY);
                    } else {
                        guiGraphics.renderComponentTooltip(font, List.of(
                                fs.getDisplayName(),
                                Component.literal(fs.getAmount() + " / " + menu.getTankCapacity(i) + " mB")
                        ), mouseX, mouseY);
                    }
                    break;
                }
            }
        }
    }

    public static class EnergyPortScreen extends AbstractContainerScreen<PortMenus.EnergyPortMenu> {
        private Button autoBtn;

        public EnergyPortScreen(PortMenus.EnergyPortMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 176;
            this.imageHeight = 176;
            this.inventoryLabelY = 81;
        }

        @Override
        protected void init() {
            super.init();
            this.autoBtn = addRenderableWidget(Button.builder(
                    autoLabel(menu.isAutoTransferEnabled()),
                    btn -> MachineryNetwork.sendPortAction(menu.getPos(), MachineryNetwork.C2SPortActionPayload.ACTION_TOGGLE_AUTO, 0)
            ).bounds(leftPos + imageWidth - 54, topPos + 4, 46, 14).build());
        }

        @Override
        protected void containerTick() {
            super.containerTick();
            if (autoBtn != null) {
                autoBtn.setMessage(autoLabel(menu.isAutoTransferEnabled()));
            }
        }

        @Override
        protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
            GuiFluidRenderer.drawWindowBackground(guiGraphics, leftPos, topPos, imageWidth, imageHeight);
            int bx = leftPos + 14;
            int by = topPos + 30;
            int bw = 148;
            int bh = 18;
            PanelRenderer.drawPanel(guiGraphics, bx, by, bw, bh);
            double ratio = Math.min(1.0, menu.getEnergyStored() / (double) menu.getMaxEnergyStored());
            int fillW = (int) Math.round((bw - 2) * ratio);
            if (fillW > 0) {
                guiGraphics.fill(bx + 1, by + 1, bx + 1 + fillW, by + bh - 1, 0xCCD93B3B);
            }
            drawPlayerInvSlots(guiGraphics, leftPos + 8, topPos + 92);
        }

        @Override
        protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
            super.renderLabels(guiGraphics, mouseX, mouseY);
            String eLine = GuiFluidRenderer.formatFe(menu.getEnergyStored()) + " / " + GuiFluidRenderer.formatFe(menu.getMaxEnergyStored());
            String rateLine = GuiFluidRenderer.formatFe(menu.getMaxTransfer()) + "/t";
            guiGraphics.drawString(font, eLine, 14, 54, 0x404040, false);
            guiGraphics.drawString(font, rateLine, 14, 66, 0x606060, false);
        }

        @Override
        public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(guiGraphics);
            super.render(guiGraphics, mouseX, mouseY, partialTick);
            renderTooltip(guiGraphics, mouseX, mouseY);
        }
    }

    private static Component autoLabel(boolean enabled) {
        return Component.translatable(enabled ? "machineryjs.port.auto_on" : "machineryjs.port.auto_off");
    }

    private static void drawPlayerInvSlots(GuiGraphics guiGraphics, int x, int y) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                PanelRenderer.drawSlotFrame(guiGraphics, x + col * 18 - 1, y + row * 18 - 1);
            }
        }
        for (int col = 0; col < 9; col++) {
            PanelRenderer.drawSlotFrame(guiGraphics, x + col * 18 - 1, y + 58 - 1);
        }
    }
}
