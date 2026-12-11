package com.hp.machineryjs.block;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.blueprint.EnergyLossPolicy;
import com.hp.machineryjs.blueprint.FormedModelSpec;
import com.hp.machineryjs.blueprint.MultiblockDefinition;
import com.hp.machineryjs.blueprint.MultiblockHooks;
import com.hp.machineryjs.blueprint.MultiblockMatcher;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.blueprint.MultiblockSpatialIndex;
import com.hp.machineryjs.blueprint.ValidationError;
import com.hp.machineryjs.blueprint.ValidationResult;
import com.hp.machineryjs.blueprint.WorkingSoundSpec;
import com.hp.machineryjs.compat.geckolib.GeckoLibCompat;
import com.hp.machineryjs.kubejs.event.MachineContextJS;
import com.hp.machineryjs.network.MachineryNetwork;
import com.hp.machineryjs.port.ControllerSpec;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.recipe.ControllerSlotRequirement;
import com.hp.machineryjs.recipe.MultiblockPortAggregator;
import com.hp.machineryjs.recipe.MultiblockRecipe;
import com.hp.machineryjs.ui.ControllerMenu;
import com.hp.machineryjs.ui.ControllerSyncState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 多方块控制器方块实体：
 * 托管三态状态机（UNFORMED / FORMED / SUSPENDED）、事件驱动脏校验、跨区块冻结保护、
 * 多仓室聚合配方执行机、并行与生命周期脚本钩子以及控制器界面实时同步。
 */
public class ControllerBlockEntity extends BlockEntity implements MenuProvider {
    public enum RedstoneMode {
        IGNORED,
        HIGH,
        LOW;

        public RedstoneMode next() {
            RedstoneMode[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    private final ControllerSpec spec;
    private final ItemStackHandler controllerInventory;

    private ValidationResult.Status status = ValidationResult.Status.UNFORMED;
    private boolean formedOnce = false;
    private boolean structureDirty = true;
    private boolean recipeDirty = true;
    private boolean registeredInIndex = false;

    private static final Set<ResourceLocation> WARNED_MISSING_GECKOLIB = ConcurrentHashMap.newKeySet();

    private Map<PortRole, List<BlockPos>> boundPorts = new EnumMap<>(PortRole.class);
    private Map<Character, List<BlockPos>> matchedSymbols = Map.of();
    private final Set<BlockPos> proxiedPositions = new LinkedHashSet<>();
    private transient boolean mutatingProxies = false;
    private List<ValidationError> lastErrors = List.of();
    private int repeatCount = 1;

    // 客户端世界内整体渲染同步状态（无需打开 GUI 即可实时驱动 GeckoLib 整体模型与待机/运行动画）
    private boolean clientFormed = false;
    private boolean clientWorking = false;
    private int clientRepeatCount = 1;
    private ItemStack clientDisplayItem = ItemStack.EMPTY;
    private transient @Nullable Object clientGeoAdapter;
    private boolean lastSyncedFormed = false;
    private boolean lastSyncedWorking = false;
    private int lastSyncedRepeat = 1;

    // 当前正在运行的配方状态
    private @Nullable ResourceLocation activeRecipeId;
    private int progress = 0;
    private int currentDuration = 0;
    private int currentParallel = 1;
    private int currentEnergyPerTick = 0;
    private boolean working = false;
    private String statusMessage = "";

    private RedstoneMode redstoneMode = RedstoneMode.IGNORED;
    private final Map<String, Object> machineData = new LinkedHashMap<>();

    // 能量读数缓存（供 KJS 钩子与界面同步共用）
    private long cachedInputEnergy = 0L;
    private long cachedMaxInputEnergy = 0L;

    public ControllerBlockEntity(BlockPos pos, BlockState state) {
        super(MachineryRegistries.CONTROLLER_BE.get(), pos, state);
        this.spec = state.getBlock() instanceof ControllerBlock cb
                ? cb.getControllerSpec()
                : new ControllerSpec(false, 0, true);
        this.controllerInventory = new ItemStackHandler(Math.max(0, spec.controllerSlots())) {
            @Override
            public int getSlotLimit(int slot) {
                return spec.slotLimit();
            }

            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                recipeDirty = true;
                if (spec.itemDisplay().enabled() && level != null && !level.isClientSide) {
                    BlockState self = getBlockState();
                    level.sendBlockUpdated(worldPosition, self, self, Block.UPDATE_CLIENTS);
                }
            }
        };
        for (PortRole role : PortRole.values()) {
            boundPorts.put(role, List.of());
        }
    }

    public ControllerSpec getSpec() {
        return spec;
    }

    public ItemStackHandler getControllerInventory() {
        return controllerInventory;
    }

    public ItemStack getControllerSlotStack(int index) {
        if (index < 0 || index >= controllerInventory.getSlots()) {
            return ItemStack.EMPTY;
        }
        return controllerInventory.getStackInSlot(index);
    }

    public void setControllerSlotStack(int index, ItemStack stack) {
        if (index < 0 || index >= controllerInventory.getSlots()) {
            return;
        }
        controllerInventory.setStackInSlot(index, stack == null ? ItemStack.EMPTY : stack.copy());
    }

    public ItemStack getClientDisplayItem() {
        return clientDisplayItem;
    }

    /**
     * 世界内右键直接向祭坛控制器槽位放入物品。
     */
    public boolean tryWorldInsert(Player player, InteractionHand hand, ItemStack held) {
        if (held.isEmpty() || controllerInventory.getSlots() <= 0) {
            return false;
        }
        ItemStack toInsert = spec.slotLimit() == 1 ? held.copyWithCount(1) : held.copy();
        ItemStack remainder = ItemHandlerHelper.insertItemStacked(controllerInventory, toInsert, false);
        int inserted = toInsert.getCount() - remainder.getCount();
        if (inserted <= 0) {
            return false;
        }
        if (!player.getAbilities().instabuild) {
            held.shrink(inserted);
            player.setItemInHand(hand, held.isEmpty() ? ItemStack.EMPTY : held);
        }
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.75F, 1.0F);
        }
        return true;
    }

    /**
     * 世界内空手右键从祭坛控制器槽位取出物品（后进先出）。
     */
    public boolean tryWorldExtract(Player player, InteractionHand hand) {
        for (int i = controllerInventory.getSlots() - 1; i >= 0; i--) {
            ItemStack existing = controllerInventory.getStackInSlot(i);
            if (existing.isEmpty()) {
                continue;
            }
            ItemStack extracted = controllerInventory.extractItem(i, existing.getCount(), false);
            if (extracted.isEmpty()) {
                continue;
            }
            if (player.getItemInHand(hand).isEmpty()) {
                player.setItemInHand(hand, extracted);
            } else {
                ItemHandlerHelper.giveItemToPlayer(player, extracted);
            }
            if (level != null) {
                level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 0.75F, 1.0F);
            }
            return true;
        }
        return false;
    }

    public ResourceLocation getControllerBlockId() {
        return BuiltInRegistries.BLOCK.getKey(getBlockState().getBlock());
    }

    public ResourceLocation getMachineId() {
        MultiblockDefinition def = getDefinition();
        return def != null ? def.getId() : getControllerBlockId();
    }

    @Nullable
    public MultiblockDefinition getDefinition() {
        return MultiblockRegistry.getServerByController(getControllerBlockId());
    }

    public Direction getFacing() {
        BlockState state = getBlockState();
        if (state.getBlock() instanceof ControllerBlock cb) {
            return cb.getFacing(state);
        }
        return Direction.SOUTH;
    }

    public ValidationResult.Status getStatus() {
        return status;
    }

    public boolean isFormed() {
        return status == ValidationResult.Status.FORMED;
    }

    public boolean isSuspended() {
        return status == ValidationResult.Status.SUSPENDED;
    }

    public boolean isFormedOrSuspended() {
        return status == ValidationResult.Status.FORMED || status == ValidationResult.Status.SUSPENDED;
    }

    public boolean isClientFormed() {
        return clientFormed;
    }

    public boolean isClientWorking() {
        return clientWorking;
    }

    public int getClientRepeatCount() {
        return clientRepeatCount;
    }

    @Nullable
    public Object getClientGeoAdapter() {
        return clientGeoAdapter;
    }

    public void setClientGeoAdapter(@Nullable Object adapter) {
        this.clientGeoAdapter = adapter;
    }

    public int getProxiedCount() {
        return proxiedPositions.size();
    }

    public boolean isWorking() {
        return working;
    }

    public int getProgress() {
        return progress;
    }

    public int getCurrentDuration() {
        return currentDuration;
    }

    public int getCurrentParallel() {
        return currentParallel;
    }

    public int getRepeatCount() {
        return repeatCount;
    }

    public RedstoneMode getRedstoneMode() {
        return redstoneMode;
    }

    public void cycleRedstoneMode() {
        this.redstoneMode = this.redstoneMode.next();
        this.recipeDirty = true;
        setChanged();
    }

    public Map<String, Object> getMachineDataMap() {
        return machineData;
    }

    public List<BlockPos> getMatchedSymbolPositions(char symbol) {
        return matchedSymbols.getOrDefault(symbol, List.of());
    }

    public List<BlockPos> getBoundPortPositions(PortRole role) {
        return boundPorts.getOrDefault(role, List.of());
    }

    public List<ValidationError> getLastErrors() {
        return lastErrors;
    }

    public long getCachedInputEnergy() {
        return cachedInputEnergy;
    }

    public long getCachedMaxInputEnergy() {
        return cachedMaxInputEnergy;
    }

    public void markStructureDirty() {
        if (!mutatingProxies) {
            this.structureDirty = true;
        }
    }

    /**
     * 当结构所跨任意区块发生卸载时立即切入挂起态，冻结配方进度且绝不触发 onBreak。
     */
    public void onStructureChunkUnloaded() {
        this.structureDirty = true;
        if (this.status == ValidationResult.Status.FORMED) {
            this.status = ValidationResult.Status.SUSPENDED;
            this.working = false;
            this.lastErrors = ValidationResult.suspended(worldPosition).errors();
            updateBlockVisualState(true, false);
            setChanged();
        }
    }

    public void markRecipeDirty() {
        this.recipeDirty = true;
    }

    public void markDataChanged() {
        setChanged();
    }

    public void onDefinitionsReloaded() {
        this.registeredInIndex = false;
        this.structureDirty = true;
        this.recipeDirty = true;
        this.lastSyncedFormed = !isFormed();
    }

    /**
     * 立即执行一次结构校验（用于玩家右键检查或调试指令）。
     */
    public void forceValidateNow() {
        if (level == null || level.isClientSide) {
            return;
        }
        MultiblockDefinition def = getDefinition();
        if (def == null) {
            setUnformedState(List.of());
            return;
        }
        ensureRegisteredInIndex(def);
        performValidation(def);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide) {
            MultiblockSpatialIndex.unregister(level, worldPosition);
            registeredInIndex = false;
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        // 区块卸载时仅切入挂起态，不拆除结构、不触发 onBreak、不清空进度
        if (level != null && !level.isClientSide) {
            MultiblockSpatialIndex.unregister(level, worldPosition);
            registeredInIndex = false;
        }
    }

    public void onDestroyed(Level lvl, BlockPos pos) {
        if (!lvl.isClientSide) {
            restoreAllProxies(lvl, null);
            if (status == ValidationResult.Status.FORMED) {
                MultiblockDefinition def = getDefinition();
                if (def != null) {
                    invokeHookSafe(def.getHooks().onBreak(), new MachineContextJS(this, null, null), "onBreak");
                }
            }
            unbindAllPorts(lvl);
            MultiblockSpatialIndex.unregister(lvl, pos);
            registeredInIndex = false;
            for (int i = 0; i < controllerInventory.getSlots(); i++) {
                ItemStack stack = controllerInventory.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    Containers.dropItemStack(lvl, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
                    controllerInventory.setStackInSlot(i, ItemStack.EMPTY);
                }
            }
        }
    }

    /**
     * 当所属多方块中的任意代理占位方块被破坏或炸毁时触发：
     * 立即将除被破坏格外的其余全部代理块无损还原为原方块，并切换至未成型态。
     */
    public void onProxyBroken(BlockPos brokenPos) {
        if (level == null || level.isClientSide || mutatingProxies) {
            return;
        }
        ValidationResult.Status prevStatus = this.status;
        restoreAllProxies(level, brokenPos);
        if (prevStatus == ValidationResult.Status.FORMED) {
            MultiblockDefinition def = getDefinition();
            if (def != null) {
                invokeHookSafe(def.getHooks().onBreak(), new MachineContextJS(this, null, null), "onBreak");
            }
        }
        setUnformedState(List.of());
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ControllerBlockEntity be) {
        MultiblockDefinition def = be.getDefinition();
        if (def == null) {
            if (be.status != ValidationResult.Status.UNFORMED) {
                be.setUnformedState(List.of());
            }
            return;
        }

        be.ensureRegisteredInIndex(def);

        // 1. 仅在标脏或极低频兜底间隔时校验多方块结构（绝不每 tick 扫矩阵）
        long gameTime = level.getGameTime();
        boolean fallbackTick = ((gameTime + Math.floorMod(pos.hashCode(), def.getFallbackCheckInterval())) % def.getFallbackCheckInterval()) == 0;
        if (be.structureDirty || fallbackTick) {
            be.performValidation(def);
        }

        // 2. 非已成型态（未成型或跨区块挂起）直接短路，保留挂起态的配方进度与外观成型标记
        if (be.status != ValidationResult.Status.FORMED) {
            be.updateBlockVisualState(be.status == ValidationResult.Status.SUSPENDED, false);
            return;
        }

        // 3. 红石控制判断
        if (!be.isRedstoneAllowed(level, pos)) {
            if (be.working) {
                be.working = false;
                be.statusMessage = Component.translatable("machineryjs.status.redstone_disabled").getString();
                be.updateBlockVisualState(true, false);
            }
            return;
        }

        MultiblockPortAggregator aggregator = MultiblockPortAggregator.collect(level, be.boundPorts);
        be.cachedInputEnergy = aggregator.getTotalInputEnergy();
        be.cachedMaxInputEnergy = aggregator.getMaxInputEnergy();

        // 4. 已有运行中配方：按 tick 扣除/产出电量并推进进度
        if (be.activeRecipeId != null) {
            be.tickActiveRecipe(level, def, aggregator, gameTime);
            return;
        }

        // 5. 空闲态仅在 recipeDirty 为 true 或极低频唤醒时匹配新配方
        if (!be.recipeDirty && (gameTime % 20L != 0L)) {
            be.updateBlockVisualState(true, false);
            return;
        }
        be.recipeDirty = false;
        be.tryStartRecipe(level, def, aggregator);
    }

    private void ensureRegisteredInIndex(MultiblockDefinition def) {
        if (!registeredInIndex && level != null && !level.isClientSide) {
            MultiblockSpatialIndex.register(level, worldPosition, def.getWorldBounds(worldPosition, getFacing()));
            registeredInIndex = true;
        }
    }

    private void performValidation(MultiblockDefinition def) {
        if (level == null) {
            return;
        }
        structureDirty = false;
        ValidationResult result = MultiblockMatcher.validate(level, def, worldPosition, getFacing());
        ValidationResult.Status prevStatus = this.status;

        if (result.isSuspended()) {
            // 仅对已成型过的机器切入跨区块挂起冻结；从未成型的新控制器保持 UNFORMED，避免跳过首次 onForm
            if (this.formedOnce || prevStatus == ValidationResult.Status.FORMED || prevStatus == ValidationResult.Status.SUSPENDED) {
                this.status = ValidationResult.Status.SUSPENDED;
                this.lastErrors = result.errors();
                this.working = false;
            } else {
                this.status = ValidationResult.Status.UNFORMED;
                this.lastErrors = result.errors();
                this.working = false;
            }
            return;
        }

        if (result.isFormed()) {
            boolean newlyFormed = !this.formedOnce || prevStatus == ValidationResult.Status.UNFORMED;
            int prevRepeat = this.repeatCount;
            rebindPorts(level, result.boundPorts());
            this.matchedSymbols = result.matchedSymbols();
            this.repeatCount = result.repeatCount();
            this.lastErrors = List.of();
            this.status = ValidationResult.Status.FORMED;
            this.formedOnce = true;
            // 若配置了整体 Geo 模型且安装了 GeckoLib，将目标普通方块替换为不可见代理占位方块；否则还原残留代理
            syncProxiesForFormed(level, def);
            if (newlyFormed || prevRepeat != this.repeatCount) {
                this.recipeDirty = true;
                invokeHookSafe(def.getHooks().onForm(), new MachineContextJS(this, null, null), "onForm");
            }
            updateBlockVisualState(true, working);
            setChanged();
        } else {
            if (prevStatus == ValidationResult.Status.FORMED) {
                invokeHookSafe(def.getHooks().onBreak(), new MachineContextJS(this, null, null), "onBreak");
            }
            setUnformedState(result.errors());
        }
    }

    private void syncProxiesForFormed(Level lvl, MultiblockDefinition def) {
        if (lvl.isClientSide) {
            return;
        }
        FormedModelSpec modelSpec = def.getFormedModel();
        if (modelSpec == null) {
            restoreAllProxies(lvl, null);
            return;
        }
        if (!GeckoLibCompat.isLoaded()) {
            if (WARNED_MISSING_GECKOLIB.add(def.getId())) {
                MachineryJS.LOGGER.warn(
                        "[MachineryJS] Machine '{}' configured formedGeoModel, but GeckoLib is not installed; keeping original blocks visible.",
                        def.getId()
                );
            }
            restoreAllProxies(lvl, null);
            return;
        }

        // 收集所有绑定的仓室位置，代理替换严格跳过仓室与任意带 BlockEntity 的方块
        Set<BlockPos> portPosSet = new HashSet<>();
        for (List<BlockPos> list : boundPorts.values()) {
            portPosSet.addAll(list);
        }

        Map<BlockPos, Character> desiredTargets = new LinkedHashMap<>();
        for (Map.Entry<Character, List<BlockPos>> entry : matchedSymbols.entrySet()) {
            char symbol = entry.getKey();
            if (!modelSpec.shouldHideSymbol(symbol)) {
                continue;
            }
            for (BlockPos target : entry.getValue()) {
                if (target.equals(worldPosition) || portPosSet.contains(target) || !lvl.isLoaded(target)) {
                    continue;
                }
                BlockState state = lvl.getBlockState(target);
                if (state.isAir()) {
                    continue;
                }
                // 已是属于本控制器的代理块直接保留；其他含方块实体的方块（箱子/管道/机器等）绝不替换为代理，防止丢失数据
                if (state.is(MachineryRegistries.FORMED_PROXY_BLOCK.get())) {
                    if (lvl.getBlockEntity(target) instanceof FormedProxyBlockEntity proxy
                            && worldPosition.equals(proxy.getControllerPos())) {
                        desiredTargets.put(target.immutable(), symbol);
                    }
                    continue;
                }
                if (state.hasBlockEntity() || lvl.getBlockEntity(target) != null || state.getBlock() instanceof PortBlock) {
                    continue;
                }
                desiredTargets.put(target.immutable(), symbol);
            }
        }

        boolean prevGuard = mutatingProxies;
        mutatingProxies = true;
        try {
            // 先还原不再属于目标隐藏集合的旧代理位（适配 /reload 修改 hideSymbols 或叠层数收缩）
            List<BlockPos> toRestore = new ArrayList<>();
            for (BlockPos existing : proxiedPositions) {
                if (!desiredTargets.containsKey(existing)) {
                    toRestore.add(existing);
                }
            }
            for (BlockPos pos : toRestore) {
                if (lvl.isLoaded(pos) && lvl.getBlockEntity(pos) instanceof FormedProxyBlockEntity proxy
                        && worldPosition.equals(proxy.getControllerPos())) {
                    proxy.restoreSelfInPlace(lvl, pos);
                }
                proxiedPositions.remove(pos);
            }

            // 将新目标方块原地替换为不可见代理占位方块，完整保存原 BlockState
            BlockState proxyState = MachineryRegistries.FORMED_PROXY_BLOCK.get().defaultBlockState();
            for (Map.Entry<BlockPos, Character> entry : desiredTargets.entrySet()) {
                BlockPos pos = entry.getKey();
                BlockState current = lvl.getBlockState(pos);
                if (current.is(MachineryRegistries.FORMED_PROXY_BLOCK.get())) {
                    proxiedPositions.add(pos);
                    continue;
                }
                lvl.setBlock(pos, proxyState, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (lvl.getBlockEntity(pos) instanceof FormedProxyBlockEntity proxy) {
                    proxy.configure(worldPosition, current, entry.getValue());
                    proxiedPositions.add(pos);
                }
            }
        } finally {
            mutatingProxies = prevGuard;
        }
    }

    private void restoreAllProxies(Level lvl, @Nullable BlockPos skipPos) {
        if (lvl.isClientSide || proxiedPositions.isEmpty()) {
            return;
        }
        boolean prevGuard = mutatingProxies;
        mutatingProxies = true;
        try {
            List<BlockPos> snapshot = List.copyOf(proxiedPositions);
            proxiedPositions.clear();
            for (BlockPos pos : snapshot) {
                if (pos.equals(skipPos) || !lvl.isLoaded(pos)) {
                    continue;
                }
                if (lvl.getBlockEntity(pos) instanceof FormedProxyBlockEntity proxy
                        && worldPosition.equals(proxy.getControllerPos())) {
                    proxy.restoreSelfInPlace(lvl, pos);
                }
            }
        } finally {
            mutatingProxies = prevGuard;
        }
    }

    private void setUnformedState(List<ValidationError> errors) {
        if (level != null) {
            restoreAllProxies(level, null);
            unbindAllPorts(level);
        }
        this.status = ValidationResult.Status.UNFORMED;
        this.formedOnce = false;
        this.matchedSymbols = Map.of();
        this.repeatCount = 1;
        this.lastErrors = errors;
        this.working = false;
        // 结构真正破坏时重置当前运行中的配方进度
        this.activeRecipeId = null;
        this.progress = 0;
        this.currentDuration = 0;
        this.currentParallel = 1;
        this.currentEnergyPerTick = 0;
        this.statusMessage = "";
        updateBlockVisualState(false, false);
        setChanged();
    }

    private void rebindPorts(Level lvl, Map<PortRole, List<BlockPos>> nextPorts) {
        unbindAllPorts(lvl);
        Map<PortRole, List<BlockPos>> copy = new EnumMap<>(PortRole.class);
        for (PortRole role : PortRole.values()) {
            List<BlockPos> list = nextPorts.getOrDefault(role, List.of());
            copy.put(role, List.copyOf(list));
            for (BlockPos portPos : list) {
                if (lvl.isLoaded(portPos) && lvl.getBlockEntity(portPos) instanceof PortBlockEntity portBe) {
                    portBe.bindController(worldPosition);
                }
            }
        }
        this.boundPorts = copy;
    }

    private void unbindAllPorts(Level lvl) {
        for (List<BlockPos> list : boundPorts.values()) {
            for (BlockPos portPos : list) {
                if (lvl.isLoaded(portPos) && lvl.getBlockEntity(portPos) instanceof PortBlockEntity portBe) {
                    portBe.unbindController(worldPosition);
                }
            }
        }
        Map<PortRole, List<BlockPos>> empty = new EnumMap<>(PortRole.class);
        for (PortRole role : PortRole.values()) {
            empty.put(role, List.of());
        }
        this.boundPorts = empty;
    }

    private boolean isRedstoneAllowed(Level lvl, BlockPos pos) {
        return switch (redstoneMode) {
            case IGNORED -> true;
            case HIGH -> lvl.hasNeighborSignal(pos);
            case LOW -> !lvl.hasNeighborSignal(pos);
        };
    }

    private void tryStartRecipe(Level lvl, MultiblockDefinition def, MultiblockPortAggregator aggregator) {
        List<RecipeHolder<MultiblockRecipe>> candidates = findRecipesForMachine(lvl, def.getId());
        if (candidates.isEmpty()) {
            working = false;
            statusMessage = "";
            updateBlockVisualState(true, false);
            return;
        }

        String lastBlockReason = "";
        for (RecipeHolder<MultiblockRecipe> holder : candidates) {
            MultiblockRecipe recipe = holder.value();
            MachineContextJS ctx = new MachineContextJS(this, recipe, holder.id());

            // 1. 允许 KJS 计算最大并行数与能耗修正
            int maxParallel = def.getBaseParallel();
            if (def.getHooks().modifyParallel() != null) {
                Number n = invokeFunctionSafe(def.getHooks().modifyParallel(), ctx, maxParallel, "modifyParallel");
                if (n != null) {
                    maxParallel = Math.max(1, n.intValue());
                }
            }
            int effEpt = recipe.energyPerTick();
            if (def.getHooks().modifyEnergy() != null && effEpt != 0) {
                Number n = invokeFunctionSafe(def.getHooks().modifyEnergy(), ctx, effEpt, "modifyEnergy");
                if (n != null) {
                    effEpt = n.intValue();
                }
            }

            int parallel = aggregator.computeMaxParallel(recipe, maxParallel, effEpt, recipe.energyTotal());
            if (parallel <= 0) {
                continue;
            }

            // 2. 校验配方要求的控制器自带槽位（如编程电路/模具/升级卡）
            int missingCtrlSlot = findMissingControllerSlot(recipe);
            if (missingCtrlSlot >= 0) {
                lastBlockReason = Component.translatable("machineryjs.status.missing_controller_slot", missingCtrlSlot).getString();
                continue;
            }

            // 3. 调用 KJS beforeRecipe 校验钩子（可附带拒绝原因显示在界面）
            if (def.getHooks().beforeRecipe() != null) {
                invokeHookSafe(def.getHooks().beforeRecipe(), ctx, "beforeRecipe");
                if (ctx.isCancelled()) {
                    lastBlockReason = ctx.getCancelReason();
                    continue;
                }
            }

            // 4. 计算最终耗时
            int effDuration = recipe.duration();
            if (def.getHooks().modifyDuration() != null) {
                Number n = invokeFunctionSafe(def.getHooks().modifyDuration(), ctx, effDuration, "modifyDuration");
                if (n != null) {
                    effDuration = Math.max(1, n.intValue());
                }
            }

            // 5. 正式扣料并启动配方
            aggregator.consumeInputs(recipe, parallel, recipe.energyTotal(), lvl.getRandom());
            this.activeRecipeId = holder.id();
            this.progress = 0;
            this.currentDuration = effDuration;
            this.currentParallel = parallel;
            this.currentEnergyPerTick = effEpt;
            this.working = true;
            this.statusMessage = "";
            updateBlockVisualState(true, true);
            setChanged();
            return;
        }

        this.working = false;
        this.statusMessage = lastBlockReason;
        updateBlockVisualState(true, false);
    }

    private int findMissingControllerSlot(MultiblockRecipe recipe) {
        if (recipe.controllerSlots().isEmpty()) {
            return -1;
        }
        for (ControllerSlotRequirement req : recipe.controllerSlots()) {
            ItemStack stack = getControllerSlotStack(req.slotIndex());
            if (!req.matches(stack)) {
                return req.slotIndex();
            }
        }
        return -1;
    }

    private void tickActiveRecipe(Level lvl, MultiblockDefinition def, MultiblockPortAggregator aggregator, long gameTime) {
        MultiblockRecipe recipe = findRecipeById(lvl, activeRecipeId);
        if (recipe == null) {
            // /reload 删除了当前配方：安全终止不崩溃
            clearActiveRecipe();
            return;
        }

        long tickEnergy = (long) currentEnergyPerTick * currentParallel;
        if (tickEnergy > 0) {
            if (!aggregator.consumeEnergy(tickEnergy)) {
                // 按机器配置的缺电策略处理进度（默认暂停不吞料，可选缓慢回退或进度归零）
                working = false;
                statusMessage = Component.translatable("machineryjs.status.no_energy").getString();
                EnergyLossPolicy policy = def.getEnergyLossPolicy();
                if (policy == EnergyLossPolicy.DECAY && progress > 0) {
                    progress = Math.max(0, progress - 2);
                    setChanged();
                } else if (policy == EnergyLossPolicy.RESET && progress > 0) {
                    progress = 0;
                    setChanged();
                }
                updateBlockVisualState(true, false);
                return;
            }
        } else if (tickEnergy < 0) {
            if (!aggregator.produceEnergy(-tickEnergy)) {
                working = false;
                statusMessage = Component.translatable("machineryjs.status.energy_full").getString();
                updateBlockVisualState(true, false);
                return;
            }
        }

        working = true;
        statusMessage = "";
        progress++;
        updateBlockVisualState(true, true);

        // 播放声明式工作循环音效
        WorkingSoundSpec soundSpec = def.getWorkingSound();
        if (soundSpec != null && lvl instanceof ServerLevel serverLevel
                && (progress == 1 || progress % soundSpec.intervalTicks() == 0)) {
            SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(soundSpec.soundId());
            if (sound != null) {
                serverLevel.playSound(null, worldPosition, sound, SoundSource.BLOCKS, soundSpec.volume(), soundSpec.pitch());
            }
        }

        // 按配置间隔执行 onWorkingTick，避免无脑每 tick 回调 JS 影响 TPS
        if (def.getHooks().onWorkingTick() != null && (progress % def.getWorkingTickInterval() == 0)) {
            invokeHookSafe(def.getHooks().onWorkingTick(), new MachineContextJS(this, recipe, activeRecipeId), "onWorkingTick");
        }

        if (progress >= currentDuration) {
            if (!aggregator.canFitOutputs(recipe, currentParallel)) {
                // 输出仓已满：卡在完成点等待清空，绝不吞产物
                progress = currentDuration;
                working = false;
                statusMessage = Component.translatable("machineryjs.status.output_full").getString();
                updateBlockVisualState(true, false);
                return;
            }
            aggregator.produceOutputs(recipe, currentParallel, lvl.getRandom());
            if (def.getHooks().onFinish() != null) {
                invokeHookSafe(def.getHooks().onFinish(), new MachineContextJS(this, recipe, activeRecipeId), "onFinish");
            }
            clearActiveRecipe();
            // 完成后立即允许下一 tick 尝试连续启动下一批配方
            recipeDirty = true;
        }
        setChanged();
    }

    private void clearActiveRecipe() {
        this.activeRecipeId = null;
        this.progress = 0;
        this.currentDuration = 0;
        this.currentParallel = 1;
        this.currentEnergyPerTick = 0;
        this.working = false;
        this.statusMessage = "";
        updateBlockVisualState(status == ValidationResult.Status.FORMED, false);
        setChanged();
    }

    private void updateBlockVisualState(boolean formedFlag, boolean workingFlag) {
        if (level == null || level.isClientSide) {
            return;
        }
        BlockState current = getBlockState();
        BlockState updated = current;
        if (spec.workingBlockState()
                && current.hasProperty(ControllerBlock.FORMED)
                && current.hasProperty(ControllerBlock.WORKING)
                && (current.getValue(ControllerBlock.FORMED) != formedFlag
                || current.getValue(ControllerBlock.WORKING) != workingFlag)) {
            updated = current
                    .setValue(ControllerBlock.FORMED, formedFlag)
                    .setValue(ControllerBlock.WORKING, workingFlag);
            level.setBlock(worldPosition, updated, Block.UPDATE_CLIENTS);
        }
        if (formedFlag != lastSyncedFormed || workingFlag != lastSyncedWorking || repeatCount != lastSyncedRepeat) {
            lastSyncedFormed = formedFlag;
            lastSyncedWorking = workingFlag;
            lastSyncedRepeat = repeatCount;
            level.sendBlockUpdated(worldPosition, updated, updated, Block.UPDATE_CLIENTS);
        }
    }

    private List<RecipeHolder<MultiblockRecipe>> findRecipesForMachine(Level lvl, ResourceLocation machineId) {
        List<RecipeHolder<MultiblockRecipe>> all = lvl.getRecipeManager().getAllRecipesFor(MachineryRegistries.MULTIBLOCK_RECIPE_TYPE.get());
        List<RecipeHolder<MultiblockRecipe>> matched = new ArrayList<>();
        for (RecipeHolder<MultiblockRecipe> holder : all) {
            if (holder.value().machineId().equals(machineId)) {
                matched.add(holder);
            }
        }
        if (matched.size() > 1) {
            matched.sort(Comparator.comparingInt((RecipeHolder<MultiblockRecipe> h) -> h.value().priority()).reversed());
        }
        return matched;
    }

    @Nullable
    private MultiblockRecipe findRecipeById(Level lvl, @Nullable ResourceLocation id) {
        if (id == null) {
            return null;
        }
        return lvl.getRecipeManager().byKey(id)
                .map(RecipeHolder::value)
                .filter(MultiblockRecipe.class::isInstance)
                .map(MultiblockRecipe.class::cast)
                .orElse(null);
    }

    /**
     * 触发 KJS 自定义 UI 按钮点击回调。
     */
    public void handleCustomButtonClick(String buttonId) {
        MultiblockDefinition def = getDefinition();
        if (def == null) {
            return;
        }
        var handler = def.getHooks().buttonHandlers().get(buttonId);
        if (handler != null) {
            invokeHookSafe(handler, new MachineContextJS(this, null, activeRecipeId), "button:" + buttonId);
            recipeDirty = true;
            setChanged();
        }
    }

    /**
     * 采集当前实时遥测状态并发送给打开界面的玩家。
     */
    public ControllerSyncState buildSyncState() {
        long inE = 0L, maxInE = 0L, outE = 0L, maxOutE = 0L;
        List<ControllerSyncState.FluidBarData> inFluids = new ArrayList<>();
        List<ControllerSyncState.FluidBarData> outFluids = new ArrayList<>();
        if (level != null && status == ValidationResult.Status.FORMED) {
            MultiblockPortAggregator agg = MultiblockPortAggregator.collect(level, boundPorts);
            inE = agg.getTotalInputEnergy();
            maxInE = agg.getMaxInputEnergy();
            outE = agg.getTotalOutputEnergy();
            maxOutE = agg.getMaxOutputEnergy();
            for (var snap : agg.snapshotFluidTanks(false)) {
                inFluids.add(new ControllerSyncState.FluidBarData(snap.fluid(), snap.capacity()));
            }
            for (var snap : agg.snapshotFluidTanks(true)) {
                outFluids.add(new ControllerSyncState.FluidBarData(snap.fluid(), snap.capacity()));
            }
        }
        Map<String, String> dynamicTexts = new LinkedHashMap<>();
        MultiblockDefinition def = getDefinition();
        if (def != null && !def.getHooks().dynamicTexts().isEmpty()) {
            MachineContextJS ctx = new MachineContextJS(this, null, activeRecipeId);
            for (var entry : def.getHooks().dynamicTexts().entrySet()) {
                try {
                    Object res = entry.getValue().apply(ctx);
                    dynamicTexts.put(entry.getKey(), res == null ? "" : String.valueOf(res));
                } catch (Throwable ex) {
                    MachineryJS.LOGGER.error("[MachineryJS] Error evaluating dynamicText '{}' for {}", entry.getKey(), getMachineId(), ex);
                    dynamicTexts.put(entry.getKey(), "ERR");
                }
            }
        }
        return new ControllerSyncState(
                worldPosition,
                status,
                working,
                progress,
                currentDuration,
                currentParallel,
                redstoneMode.ordinal(),
                inE,
                maxInE,
                outE,
                maxOutE,
                inFluids,
                outFluids,
                statusMessage,
                lastErrors,
                dynamicTexts
        );
    }

    public void sendStateToPlayer(ServerPlayer player) {
        MachineryNetwork.sendControllerState(player, buildSyncState());
    }

    private void invokeHookSafe(@Nullable java.util.function.Consumer<MachineContextJS> hook, MachineContextJS ctx, String name) {
        if (hook == null) {
            return;
        }
        try {
            hook.accept(ctx);
        } catch (Throwable ex) {
            MachineryJS.LOGGER.error("[MachineryJS] Error executing hook '{}' on machine {} at {}", name, getMachineId(), worldPosition, ex);
        }
    }

    @Nullable
    private Number invokeFunctionSafe(
            java.util.function.BiFunction<MachineContextJS, Integer, Number> fn,
            MachineContextJS ctx,
            int base,
            String name
    ) {
        try {
            return fn.apply(ctx, base);
        } catch (Throwable ex) {
            MachineryJS.LOGGER.error("[MachineryJS] Error executing modifier '{}' on machine {} at {}", name, getMachineId(), worldPosition, ex);
            return null;
        }
    }

    @Override
    public Component getDisplayName() {
        MultiblockDefinition def = getDefinition();
        return def != null ? def.getDisplayName() : getBlockState().getBlock().getName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ControllerMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (controllerInventory.getSlots() > 0) {
            tag.put("ControllerItems", controllerInventory.serializeNBT(registries));
        }
        tag.putInt("RedstoneMode", redstoneMode.ordinal());
        tag.putBoolean("WasFormed", formedOnce || status == ValidationResult.Status.FORMED || status == ValidationResult.Status.SUSPENDED);
        tag.putInt("RepeatCount", repeatCount);
        if (!proxiedPositions.isEmpty()) {
            long[] packed = new long[proxiedPositions.size()];
            int idx = 0;
            for (BlockPos p : proxiedPositions) {
                packed[idx++] = p.asLong();
            }
            tag.putLongArray("ProxiedPositions", packed);
        }
        if (activeRecipeId != null) {
            tag.putString("ActiveRecipe", activeRecipeId.toString());
            tag.putInt("Progress", progress);
            tag.putInt("Duration", currentDuration);
            tag.putInt("Parallel", currentParallel);
            tag.putInt("EnergyPerTick", currentEnergyPerTick);
        }
        if (!machineData.isEmpty()) {
            tag.put("MachineData", serializeMachineData(machineData));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("ControllerItems") && controllerInventory.getSlots() > 0) {
            controllerInventory.deserializeNBT(registries, tag.getCompound("ControllerItems"));
        }
        int rs = tag.getInt("RedstoneMode");
        this.redstoneMode = RedstoneMode.values()[Math.floorMod(rs, RedstoneMode.values().length)];
        this.repeatCount = Math.max(1, tag.getInt("RepeatCount"));
        boolean wasFormed = tag.getBoolean("WasFormed");
        this.formedOnce = wasFormed;
        if (wasFormed) {
            // 区块重新加载前先置于挂起态，待结构周边全部加载完毕后无缝恢复为已成型，不重复触发 onForm
            this.status = ValidationResult.Status.SUSPENDED;
        }
        proxiedPositions.clear();
        if (tag.contains("ProxiedPositions")) {
            for (long packed : tag.getLongArray("ProxiedPositions")) {
                proxiedPositions.add(BlockPos.of(packed));
            }
        }
        if (tag.contains("ActiveRecipe")) {
            this.activeRecipeId = ResourceLocation.tryParse(tag.getString("ActiveRecipe"));
            this.progress = Math.max(0, tag.getInt("Progress"));
            this.currentDuration = Math.max(1, tag.getInt("Duration"));
            this.currentParallel = Math.max(1, tag.getInt("Parallel"));
            this.currentEnergyPerTick = tag.getInt("EnergyPerTick");
        } else {
            this.activeRecipeId = null;
            this.progress = 0;
            this.currentDuration = 0;
        }
        machineData.clear();
        if (tag.contains("MachineData")) {
            deserializeMachineData(tag.getCompound("MachineData"), machineData);
        }
        this.structureDirty = true;
        this.recipeDirty = true;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putBoolean("ClientFormed", status == ValidationResult.Status.FORMED || status == ValidationResult.Status.SUSPENDED);
        tag.putBoolean("ClientWorking", working);
        tag.putInt("ClientRepeat", repeatCount);
        if (spec.itemDisplay().enabled()) {
            ItemStack display = getFirstNonEmptyControllerItem();
            if (!display.isEmpty()) {
                tag.put("DisplayItem", display.saveOptional(registries));
            }
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        applyClientRenderTag(tag, registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            applyClientRenderTag(tag, registries);
        }
    }

    private void applyClientRenderTag(CompoundTag tag, HolderLookup.Provider registries) {
        this.clientFormed = tag.getBoolean("ClientFormed");
        this.clientWorking = tag.getBoolean("ClientWorking");
        this.clientRepeatCount = Math.max(1, tag.getInt("ClientRepeat"));
        if (spec.itemDisplay().enabled()) {
            this.clientDisplayItem = tag.contains("DisplayItem")
                    ? ItemStack.parseOptional(registries, tag.getCompound("DisplayItem"))
                    : ItemStack.EMPTY;
        } else {
            this.clientDisplayItem = ItemStack.EMPTY;
        }
    }

    private ItemStack getFirstNonEmptyControllerItem() {
        for (int i = 0; i < controllerInventory.getSlots(); i++) {
            ItemStack s = controllerInventory.getStackInSlot(i);
            if (!s.isEmpty()) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    private static CompoundTag serializeMachineData(Map<String, Object> map) {
        CompoundTag out = new CompoundTag();
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            String key = entry.getKey();
            Object val = entry.getValue();
            if (key == null || val == null) {
                continue;
            }
            if (val instanceof Boolean b) {
                out.putBoolean(key, b);
            } else if (val instanceof Integer i) {
                out.putInt(key, i);
            } else if (val instanceof Long l) {
                out.putLong(key, l);
            } else if (val instanceof Number n) {
                out.putDouble(key, n.doubleValue());
            } else {
                out.putString(key, String.valueOf(val));
            }
        }
        return out;
    }

    private static void deserializeMachineData(CompoundTag tag, Map<String, Object> map) {
        for (String key : tag.getAllKeys()) {
            byte type = tag.getTagType(key);
            switch (type) {
                case CompoundTag.TAG_BYTE -> map.put(key, tag.getBoolean(key));
                case CompoundTag.TAG_INT -> map.put(key, tag.getInt(key));
                case CompoundTag.TAG_LONG -> map.put(key, tag.getLong(key));
                case CompoundTag.TAG_DOUBLE, CompoundTag.TAG_FLOAT -> map.put(key, tag.getDouble(key));
                case CompoundTag.TAG_STRING -> map.put(key, tag.getString(key));
                default -> {
                }
            }
        }
    }
}
