package com.hp.machineryjs.ui;

import com.hp.machineryjs.blueprint.ValidationError;
import com.hp.machineryjs.blueprint.ValidationResult;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 控制器界面实时同步快照（由服务端推送给当前打开该控制器界面的客户端）。
 */
public record ControllerSyncState(
        BlockPos controllerPos,
        ValidationResult.Status status,
        boolean working,
        int progress,
        int duration,
        int parallel,
        int redstoneMode,
        long inputEnergy,
        long maxInputEnergy,
        long outputEnergy,
        long maxOutputEnergy,
        List<FluidBarData> inputFluids,
        List<FluidBarData> outputFluids,
        String statusMessage,
        List<ValidationError> errors,
        Map<String, String> dynamicTexts
) {
    public record FluidBarData(FluidStack fluid, int capacity) {
        public void writeToBuf(FriendlyByteBuf buf) {
            fluid.writeToPacket(buf);
            buf.writeVarInt(capacity);
        }

        public static FluidBarData readFromBuf(FriendlyByteBuf buf) {
            FluidStack stack = FluidStack.readFromPacket(buf);
            int cap = buf.readVarInt();
            return new FluidBarData(stack, cap);
        }
    }

    public void writeToBuf(FriendlyByteBuf buf) {
        buf.writeBlockPos(controllerPos);
        buf.writeVarInt(status.ordinal());
        buf.writeBoolean(working);
        buf.writeVarInt(progress);
        buf.writeVarInt(duration);
        buf.writeVarInt(parallel);
        buf.writeVarInt(redstoneMode);
        buf.writeVarLong(inputEnergy);
        buf.writeVarLong(maxInputEnergy);
        buf.writeVarLong(outputEnergy);
        buf.writeVarLong(maxOutputEnergy);

        buf.writeVarInt(inputFluids.size());
        for (FluidBarData f : inputFluids) {
            f.writeToBuf(buf);
        }
        buf.writeVarInt(outputFluids.size());
        for (FluidBarData f : outputFluids) {
            f.writeToBuf(buf);
        }

        buf.writeUtf(statusMessage == null ? "" : statusMessage);

        buf.writeVarInt(errors.size());
        for (ValidationError err : errors) {
            err.writeToBuf(buf);
        }

        buf.writeVarInt(dynamicTexts.size());
        for (Map.Entry<String, String> entry : dynamicTexts.entrySet()) {
            buf.writeUtf(entry.getKey());
            buf.writeUtf(entry.getValue() == null ? "" : entry.getValue());
        }
    }

    public static ControllerSyncState readFromBuf(FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        int statusIdx = buf.readVarInt();
        ValidationResult.Status[] statuses = ValidationResult.Status.values();
        ValidationResult.Status status = statuses[Math.floorMod(statusIdx, statuses.length)];
        boolean working = buf.readBoolean();
        int progress = buf.readVarInt();
        int duration = buf.readVarInt();
        int parallel = buf.readVarInt();
        int rsMode = buf.readVarInt();
        long inE = buf.readVarLong();
        long maxInE = buf.readVarLong();
        long outE = buf.readVarLong();
        long maxOutE = buf.readVarLong();

        int inFCount = buf.readVarInt();
        List<FluidBarData> inFluids = new ArrayList<>(inFCount);
        for (int i = 0; i < inFCount; i++) {
            inFluids.add(FluidBarData.readFromBuf(buf));
        }

        int outFCount = buf.readVarInt();
        List<FluidBarData> outFluids = new ArrayList<>(outFCount);
        for (int i = 0; i < outFCount; i++) {
            outFluids.add(FluidBarData.readFromBuf(buf));
        }

        String msg = buf.readUtf();

        int errCount = buf.readVarInt();
        List<ValidationError> errors = new ArrayList<>(errCount);
        for (int i = 0; i < errCount; i++) {
            errors.add(ValidationError.readFromBuf(buf));
        }

        int dynCount = buf.readVarInt();
        Map<String, String> dyn = new LinkedHashMap<>(dynCount);
        for (int i = 0; i < dynCount; i++) {
            dyn.put(buf.readUtf(), buf.readUtf());
        }

        return new ControllerSyncState(
                pos, status, working, progress, duration, parallel, rsMode,
                inE, maxInE, outE, maxOutE, inFluids, outFluids, msg, errors, dyn
        );
    }

    public static ControllerSyncState empty(BlockPos pos) {
        return new ControllerSyncState(
                pos,
                ValidationResult.Status.UNFORMED,
                false,
                0,
                0,
                1,
                0,
                0L,
                0L,
                0L,
                0L,
                new ArrayList<>(),
                new ArrayList<>(),
                "",
                List.of(),
                Map.of()
        );
    }
}
