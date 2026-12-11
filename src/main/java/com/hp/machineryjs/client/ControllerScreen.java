package com.hp.machineryjs.client;

import com.hp.machineryjs.blueprint.ValidationError;
import com.hp.machineryjs.blueprint.ValidationResult;
import com.hp.machineryjs.network.MachineryNetwork;
import com.hp.machineryjs.ui.ControllerMenu;
import com.hp.machineryjs.ui.ControllerSyncState;
import com.hp.machineryjs.ui.UiDefinition;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.hp.hpslib.render.PanelRenderer;
import org.hp.hpslib.render.TextWrapUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 多方块控制器界面：
 * 统一渲染免配置默认面板与 KubeJS 声明式自定义面板，复用 HPSlib 九宫格材质与中英混排自动换行。
 */
public class ControllerScreen extends AbstractContainerScreen<ControllerMenu> {
    private final UiDefinition ui;

    public ControllerScreen(ControllerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.ui = menu.getUiDefinition();
        this.imageWidth = ui.width();
        this.imageHeight = ui.height();
        this.titleLabelX = 8;
        this.titleLabelY = 6;
    }

    @Override
    protected void init() {
        super.init();
        // 按声明式 UI 配置注册原生可交互按钮（使用原版可被资源包替换的按钮材质）
        for (UiDefinition.WidgetSpec widget : ui.widgets()) {
            int wx = leftPos + widget.x();
            int wy = topPos + widget.y();
            switch (widget.type()) {
                case REDSTONE_BUTTON -> addRenderableWidget(Button.builder(
                        Component.literal("R"),
                        btn -> MachineryNetwork.sendControllerAction(
                                menu.getControllerPos(),
                                MachineryNetwork.C2SControllerActionPayload.ACTION_CYCLE_REDSTONE,
                                ""
                        )
                ).bounds(wx, wy, widget.width(), widget.height()).build());

                case PREVIEW_BUTTON -> addRenderableWidget(Button.builder(
                        Component.literal("P"),
                        btn -> HologramManager.toggle(menu.getControllerPos(), menu.getMachineId(), menu.getControllerFacing())
                ).bounds(wx, wy, widget.width(), widget.height()).build());

                case BUILD_BUTTON -> addRenderableWidget(Button.builder(
                        Component.literal("B"),
                        btn -> MachineryNetwork.sendControllerAction(
                                menu.getControllerPos(),
                                MachineryNetwork.C2SControllerActionPayload.ACTION_ASSIST_BUILD,
                                ""
                        )
                ).bounds(wx, wy, widget.width(), widget.height()).build());

                case CUSTOM_BUTTON -> addRenderableWidget(Button.builder(
                        Component.literal(widget.text()),
                        btn -> MachineryNetwork.sendControllerAction(
                                menu.getControllerPos(),
                                MachineryNetwork.C2SControllerActionPayload.ACTION_CUSTOM_BUTTON,
                                widget.id()
                        )
                ).bounds(wx, wy, widget.width(), widget.height()).build());

                default -> {
                }
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        if (ui.background() != null) {
            RenderSystem.enableBlend();
            guiGraphics.blit(ui.background(), leftPos, topPos, imageWidth, imageHeight, 0.0F, 0.0F, ui.bgTexWidth(), ui.bgTexHeight(), ui.bgTexWidth(), ui.bgTexHeight());
        } else {
            GuiFluidRenderer.drawWindowBackground(guiGraphics, leftPos, topPos, imageWidth, imageHeight);
        }

        ControllerSyncState state = menu.getClientSyncState();

        for (UiDefinition.WidgetSpec widget : ui.widgets()) {
            int wx = leftPos + widget.x();
            int wy = topPos + widget.y();
            switch (widget.type()) {
                case PROGRESS_BAR -> renderProgressBar(guiGraphics, widget, state, wx, wy);
                case ENERGY_BAR -> renderEnergyBar(guiGraphics, widget, state, wx, wy);
                case FLUID_BAR -> renderFluidBar(guiGraphics, widget, state, wx, wy);
                case STATUS_INDICATOR -> renderStatusIndicator(guiGraphics, widget, state, wx, wy);
                case ERROR_PANEL -> renderErrorPanel(guiGraphics, widget, state, wx, wy);
                case IMAGE -> renderImageWidget(guiGraphics, widget, wx, wy);
                case CONTROLLER_SLOT -> PanelRenderer.drawSlotFrame(guiGraphics, wx, wy);
                case PLAYER_INVENTORY -> renderPlayerInventoryFrames(guiGraphics, wx, wy);
                default -> {
                }
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(font, title, titleLabelX, titleLabelY, 0x404040, false);
        ControllerSyncState state = menu.getClientSyncState();

        for (UiDefinition.WidgetSpec widget : ui.widgets()) {
            switch (widget.type()) {
                case LABEL -> guiGraphics.drawString(font, widget.text(), widget.x(), widget.y(), widget.intParam1(), false);
                case DYNAMIC_TEXT -> {
                    String text = state.dynamicTexts().getOrDefault(widget.id(), "");
                    if (!text.isEmpty()) {
                        guiGraphics.drawString(font, text, widget.x(), widget.y(), widget.intParam1(), false);
                    }
                }
                default -> {
                }
            }
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(guiGraphics);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        renderTooltip(guiGraphics, mouseX, mouseY);
        renderWidgetTooltips(guiGraphics, mouseX, mouseY);
    }

    private void renderProgressBar(GuiGraphics guiGraphics, UiDefinition.WidgetSpec w, ControllerSyncState state, int x, int y) {
        PanelRenderer.drawPanel(guiGraphics, x, y, w.width(), w.height());
        double ratio = state.duration() > 0 ? Math.min(1.0, state.progress() / (double) state.duration()) : 0.0;
        if (ratio <= 0.0) {
            return;
        }
        int innerX = x + 1;
        int innerY = y + 1;
        int innerW = Math.max(1, w.width() - 2);
        int innerH = Math.max(1, w.height() - 2);

        if (w.texture() != null) {
            drawDirectionalTexture(guiGraphics, w.texture(), innerX, innerY, innerW, innerH, ratio, w.fillDirection());
        } else {
            drawDirectionalFill(guiGraphics, innerX, innerY, innerW, innerH, ratio, w.fillDirection(), 0xCC48B86A);
        }
    }

    private void renderEnergyBar(GuiGraphics guiGraphics, UiDefinition.WidgetSpec w, ControllerSyncState state, int x, int y) {
        PanelRenderer.drawPanel(guiGraphics, x, y, w.width(), w.height());
        long stored = w.flag() ? state.outputEnergy() : state.inputEnergy();
        long max = w.flag() ? state.maxOutputEnergy() : state.maxInputEnergy();
        double ratio = max > 0L ? Math.min(1.0, stored / (double) max) : 0.0;
        if (ratio <= 0.0) {
            return;
        }
        int innerX = x + 1;
        int innerY = y + 1;
        int innerW = Math.max(1, w.width() - 2);
        int innerH = Math.max(1, w.height() - 2);
        if (w.texture() != null) {
            drawDirectionalTexture(guiGraphics, w.texture(), innerX, innerY, innerW, innerH, ratio, UiDefinition.FillDirection.UP);
        } else {
            drawDirectionalFill(guiGraphics, innerX, innerY, innerW, innerH, ratio, UiDefinition.FillDirection.UP, 0xCCD93B3B);
        }
    }

    private void renderFluidBar(GuiGraphics guiGraphics, UiDefinition.WidgetSpec w, ControllerSyncState state, int x, int y) {
        PanelRenderer.drawPanel(guiGraphics, x, y, w.width(), w.height());
        List<ControllerSyncState.FluidBarData> list = w.flag() ? state.outputFluids() : state.inputFluids();
        int idx = w.intParam1();
        if (idx >= 0 && idx < list.size()) {
            ControllerSyncState.FluidBarData data = list.get(idx);
            GuiFluidRenderer.drawFluidBar(guiGraphics, data.fluid(), data.capacity(), x + 1, y + 1, w.width() - 2, w.height() - 2);
        }
    }

    private void renderStatusIndicator(GuiGraphics guiGraphics, UiDefinition.WidgetSpec w, ControllerSyncState state, int x, int y) {
        PanelRenderer.drawPanel(guiGraphics, x, y, w.width(), w.height());
        int color = switch (state.status()) {
            case FORMED -> state.working() ? 0xCC35C95A : 0xCC3F8EE6;
            case SUSPENDED -> 0xCCE5B835;
            case UNFORMED -> 0xCCD93B3B;
        };
        guiGraphics.fill(x + 3, y + 3, x + w.width() - 3, y + w.height() - 3, color);
    }

    private void renderErrorPanel(GuiGraphics guiGraphics, UiDefinition.WidgetSpec w, ControllerSyncState state, int x, int y) {
        PanelRenderer.drawPanel(guiGraphics, x, y, w.width(), w.height());
        int tx = x + 4;
        int ty = y + 4;
        int maxW = Math.max(20, w.width() - 8);
        int maxLines = Math.max(1, (w.height() - 8) / 10);

        if (state.status() == ValidationResult.Status.FORMED) {
            Component line;
            if (!state.statusMessage().isEmpty()) {
                line = Component.literal(state.statusMessage());
            } else if (state.working()) {
                int pct = state.duration() > 0 ? (int) Math.round(100.0 * state.progress() / state.duration()) : 0;
                line = state.parallel() > 1
                        ? Component.translatable("machineryjs.status.working_parallel", pct, state.parallel())
                        : Component.translatable("machineryjs.status.working", pct);
            } else {
                line = Component.translatable("machineryjs.status.idle");
            }
            TextWrapUtil.drawWrappedEllipsis(guiGraphics, font, line, tx, ty, maxW, 10, 0x303030, maxLines);
            return;
        }

        if (state.status() == ValidationResult.Status.SUSPENDED) {
            TextWrapUtil.drawWrappedEllipsis(guiGraphics, font, Component.translatable("machineryjs.status.suspended"), tx, ty, maxW, 10, 0x8A6D00, maxLines);
            return;
        }

        if (state.errors().isEmpty()) {
            TextWrapUtil.drawWrappedEllipsis(guiGraphics, font, Component.translatable("machineryjs.status.unformed"), tx, ty, maxW, 10, 0x992222, maxLines);
            return;
        }

        int usedLines = 0;
        for (ValidationError err : state.errors()) {
            if (usedLines >= maxLines) {
                break;
            }
            int drawn = TextWrapUtil.drawWrappedEllipsis(
                    guiGraphics, font, err.toDisplayLine(), tx, ty + usedLines * 10, maxW, 10, 0x992222, maxLines - usedLines
            );
            usedLines += Math.max(1, drawn);
        }
    }

    private void renderImageWidget(GuiGraphics guiGraphics, UiDefinition.WidgetSpec w, int x, int y) {
        if (w.texture() == null) {
            return;
        }
        RenderSystem.enableBlend();
        guiGraphics.blit(w.texture(), x, y, w.width(), w.height(), w.intParam1(), w.intParam2(), w.width(), w.height(), w.intParam3(), w.intParam4());
    }

    private void renderPlayerInventoryFrames(GuiGraphics guiGraphics, int x, int y) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                PanelRenderer.drawSlotFrame(guiGraphics, x + col * 18 - 1, y + row * 18 - 1);
            }
        }
        for (int col = 0; col < 9; col++) {
            PanelRenderer.drawSlotFrame(guiGraphics, x + col * 18 - 1, y + 58 - 1);
        }
    }

    private void renderWidgetTooltips(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        ControllerSyncState state = menu.getClientSyncState();
        for (UiDefinition.WidgetSpec w : ui.widgets()) {
            int wx = leftPos + w.x();
            int wy = topPos + w.y();
            if (mouseX < wx || mouseX >= wx + w.width() || mouseY < wy || mouseY >= wy + w.height()) {
                continue;
            }
            List<Component> lines = new ArrayList<>();
            switch (w.type()) {
                case ENERGY_BAR -> {
                    long stored = w.flag() ? state.outputEnergy() : state.inputEnergy();
                    long max = w.flag() ? state.maxOutputEnergy() : state.maxInputEnergy();
                    lines.add(Component.literal(GuiFluidRenderer.formatFe(stored) + " / " + GuiFluidRenderer.formatFe(max)));
                }
                case FLUID_BAR -> {
                    List<ControllerSyncState.FluidBarData> list = w.flag() ? state.outputFluids() : state.inputFluids();
                    int idx = w.intParam1();
                    if (idx >= 0 && idx < list.size() && !list.get(idx).fluid().isEmpty()) {
                        var data = list.get(idx);
                        lines.add(data.fluid().getDisplayName());
                        lines.add(Component.literal(data.fluid().getAmount() + " / " + data.capacity() + " mB"));
                    } else {
                        lines.add(Component.translatable("machineryjs.tooltip.fluid_empty"));
                    }
                }
                case PROGRESS_BAR -> {
                    int pct = state.duration() > 0 ? (int) Math.round(100.0 * state.progress() / state.duration()) : 0;
                    lines.add(Component.translatable("machineryjs.tooltip.progress", pct, state.progress(), state.duration()));
                }
                case STATUS_INDICATOR -> lines.add(switch (state.status()) {
                    case FORMED -> state.working()
                            ? Component.translatable("machineryjs.status.working_short")
                            : Component.translatable("machineryjs.status.formed");
                    case SUSPENDED -> Component.translatable("machineryjs.status.suspended");
                    case UNFORMED -> Component.translatable("machineryjs.status.unformed");
                });
                case REDSTONE_BUTTON -> lines.add(Component.translatable("machineryjs.redstone.mode." + state.redstoneMode()));
                case PREVIEW_BUTTON -> lines.add(Component.translatable(
                        HologramManager.isActive(menu.getControllerPos())
                                ? "machineryjs.hologram.hide"
                                : "machineryjs.hologram.show"
                ));
                case BUILD_BUTTON -> lines.add(Component.translatable("machineryjs.assist.button_tooltip"));
                default -> {
                }
            }
            if (!lines.isEmpty()) {
                guiGraphics.renderComponentTooltip(font, lines, mouseX, mouseY);
                return;
            }
        }
    }

    private static void drawDirectionalTexture(
            GuiGraphics guiGraphics, ResourceLocation tex, int x, int y, int w, int h, double ratio, UiDefinition.FillDirection dir
    ) {
        RenderSystem.enableBlend();
        switch (dir) {
            case RIGHT -> {
                int fw = Math.max(1, (int) Math.round(w * ratio));
                guiGraphics.blit(tex, x, y, fw, h, 0.0F, 0.0F, fw, h, w, h);
            }
            case LEFT -> {
                int fw = Math.max(1, (int) Math.round(w * ratio));
                int dx = w - fw;
                guiGraphics.blit(tex, x + dx, y, fw, h, dx, 0.0F, fw, h, w, h);
            }
            case DOWN -> {
                int fh = Math.max(1, (int) Math.round(h * ratio));
                guiGraphics.blit(tex, x, y, w, fh, 0.0F, 0.0F, w, fh, w, h);
            }
            case UP -> {
                int fh = Math.max(1, (int) Math.round(h * ratio));
                int dy = h - fh;
                guiGraphics.blit(tex, x, y + dy, w, fh, 0.0F, dy, w, fh, w, h);
            }
        }
    }

    private static void drawDirectionalFill(
            GuiGraphics guiGraphics, int x, int y, int w, int h, double ratio, UiDefinition.FillDirection dir, int color
    ) {
        switch (dir) {
            case RIGHT -> guiGraphics.fill(x, y, x + Math.max(1, (int) Math.round(w * ratio)), y + h, color);
            case LEFT -> guiGraphics.fill(x + w - Math.max(1, (int) Math.round(w * ratio)), y, x + w, y + h, color);
            case DOWN -> guiGraphics.fill(x, y, x + w, y + Math.max(1, (int) Math.round(h * ratio)), color);
            case UP -> guiGraphics.fill(x, y + h - Math.max(1, (int) Math.round(h * ratio)), x + w, y + h, color);
        }
    }
}
