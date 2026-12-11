package com.hp.machineryjs.kubejs.event;

import com.hp.machineryjs.ui.UiDefinition;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 声明式多方块控制器 UI 构建器（在 MachineryEvents.multiblock 的 .ui(ui => ...) 中使用）。
 */
public final class UiBuilderJS {
    private int width = 176;
    private int height = 172;
    private @Nullable ResourceLocation background = null;
    private int bgTexWidth = 0;
    private int bgTexHeight = 0;
    private final List<UiDefinition.WidgetSpec> widgets = new ArrayList<>();
    private final Map<String, Function<MachineContextJS, Object>> dynamicTexts = new LinkedHashMap<>();
    private final Map<String, Consumer<MachineContextJS>> buttonHandlers = new LinkedHashMap<>();
    private int autoDynamicId = 0;

    public UiBuilderJS size(int width, int height) {
        this.width = width;
        this.height = height;
        return this;
    }

    public UiBuilderJS background(String texturePath) {
        return background(texturePath, 0, 0);
    }

    public UiBuilderJS background(String texturePath, int texWidth, int texHeight) {
        this.background = parseOptionalLocation(texturePath);
        this.bgTexWidth = texWidth;
        this.bgTexHeight = texHeight;
        return this;
    }

    public UiBuilderJS progressBar(int x, int y, int width, int height) {
        return progressBar(x, y, width, height, null, "right");
    }

    public UiBuilderJS progressBar(int x, int y, int width, int height, @Nullable String texture) {
        return progressBar(x, y, width, height, texture, "right");
    }

    public UiBuilderJS progressBar(int x, int y, int width, int height, @Nullable String texture, String direction) {
        widgets.add(UiDefinition.WidgetSpec.progressBar(
                x, y, width, height,
                parseOptionalLocation(texture),
                UiDefinition.FillDirection.parse(direction)
        ));
        return this;
    }

    public UiBuilderJS energyBar(int x, int y, int width, int height) {
        return energyBar(x, y, width, height, null, false);
    }

    public UiBuilderJS energyBar(int x, int y, int width, int height, @Nullable String texture) {
        return energyBar(x, y, width, height, texture, false);
    }

    public UiBuilderJS energyBar(int x, int y, int width, int height, @Nullable String texture, boolean outputMode) {
        widgets.add(UiDefinition.WidgetSpec.energyBar(x, y, width, height, parseOptionalLocation(texture), outputMode));
        return this;
    }

    public UiBuilderJS outputEnergyBar(int x, int y, int width, int height) {
        return energyBar(x, y, width, height, null, true);
    }

    public UiBuilderJS fluidBar(int x, int y, int width, int height, int tankIndex) {
        return fluidBar(x, y, width, height, tankIndex, false);
    }

    public UiBuilderJS fluidBar(int x, int y, int width, int height, int tankIndex, boolean outputMode) {
        widgets.add(UiDefinition.WidgetSpec.fluidBar(x, y, width, height, tankIndex, outputMode));
        return this;
    }

    public UiBuilderJS outputFluidBar(int x, int y, int width, int height, int tankIndex) {
        return fluidBar(x, y, width, height, tankIndex, true);
    }

    public UiBuilderJS statusIndicator(int x, int y) {
        widgets.add(UiDefinition.WidgetSpec.statusIndicator(x, y));
        return this;
    }

    public UiBuilderJS errorPanel(int x, int y, int width, int height) {
        widgets.add(UiDefinition.WidgetSpec.errorPanel(x, y, width, height));
        return this;
    }

    public UiBuilderJS label(int x, int y, String text) {
        return label(x, y, text, 0x404040);
    }

    public UiBuilderJS label(int x, int y, String text, int color) {
        widgets.add(UiDefinition.WidgetSpec.label(x, y, text == null ? "" : text, color));
        return this;
    }

    public UiBuilderJS dynamicText(int x, int y, Function<MachineContextJS, Object> provider) {
        return dynamicText(x, y, 0x404040, provider);
    }

    public UiBuilderJS dynamicText(int x, int y, int color, Function<MachineContextJS, Object> provider) {
        String id = "dyn_" + (autoDynamicId++);
        dynamicTexts.put(id, provider);
        widgets.add(UiDefinition.WidgetSpec.dynamicText(id, x, y, color));
        return this;
    }

    public UiBuilderJS image(int x, int y, int width, int height, String texture) {
        return image(x, y, width, height, texture, 0, 0, width, height);
    }

    public UiBuilderJS image(int x, int y, int width, int height, String texture, int u, int v, int texW, int texH) {
        ResourceLocation loc = parseOptionalLocation(texture);
        if (loc == null) {
            throw new IllegalArgumentException("无效的图片贴图路径：" + texture);
        }
        widgets.add(UiDefinition.WidgetSpec.image(x, y, width, height, loc, u, v, texW, texH));
        return this;
    }

    public UiBuilderJS redstoneButton(int x, int y) {
        widgets.add(UiDefinition.WidgetSpec.redstoneButton(x, y));
        return this;
    }

    public UiBuilderJS previewButton(int x, int y) {
        widgets.add(UiDefinition.WidgetSpec.previewButton(x, y));
        return this;
    }

    public UiBuilderJS buildButton(int x, int y) {
        widgets.add(UiDefinition.WidgetSpec.buildButton(x, y));
        return this;
    }

    public UiBuilderJS button(int x, int y, int width, int height, String id, String label, Consumer<MachineContextJS> onClick) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("自定义按钮 ID 不能为空");
        }
        buttonHandlers.put(id.trim(), onClick);
        widgets.add(UiDefinition.WidgetSpec.customButton(id.trim(), x, y, width, height, label == null ? "" : label));
        return this;
    }

    public UiBuilderJS controllerSlot(int slotIndex, int x, int y) {
        widgets.add(UiDefinition.WidgetSpec.controllerSlot(slotIndex, x, y));
        return this;
    }

    public UiBuilderJS playerInventory(int x, int y) {
        widgets.add(UiDefinition.WidgetSpec.playerInventory(x, y));
        return this;
    }

    public UiDefinition buildDefinition() {
        return new UiDefinition(width, height, background, bgTexWidth, bgTexHeight, widgets);
    }

    public Map<String, Function<MachineContextJS, Object>> getDynamicTexts() {
        return dynamicTexts;
    }

    public Map<String, Consumer<MachineContextJS>> getButtonHandlers() {
        return buttonHandlers;
    }

    @Nullable
    private static ResourceLocation parseOptionalLocation(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        ResourceLocation loc = ResourceLocation.tryParse(raw.trim());
        if (loc == null) {
            throw new IllegalArgumentException("无效的资源路径：" + raw);
        }
        return loc;
    }
}
