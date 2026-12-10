package com.hp.machineryjs.recipe;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.RecipeSerializer;

/**
 * 多方块加工配方序列化器（machineryjs:process）。
 */
public final class MultiblockRecipeSerializer implements RecipeSerializer<MultiblockRecipe> {
    @Override
    public MapCodec<MultiblockRecipe> codec() {
        return MultiblockRecipe.CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, MultiblockRecipe> streamCodec() {
        return MultiblockRecipe.STREAM_CODEC;
    }
}
