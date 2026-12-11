package com.hp.machineryjs.block;

import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.ui.PortMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 物品输入/输出总线方块实体：提供外部定向 Capability、自动推拉物流、基座 3D 悬浮物品同步与掉落保护。
 */
public class ItemPortBlockEntity extends PortBlockEntity {
    private final ItemStackHandler inventory;
    private final IItemHandler externalHandler;
    private LazyOptional<IItemHandler> itemCap;

    public ItemPortBlockEntity(BlockPos pos, BlockState state) {
        super(resolveType(state), pos, state);
        this.inventory = new ItemStackHandler(spec.itemSlots()) {
            @Override
            public int getSlotLimit(int slot) {
                return spec.slotLimit();
            }

            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
                notifyControllersContentChanged();
                if (spec.itemDisplay().enabled() && level != null && !level.isClientSide) {
                    BlockState self = getBlockState();
                    level.sendBlockUpdated(worldPosition, self, self, Block.UPDATE_CLIENTS);
                }
            }
        };
        this.externalHandler = new ExternalItemHandler(inventory, spec.role() == PortRole.ITEM_INPUT);
        this.itemCap = LazyOptional.of(() -> externalHandler);
    }

    private static net.minecraft.world.level.block.entity.BlockEntityType<?> resolveType(BlockState state) {
        if (state.getBlock() instanceof PortBlock pb && pb.getPortSpec().role() == PortRole.ITEM_OUTPUT) {
            return MachineryRegistries.ITEM_OUTPUT_PORT_BE.get();
        }
        return MachineryRegistries.ITEM_INPUT_PORT_BE.get();
    }

    @Override
    public AABB getRenderBoundingBox() {
        if (spec.itemDisplay().enabled()) {
            return new AABB(worldPosition).inflate(1.5, 2.5, 1.5);
        }
        return super.getRenderBoundingBox();
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ITEM_HANDLER) {
            return itemCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        itemCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        itemCap = LazyOptional.of(() -> externalHandler);
    }

    public ItemStackHandler getInventory() {
        return inventory;
    }

    public IItemHandler getExternalHandler() {
        return externalHandler;
    }

    /**
     * 获取用于在方块上方 3D 悬浮展示的首个非空物品。
     */
    public ItemStack getDisplayStack() {
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack s = inventory.getStackInSlot(i);
            if (!s.isEmpty()) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * 世界内右键直接放入物品（仅用于开启 worldInteraction 的物品输入仓/祭坛基座）。
     */
    public boolean tryWorldInsert(Player player, InteractionHand hand, ItemStack held) {
        if (held.isEmpty() || spec.role() != PortRole.ITEM_INPUT) {
            return false;
        }
        ItemStack toInsert = spec.slotLimit() == 1 ? held.copyWithCount(1) : held.copy();
        ItemStack remainder = ItemHandlerHelper.insertItemStacked(inventory, toInsert, false);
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
     * 世界内右键直接取出物品（后进先出，适用于输入基座与输出基座）。
     */
    public boolean tryWorldExtract(Player player, InteractionHand hand) {
        for (int i = inventory.getSlots() - 1; i >= 0; i--) {
            ItemStack existing = inventory.getStackInSlot(i);
            if (existing.isEmpty()) {
                continue;
            }
            ItemStack extracted = inventory.extractItem(i, existing.getCount(), false);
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
            if (!level.isLoaded(neighborPos)) {
                continue;
            }
            BlockEntity neighborBe = level.getBlockEntity(neighborPos);
            if (neighborBe == null || neighborBe instanceof PortBlockEntity) {
                continue;
            }
            IItemHandler neighbor = neighborBe.getCapability(ForgeCapabilities.ITEM_HANDLER, dir.getOpposite()).orElse(null);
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
            if (!level.isLoaded(neighborPos)) {
                continue;
            }
            BlockEntity neighborBe = level.getBlockEntity(neighborPos);
            if (neighborBe == null || neighborBe instanceof PortBlockEntity) {
                continue;
            }
            IItemHandler neighbor = neighborBe.getCapability(ForgeCapabilities.ITEM_HANDLER, dir.getOpposite()).orElse(null);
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
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("Items", inventory.serializeNBT());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.contains("Items")) {
            inventory.deserializeNBT(tag.getCompound("Items"));
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        if (spec.itemDisplay().enabled()) {
            tag.put("Items", inventory.serializeNBT());
        }
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        if (tag.contains("Items")) {
            inventory.deserializeNBT(tag.getCompound("Items"));
        }
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return spec.itemDisplay().enabled() ? ClientboundBlockEntityDataPacket.create(this) : null;
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt) {
        CompoundTag tag = pkt.getTag();
        if (tag != null && tag.contains("Items")) {
            inventory.deserializeNBT(tag.getCompound("Items"));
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
