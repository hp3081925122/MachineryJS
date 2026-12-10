package com.hp.machineryjs.network;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.block.FluidPortBlockEntity;
import com.hp.machineryjs.block.PortBlockEntity;
import com.hp.machineryjs.blueprint.ClientMultiblockSnapshot;
import com.hp.machineryjs.blueprint.MultiblockAssistBuilder;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.client.HologramManager;
import com.hp.machineryjs.ui.ControllerMenu;
import com.hp.machineryjs.ui.ControllerSyncState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.List;

/**
 * MachineryJS 网络通信协议（NeoForge 1.21.1 CustomPacketPayload）：
 * 负责多方块快照热同步、控制器遥测状态推送、全息投影切换与界面按钮动作回传。
 */
public final class MachineryNetwork {
    private MachineryNetwork() {
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(
                S2CSyncMultiblocksPayload.TYPE,
                S2CSyncMultiblocksPayload.STREAM_CODEC,
                MachineryNetwork::handleSyncMultiblocks
        );
        registrar.playToClient(
                S2CControllerStatePayload.TYPE,
                S2CControllerStatePayload.STREAM_CODEC,
                MachineryNetwork::handleControllerState
        );
        registrar.playToClient(
                S2CToggleHologramPayload.TYPE,
                S2CToggleHologramPayload.STREAM_CODEC,
                MachineryNetwork::handleToggleHologram
        );
        registrar.playToServer(
                C2SControllerActionPayload.TYPE,
                C2SControllerActionPayload.STREAM_CODEC,
                MachineryNetwork::handleControllerAction
        );
        registrar.playToServer(
                C2SPortActionPayload.TYPE,
                C2SPortActionPayload.STREAM_CODEC,
                MachineryNetwork::handlePortAction
        );
    }

    public static void syncMultiblocksToPlayer(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new S2CSyncMultiblocksPayload(MultiblockRegistry.buildClientSnapshots()));
    }

    public static void syncMultiblocksToAll(MinecraftServer server) {
        List<ClientMultiblockSnapshot> snapshots = MultiblockRegistry.buildClientSnapshots();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player, new S2CSyncMultiblocksPayload(snapshots));
        }
    }

    public static void sendControllerState(ServerPlayer player, ControllerSyncState state) {
        PacketDistributor.sendToPlayer(player, new S2CControllerStatePayload(state));
    }

    public static void sendToggleHologram(ServerPlayer player, BlockPos pos, ResourceLocation machineId, Direction facing) {
        PacketDistributor.sendToPlayer(player, new S2CToggleHologramPayload(pos, machineId, facing));
    }

    public static void sendControllerAction(BlockPos pos, int actionCode, String extraId) {
        PacketDistributor.sendToServer(new C2SControllerActionPayload(pos, actionCode, extraId == null ? "" : extraId));
    }

    public static void sendPortAction(BlockPos pos, int actionCode, int param) {
        PacketDistributor.sendToServer(new C2SPortActionPayload(pos, actionCode, param));
    }

    private static void handleSyncMultiblocks(S2CSyncMultiblocksPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> MultiblockRegistry.replaceClientSnapshots(payload.snapshots()));
    }

    private static void handleControllerState(S2CControllerStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player != null && player.containerMenu instanceof ControllerMenu menu
                    && menu.getControllerPos().equals(payload.state().controllerPos())) {
                menu.applyClientSyncState(payload.state());
            }
        });
    }

    private static void handleToggleHologram(S2CToggleHologramPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> HologramManager.toggle(payload.pos(), payload.machineId(), payload.facing()));
    }

    private static void handleControllerAction(C2SControllerActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (player.distanceToSqr(payload.pos().getCenter()) > 100.0) {
                return;
            }
            if (!(player.level().getBlockEntity(payload.pos()) instanceof ControllerBlockEntity controller)) {
                return;
            }
            switch (payload.actionCode()) {
                case C2SControllerActionPayload.ACTION_CYCLE_REDSTONE -> {
                    controller.cycleRedstoneMode();
                    controller.sendStateToPlayer(player);
                }
                case C2SControllerActionPayload.ACTION_FORCE_CHECK -> {
                    controller.forceValidateNow();
                    controller.sendStateToPlayer(player);
                }
                case C2SControllerActionPayload.ACTION_CUSTOM_BUTTON -> {
                    controller.handleCustomButtonClick(payload.extraId());
                    controller.sendStateToPlayer(player);
                }
                case C2SControllerActionPayload.ACTION_ASSIST_BUILD -> {
                    MultiblockAssistBuilder.assistBuild(player.serverLevel(), player, controller);
                    controller.sendStateToPlayer(player);
                }
                default -> {
                }
            }
        });
    }

    private static void handlePortAction(C2SPortActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (player.distanceToSqr(payload.pos().getCenter()) > 100.0) {
                return;
            }
            if (!(player.level().getBlockEntity(payload.pos()) instanceof PortBlockEntity port)) {
                return;
            }
            switch (payload.actionCode()) {
                case C2SPortActionPayload.ACTION_TOGGLE_AUTO -> port.setAutoTransferEnabled(!port.isAutoTransferEnabled());
                case C2SPortActionPayload.ACTION_CLEAR_TANK -> {
                    if (port instanceof FluidPortBlockEntity fluidPort) {
                        fluidPort.clearTank(payload.param());
                    }
                }
                default -> {
                }
            }
        });
    }

    public record S2CSyncMultiblocksPayload(List<ClientMultiblockSnapshot> snapshots) implements CustomPacketPayload {
        public static final Type<S2CSyncMultiblocksPayload> TYPE = new Type<>(MachineryJS.id("sync_multiblocks"));
        public static final StreamCodec<RegistryFriendlyByteBuf, S2CSyncMultiblocksPayload> STREAM_CODEC =
                ClientMultiblockSnapshot.STREAM_CODEC.apply(ByteBufCodecs.list())
                        .map(S2CSyncMultiblocksPayload::new, S2CSyncMultiblocksPayload::snapshots);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record S2CControllerStatePayload(ControllerSyncState state) implements CustomPacketPayload {
        public static final Type<S2CControllerStatePayload> TYPE = new Type<>(MachineryJS.id("controller_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, S2CControllerStatePayload> STREAM_CODEC =
                ControllerSyncState.STREAM_CODEC.map(S2CControllerStatePayload::new, S2CControllerStatePayload::state);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record S2CToggleHologramPayload(BlockPos pos, ResourceLocation machineId, Direction facing) implements CustomPacketPayload {
        public static final Type<S2CToggleHologramPayload> TYPE = new Type<>(MachineryJS.id("toggle_hologram"));
        public static final StreamCodec<RegistryFriendlyByteBuf, S2CToggleHologramPayload> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, S2CToggleHologramPayload::pos,
                ResourceLocation.STREAM_CODEC, S2CToggleHologramPayload::machineId,
                Direction.STREAM_CODEC, S2CToggleHologramPayload::facing,
                S2CToggleHologramPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record C2SControllerActionPayload(BlockPos pos, int actionCode, String extraId) implements CustomPacketPayload {
        public static final int ACTION_CYCLE_REDSTONE = 1;
        public static final int ACTION_FORCE_CHECK = 2;
        public static final int ACTION_CUSTOM_BUTTON = 3;
        public static final int ACTION_ASSIST_BUILD = 4;

        public static final Type<C2SControllerActionPayload> TYPE = new Type<>(MachineryJS.id("controller_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, C2SControllerActionPayload> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, C2SControllerActionPayload::pos,
                ByteBufCodecs.VAR_INT, C2SControllerActionPayload::actionCode,
                ByteBufCodecs.STRING_UTF8, C2SControllerActionPayload::extraId,
                C2SControllerActionPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record C2SPortActionPayload(BlockPos pos, int actionCode, int param) implements CustomPacketPayload {
        public static final int ACTION_TOGGLE_AUTO = 1;
        public static final int ACTION_CLEAR_TANK = 2;

        public static final Type<C2SPortActionPayload> TYPE = new Type<>(MachineryJS.id("port_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, C2SPortActionPayload> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, C2SPortActionPayload::pos,
                ByteBufCodecs.VAR_INT, C2SPortActionPayload::actionCode,
                ByteBufCodecs.VAR_INT, C2SPortActionPayload::param,
                C2SPortActionPayload::new
        );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
