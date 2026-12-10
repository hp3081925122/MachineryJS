package com.hp.machineryjs.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * 带数量与消耗概率的多方块物品输入项（chance = 0 表示不消耗的催化剂）。
 */
public record SizedItemInput(Ingredient ingredient, int count, float chance) {
    public static final Codec<SizedItemInput> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(SizedItemInput::ingredient),
            Codec.INT.optionalFieldOf("count", 1).forGetter(SizedItemInput::count),
            Codec.FLOAT.optionalFieldOf("chance", 1.0F).forGetter(SizedItemInput::chance)
    ).apply(instance, SizedItemInput::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, SizedItemInput> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, SizedItemInput::ingredient,
            ByteBufCodecs.VAR_INT, SizedItemInput::count,
            ByteBufCodecs.FLOAT, SizedItemInput::chance,
            SizedItemInput::new
    );

    public SizedItemInput {
        count = Math.max(1, count);
        chance = Mth.clamp(chance, 0.0F, 1.0F);
    }

    public boolean isCatalyst() {
        return chance <= 0.0F;
    }
}
