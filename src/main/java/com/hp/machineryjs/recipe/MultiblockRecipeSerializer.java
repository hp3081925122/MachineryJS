package com.hp.machineryjs.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.crafting.RecipeSerializer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 多方块加工配方序列化器（machineryjs:process）：负责 JSON 数据包解析与服务端-客户端网络同步。
 */
public final class MultiblockRecipeSerializer implements RecipeSerializer<MultiblockRecipe> {
    @Override
    public MultiblockRecipe fromJson(ResourceLocation recipeId, JsonObject json) {
        String machineRaw = GsonHelper.getAsString(json, "machine");
        ResourceLocation machineId = ResourceLocation.tryParse(machineRaw.trim());
        if (machineId == null) {
            throw new JsonSyntaxException("无效的多方块机器 ID：" + machineRaw);
        }
        int duration = GsonHelper.getAsInt(json, "duration", 100);
        int energyPerTick = GsonHelper.getAsInt(json, "energy_per_tick", 0);
        int energyTotal = GsonHelper.getAsInt(json, "energy_total", 0);
        int priority = GsonHelper.getAsInt(json, "priority", 0);

        List<SizedItemInput> itemInputs = new ArrayList<>();
        if (json.has("item_inputs")) {
            JsonArray arr = GsonHelper.getAsJsonArray(json, "item_inputs");
            for (JsonElement elem : arr) {
                itemInputs.add(SizedItemInput.fromJson(elem));
            }
        }

        List<SizedFluidInput> fluidInputs = new ArrayList<>();
        if (json.has("fluid_inputs")) {
            JsonArray arr = GsonHelper.getAsJsonArray(json, "fluid_inputs");
            for (JsonElement elem : arr) {
                fluidInputs.add(SizedFluidInput.fromJson(elem));
            }
        }

        List<ChanceItemOutput> itemOutputs = new ArrayList<>();
        if (json.has("item_outputs")) {
            JsonArray arr = GsonHelper.getAsJsonArray(json, "item_outputs");
            for (JsonElement elem : arr) {
                itemOutputs.add(ChanceItemOutput.fromJson(elem));
            }
        }

        List<ChanceFluidOutput> fluidOutputs = new ArrayList<>();
        if (json.has("fluid_outputs")) {
            JsonArray arr = GsonHelper.getAsJsonArray(json, "fluid_outputs");
            for (JsonElement elem : arr) {
                fluidOutputs.add(ChanceFluidOutput.fromJson(elem));
            }
        }

        List<ControllerSlotRequirement> controllerSlots = new ArrayList<>();
        if (json.has("controller_slots")) {
            JsonArray arr = GsonHelper.getAsJsonArray(json, "controller_slots");
            for (JsonElement elem : arr) {
                controllerSlots.add(ControllerSlotRequirement.fromJson(elem));
            }
        }

        CompoundTag customData = new CompoundTag();
        if (json.has("data") && !json.get("data").isJsonNull()) {
            JsonElement dataElem = json.get("data");
            customData = parseCompoundTag(dataElem);
        }

        List<String> infoLines = new ArrayList<>();
        if (json.has("info_lines")) {
            JsonArray arr = GsonHelper.getAsJsonArray(json, "info_lines");
            for (JsonElement elem : arr) {
                if (elem.isJsonPrimitive()) {
                    infoLines.add(elem.getAsString());
                }
            }
        }

        return new MultiblockRecipe(
                recipeId,
                machineId,
                duration,
                energyPerTick,
                energyTotal,
                priority,
                itemInputs,
                fluidInputs,
                itemOutputs,
                fluidOutputs,
                controllerSlots,
                customData,
                infoLines
        );
    }

    private static CompoundTag parseCompoundTag(JsonElement elem) {
        if (elem.isJsonPrimitive() && elem.getAsJsonPrimitive().isString()) {
            try {
                return TagParser.parseTag(elem.getAsString());
            } catch (Exception e) {
                throw new JsonSyntaxException("解析配方自定义数据 NBT 字符串失败：" + e.getMessage(), e);
            }
        }
        return CompoundTag.CODEC.parse(JsonOps.INSTANCE, elem)
                .result()
                .orElseGet(() -> {
                    try {
                        return TagParser.parseTag(elem.toString());
                    } catch (Exception e) {
                        throw new JsonSyntaxException("解析配方自定义数据失败：" + e.getMessage(), e);
                    }
                });
    }

    @Override
    public @Nullable MultiblockRecipe fromNetwork(ResourceLocation recipeId, FriendlyByteBuf buf) {
        ResourceLocation machine = buf.readResourceLocation();
        int duration = buf.readVarInt();
        int ept = buf.readInt();
        int etotal = buf.readInt();
        int priority = buf.readInt();

        int iInCount = buf.readVarInt();
        List<SizedItemInput> iIn = new ArrayList<>(iInCount);
        for (int i = 0; i < iInCount; i++) {
            iIn.add(SizedItemInput.readFromBuf(buf));
        }

        int fInCount = buf.readVarInt();
        List<SizedFluidInput> fIn = new ArrayList<>(fInCount);
        for (int i = 0; i < fInCount; i++) {
            fIn.add(SizedFluidInput.readFromBuf(buf));
        }

        int iOutCount = buf.readVarInt();
        List<ChanceItemOutput> iOut = new ArrayList<>(iOutCount);
        for (int i = 0; i < iOutCount; i++) {
            iOut.add(ChanceItemOutput.readFromBuf(buf));
        }

        int fOutCount = buf.readVarInt();
        List<ChanceFluidOutput> fOut = new ArrayList<>(fOutCount);
        for (int i = 0; i < fOutCount; i++) {
            fOut.add(ChanceFluidOutput.readFromBuf(buf));
        }

        int ctrlCount = buf.readVarInt();
        List<ControllerSlotRequirement> ctrlSlots = new ArrayList<>(ctrlCount);
        for (int i = 0; i < ctrlCount; i++) {
            ctrlSlots.add(ControllerSlotRequirement.readFromBuf(buf));
        }

        CompoundTag data = buf.readNbt();
        if (data == null) {
            data = new CompoundTag();
        }

        int infoCount = buf.readVarInt();
        List<String> info = new ArrayList<>(infoCount);
        for (int i = 0; i < infoCount; i++) {
            info.add(buf.readUtf());
        }

        return new MultiblockRecipe(
                recipeId, machine, duration, ept, etotal, priority,
                iIn, fIn, iOut, fOut, ctrlSlots, data, info
        );
    }

    @Override
    public void toNetwork(FriendlyByteBuf buf, MultiblockRecipe recipe) {
        buf.writeResourceLocation(recipe.machineId());
        buf.writeVarInt(recipe.duration());
        buf.writeInt(recipe.energyPerTick());
        buf.writeInt(recipe.energyTotal());
        buf.writeInt(recipe.priority());

        buf.writeVarInt(recipe.itemInputs().size());
        for (SizedItemInput in : recipe.itemInputs()) {
            in.writeToBuf(buf);
        }

        buf.writeVarInt(recipe.fluidInputs().size());
        for (SizedFluidInput in : recipe.fluidInputs()) {
            in.writeToBuf(buf);
        }

        buf.writeVarInt(recipe.itemOutputs().size());
        for (ChanceItemOutput out : recipe.itemOutputs()) {
            out.writeToBuf(buf);
        }

        buf.writeVarInt(recipe.fluidOutputs().size());
        for (ChanceFluidOutput out : recipe.fluidOutputs()) {
            out.writeToBuf(buf);
        }

        buf.writeVarInt(recipe.controllerSlots().size());
        for (ControllerSlotRequirement req : recipe.controllerSlots()) {
            req.writeToBuf(buf);
        }

        buf.writeNbt(recipe.customData());

        buf.writeVarInt(recipe.infoLines().size());
        for (String line : recipe.infoLines()) {
            buf.writeUtf(line);
        }
    }
}
