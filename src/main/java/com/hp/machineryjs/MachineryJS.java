package com.hp.machineryjs;

import com.hp.machineryjs.block.ControllerBlock;
import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.blueprint.MultiblockSpatialIndex;
import com.hp.machineryjs.network.MachineryNetwork;
import com.hp.machineryjs.port.MachineryBlockRegistry;
import com.hp.machineryjs.port.PortRole;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

/**
 * MachineryJS 主入口：面向 Minecraft 1.21.1 NeoForge 与 KubeJS 7 的现代多方块机器框架。
 */
@Mod(MachineryJS.MOD_ID)
public class MachineryJS {
    public static final String MOD_ID = "machineryjs";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MachineryJS(IEventBus modEventBus, ModContainer modContainer) {
        MachineryRegistries.register(modEventBus);

        // Mod 总线事件：动态将 KJS 注册的控制器/仓室绑定至对应 BlockEntityType、注册 Capabilities 与网络包
        modEventBus.addListener(this::onAddBlockEntityBlocks);
        modEventBus.addListener(this::onRegisterCapabilities);
        modEventBus.addListener(MachineryNetwork::registerPayloads);

        // 游戏总线事件：空间索引方块/邻接/区块监听、数据包同步、指令注册与世界清理
        IEventBus gameBus = NeoForge.EVENT_BUS;
        gameBus.addListener(this::onBlockPlace);
        gameBus.addListener(this::onBlockBreak);
        gameBus.addListener(this::onNeighborNotify);
        gameBus.addListener(this::onRightClickBlock);
        gameBus.addListener(this::onChunkLoad);
        gameBus.addListener(this::onChunkUnload);
        gameBus.addListener(this::onLevelUnload);
        gameBus.addListener(this::onServerStopped);
        gameBus.addListener(this::onDatapackSync);
        gameBus.addListener(this::onRegisterCommands);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }

    private void onAddBlockEntityBlocks(BlockEntityTypeAddBlocksEvent event) {
        Block[] controllers = MachineryBlockRegistry.getControllerBlockArray();
        if (controllers.length > 0) {
            event.modify(MachineryRegistries.CONTROLLER_BE.get(), controllers);
        }
        for (PortRole role : PortRole.values()) {
            Block[] ports = MachineryBlockRegistry.getPortBlockArray(role);
            if (ports.length > 0) {
                event.modify(MachineryRegistries.portEntityType(role), ports);
            }
        }
    }

    private void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, MachineryRegistries.ITEM_INPUT_PORT_BE.get(), (be, side) -> be.getExternalHandler());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, MachineryRegistries.ITEM_OUTPUT_PORT_BE.get(), (be, side) -> be.getExternalHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, MachineryRegistries.FLUID_INPUT_PORT_BE.get(), (be, side) -> be.getExternalHandler());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, MachineryRegistries.FLUID_OUTPUT_PORT_BE.get(), (be, side) -> be.getExternalHandler());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, MachineryRegistries.ENERGY_INPUT_PORT_BE.get(), (be, side) -> be.getExternalStorage());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, MachineryRegistries.ENERGY_OUTPUT_PORT_BE.get(), (be, side) -> be.getExternalStorage());
    }

    private void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide) {
            MultiblockSpatialIndex.onBlockChanged(level, event.getPos());
        }
    }

    private void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide) {
            MultiblockSpatialIndex.onBlockChanged(level, event.getPos());
        }
    }

    private void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide) {
            MultiblockSpatialIndex.onBlockChanged(level, event.getPos());
        }
    }

    private void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player player = event.getEntity();
        if (!player.isSecondaryUseActive() || !(event.getItemStack().getItem() instanceof BlockItem)) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ControllerBlock)) {
            return;
        }
        // 已成型控制器保留原版潜行贴方块体验；未成型时绕过原版潜行跳过 useItemOn 逻辑，进入背包辅助搭建
        if (state.hasProperty(ControllerBlock.FORMED) && state.getValue(ControllerBlock.FORMED)) {
            return;
        }
        if (!level.isClientSide
                && level.getBlockEntity(pos) instanceof ControllerBlockEntity controller
                && controller.isFormed()) {
            return;
        }
        event.setUseBlock(TriState.TRUE);
    }

    private void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide) {
            MultiblockSpatialIndex.onChunkStateChanged(level, event.getChunk().getPos());
        }
    }

    private void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide) {
            MultiblockSpatialIndex.onChunkUnloaded(level, event.getChunk().getPos());
        }
    }

    private void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide) {
            MultiblockSpatialIndex.clearDimension(level.dimension());
        }
    }

    private void onServerStopped(ServerStoppedEvent event) {
        MultiblockSpatialIndex.clearAll();
    }

    private void onDatapackSync(OnDatapackSyncEvent event) {
        ServerPlayer player = event.getPlayer();
        if (player != null) {
            MachineryNetwork.syncMultiblocksToPlayer(player);
        } else {
            for (ServerPlayer sp : event.getRelevantPlayers().toList()) {
                MachineryNetwork.syncMultiblocksToPlayer(sp);
            }
        }
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        MachineryCommands.register(event.getDispatcher());
    }
}
