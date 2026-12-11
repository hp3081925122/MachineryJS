package com.hp.machineryjs.port;

import com.mojang.serialization.Codec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * 仓室角色枚举：涵盖物品、流体、FE 能量三大核心输入/输出仓类型。
 */
public enum PortRole implements StringRepresentable {
    ITEM_INPUT("item_input", "machineryjs.port.role.item_input", true, Category.ITEM),
    ITEM_OUTPUT("item_output", "machineryjs.port.role.item_output", false, Category.ITEM),
    FLUID_INPUT("fluid_input", "machineryjs.port.role.fluid_input", true, Category.FLUID),
    FLUID_OUTPUT("fluid_output", "machineryjs.port.role.fluid_output", false, Category.FLUID),
    ENERGY_INPUT("energy_input", "machineryjs.port.role.energy_input", true, Category.ENERGY),
    ENERGY_OUTPUT("energy_output", "machineryjs.port.role.energy_output", false, Category.ENERGY);

    public enum Category {
        ITEM, FLUID, ENERGY
    }

    public static final Codec<PortRole> CODEC = StringRepresentable.fromEnum(PortRole::values);

    private final String serializedName;
    private final String translationKey;
    private final boolean input;
    private final Category category;

    PortRole(String serializedName, String translationKey, boolean input, Category category) {
        this.serializedName = serializedName;
        this.translationKey = translationKey;
        this.input = input;
        this.category = category;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public Component getDisplayName() {
        return Component.translatable(translationKey);
    }

    public boolean isInput() {
        return input;
    }

    public boolean isOutput() {
        return !input;
    }

    public Category getCategory() {
        return category;
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        buf.writeVarInt(ordinal());
    }

    public static PortRole readFromBuf(FriendlyByteBuf buf) {
        int idx = buf.readVarInt();
        PortRole[] vals = values();
        return vals[Math.floorMod(idx, vals.length)];
    }

    /**
     * 解析脚本中传入的仓室角色名称（支持常用简写别名）。
     */
    @Nullable
    public static PortRole tryParse(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String key = raw.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "item_input", "item_in", "itemin", "input_item" -> ITEM_INPUT;
            case "item_output", "item_out", "itemout", "output_item" -> ITEM_OUTPUT;
            case "fluid_input", "fluid_in", "fluidin", "input_fluid" -> FLUID_INPUT;
            case "fluid_output", "fluid_out", "fluidout", "output_fluid" -> FLUID_OUTPUT;
            case "energy_input", "energy_in", "energyin", "fe_in", "input_energy" -> ENERGY_INPUT;
            case "energy_output", "energy_out", "energyout", "fe_out", "output_energy" -> ENERGY_OUTPUT;
            default -> null;
        };
    }

    public static PortRole parseOrThrow(String raw) {
        PortRole role = tryParse(raw);
        if (role == null) {
            throw new IllegalArgumentException("未知的仓室角色 '" + raw + "'，可选值：item_input, item_output, fluid_input, fluid_output, energy_input, energy_output");
        }
        return role;
    }
}
