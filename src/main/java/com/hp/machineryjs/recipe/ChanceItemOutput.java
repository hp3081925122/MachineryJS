package com.hp.machineryjs.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * 带概率的多方块物品产出项（支持 0.0~1.0 概率与完整 Data Components）。
 */
public record ChanceItemOutput(ItemStack stack, float chance) {
    public static final Codec<ChanceItemOutput> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ItemStack.STRICT_CODEC.fieldOf("stack").forGetter(ChanceItemOutput::stack),
            Codec.FLOAT.optionalFieldOf("chance", 1.0F).forGetter(ChanceItemOutput::chance)
    ).apply(instance, ChanceItemOutput::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ChanceItemOutput> STREAM_CODEC = StreamCodec.composite(
            ItemStack.STREAM_CODEC, ChanceItemOutput::stack,
            ByteBufCodecs.FLOAT, ChanceItemOutput::chance,
            ChanceItemOutput::new
    );

    public ChanceItemOutput {
        chance = Mth.clamp(chance, 0.0F, 1.0F);
    }
}
