package com.hp.machineryjs.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * 配方对控制器自带槽位的物品/标签前置要求（如编程电路、模具、升级卡；不消耗）。
 */
public record ControllerSlotRequirement(int slotIndex, Ingredient ingredient, int count) {
    public static final Codec<ControllerSlotRequirement> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("slot", 0).forGetter(ControllerSlotRequirement::slotIndex),
            Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(ControllerSlotRequirement::ingredient),
            Codec.INT.optionalFieldOf("count", 1).forGetter(ControllerSlotRequirement::count)
    ).apply(instance, ControllerSlotRequirement::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ControllerSlotRequirement> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ControllerSlotRequirement::slotIndex,
            Ingredient.CONTENTS_STREAM_CODEC, ControllerSlotRequirement::ingredient,
            ByteBufCodecs.VAR_INT, ControllerSlotRequirement::count,
            ControllerSlotRequirement::new
    );

    public ControllerSlotRequirement {
        slotIndex = Math.max(0, slotIndex);
        count = Math.max(1, count);
    }

    public boolean matches(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getCount() >= count && ingredient.test(stack);
    }
}
