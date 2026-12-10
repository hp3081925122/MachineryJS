package com.hp.machineryjs.kubejs;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.blueprint.MultiblockDefinition;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.blueprint.MultiblockSpatialIndex;
import com.hp.machineryjs.kubejs.builder.ControllerBlockBuilder;
import com.hp.machineryjs.kubejs.builder.PortBlockBuilder;
import com.hp.machineryjs.kubejs.event.MultiblockRegisterEventJS;
import com.hp.machineryjs.kubejs.recipe.MachineryKubeRecipe;
import com.hp.machineryjs.kubejs.recipe.MachineryRecipeComponents;
import com.hp.machineryjs.kubejs.recipe.MachineryRecipeSchema;
import com.hp.machineryjs.network.MachineryNetwork;
import com.hp.machineryjs.port.PortRole;
import dev.latvian.mods.kubejs.event.EventGroupRegistry;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponentTypeRegistry;
import dev.latvian.mods.kubejs.recipe.schema.RecipeFactoryRegistry;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchemaRegistry;
import dev.latvian.mods.kubejs.registry.BuilderTypeRegistry;
import dev.latvian.mods.kubejs.script.ScriptManager;
import dev.latvian.mods.kubejs.script.ScriptType;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.List;

/**
 * MachineryJS 的 KubeJS 7 核心插件入口：
 * 注册 7 类控制器/仓室方块构建器、多方块事件组、加工配方 Schema 与服务端热重载管线。
 */
public class MachineryJSPlugin implements KubeJSPlugin {
    @Override
    public void registerEvents(EventGroupRegistry registry) {
        registry.register(MachineryEvents.GROUP);
    }

    @Override
    public void registerBuilderTypes(BuilderTypeRegistry registry) {
        registry.of(Registries.BLOCK, callback -> {
            callback.add(MachineryJS.id("controller"), ControllerBlockBuilder.class, ControllerBlockBuilder::new);
            callback.add(MachineryJS.id("item_input_port"), PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.ITEM_INPUT));
            callback.add(MachineryJS.id("item_output_port"), PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.ITEM_OUTPUT));
            callback.add(MachineryJS.id("fluid_input_port"), PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.FLUID_INPUT));
            callback.add(MachineryJS.id("fluid_output_port"), PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.FLUID_OUTPUT));
            callback.add(MachineryJS.id("energy_input_port"), PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.ENERGY_INPUT));
            callback.add(MachineryJS.id("energy_output_port"), PortBlockBuilder.class, id -> new PortBlockBuilder(id, PortRole.ENERGY_OUTPUT));
        });
    }

    @Override
    public void registerRecipeComponents(RecipeComponentTypeRegistry registry) {
        registry.register(MachineryRecipeComponents.SIZED_ITEM_INPUT);
        registry.register(MachineryRecipeComponents.SIZED_FLUID_INPUT);
        registry.register(MachineryRecipeComponents.CHANCE_ITEM_OUTPUT);
        registry.register(MachineryRecipeComponents.CHANCE_FLUID_OUTPUT);
        registry.register(MachineryRecipeComponents.CONTROLLER_SLOT_REQ);
        registry.register(MachineryRecipeComponents.CUSTOM_DATA);
    }

    @Override
    public void registerRecipeFactories(RecipeFactoryRegistry registry) {
        registry.register(MachineryKubeRecipe.FACTORY);
    }

    @Override
    public void registerRecipeSchemas(RecipeSchemaRegistry registry) {
        registry.register(MachineryJS.id("process"), MachineryRecipeSchema.SCHEMA);
    }

    @Override
    public void afterScriptsLoaded(ScriptManager manager) {
        if (manager.scriptType == ScriptType.SERVER) {
            reloadMultiblockDefinitions();
        }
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
