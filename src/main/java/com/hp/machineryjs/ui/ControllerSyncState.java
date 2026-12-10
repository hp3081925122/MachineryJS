package com.hp.machineryjs.ui;

import com.hp.machineryjs.blueprint.ValidationError;
import com.hp.machineryjs.blueprint.ValidationResult;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.fluids.FluidStack;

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
        public static final StreamCodec<RegistryFriendlyByteBuf, FluidBarData> STREAM_CODEC = StreamCodec.composite(
                FluidStack.OPTIONAL_STREAM_CODEC, FluidBarData::fluid,
                ByteBufCodecs.VAR_INT, FluidBarData::capacity,
                FluidBarData::new
        );
    }

    public static final StreamCodec<ByteBuf, ValidationResult.Status> STATUS_CODEC =
            ByteBufCodecs.idMapper(
                    i -> ValidationResult.Status.values()[Math.floorMod(i, ValidationResult.Status.values().length)],
                    Enum::ordinal
            );

    public static final StreamCodec<RegistryFriendlyByteBuf, ControllerSyncState> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public ControllerSyncState decode(RegistryFriendlyByteBuf buf) {
            BlockPos pos = buf.readBlockPos();
            ValidationResult.Status status = STATUS_CODEC.decode(buf);
            boolean working = buf.readBoolean();
            int progress = buf.readVarInt();
            int duration = buf.readVarInt();
            int parallel = buf.readVarInt();
            int rsMode = buf.readVarInt();
            long inE = buf.readVarLong();
            long maxInE = buf.readVarLong();
            long outE = buf.readVarLong();
            long maxOutE = buf.readVarLong();
            List<FluidBarData> inFluids = FluidBarData.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            List<FluidBarData> outFluids = FluidBarData.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            String msg = buf.readUtf();
            List<ValidationError> errors = ValidationError.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            int dynCount = buf.readVarInt();
            Map<String, String> dyn = new LinkedHashMap<>(dynCount);
            for (int i = 0; i < dynCount; i++) {
                dyn.put(buf.readUtf(), buf.readUtf());
            }
            return new ControllerSyncState(pos, status, working, progress, duration, parallel, rsMode,
                    inE, maxInE, outE, maxOutE, inFluids, outFluids, msg, errors, dyn);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, ControllerSyncState s) {
            buf.writeBlockPos(s.controllerPos());
            STATUS_CODEC.encode(buf, s.status());
            buf.writeBoolean(s.working());
            buf.writeVarInt(s.progress());
            buf.writeVarInt(s.duration());
            buf.writeVarInt(s.parallel());
            buf.writeVarInt(s.redstoneMode());
            buf.writeVarLong(s.inputEnergy());
            buf.writeVarLong(s.maxInputEnergy());
            buf.writeVarLong(s.outputEnergy());
            buf.writeVarLong(s.maxOutputEnergy());
            FluidBarData.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, s.inputFluids());
            FluidBarData.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, s.outputFluids());
            buf.writeUtf(s.statusMessage() == null ? "" : s.statusMessage());
            ValidationError.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, s.errors());
            buf.writeVarInt(s.dynamicTexts().size());
            for (Map.Entry<String, String> entry : s.dynamicTexts().entrySet()) {
                buf.writeUtf(entry.getKey());
                buf.writeUtf(entry.getValue() == null ? "" : entry.getValue());
            }
        }
    };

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
