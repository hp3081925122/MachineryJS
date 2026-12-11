package com.hp.machineryjs.port;

import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.block.ControllerBlock;
import com.hp.machineryjs.block.PortBlock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 收集启动期由 KubeJS 注册的全部控制器与仓室方块，供 BlockEntityType 动态绑定与运行时查询。
 */
public final class MachineryBlockRegistry {
    private static final Map<ResourceLocation, ControllerBlock> CONTROLLERS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, PortBlock> PORTS = new ConcurrentHashMap<>();
    private static final Map<PortRole, List<PortBlock>> PORTS_BY_ROLE = new EnumMap<>(PortRole.class);

    static {
        for (PortRole role : PortRole.values()) {
            PORTS_BY_ROLE.put(role, Collections.synchronizedList(new ArrayList<>()));
        }
    }

    private MachineryBlockRegistry() {
    }

    public static void registerController(ResourceLocation id, ControllerBlock block) {
        CONTROLLERS.put(id, block);
        MachineryRegistries.bindControllerBlock(block);
    }

    public static void registerPort(ResourceLocation id, PortBlock block) {
        PORTS.put(id, block);
        List<PortBlock> list = PORTS_BY_ROLE.get(block.getPortSpec().role());
        synchronized (list) {
            if (!list.contains(block)) {
                list.add(block);
            }
        }
        MachineryRegistries.bindPortBlock(block.getPortSpec().role(), block);
    }

    public static Collection<ControllerBlock> getControllers() {
        return Collections.unmodifiableCollection(CONTROLLERS.values());
    }

    public static Map<ResourceLocation, ControllerBlock> getControllerMap() {
        return Collections.unmodifiableMap(CONTROLLERS);
    }

    @Nullable
    public static ControllerBlock getController(ResourceLocation id) {
        return CONTROLLERS.get(id);
    }

    public static Collection<PortBlock> getPorts() {
        return Collections.unmodifiableCollection(PORTS.values());
    }

    public static List<PortBlock> getPortsByRole(PortRole role) {
        List<PortBlock> list = PORTS_BY_ROLE.get(role);
        synchronized (list) {
            return List.copyOf(list);
        }
    }

    public static Block[] getControllerBlockArray() {
        return CONTROLLERS.values().toArray(Block[]::new);
    }

    public static Block[] getPortBlockArray(PortRole role) {
        return getPortsByRole(role).toArray(Block[]::new);
    }
}
