package com.hp.machineryjs.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.crafting.CraftingHelper;

/**
 * 带概率的多方块物品产出项（支持 0.0~1.0 概率与完整 NBT 数据）。
 */
public record ChanceItemOutput(ItemStack stack, float chance) {
    public ChanceItemOutput {
        chance = Mth.clamp(chance, 0.0F, 1.0F);
    }

    public JsonObject toJson() {
        JsonObject obj = new JsonObject();
        JsonObject stackObj = new JsonObject();
        stackObj.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        stackObj.addProperty("count", Math.max(1, stack.getCount()));
        if (stack.hasTag() && stack.getTag() != null && !stack.getTag().isEmpty()) {
            stackObj.addProperty("nbt", stack.getTag().toString());
        }
        obj.add("stack", stackObj);
        if (chance != 1.0F) {
            obj.addProperty("chance", chance);
        }
        return obj;
    }

    public static ChanceItemOutput fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            throw new JsonSyntaxException("物品输出必须为 JSON 对象：" + element);
        }
        JsonObject obj = element.getAsJsonObject();
        float chance = GsonHelper.getAsFloat(obj, "chance", 1.0F);
        JsonObject stackObj = obj.has("stack") && obj.get("stack").isJsonObject()
                ? obj.getAsJsonObject("stack")
                : obj;
        ItemStack parsed = parseItemStack(stackObj);
        return new ChanceItemOutput(parsed, chance);
    }

    private static ItemStack parseItemStack(JsonObject stackObj) {
        if (stackObj.has("item")) {
            return CraftingHelper.getItemStack(stackObj, true, true);
        }
        if (stackObj.has("id")) {
            ResourceLocation id = ResourceLocation.tryParse(stackObj.get("id").getAsString().trim());
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
                throw new JsonSyntaxException("未知的输出物品 ID：" + stackObj.get("id"));
            }
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == Items.AIR) {
                throw new JsonSyntaxException("输出物品不能为空气");
            }
            int count = GsonHelper.getAsInt(stackObj, "count", 1);
            ItemStack out = new ItemStack(item, Math.max(1, count));
            if (stackObj.has("nbt")) {
                try {
                    CompoundTag nbt = stackObj.get("nbt").isJsonObject()
                            ? TagParser.parseTag(stackObj.get("nbt").toString())
                            : TagParser.parseTag(stackObj.get("nbt").getAsString());
                    out.setTag(nbt);
                } catch (Exception e) {
                    throw new JsonSyntaxException("解析输出物品 NBT 失败：" + e.getMessage(), e);
                }
            }
            return out;
        }
        throw new JsonSyntaxException("物品输出缺少 item 或 id 字段：" + stackObj);
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        buf.writeItem(stack);
        buf.writeFloat(chance);
    }

    public static ChanceItemOutput readFromBuf(FriendlyByteBuf buf) {
        ItemStack stack = buf.readItem();
        float chance = buf.readFloat();
        return new ChanceItemOutput(stack, chance);
    }
}
