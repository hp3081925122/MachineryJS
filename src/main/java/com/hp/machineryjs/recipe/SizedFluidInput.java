package com.hp.machineryjs.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;

/**
 * 带毫升数量与消耗概率的多方块流体输入项（chance = 0 表示不消耗流体催化剂）。
 */
public record SizedFluidInput(FluidIngredientSpec ingredient, int amount, float chance) {
    public SizedFluidInput {
        amount = Math.max(1, amount);
        chance = Mth.clamp(chance, 0.0F, 1.0F);
    }

    public boolean isCatalyst() {
        return chance <= 0.0F;
    }

    public JsonObject toJson() {
        JsonObject obj = new JsonObject();
        obj.add("ingredient", ingredient.toJson());
        obj.addProperty("amount", amount);
        if (chance != 1.0F) {
            obj.addProperty("chance", chance);
        }
        return obj;
    }

    public static SizedFluidInput fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            throw new JsonSyntaxException("流体输入必须为 JSON 对象：" + element);
        }
        JsonObject obj = element.getAsJsonObject();
        FluidIngredientSpec ing = obj.has("ingredient")
                ? FluidIngredientSpec.fromJson(obj.get("ingredient"))
                : FluidIngredientSpec.fromJson(obj);
        int amount = GsonHelper.getAsInt(obj, "amount", 1000);
        float chance = GsonHelper.getAsFloat(obj, "chance", 1.0F);
        return new SizedFluidInput(ing, amount, chance);
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        ingredient.writeToBuf(buf);
        buf.writeVarInt(amount);
        buf.writeFloat(chance);
    }

    public static SizedFluidInput readFromBuf(FriendlyByteBuf buf) {
        FluidIngredientSpec ing = FluidIngredientSpec.readFromBuf(buf);
        int amount = buf.readVarInt();
        float chance = buf.readFloat();
        return new SizedFluidInput(ing, amount, chance);
    }
}
