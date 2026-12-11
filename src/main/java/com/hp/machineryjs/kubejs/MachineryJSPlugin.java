package com.hp.machineryjs.kubejs;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.blueprint.MultiblockDefinition;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.blueprint.MultiblockSpatialIndex;
import com.hp.machineryjs.kubejs.builder.ControllerBlockBuilder;
import com.hp.machineryjs.kubejs.builder.PortBlockBuilder;
import com.hp.machineryjs.kubejs.event.MultiblockRegisterEventJS;
import com.hp.machineryjs.kubejs.recipe.MachineryRecipeSchema;
import com.hp.machineryjs.network.MachineryNetwork;
import com.hp.machineryjs.port.PortRole;
import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.generator.DataJsonGenerator;
import dev.latvian.mods.kubejs.recipe.schema.RegisterRecipeSchemasEvent;
import dev.latvian.mods.kubejs.registry.RegistryInfo;
import dev.latvian.mods.kubejs.script.ScriptType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.List;

/**
 * MachineryJS 的 KubeJS 6 核心插件入口（1.20.1 Forge）：
 * 注册 7 类控制器/仓室方块构建器、多方块事件组、加工配方 Schema 与服务端热重载管线。
 */
public class MachineryJSPlugin extends KubeJSPlugin {
    @Override
    public void init() {
        RegistryInfo.BLOCK.addType("machineryjs:controller", ControllerBlockBuilder.class, ControllerBlockBuilder::new);
        RegistryInfo.BLOCK.addType("machineryjs:item_input_port", PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.ITEM_INPUT));
        RegistryInfo.BLOCK.addType("machineryjs:item_output_port", PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.ITEM_OUTPUT));
        RegistryInfo.BLOCK.addType("machineryjs:fluid_input_port", PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.FLUID_INPUT));
        RegistryInfo.BLOCK.addType("machineryjs:fluid_output_port", PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.FLUID_OUTPUT));
        RegistryInfo.BLOCK.addType("machineryjs:energy_input_port", PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.ENERGY_INPUT));
        RegistryInfo.BLOCK.addType("machineryjs:energy_output_port", PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.ENERGY_OUTPUT));
    }

    @Override
    public void registerEvents() {
        MachineryEvents.GROUP.register();
    }

    @Override
    public void registerRecipeSchemas(RegisterRecipeSchemasEvent event) {
        event.namespace(MachineryJS.MOD_ID).register("process", MachineryRecipeSchema.SCHEMA);
    }

    @Override
    public void onServerReload() {
        reloadMultiblockDefinitions();
    }

    @Override
    public void generateDataJsons(DataJsonGenerator generator) {
        // 首次进入存档与 /reload 均会执行 generateDataJsons，确保服务端多方块蓝图定义始终最新
        reloadMultiblockDefinitions();
    }

    /**
     * 执行 MachineryEvents.multiblock 脚本收集，原子替换定义表并同步给所有在线客户端与已加载控制器。
     */
    public static void reloadMultiblockDefinitions() {
        MultiblockRegisterEventJS event = new MultiblockRegisterEventJS();
        if (MachineryEvents.MULTIBLOCK.hasListeners()) {
            try {
                MachineryEvents.MULTIBLOCK.post(ScriptType.SERVER, event);
                List<MultiblockDefinition> defs = event.buildAll();
                MultiblockRegistry.replaceServerDefinitions(defs);
                MachineryJS.LOGGER.info("[MachineryJS] Loaded {} multiblock definition(s)", defs.size());
            } catch (Throwable ex) {
                MachineryJS.LOGGER.error("[MachineryJS] Error loading multiblock definitions, keeping previous definitions", ex);
            }
        } else {
            MultiblockRegistry.clearServerDefinitions();
        }

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            for (ServerLevel level : server.getAllLevels()) {
                MultiblockSpatialIndex.markAllDirtyOnReload(level);
            }
            MachineryNetwork.syncMultiblocksToAll(server);
        }
    }
}
