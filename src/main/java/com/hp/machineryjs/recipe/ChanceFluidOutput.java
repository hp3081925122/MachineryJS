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
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;

/**
 * 带概率的多方块流体产出项。
 */
public record ChanceFluidOutput(FluidStack stack, float chance) {
    public ChanceFluidOutput {
        chance = Mth.clamp(chance, 0.0F, 1.0F);
    }

    public JsonObject toJson() {
        JsonObject obj = new JsonObject();
        JsonObject stackObj = new JsonObject();
        stackObj.addProperty("fluid", BuiltInRegistries.FLUID.getKey(stack.getFluid()).toString());
        stackObj.addProperty("amount", Math.max(1, stack.getAmount()));
        if (stack.hasTag() && stack.getTag() != null && !stack.getTag().isEmpty()) {
            stackObj.addProperty("nbt", stack.getTag().toString());
        }
        obj.add("stack", stackObj);
        if (chance != 1.0F) {
            obj.addProperty("chance", chance);
        }
        return obj;
    }

    public static ChanceFluidOutput fromJson(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            throw new JsonSyntaxException("流体输出必须为 JSON 对象：" + element);
        }
        JsonObject obj = element.getAsJsonObject();
        float chance = GsonHelper.getAsFloat(obj, "chance", 1.0F);
        JsonObject stackObj = obj.has("stack") && obj.get("stack").isJsonObject()
                ? obj.getAsJsonObject("stack")
                : obj;
        String fluidStr = stackObj.has("fluid")
                ? stackObj.get("fluid").getAsString()
                : (stackObj.has("id") ? stackObj.get("id").getAsString() : null);
        if (fluidStr == null || fluidStr.isBlank()) {
            throw new JsonSyntaxException("流体输出缺少 fluid 字段：" + stackObj);
        }
        ResourceLocation id = ResourceLocation.tryParse(fluidStr.trim());
        if (id == null || !BuiltInRegistries.FLUID.containsKey(id)) {
            throw new JsonSyntaxException("未知的输出流体 ID：" + fluidStr);
        }
        Fluid fluid = BuiltInRegistries.FLUID.get(id);
        if (fluid == Fluids.EMPTY) {
            throw new JsonSyntaxException("输出流体不能为空流体");
        }
        int amount = Math.max(1, GsonHelper.getAsInt(stackObj, "amount", 1000));
        CompoundTag nbt = null;
        if (stackObj.has("nbt")) {
            try {
                nbt = stackObj.get("nbt").isJsonObject()
                        ? TagParser.parseTag(stackObj.get("nbt").toString())
                        : TagParser.parseTag(stackObj.get("nbt").getAsString());
            } catch (Exception e) {
                throw new JsonSyntaxException("解析输出流体 NBT 失败：" + e.getMessage(), e);
            }
        }
        return new ChanceFluidOutput(new FluidStack(fluid, amount, nbt), chance);
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        stack.writeToPacket(buf);
        buf.writeFloat(chance);
    }

    public static ChanceFluidOutput readFromBuf(FriendlyByteBuf buf) {
        FluidStack stack = FluidStack.readFromPacket(buf);
        float chance = buf.readFloat();
        return new ChanceFluidOutput(stack, chance);
    }
}
