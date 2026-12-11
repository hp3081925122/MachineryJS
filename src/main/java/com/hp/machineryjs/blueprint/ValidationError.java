package com.hp.machineryjs.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

/**
 * 单条多方块结构校验错误诊断信息（供控制器界面错误列表与世界全息投影错块标红共用）。
 */
public record ValidationError(
        Kind kind,
        BlockPos pos,
        Component expected,
        Component actual
) {
    public enum Kind {
        MISSING_BLOCK,
        WRONG_BLOCK,
        PORT_TOO_FEW,
        PORT_TOO_MANY,
        PORT_OCCUPIED,
        CHUNK_UNLOADED
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        buf.writeVarInt(kind.ordinal());
        buf.writeBlockPos(pos);
        buf.writeComponent(expected);
        buf.writeComponent(actual);
    }

    public static ValidationError readFromBuf(FriendlyByteBuf buf) {
        int idx = buf.readVarInt();
        Kind[] kinds = Kind.values();
        Kind kind = kinds[Math.floorMod(idx, kinds.length)];
        BlockPos pos = buf.readBlockPos();
        Component expected = buf.readComponent();
        Component actual = buf.readComponent();
        return new ValidationError(kind, pos, expected, actual);
    }

    /**
     * 生成面向玩家的简洁单行诊断文本。
     */
    public Component toDisplayLine() {
        return switch (kind) {
            case MISSING_BLOCK -> Component.translatable(
                    "machineryjs.error.missing_block",
                    pos.getX(), pos.getY(), pos.getZ(), expected
            );
            case WRONG_BLOCK -> Component.translatable(
                    "machineryjs.error.wrong_block",
                    pos.getX(), pos.getY(), pos.getZ(), expected, actual
            );
            case PORT_TOO_FEW -> Component.translatable(
                    "machineryjs.error.port_too_few",
                    expected, actual
            );
            case PORT_TOO_MANY -> Component.translatable(
                    "machineryjs.error.port_too_many",
                    expected, actual
            );
            case PORT_OCCUPIED -> Component.translatable(
                    "machineryjs.error.port_occupied",
                    pos.getX(), pos.getY(), pos.getZ(), actual
            );
            case CHUNK_UNLOADED -> Component.translatable("machineryjs.error.chunk_unloaded");
        };
    }
}
