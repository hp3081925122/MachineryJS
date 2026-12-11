package com.hp.machineryjs;

import com.hp.machineryjs.block.ControllerBlock;
import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.blueprint.MultiblockSpatialIndex;
import com.hp.machineryjs.network.MachineryNetwork;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/**
 * MachineryJS 主入口：面向 Minecraft 1.20.1 Forge 与 KubeJS 6 的现代多方块机器框架。
 */
@Mod(MachineryJS.MOD_ID)
public class MachineryJS {
    public static final String MOD_ID = "machineryjs";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MachineryJS() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        MachineryRegistries.register(modEventBus);
        modEventBus.addListener(this::onCommonSetup);

        // 游戏总线事件：空间索引方块/邻接/区块监听、潜行辅助搭建拦截、数据包同步、指令注册与世界清理
        IEventBus gameBus = MinecraftForge.EVENT_BUS;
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
        return new ResourceLocation(MOD_ID, path);
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            MachineryNetwork.register();
            MachineryRegistries.syncRegisteredBlocks();
        });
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
        // 已成型控制器保留原版潜行贴方块体验；未成型时绕过原版潜行跳过 use 逻辑，进入背包辅助搭建
        if (state.hasProperty(ControllerBlock.FORMED) && state.getValue(ControllerBlock.FORMED)) {
            return;
        }
        if (!level.isClientSide
                && level.getBlockEntity(pos) instanceof ControllerBlockEntity controller
                && controller.isFormed()) {
            return;
        }
        event.setUseBlock(Event.Result.ALLOW);
        event.setUseItem(Event.Result.DENY);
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
            for (ServerPlayer sp : event.getPlayerList().getPlayers()) {
                MachineryNetwork.syncMultiblocksToPlayer(sp);
            }
        }
    }

    private void onRegisterCommands(RegisterCommandsEvent event) {
        MachineryCommands.register(event.getDispatcher());
    }
}
