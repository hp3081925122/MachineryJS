package com.hp.machineryjs.ui;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 声明式多方块控制器 UI 布局定义（由服务端加载并通过网络同步给客户端，支持 /reload 热刷新）。
 */
public record UiDefinition(
        int width,
        int height,
        @Nullable ResourceLocation background,
        int bgTexWidth,
        int bgTexHeight,
        List<WidgetSpec> widgets
) {
    public enum FillDirection {
        RIGHT, LEFT, UP, DOWN;

        public static FillDirection parse(String raw) {
            if (raw == null) {
                return RIGHT;
            }
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "left" -> LEFT;
                case "up", "top" -> UP;
                case "down", "bottom" -> DOWN;
                default -> RIGHT;
            };
        }
    }

    public enum WidgetType {
        PROGRESS_BAR,
        ENERGY_BAR,
        FLUID_BAR,
        STATUS_INDICATOR,
        ERROR_PANEL,
        LABEL,
        DYNAMIC_TEXT,
        IMAGE,
        REDSTONE_BUTTON,
        PREVIEW_BUTTON,
        BUILD_BUTTON,
        CUSTOM_BUTTON,
        CONTROLLER_SLOT,
        PLAYER_INVENTORY
    }

    /**
     * 扁平化控件规格记录：便于网络高效稳定编解码与跨端一致渲染。
     */
    public record WidgetSpec(
            WidgetType type,
            int x,
            int y,
            int width,
            int height,
            int intParam1,
            int intParam2,
            int intParam3,
            int intParam4,
            boolean flag,
            String text,
            String id,
            @Nullable ResourceLocation texture
    ) {
        public void writeToBuf(FriendlyByteBuf buf) {
            buf.writeVarInt(type.ordinal());
            buf.writeVarInt(x);
            buf.writeVarInt(y);
            buf.writeVarInt(width);
            buf.writeVarInt(height);
            buf.writeInt(intParam1);
            buf.writeInt(intParam2);
            buf.writeInt(intParam3);
            buf.writeInt(intParam4);
            buf.writeBoolean(flag);
            buf.writeUtf(text == null ? "" : text);
            buf.writeUtf(id == null ? "" : id);
            if (texture != null) {
                buf.writeBoolean(true);
                buf.writeResourceLocation(texture);
            } else {
                buf.writeBoolean(false);
            }
        }

        public static WidgetSpec readFromBuf(FriendlyByteBuf buf) {
            int typeIdx = buf.readVarInt();
            WidgetType[] types = WidgetType.values();
            WidgetType type = types[Math.floorMod(typeIdx, types.length)];
            int x = buf.readVarInt();
            int y = buf.readVarInt();
            int w = buf.readVarInt();
            int h = buf.readVarInt();
            int p1 = buf.readInt();
            int p2 = buf.readInt();
            int p3 = buf.readInt();
            int p4 = buf.readInt();
            boolean flag = buf.readBoolean();
            String text = buf.readUtf();
            String id = buf.readUtf();
            ResourceLocation tex = buf.readBoolean() ? buf.readResourceLocation() : null;
            return new WidgetSpec(type, x, y, w, h, p1, p2, p3, p4, flag, text, id, tex);
        }

        public static WidgetSpec progressBar(int x, int y, int w, int h, @Nullable ResourceLocation texture, FillDirection dir) {
            return new WidgetSpec(WidgetType.PROGRESS_BAR, x, y, w, h, dir.ordinal(), 0, 0, 0, false, "", "", texture);
        }

        public static WidgetSpec energyBar(int x, int y, int w, int h, @Nullable ResourceLocation texture, boolean outputMode) {
            return new WidgetSpec(WidgetType.ENERGY_BAR, x, y, w, h, 0, 0, 0, 0, outputMode, "", "", texture);
        }

        public static WidgetSpec fluidBar(int x, int y, int w, int h, int tankIndex, boolean outputMode) {
            return new WidgetSpec(WidgetType.FLUID_BAR, x, y, w, h, Math.max(0, tankIndex), 0, 0, 0, outputMode, "", "", null);
        }

        public static WidgetSpec statusIndicator(int x, int y) {
            return new WidgetSpec(WidgetType.STATUS_INDICATOR, x, y, 14, 14, 0, 0, 0, 0, false, "", "", null);
        }

        public static WidgetSpec errorPanel(int x, int y, int w, int h) {
            return new WidgetSpec(WidgetType.ERROR_PANEL, x, y, w, h, 0, 0, 0, 0, false, "", "", null);
        }

        public static WidgetSpec label(int x, int y, String text, int color) {
            return new WidgetSpec(WidgetType.LABEL, x, y, 0, 0, color, 0, 0, 0, false, text, "", null);
        }

        public static WidgetSpec dynamicText(String id, int x, int y, int color) {
            return new WidgetSpec(WidgetType.DYNAMIC_TEXT, x, y, 0, 0, color, 0, 0, 0, false, "", id, null);
        }

        public static WidgetSpec image(int x, int y, int w, int h, ResourceLocation texture, int u, int v, int texW, int texH) {
            return new WidgetSpec(WidgetType.IMAGE, x, y, w, h, u, v, texW, texH, false, "", "", texture);
        }

        public static WidgetSpec redstoneButton(int x, int y) {
            return new WidgetSpec(WidgetType.REDSTONE_BUTTON, x, y, 18, 18, 0, 0, 0, 0, false, "", "", null);
        }

        public static WidgetSpec previewButton(int x, int y) {
            return new WidgetSpec(WidgetType.PREVIEW_BUTTON, x, y, 18, 18, 0, 0, 0, 0, false, "", "", null);
        }

        public static WidgetSpec buildButton(int x, int y) {
            return new WidgetSpec(WidgetType.BUILD_BUTTON, x, y, 18, 18, 0, 0, 0, 0, false, "", "", null);
        }

        public static WidgetSpec customButton(String id, int x, int y, int w, int h, String label) {
            return new WidgetSpec(WidgetType.CUSTOM_BUTTON, x, y, w, h, 0, 0, 0, 0, false, label, id, null);
        }

        public static WidgetSpec controllerSlot(int slotIndex, int x, int y) {
            return new WidgetSpec(WidgetType.CONTROLLER_SLOT, x, y, 18, 18, Math.max(0, slotIndex), 0, 0, 0, false, "", "", null);
        }

        public static WidgetSpec playerInventory(int x, int y) {
            return new WidgetSpec(WidgetType.PLAYER_INVENTORY, x, y, 162, 76, 0, 0, 0, 0, false, "", "", null);
        }

        public FillDirection fillDirection() {
            FillDirection[] vals = FillDirection.values();
            return vals[Math.floorMod(intParam1, vals.length)];
        }
    }

    public UiDefinition {
        width = Math.max(120, Math.min(420, width));
        height = Math.max(100, Math.min(320, height));
        bgTexWidth = bgTexWidth <= 0 ? width : bgTexWidth;
        bgTexHeight = bgTexHeight <= 0 ? height : bgTexHeight;
        widgets = widgets == null ? List.of() : List.copyOf(widgets);
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        buf.writeVarInt(width);
        buf.writeVarInt(height);
        if (background != null) {
            buf.writeBoolean(true);
            buf.writeResourceLocation(background);
        } else {
            buf.writeBoolean(false);
        }
        buf.writeVarInt(bgTexWidth);
        buf.writeVarInt(bgTexHeight);
        buf.writeVarInt(widgets.size());
        for (WidgetSpec w : widgets) {
            w.writeToBuf(buf);
        }
    }

    public static UiDefinition readFromBuf(FriendlyByteBuf buf) {
        int w = buf.readVarInt();
        int h = buf.readVarInt();
        ResourceLocation bg = buf.readBoolean() ? buf.readResourceLocation() : null;
        int tw = buf.readVarInt();
        int th = buf.readVarInt();
        int count = buf.readVarInt();
        List<WidgetSpec> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(WidgetSpec.readFromBuf(buf));
        }
        return new UiDefinition(w, h, bg, tw, th, List.copyOf(list));
    }

    /**
     * 为未编写自定义 UI 的控制器生成清晰、零配置即可用的默认布局。
     */
    public static UiDefinition createDefault(int controllerSlots) {
        ArrayList<WidgetSpec> list = new ArrayList<>();
        // 左侧竖向能量条
        list.add(WidgetSpec.energyBar(10, 20, 14, 70, null, false));
        // 中部运行进度条与错块/状态面板
        list.add(WidgetSpec.progressBar(32, 20, 114, 14, null, FillDirection.RIGHT));
        list.add(WidgetSpec.errorPanel(32, 38, 114, 52));
        // 右侧状态灯、红石模式、全息投影与背包辅助搭建按钮
        list.add(WidgetSpec.statusIndicator(154, 18));
        list.add(WidgetSpec.redstoneButton(150, 34));
        list.add(WidgetSpec.previewButton(150, 54));
        list.add(WidgetSpec.buildButton(150, 74));
        // 若控制器配置了自带槽位（如升级卡/编程电路槽），自动排在中部下方横排
        int invY = 98;
        if (controllerSlots > 0) {
            int count = Math.min(controllerSlots, 9);
            int startX = 8 + (162 - count * 18) / 2;
            for (int i = 0; i < count; i++) {
                list.add(WidgetSpec.controllerSlot(i, startX + i * 18, 95));
            }
            invY = 117;
        }
        list.add(WidgetSpec.playerInventory(8, invY));
        return new UiDefinition(176, invY + 84, null, 176, invY + 84, list);
    }
}
