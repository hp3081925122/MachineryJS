package com.hp.machineryjs.recipe;

import com.hp.machineryjs.MachineryRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 标准多方块加工配方（machineryjs:process）：
 * 完整支持多物品/多流体输入输出、概率与催化剂、控制器槽位匹配、自定义元数据、JEI/EMI 说明行、每 tick 耗能/发电与优先级排序。
 */
public record MultiblockRecipe(
        ResourceLocation machineId,
        int duration,
        int energyPerTick,
        int energyTotal,
        int priority,
        List<SizedItemInput> itemInputs,
        List<SizedFluidInput> fluidInputs,
        List<ChanceItemOutput> itemOutputs,
        List<ChanceFluidOutput> fluidOutputs,
        List<ControllerSlotRequirement> controllerSlots,
        CompoundTag customData,
        List<String> infoLines
) implements Recipe<RecipeInput> {
    public static final MapCodec<MultiblockRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("machine").forGetter(MultiblockRecipe::machineId),
            Codec.INT.optionalFieldOf("duration", 100).forGetter(MultiblockRecipe::duration),
            Codec.INT.optionalFieldOf("energy_per_tick", 0).forGetter(MultiblockRecipe::energyPerTick),
            Codec.INT.optionalFieldOf("energy_total", 0).forGetter(MultiblockRecipe::energyTotal),
            Codec.INT.optionalFieldOf("priority", 0).forGetter(MultiblockRecipe::priority),
            SizedItemInput.CODEC.listOf().optionalFieldOf("item_inputs", List.of()).forGetter(MultiblockRecipe::itemInputs),
            SizedFluidInput.CODEC.listOf().optionalFieldOf("fluid_inputs", List.of()).forGetter(MultiblockRecipe::fluidInputs),
            ChanceItemOutput.CODEC.listOf().optionalFieldOf("item_outputs", List.of()).forGetter(MultiblockRecipe::itemOutputs),
            ChanceFluidOutput.CODEC.listOf().optionalFieldOf("fluid_outputs", List.of()).forGetter(MultiblockRecipe::fluidOutputs),
            ControllerSlotRequirement.CODEC.listOf().optionalFieldOf("controller_slots", List.of()).forGetter(MultiblockRecipe::controllerSlots),
            CompoundTag.CODEC.optionalFieldOf("data", new CompoundTag()).forGetter(MultiblockRecipe::customData),
            Codec.STRING.listOf().optionalFieldOf("info_lines", List.of()).forGetter(MultiblockRecipe::infoLines)
    ).apply(instance, MultiblockRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, MultiblockRecipe> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public MultiblockRecipe decode(RegistryFriendlyByteBuf buf) {
            ResourceLocation machine = buf.readResourceLocation();
            int duration = buf.readVarInt();
            int ept = buf.readInt();
            int etotal = buf.readInt();
            int priority = buf.readInt();
            List<SizedItemInput> iIn = SizedItemInput.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            List<SizedFluidInput> fIn = SizedFluidInput.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            List<ChanceItemOutput> iOut = ChanceItemOutput.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            List<ChanceFluidOutput> fOut = ChanceFluidOutput.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            List<ControllerSlotRequirement> ctrlSlots = ControllerSlotRequirement.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            CompoundTag data = ByteBufCodecs.COMPOUND_TAG.decode(buf);
            List<String> info = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).decode(buf);
            return new MultiblockRecipe(machine, duration, ept, etotal, priority, iIn, fIn, iOut, fOut, ctrlSlots, data, info);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, MultiblockRecipe recipe) {
            buf.writeResourceLocation(recipe.machineId());
            buf.writeVarInt(recipe.duration());
            buf.writeInt(recipe.energyPerTick());
            buf.writeInt(recipe.energyTotal());
            buf.writeInt(recipe.priority());
            SizedItemInput.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, recipe.itemInputs());
            SizedFluidInput.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, recipe.fluidInputs());
            ChanceItemOutput.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, recipe.itemOutputs());
            ChanceFluidOutput.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, recipe.fluidOutputs());
            ControllerSlotRequirement.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, recipe.controllerSlots());
            ByteBufCodecs.COMPOUND_TAG.encode(buf, recipe.customData());
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).encode(buf, recipe.infoLines());
        }
    };

    public MultiblockRecipe {
        duration = Math.max(1, duration);
        itemInputs = itemInputs == null ? List.of() : List.copyOf(itemInputs);
        fluidInputs = fluidInputs == null ? List.of() : List.copyOf(fluidInputs);
        itemOutputs = itemOutputs == null ? List.of() : List.copyOf(itemOutputs);
        fluidOutputs = fluidOutputs == null ? List.of() : List.copyOf(fluidOutputs);
        controllerSlots = controllerSlots == null ? List.of() : List.copyOf(controllerSlots);
        customData = customData == null ? new CompoundTag() : customData.copy();
        infoLines = infoLines == null ? List.of() : List.copyOf(infoLines);
    }

    /**
     * 将自定义 NBT 转换为便于 KubeJS 直接通过点语法读取的不可变键值表。
     */
    public Map<String, Object> getDataMap() {
        if (customData.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (String key : customData.getAllKeys()) {
            byte tagType = customData.getTagType(key);
            switch (tagType) {
                case CompoundTag.TAG_BYTE -> map.put(key, customData.getBoolean(key));
                case CompoundTag.TAG_SHORT, CompoundTag.TAG_INT -> map.put(key, customData.getInt(key));
                case CompoundTag.TAG_LONG -> map.put(key, customData.getLong(key));
                case CompoundTag.TAG_FLOAT, CompoundTag.TAG_DOUBLE -> map.put(key, customData.getDouble(key));
                case CompoundTag.TAG_STRING -> map.put(key, customData.getString(key));
                default -> map.put(key, customData.get(key));
            }
        }
        return Collections.unmodifiableMap(map);
    }

    @Override
    public boolean matches(RecipeInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) {
        return getResultItem(registries);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return itemOutputs.isEmpty() ? ItemStack.EMPTY : itemOutputs.get(0).stack().copy();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return MachineryRegistries.MULTIBLOCK_RECIPE_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return MachineryRegistries.MULTIBLOCK_RECIPE_TYPE.get();
    }
}
