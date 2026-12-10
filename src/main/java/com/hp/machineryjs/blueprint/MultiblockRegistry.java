package com.hp.machineryjs.blueprint;

import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 多方块定义中央注册表：同时托管服务端完整定义与客户端同步快照，支持 /reload 原子替换并通知监听器（JEI/EMI/控制器）。
 */
public final class MultiblockRegistry {
    private static volatile Map<ResourceLocation, MultiblockDefinition> SERVER_BY_ID = Map.of();
    private static volatile Map<ResourceLocation, MultiblockDefinition> SERVER_BY_CONTROLLER = Map.of();

    private static volatile Map<ResourceLocation, ClientMultiblockSnapshot> CLIENT_BY_ID = Map.of();
    private static volatile Map<ResourceLocation, ClientMultiblockSnapshot> CLIENT_BY_CONTROLLER = Map.of();

    private static final List<Runnable> CLIENT_SYNC_LISTENERS = new CopyOnWriteArrayList<>();

    private MultiblockRegistry() {
    }

    public static synchronized void replaceServerDefinitions(Collection<MultiblockDefinition> definitions) {
        Map<ResourceLocation, MultiblockDefinition> byId = new LinkedHashMap<>();
        Map<ResourceLocation, MultiblockDefinition> byCtrl = new LinkedHashMap<>();
        for (MultiblockDefinition def : definitions) {
            byId.put(def.getId(), def);
            byCtrl.put(def.getControllerBlockId(), def);
        }
        SERVER_BY_ID = Collections.unmodifiableMap(byId);
        SERVER_BY_CONTROLLER = Collections.unmodifiableMap(byCtrl);
    }

    public static void clearServerDefinitions() {
        SERVER_BY_ID = Map.of();
        SERVER_BY_CONTROLLER = Map.of();
    }

    @Nullable
    public static MultiblockDefinition getServerById(ResourceLocation id) {
        return SERVER_BY_ID.get(id);
    }

    @Nullable
    public static MultiblockDefinition getServerByController(ResourceLocation controllerBlockId) {
        return SERVER_BY_CONTROLLER.get(controllerBlockId);
    }

    public static Collection<MultiblockDefinition> getAllServerDefinitions() {
        return SERVER_BY_ID.values();
    }

    public static List<ClientMultiblockSnapshot> buildClientSnapshots() {
        List<ClientMultiblockSnapshot> list = new ArrayList<>(SERVER_BY_ID.size());
        for (MultiblockDefinition def : SERVER_BY_ID.values()) {
            list.add(ClientMultiblockSnapshot.fromDefinition(def));
        }
        return list;
    }

    public static synchronized void replaceClientSnapshots(Collection<ClientMultiblockSnapshot> snapshots) {
        Map<ResourceLocation, ClientMultiblockSnapshot> byId = new LinkedHashMap<>();
        Map<ResourceLocation, ClientMultiblockSnapshot> byCtrl = new LinkedHashMap<>();
        for (ClientMultiblockSnapshot snap : snapshots) {
            byId.put(snap.id(), snap);
            byCtrl.put(snap.controllerBlockId(), snap);
        }
        CLIENT_BY_ID = Collections.unmodifiableMap(byId);
        CLIENT_BY_CONTROLLER = Collections.unmodifiableMap(byCtrl);
        for (Runnable listener : CLIENT_SYNC_LISTENERS) {
            listener.run();
        }
    }

    public static void clearClientSnapshots() {
        CLIENT_BY_ID = Map.of();
        CLIENT_BY_CONTROLLER = Map.of();
    }

    @Nullable
    public static ClientMultiblockSnapshot getClientById(ResourceLocation id) {
        return CLIENT_BY_ID.get(id);
    }

    @Nullable
    public static ClientMultiblockSnapshot getClientByController(ResourceLocation controllerBlockId) {
        return CLIENT_BY_CONTROLLER.get(controllerBlockId);
    }

    public static Collection<ClientMultiblockSnapshot> getAllClientSnapshots() {
        return CLIENT_BY_ID.values();
    }

    public static void addClientSyncListener(Runnable listener) {
        CLIENT_SYNC_LISTENERS.add(listener);
    }

    /**
     * 判断指定控制器方块在成型后是否应隐藏自身原方块模型（需配置 formedModel 且启用 hideController）。
     */
    public static boolean shouldHideControllerOnForm(ResourceLocation controllerBlockId) {
        ClientMultiblockSnapshot snap = CLIENT_BY_CONTROLLER.get(controllerBlockId);
        if (snap != null) {
            return snap.formedModel() != null && snap.formedModel().hideController();
        }
        MultiblockDefinition def = SERVER_BY_CONTROLLER.get(controllerBlockId);
        return def != null && def.getFormedModel() != null && def.getFormedModel().hideController();
    }
}
