package com.hp.machineryjs;

import com.hp.machineryjs.block.ControllerBlock;
import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.block.EnergyPortBlockEntity;
import com.hp.machineryjs.block.FluidPortBlockEntity;
import com.hp.machineryjs.block.FormedProxyBlock;
import com.hp.machineryjs.block.FormedProxyBlockEntity;
import com.hp.machineryjs.block.ItemPortBlockEntity;
import com.hp.machineryjs.block.PortBlock;
import com.hp.machineryjs.port.MachineryBlockRegistry;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.recipe.MultiblockRecipe;
import com.hp.machineryjs.recipe.MultiblockRecipeSerializer;
import com.hp.machineryjs.ui.ControllerMenu;
import com.hp.machineryjs.ui.PortMenus;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MachineryJS 原生注册表项（1.20.1 Forge）：
 * 利用 BlockEntityType 直接持有外部 Set<Block> 引用的特性，在零 Mixin 下动态绑定全部由 KubeJS 注册的控制器与仓室方块。
 */
public final class MachineryRegistries {
    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MachineryJS.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MachineryJS.MOD_ID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, MachineryJS.MOD_ID);
    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, MachineryJS.MOD_ID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, MachineryJS.MOD_ID);

    // 动态有效方块集合：BlockEntityType 构造器直接持有引用，KJS 注册方块后立即加入即可生效
    private static final Set<Block> CONTROLLER_VALID_BLOCKS = ConcurrentHashMap.newKeySet();
    private static final Map<PortRole, Set<Block>> PORT_VALID_BLOCKS = new EnumMap<>(PortRole.class);

    static {
        for (PortRole role : PortRole.values()) {
            PORT_VALID_BLOCKS.put(role, ConcurrentHashMap.newKeySet());
        }
    }

    // 成型整体模型专用不可见代理占位方块（无物品形式，仅由控制器成型自动放置与拆解还原）
    public static final RegistryObject<FormedProxyBlock> FORMED_PROXY_BLOCK =
            BLOCKS.register("formed_proxy", FormedProxyBlock::new);

    public static final RegistryObject<BlockEntityType<FormedProxyBlockEntity>> FORMED_PROXY_BE =
            BLOCK_ENTITIES.register("formed_proxy", () -> new BlockEntityType<>(FormedProxyBlockEntity::new, Set.of(FORMED_PROXY_BLOCK.get()), null));

    // 控制器与 6 类仓室方块实体类型
    public static final RegistryObject<BlockEntityType<ControllerBlockEntity>> CONTROLLER_BE =
            BLOCK_ENTITIES.register("controller", () -> new BlockEntityType<>(ControllerBlockEntity::new, CONTROLLER_VALID_BLOCKS, null));

    public static final RegistryObject<BlockEntityType<ItemPortBlockEntity>> ITEM_INPUT_PORT_BE =
            BLOCK_ENTITIES.register("item_input_port", () -> new BlockEntityType<>(ItemPortBlockEntity::new, PORT_VALID_BLOCKS.get(PortRole.ITEM_INPUT), null));
    public static final RegistryObject<BlockEntityType<ItemPortBlockEntity>> ITEM_OUTPUT_PORT_BE =
            BLOCK_ENTITIES.register("item_output_port", () -> new BlockEntityType<>(ItemPortBlockEntity::new, PORT_VALID_BLOCKS.get(PortRole.ITEM_OUTPUT), null));

    public static final RegistryObject<BlockEntityType<FluidPortBlockEntity>> FLUID_INPUT_PORT_BE =
            BLOCK_ENTITIES.register("fluid_input_port", () -> new BlockEntityType<>(FluidPortBlockEntity::new, PORT_VALID_BLOCKS.get(PortRole.FLUID_INPUT), null));
    public static final RegistryObject<BlockEntityType<FluidPortBlockEntity>> FLUID_OUTPUT_PORT_BE =
            BLOCK_ENTITIES.register("fluid_output_port", () -> new BlockEntityType<>(FluidPortBlockEntity::new, PORT_VALID_BLOCKS.get(PortRole.FLUID_OUTPUT), null));

    public static final RegistryObject<BlockEntityType<EnergyPortBlockEntity>> ENERGY_INPUT_PORT_BE =
            BLOCK_ENTITIES.register("energy_input_port", () -> new BlockEntityType<>(EnergyPortBlockEntity::new, PORT_VALID_BLOCKS.get(PortRole.ENERGY_INPUT), null));
    public static final RegistryObject<BlockEntityType<EnergyPortBlockEntity>> ENERGY_OUTPUT_PORT_BE =
            BLOCK_ENTITIES.register("energy_output_port", () -> new BlockEntityType<>(EnergyPortBlockEntity::new, PORT_VALID_BLOCKS.get(PortRole.ENERGY_OUTPUT), null));

    // 菜单类型
    public static final RegistryObject<MenuType<ControllerMenu>> CONTROLLER_MENU =
            MENUS.register("controller", () -> IForgeMenuType.create(ControllerMenu::fromNetwork));
    public static final RegistryObject<MenuType<PortMenus.ItemPortMenu>> ITEM_PORT_MENU =
            MENUS.register("item_port", () -> IForgeMenuType.create(PortMenus.ItemPortMenu::fromNetwork));
    public static final RegistryObject<MenuType<PortMenus.FluidPortMenu>> FLUID_PORT_MENU =
            MENUS.register("fluid_port", () -> IForgeMenuType.create(PortMenus.FluidPortMenu::fromNetwork));
    public static final RegistryObject<MenuType<PortMenus.EnergyPortMenu>> ENERGY_PORT_MENU =
            MENUS.register("energy_port", () -> IForgeMenuType.create(PortMenus.EnergyPortMenu::fromNetwork));

    // 多方块加工配方类型与序列化器
    public static final RegistryObject<RecipeType<MultiblockRecipe>> MULTIBLOCK_RECIPE_TYPE =
            RECIPE_TYPES.register("process", () -> new RecipeType<>() {
                @Override
                public String toString() {
                    return MachineryJS.MOD_ID + ":process";
                }
            });

    public static final RegistryObject<RecipeSerializer<MultiblockRecipe>> MULTIBLOCK_RECIPE_SERIALIZER =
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

    public static void bindControllerBlock(Block block) {
        if (block != null) {
            CONTROLLER_VALID_BLOCKS.add(block);
        }
    }

    public static void bindPortBlock(PortRole role, Block block) {
        if (role != null && block != null) {
            PORT_VALID_BLOCKS.get(role).add(block);
        }
    }

    /**
     * 在通用初始化阶段再次同步全部 KJS 注册方块，确保跨加载顺序下 validBlocks 完整无遗漏。
     */
    public static void syncRegisteredBlocks() {
        for (ControllerBlock ctrl : MachineryBlockRegistry.getControllers()) {
            CONTROLLER_VALID_BLOCKS.add(ctrl);
        }
        for (PortRole role : PortRole.values()) {
            Set<Block> target = PORT_VALID_BLOCKS.get(role);
            for (PortBlock port : MachineryBlockRegistry.getPortsByRole(role)) {
                target.add(port);
            }
        }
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
