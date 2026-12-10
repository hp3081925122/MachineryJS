package com.hp.machineryjs.block;

import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.port.PortSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 多方块仓室方块实体抽象基类：托管控制器绑定归属、自动推拉开关与内容变动通知。
 */
public abstract class PortBlockEntity extends BlockEntity implements MenuProvider {
    private static final int AUTO_TRANSFER_INTERVAL = 10;

    protected final PortSpec spec;
    private final Set<BlockPos> boundControllers = new HashSet<>();
    protected boolean autoTransferEnabled;
    private int tickOffset;

    protected PortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.spec = state.getBlock() instanceof PortBlock portBlock
                ? portBlock.getPortSpec()
                : new PortSpec(PortRole.ITEM_INPUT, 9, 16000, 1, 100000, 4096, false, "");
        this.autoTransferEnabled = spec.defaultAutoTransfer();
        this.tickOffset = Math.floorMod(pos.hashCode(), AUTO_TRANSFER_INTERVAL);
    }

    public PortSpec getSpec() {
        return spec;
    }

    public PortRole getRole() {
        return spec.role();
    }

    public boolean isAutoTransferEnabled() {
        return autoTransferEnabled;
    }

    public void setAutoTransferEnabled(boolean enabled) {
        if (this.autoTransferEnabled != enabled) {
            this.autoTransferEnabled = enabled;
            setChanged();
        }
    }

    public void bindController(BlockPos controllerPos) {
        boundControllers.add(controllerPos.immutable());
    }

    public void unbindController(BlockPos controllerPos) {
        boundControllers.remove(controllerPos);
    }

    public Set<BlockPos> getBoundControllers() {
        return Collections.unmodifiableSet(boundControllers);
    }

    /**
     * 检查该仓室是否已被其他活跃且已成型的控制器独占占用。
     */
    public boolean isOccupiedByOther(BlockPos selfController) {
        if (level == null || boundControllers.isEmpty()) {
            return false;
        }
        boundControllers.removeIf(pos -> !level.isLoaded(pos)
                || !(level.getBlockEntity(pos) instanceof ControllerBlockEntity ctrl)
                || !ctrl.isFormed());
        for (BlockPos other : boundControllers) {
            if (!other.equals(selfController)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 仓室内物品/流体/能量变化时通知所有已绑定控制器，触发配方重新检查（空闲机器零开销短路的关键）。
     */
    protected void notifyControllersContentChanged() {
        if (level == null || level.isClientSide || boundControllers.isEmpty()) {
            return;
        }
        for (BlockPos ctrlPos : Set.copyOf(boundControllers)) {
            if (level.isLoaded(ctrlPos) && level.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity ctrl) {
                ctrl.markRecipeDirty();
            }
        }
    }

    /**
     * 仓室方块被移除时通知绑定控制器标脏，并交由子类掉落内部物品。
     */
    public void onDestroyed(Level lvl, BlockPos pos) {
        if (!lvl.isClientSide) {
            for (BlockPos ctrlPos : Set.copyOf(boundControllers)) {
                if (lvl.isLoaded(ctrlPos) && lvl.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity ctrl) {
                    ctrl.markStructureDirty();
                }
            }
            boundControllers.clear();
        }
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, PortBlockEntity be) {
        if (!be.autoTransferEnabled) {
            return;
        }
        if ((level.getGameTime() + be.tickOffset) % AUTO_TRANSFER_INTERVAL != 0) {
            return;
        }
        be.performAutoTransfer(level, pos);
    }

    protected abstract void performAutoTransfer(Level level, BlockPos pos);

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("AutoTransfer", autoTransferEnabled);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("AutoTransfer")) {
            this.autoTransferEnabled = tag.getBoolean("AutoTransfer");
        }
    }
}
