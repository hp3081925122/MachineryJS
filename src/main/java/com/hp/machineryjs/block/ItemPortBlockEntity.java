package com.hp.machineryjs.block;

import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.ui.PortMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/**
 * 物品输入/输出总线方块实体：提供外部定向 Capability、自动推拉物流与物品掉落保护。
 */
public class ItemPortBlockEntity extends PortBlockEntity {
    private final ItemStackHandler inventory;
    private final IItemHandler externalHandler;

    public ItemPortBlockEntity(BlockPos pos, BlockState state) {
        super(resolveType(state), pos, state);
        this.inventory = new ItemStackHandler(spec.itemSlots()) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                notifyControllersContentChanged();
            }
        };
        this.externalHandler = new ExternalItemHandler(inventory, spec.role() == PortRole.ITEM_INPUT);
    }

    private static net.minecraft.world.level.block.entity.BlockEntityType<?> resolveType(BlockState state) {
        if (state.getBlock() instanceof PortBlock pb && pb.getPortSpec().role() == PortRole.ITEM_OUTPUT) {
            return MachineryRegistries.ITEM_OUTPUT_PORT_BE.get();
        }
        return MachineryRegistries.ITEM_INPUT_PORT_BE.get();
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public IItemHandler getExternalHandler() {
        return externalHandler;
    }

    @Override
    public void onDestroyed(Level lvl, BlockPos pos) {
        if (!lvl.isClientSide) {
            for (int i = 0; i < inventory.getSlots(); i++) {
                ItemStack stack = inventory.getStackInSlot(i);
                if (!stack.isEmpty()) {
                    Containers.dropItemStack(lvl, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
                    inventory.setStackInSlot(i, ItemStack.EMPTY);
                }
            }
        }
        super.onDestroyed(lvl, pos);
    }

    @Override
    protected void performAutoTransfer(Level level, BlockPos pos) {
        if (spec.role() == PortRole.ITEM_INPUT) {
            autoPull(level, pos);
        } else {
            autoPush(level, pos);
        }
    }

    private void autoPull(Level level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = pos.relative(dir);
            if (!level.isLoaded(neighborPos) || level.getBlockEntity(neighborPos) instanceof PortBlockEntity) {
                continue;
            }
            IItemHandler neighbor = level.getCapability(Capabilities.ItemHandler.BLOCK, neighborPos, dir.getOpposite());
            if (neighbor == null) {
                continue;
            }
            for (int slot = 0; slot < neighbor.getSlots(); slot++) {
                ItemStack extractedSim = neighbor.extractItem(slot, 64, true);
                if (extractedSim.isEmpty()) {
                    continue;
                }
                ItemStack remainder = ItemHandlerHelper.insertItemStacked(inventory, extractedSim, true);
                int canMove = extractedSim.getCount() - remainder.getCount();
                if (canMove > 0) {
                    ItemStack actual = neighbor.extractItem(slot, canMove, false);
                    if (!actual.isEmpty()) {
                        ItemHandlerHelper.insertItemStacked(inventory, actual, false);
                        return;
                    }
                }
            }
        }
    }

    private void autoPush(Level level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = pos.relative(dir);
            if (!level.isLoaded(neighborPos) || level.getBlockEntity(neighborPos) instanceof PortBlockEntity) {
                continue;
            }
            IItemHandler neighbor = level.getCapability(Capabilities.ItemHandler.BLOCK, neighborPos, dir.getOpposite());
            if (neighbor == null) {
                continue;
            }
            for (int slot = 0; slot < inventory.getSlots(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                ItemStack remainder = ItemHandlerHelper.insertItemStacked(neighbor, stack.copy(), false);
                int moved = stack.getCount() - remainder.getCount();
                if (moved > 0) {
                    inventory.extractItem(slot, moved, false);
                    return;
                }
            }
        }
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PortMenus.ItemPortMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Items", inventory.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Items")) {
            inventory.deserializeNBT(registries, tag.getCompound("Items"));
        }
    }

    /**
     * 外部物流定向包装：输入总线只允许外部输入，输出总线只允许外部抽取。
     */
    private record ExternalItemHandler(ItemStackHandler delegate, boolean inputOnly) implements IItemHandler {
        @Override
        public int getSlots() {
            return delegate.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return delegate.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return inputOnly ? delegate.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return inputOnly ? ItemStack.EMPTY : delegate.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return delegate.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return inputOnly && delegate.isItemValid(slot, stack);
        }
    }
}
