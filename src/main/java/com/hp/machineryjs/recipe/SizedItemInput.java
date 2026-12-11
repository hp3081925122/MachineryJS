package com.hp.machineryjs.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * 带数量与消耗概率的多方块物品输入项（chance = 0 表示不消耗的催化剂）。
 */
public record SizedItemInput(Ingredient ingredient, int count, float chance) {
    public SizedItemInput {
        count = Math.max(1, count);
        chance = Mth.clamp(chance, 0.0F, 1.0F);
    }

    public boolean isCatalyst() {
        return chance <= 0.0F;
    }

    public JsonObject toJson() {
        JsonObject obj = new JsonObject();
        obj.add("ingredient", ingredient.toJson());
        obj.addProperty("count", count);
        if (chance != 1.0F) {
            obj.addProperty("chance", chance);
        }
        return obj;
    }

    public static SizedItemInput fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            throw new JsonSyntaxException("物品输入必须为 JSON 对象：" + element);
        }
        JsonObject obj = element.getAsJsonObject();
        Ingredient ing = obj.has("ingredient")
                ? Ingredient.fromJson(obj.get("ingredient"))
                : Ingredient.fromJson(obj);
        int count = GsonHelper.getAsInt(obj, "count", 1);
        float chance = GsonHelper.getAsFloat(obj, "chance", 1.0F);
        return new SizedItemInput(ing, count, chance);
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        ingredient.toNetwork(buf);
        buf.writeVarInt(count);
        buf.writeFloat(chance);
    }

    public static SizedItemInput readFromBuf(FriendlyByteBuf buf) {
        Ingredient ing = Ingredient.fromNetwork(buf);
        int count = buf.readVarInt();
        float chance = buf.readFloat();
        return new SizedItemInput(ing, count, chance);
    }
}
