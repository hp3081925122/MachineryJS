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
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * MachineryJS 网络通信协议（Forge 1.20.1 SimpleChannel）：
 * 负责多方块快照热同步、控制器遥测状态推送、全息投影切换与界面按钮动作回传。
 */
public final class MachineryNetwork {
    private static final String PROTOCOL_VERSION = "1";
    private static SimpleChannel CHANNEL;

    private MachineryNetwork() {
    }

    public static void register() {
        CHANNEL = NetworkRegistry.newSimpleChannel(
                MachineryJS.id("main"),
                () -> PROTOCOL_VERSION,
                PROTOCOL_VERSION::equals,
                PROTOCOL_VERSION::equals
        );
        int id = 0;
        CHANNEL.registerMessage(
                id++,
                S2CSyncMultiblocksPayload.class,
                S2CSyncMultiblocksPayload::encode,
                S2CSyncMultiblocksPayload::decode,
                MachineryNetwork::handleSyncMultiblocks,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                id++,
                S2CControllerStatePayload.class,
                S2CControllerStatePayload::encode,
                S2CControllerStatePayload::decode,
                MachineryNetwork::handleControllerState,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                id++,
                S2CToggleHologramPayload.class,
                S2CToggleHologramPayload::encode,
                S2CToggleHologramPayload::decode,
                MachineryNetwork::handleToggleHologram,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                id++,
                C2SControllerActionPayload.class,
                C2SControllerActionPayload::encode,
                C2SControllerActionPayload::decode,
                MachineryNetwork::handleControllerAction,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                id++,
                C2SPortActionPayload.class,
                C2SPortActionPayload::encode,
                C2SPortActionPayload::decode,
                MachineryNetwork::handlePortAction,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
    }

    public static void syncMultiblocksToPlayer(ServerPlayer player) {
        if (CHANNEL != null) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new S2CSyncMultiblocksPayload(MultiblockRegistry.buildClientSnapshots()));
        }
    }

    public static void syncMultiblocksToAll(MinecraftServer server) {
        if (CHANNEL == null) {
            return;
        }
        List<ClientMultiblockSnapshot> snapshots = MultiblockRegistry.buildClientSnapshots();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2CSyncMultiblocksPayload(snapshots));
        }
    }

    public static void sendControllerState(ServerPlayer player, ControllerSyncState state) {
        if (CHANNEL != null) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2CControllerStatePayload(state));
        }
    }

    public static void sendToggleHologram(ServerPlayer player, BlockPos pos, ResourceLocation machineId, Direction facing) {
        if (CHANNEL != null) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new S2CToggleHologramPayload(pos, machineId, facing));
        }
    }

    public static void sendControllerAction(BlockPos pos, int actionCode, String extraId) {
        if (CHANNEL != null) {
            CHANNEL.sendToServer(new C2SControllerActionPayload(pos, actionCode, extraId == null ? "" : extraId));
        }
    }

    public static void sendPortAction(BlockPos pos, int actionCode, int param) {
        if (CHANNEL != null) {
            CHANNEL.sendToServer(new C2SPortActionPayload(pos, actionCode, param));
        }
    }

    private static void handleSyncMultiblocks(S2CSyncMultiblocksPayload payload, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> MultiblockRegistry.replaceClientSnapshots(payload.snapshots()));
        ctx.setPacketHandled(true);
    }

    private static void handleControllerState(S2CControllerStatePayload payload, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandlers.applyControllerState(payload.state())));
        ctx.setPacketHandled(true);
    }

    private static void handleToggleHologram(S2CToggleHologramPayload payload, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHandlers.toggleHologram(payload.pos(), payload.machineId(), payload.facing())));
        ctx.setPacketHandled(true);
    }

    private static void handleControllerAction(C2SControllerActionPayload payload, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) {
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
        ctx.setPacketHandled(true);
    }

    private static void handlePortAction(C2SPortActionPayload payload, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer player = ctx.getSender();
            if (player == null) {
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
        ctx.setPacketHandled(true);
    }

    /**
     * 严格隔离的客户端收包处理内部类，避免专用服务端加载 Minecraft 客户端类。
     */
    private static final class ClientHandlers {
        private static void applyControllerState(ControllerSyncState state) {
            Player player = Minecraft.getInstance().player;
            if (player != null && player.containerMenu instanceof ControllerMenu menu
                    && menu.getControllerPos().equals(state.controllerPos())) {
                menu.applyClientSyncState(state);
            }
        }

        private static void toggleHologram(BlockPos pos, ResourceLocation machineId, Direction facing) {
            HologramManager.toggle(pos, machineId, facing);
        }
    }

    public record S2CSyncMultiblocksPayload(List<ClientMultiblockSnapshot> snapshots) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(snapshots.size());
            for (ClientMultiblockSnapshot snap : snapshots) {
                snap.writeToBuf(buf);
            }
        }

        public static S2CSyncMultiblocksPayload decode(FriendlyByteBuf buf) {
            int count = buf.readVarInt();
            List<ClientMultiblockSnapshot> list = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                list.add(ClientMultiblockSnapshot.readFromBuf(buf));
            }
            return new S2CSyncMultiblocksPayload(List.copyOf(list));
        }
    }

    public record S2CControllerStatePayload(ControllerSyncState state) {
        public void encode(FriendlyByteBuf buf) {
            state.writeToBuf(buf);
        }

        public static S2CControllerStatePayload decode(FriendlyByteBuf buf) {
            return new S2CControllerStatePayload(ControllerSyncState.readFromBuf(buf));
        }
    }

    public record S2CToggleHologramPayload(BlockPos pos, ResourceLocation machineId, Direction facing) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeResourceLocation(machineId);
            buf.writeVarInt(facing.get3DDataValue());
        }

        public static S2CToggleHologramPayload decode(FriendlyByteBuf buf) {
            BlockPos pos = buf.readBlockPos();
            ResourceLocation id = buf.readResourceLocation();
            Direction facing = Direction.from3DDataValue(buf.readVarInt());
            return new S2CToggleHologramPayload(pos, id, facing);
        }
    }

    public record C2SControllerActionPayload(BlockPos pos, int actionCode, String extraId) {
        public static final int ACTION_CYCLE_REDSTONE = 1;
        public static final int ACTION_FORCE_CHECK = 2;
        public static final int ACTION_CUSTOM_BUTTON = 3;
        public static final int ACTION_ASSIST_BUILD = 4;

        public void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeVarInt(actionCode);
            buf.writeUtf(extraId == null ? "" : extraId);
        }

        public static C2SControllerActionPayload decode(FriendlyByteBuf buf) {
            BlockPos pos = buf.readBlockPos();
            int action = buf.readVarInt();
            String extra = buf.readUtf();
            return new C2SControllerActionPayload(pos, action, extra);
        }
    }

    public record C2SPortActionPayload(BlockPos pos, int actionCode, int param) {
        public static final int ACTION_TOGGLE_AUTO = 1;
        public static final int ACTION_CLEAR_TANK = 2;

        public void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeVarInt(actionCode);
            buf.writeVarInt(param);
        }

        public static C2SPortActionPayload decode(FriendlyByteBuf buf) {
            BlockPos pos = buf.readBlockPos();
            int action = buf.readVarInt();
            int param = buf.readVarInt();
            return new C2SPortActionPayload(pos, action, param);
        }
    }
}
