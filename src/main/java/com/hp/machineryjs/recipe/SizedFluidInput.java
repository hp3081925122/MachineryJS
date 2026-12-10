package com.hp.machineryjs.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;

/**
 * 带毫升数量与消耗概率的多方块流体输入项（chance = 0 表示不消耗流体催化剂）。
 */
public record SizedFluidInput(FluidIngredient ingredient, int amount, float chance) {
    public static final Codec<SizedFluidInput> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            FluidIngredient.CODEC_NON_EMPTY.fieldOf("ingredient").forGetter(SizedFluidInput::ingredient),
            Codec.INT.optionalFieldOf("amount", 1000).forGetter(SizedFluidInput::amount),
            Codec.FLOAT.optionalFieldOf("chance", 1.0F).forGetter(SizedFluidInput::chance)
    ).apply(instance, SizedFluidInput::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, SizedFluidInput> STREAM_CODEC = StreamCodec.composite(
            FluidIngredient.STREAM_CODEC, SizedFluidInput::ingredient,
            ByteBufCodecs.VAR_INT, SizedFluidInput::amount,
            ByteBufCodecs.FLOAT, SizedFluidInput::chance,
            SizedFluidInput::new
    );

    public SizedFluidInput {
        amount = Math.max(1, amount);
        chance = Mth.clamp(chance, 0.0F, 1.0F);
    }

    public boolean isCatalyst() {
        return chance <= 0.0F;
    }
}
