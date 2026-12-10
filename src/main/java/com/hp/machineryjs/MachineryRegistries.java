package com.hp.machineryjs;

import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.block.EnergyPortBlockEntity;
import com.hp.machineryjs.block.FluidPortBlockEntity;
import com.hp.machineryjs.block.FormedProxyBlock;
import com.hp.machineryjs.block.FormedProxyBlockEntity;
import com.hp.machineryjs.block.ItemPortBlockEntity;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.recipe.MultiblockRecipe;
import com.hp.machineryjs.recipe.MultiblockRecipeSerializer;
import com.hp.machineryjs.ui.ControllerMenu;
import com.hp.machineryjs.ui.PortMenus;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/**
 * MachineryJS 原生注册表项：方块实体类型（空初始方块集，由 BlockEntityTypeAddBlocksEvent 绑定 KJS 方块）、菜单与配方类型。
 */
public final class MachineryRegistries {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(Registries.BLOCK, MachineryJS.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MachineryJS.MOD_ID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, MachineryJS.MOD_ID);
    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, MachineryJS.MOD_ID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, MachineryJS.MOD_ID);

    // 成型整体模型专用不可见代理占位方块（无物品形式，仅由控制器成型自动放置与拆解还原）
    public static final DeferredHolder<Block, FormedProxyBlock> FORMED_PROXY_BLOCK =
            BLOCKS.register("formed_proxy", FormedProxyBlock::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FormedProxyBlockEntity>> FORMED_PROXY_BE =
            BLOCK_ENTITIES.register("formed_proxy", () -> new BlockEntityType<>(FormedProxyBlockEntity::new, Set.of(FORMED_PROXY_BLOCK.get()), null));

    // 方块实体类型（有效方块集合在 BlockEntityTypeAddBlocksEvent 中注入全部 KJS 注册方块）
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ControllerBlockEntity>> CONTROLLER_BE =
            BLOCK_ENTITIES.register("controller", () -> new BlockEntityType<>(ControllerBlockEntity::new, Set.of(), null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ItemPortBlockEntity>> ITEM_INPUT_PORT_BE =
            BLOCK_ENTITIES.register("item_input_port", () -> new BlockEntityType<>(ItemPortBlockEntity::new, Set.of(), null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ItemPortBlockEntity>> ITEM_OUTPUT_PORT_BE =
            BLOCK_ENTITIES.register("item_output_port", () -> new BlockEntityType<>(ItemPortBlockEntity::new, Set.of(), null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidPortBlockEntity>> FLUID_INPUT_PORT_BE =
            BLOCK_ENTITIES.register("fluid_input_port", () -> new BlockEntityType<>(FluidPortBlockEntity::new, Set.of(), null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluidPortBlockEntity>> FLUID_OUTPUT_PORT_BE =
            BLOCK_ENTITIES.register("fluid_output_port", () -> new BlockEntityType<>(FluidPortBlockEntity::new, Set.of(), null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EnergyPortBlockEntity>> ENERGY_INPUT_PORT_BE =
            BLOCK_ENTITIES.register("energy_input_port", () -> new BlockEntityType<>(EnergyPortBlockEntity::new, Set.of(), null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EnergyPortBlockEntity>> ENERGY_OUTPUT_PORT_BE =
            BLOCK_ENTITIES.register("energy_output_port", () -> new BlockEntityType<>(EnergyPortBlockEntity::new, Set.of(), null));

    // 菜单类型
    public static final DeferredHolder<MenuType<?>, MenuType<ControllerMenu>> CONTROLLER_MENU =
            MENUS.register("controller", () -> IMenuTypeExtension.create(ControllerMenu::fromNetwork));
    public static final DeferredHolder<MenuType<?>, MenuType<PortMenus.ItemPortMenu>> ITEM_PORT_MENU =
            MENUS.register("item_port", () -> IMenuTypeExtension.create(PortMenus.ItemPortMenu::fromNetwork));
    public static final DeferredHolder<MenuType<?>, MenuType<PortMenus.FluidPortMenu>> FLUID_PORT_MENU =
            MENUS.register("fluid_port", () -> IMenuTypeExtension.create(PortMenus.FluidPortMenu::fromNetwork));
    public static final DeferredHolder<MenuType<?>, MenuType<PortMenus.EnergyPortMenu>> ENERGY_PORT_MENU =
            MENUS.register("energy_port", () -> IMenuTypeExtension.create(PortMenus.EnergyPortMenu::fromNetwork));

    // 多方块加工配方类型与序列化器
    public static final DeferredHolder<RecipeType<?>, RecipeType<MultiblockRecipe>> MULTIBLOCK_RECIPE_TYPE =
            RECIPE_TYPES.register("process", () -> new RecipeType<>() {
                @Override
                public String toString() {
                    return MachineryJS.MOD_ID + ":process";
                }
            });

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<MultiblockRecipe>> MULTIBLOCK_RECIPE_SERIALIZER =
            RECIPE_SERIALIZERS.register("process", MultiblockRecipeSerializer::new);

    private MachineryRegistries() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        RECIPE_TYPES.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
    }

    public static BlockEntityType<?> portEntityType(PortRole role) {
        return switch (role) {
            case ITEM_INPUT -> ITEM_INPUT_PORT_BE.get();
            case ITEM_OUTPUT -> ITEM_OUTPUT_PORT_BE.get();
            case FLUID_INPUT -> FLUID_INPUT_PORT_BE.get();
            case FLUID_OUTPUT -> FLUID_OUTPUT_PORT_BE.get();
            case ENERGY_INPUT -> ENERGY_INPUT_PORT_BE.get();
            case ENERGY_OUTPUT -> ENERGY_OUTPUT_PORT_BE.get();
        };
    }
}
