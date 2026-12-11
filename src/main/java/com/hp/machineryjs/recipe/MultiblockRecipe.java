package com.hp.machineryjs.recipe;

import com.hp.machineryjs.MachineryRegistries;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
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
        ResourceLocation id,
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
) implements Recipe<Container> {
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
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public boolean matches(Container input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(Container input, RegistryAccess registries) {
        return getResultItem(registries);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(RegistryAccess registries) {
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
