package com.hp.machineryjs.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * 配方对控制器自带槽位的物品/标签前置要求（如编程电路、模具、升级卡；不消耗）。
 */
public record ControllerSlotRequirement(int slotIndex, Ingredient ingredient, int count) {
    public ControllerSlotRequirement {
        slotIndex = Math.max(0, slotIndex);
        count = Math.max(1, count);
    }

    public boolean matches(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getCount() >= count && ingredient.test(stack);
    }

    public JsonObject toJson() {
        JsonObject obj = new JsonObject();
        obj.addProperty("slot", slotIndex);
        obj.add("ingredient", ingredient.toJson());
        if (count != 1) {
            obj.addProperty("count", count);
        }
        return obj;
    }

    public static ControllerSlotRequirement fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            throw new JsonSyntaxException("控制器槽位要求必须为 JSON 对象：" + element);
        }
        JsonObject obj = element.getAsJsonObject();
        int slot = GsonHelper.getAsInt(obj, "slot", 0);
        Ingredient ing = Ingredient.fromJson(obj.get("ingredient"));
        int count = GsonHelper.getAsInt(obj, "count", 1);
        return new ControllerSlotRequirement(slot, ing, count);
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        buf.writeVarInt(slotIndex);
        ingredient.toNetwork(buf);
        buf.writeVarInt(count);
    }

    public static ControllerSlotRequirement readFromBuf(FriendlyByteBuf buf) {
        int slot = buf.readVarInt();
        Ingredient ing = Ingredient.fromNetwork(buf);
        int count = buf.readVarInt();
        return new ControllerSlotRequirement(slot, ing, count);
    }
}
