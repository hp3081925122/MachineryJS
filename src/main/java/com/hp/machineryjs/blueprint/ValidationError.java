package com.hp.machineryjs.blueprint;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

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

    public static final StreamCodec<ByteBuf, Kind> KIND_STREAM_CODEC =
            ByteBufCodecs.idMapper(i -> Kind.values()[Math.floorMod(i, Kind.values().length)], Enum::ordinal);

    public static final StreamCodec<RegistryFriendlyByteBuf, ValidationError> STREAM_CODEC = StreamCodec.composite(
            KIND_STREAM_CODEC, ValidationError::kind,
            BlockPos.STREAM_CODEC, ValidationError::pos,
            ComponentSerialization.TRUSTED_STREAM_CODEC, ValidationError::expected,
            ComponentSerialization.TRUSTED_STREAM_CODEC, ValidationError::actual,
            ValidationError::new
    );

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
