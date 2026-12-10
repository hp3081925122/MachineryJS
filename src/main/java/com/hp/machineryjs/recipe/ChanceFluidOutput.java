package com.hp.machineryjs.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * 带概率的多方块流体产出项。
 */
public record ChanceFluidOutput(FluidStack stack, float chance) {
    public static final Codec<ChanceFluidOutput> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            FluidStack.CODEC.fieldOf("stack").forGetter(ChanceFluidOutput::stack),
            Codec.FLOAT.optionalFieldOf("chance", 1.0F).forGetter(ChanceFluidOutput::chance)
    ).apply(instance, ChanceFluidOutput::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChanceFluidOutput> STREAM_CODEC = StreamCodec.composite(
            FluidStack.STREAM_CODEC, ChanceFluidOutput::stack,
            ByteBufCodecs.FLOAT, ChanceFluidOutput::chance,
            ChanceFluidOutput::new
    );

    public ChanceFluidOutput {
        chance = Mth.clamp(chance, 0.0F, 1.0F);
    }
}
