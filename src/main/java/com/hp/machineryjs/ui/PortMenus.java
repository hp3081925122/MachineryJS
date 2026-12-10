package com.hp.machineryjs.ui;

import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.block.EnergyPortBlockEntity;
import com.hp.machineryjs.block.FluidPortBlockEntity;
import com.hp.machineryjs.block.ItemPortBlockEntity;
import com.hp.machineryjs.block.PortBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

/**
 * 物品、流体、FE 能量三类仓室的内置菜单实现。
 */
public final class PortMenus {
    private PortMenus() {
    }

    /**
     * 物品输入/输出总线菜单：根据槽位数自动排布 1~6 行，支持自动推拉开关。
     */
    public static class ItemPortMenu extends AbstractContainerMenu {
        private final BlockPos pos;
        private final @Nullable ItemPortBlockEntity port;
        private final int portSlots;
        private final int columns;
        private final int rows;
        private final ContainerData data;

        public static ItemPortMenu fromNetwork(int id, Inventory inv, FriendlyByteBuf buf) {
            BlockPos pos = buf.readBlockPos();
            ItemPortBlockEntity be = inv.player.level().getBlockEntity(pos) instanceof ItemPortBlockEntity p ? p : null;
            return new ItemPortMenu(id, inv, pos, be);
        }

        public ItemPortMenu(int id, Inventory inv, ItemPortBlockEntity port) {
            this(id, inv, port.getBlockPos(), port);
        }

        private ItemPortMenu(int id, Inventory inv, BlockPos pos, @Nullable ItemPortBlockEntity port) {
            super(MachineryRegistries.ITEM_PORT_MENU.get(), id);
            this.pos = pos;
            this.port = port;
            this.portSlots = port != null ? port.getInventory().getSlots() : 9;
            this.columns = Math.min(9, Math.max(1, portSlots <= 4 ? portSlots : (portSlots <= 9 ? Math.min(portSlots, 9) : 9)));
            this.rows = (int) Math.ceil(portSlots / (double) columns);
            // 客户端菜单必须使用可写入的 SimpleContainerData 承接服务端同步包，不能直接读取未同步的客户端方块实体
            boolean clientSide = inv.player.level().isClientSide;
            this.data = (!clientSide && port != null) ? new PortAutoData(port) : new SimpleContainerData(1);
            addDataSlots(data);

            int startX = 8 + (162 - columns * 18) / 2;
            int startY = 22;
            if (port != null) {
                for (int i = 0; i < portSlots; i++) {
                    int r = i / columns;
                    int c = i % columns;
                    addSlot(new SlotItemHandler(port.getInventory(), i, startX + c * 18 + 1, startY + r * 18 + 1));
                }
            }

            int invY = getPlayerInvY();
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, invY + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col, 8 + col * 18, invY + 58));
            }
        }

        public BlockPos getPos() {
            return pos;
        }

        public int getPortSlots() {
            return portSlots;
        }

        public int getColumns() {
            return columns;
        }

        public int getRows() {
            return rows;
        }

        public int getPlayerInvY() {
            return 22 + rows * 18 + 14;
        }

        public boolean isAutoTransferEnabled() {
            return data.get(0) != 0;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            if (index < 0 || index >= slots.size()) {
                return ItemStack.EMPTY;
            }
            Slot slot = slots.get(index);
            if (!slot.hasItem()) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = slot.getItem();
            ItemStack copy = stack.copy();
            if (index < portSlots) {
                if (!moveItemStackTo(stack, portSlots, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, 0, portSlots, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            return copy;
        }

        @Override
        public boolean stillValid(Player player) {
            return port != null && !port.isRemoved() && player.distanceToSqr(pos.getCenter()) <= 64.0;
        }
    }

    /**
     * 流体输入/输出仓菜单：同步 1~4 个储罐的流体 ID、余量与容量，支持清空与自动推拉开关。
     */
    public static class FluidPortMenu extends AbstractContainerMenu {
        private final BlockPos pos;
        private final @Nullable FluidPortBlockEntity port;
        private final int tankCount;
        private final ContainerData data;

        public static FluidPortMenu fromNetwork(int id, Inventory inv, FriendlyByteBuf buf) {
            BlockPos pos = buf.readBlockPos();
            FluidPortBlockEntity be = inv.player.level().getBlockEntity(pos) instanceof FluidPortBlockEntity p ? p : null;
            return new FluidPortMenu(id, inv, pos, be);
        }

        public FluidPortMenu(int id, Inventory inv, FluidPortBlockEntity port) {
            this(id, inv, port.getBlockPos(), port);
        }

        private FluidPortMenu(int id, Inventory inv, BlockPos pos, @Nullable FluidPortBlockEntity port) {
            super(MachineryRegistries.FLUID_PORT_MENU.get(), id);
            this.pos = pos;
            this.port = port;
            this.tankCount = port != null ? port.getTankCount() : 1;
            // 每储罐占 5 个槽（fluidRawId, amountLo, amountHi, capacityLo, capacityHi）+ 末位 1 个自动推拉开关，避免 16 位截断
            int dataCount = tankCount * 5 + 1;
            boolean clientSide = inv.player.level().isClientSide;
            this.data = (!clientSide && port != null) ? new FluidPortData(port, tankCount) : new SimpleContainerData(dataCount);
            addDataSlots(data);

            int invY = 92;
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, invY + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col, 8 + col * 18, invY + 58));
            }
        }

        public BlockPos getPos() {
            return pos;
        }

        public int getTankCount() {
            return tankCount;
        }

        public FluidStack getTankFluid(int idx) {
            int base = idx * 5;
            int rawId = data.get(base);
            int amount = unpackInt(data.get(base + 1), data.get(base + 2));
            if (rawId < 0 || amount <= 0) {
                return FluidStack.EMPTY;
            }
            Fluid fluid = BuiltInRegistries.FLUID.byId(rawId);
            return fluid == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(fluid, amount);
        }

        public int getTankCapacity(int idx) {
            int base = idx * 5;
            return Math.max(1, unpackInt(data.get(base + 3), data.get(base + 4)));
        }

        public boolean isAutoTransferEnabled() {
            return data.get(tankCount * 5) != 0;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return port != null && !port.isRemoved() && player.distanceToSqr(pos.getCenter()) <= 64.0;
        }
    }

    /**
     * FE 能量输入/输出仓菜单：同步当前电量、容量、最大传输速率与自动输出开关。
     */
    public static class EnergyPortMenu extends AbstractContainerMenu {
        private final BlockPos pos;
        private final @Nullable EnergyPortBlockEntity port;
        private final ContainerData data;

        public static EnergyPortMenu fromNetwork(int id, Inventory inv, FriendlyByteBuf buf) {
            BlockPos pos = buf.readBlockPos();
            EnergyPortBlockEntity be = inv.player.level().getBlockEntity(pos) instanceof EnergyPortBlockEntity p ? p : null;
            return new EnergyPortMenu(id, inv, pos, be);
        }

        public EnergyPortMenu(int id, Inventory inv, EnergyPortBlockEntity port) {
            this(id, inv, port.getBlockPos(), port);
        }

        private EnergyPortMenu(int id, Inventory inv, BlockPos pos, @Nullable EnergyPortBlockEntity port) {
            super(MachineryRegistries.ENERGY_PORT_MENU.get(), id);
            this.pos = pos;
            this.port = port;
            // 用高低 16 位分拆同步 32 位 int（避免 ContainerData 16 位截断），客户端必须使用 SimpleContainerData 承接同步值
            boolean clientSide = inv.player.level().isClientSide;
            this.data = (!clientSide && port != null) ? new EnergyPortData(port) : new SimpleContainerData(7);
            addDataSlots(data);

            int invY = 92;
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, invY + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col, 8 + col * 18, invY + 58));
            }
        }

        public BlockPos getPos() {
            return pos;
        }

        public int getEnergyStored() {
            return unpackInt(data.get(0), data.get(1));
        }

        public int getMaxEnergyStored() {
            return Math.max(1, unpackInt(data.get(2), data.get(3)));
        }

        public int getMaxTransfer() {
            return unpackInt(data.get(4), data.get(5));
        }

        public boolean isAutoTransferEnabled() {
            return data.get(6) != 0;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return port != null && !port.isRemoved() && player.distanceToSqr(pos.getCenter()) <= 64.0;
        }
    }

    private static int unpackInt(int low, int high) {
        return (low & 0xFFFF) | ((high & 0xFFFF) << 16);
    }

    private record PortAutoData(PortBlockEntity port) implements ContainerData {
        @Override
        public int get(int index) {
            return index == 0 && port.isAutoTransferEnabled() ? 1 : 0;
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 1;
        }
    }

    private record FluidPortData(FluidPortBlockEntity port, int tankCount) implements ContainerData {
        @Override
        public int get(int index) {
            if (index == tankCount * 5) {
                return port.isAutoTransferEnabled() ? 1 : 0;
            }
            int t = index / 5;
            int f = index % 5;
            var tank = port.getTank(t);
            return switch (f) {
                case 0 -> tank.isEmpty() ? -1 : BuiltInRegistries.FLUID.getId(tank.getFluid().getFluid());
                case 1 -> tank.getFluidAmount() & 0xFFFF;
                case 2 -> (tank.getFluidAmount() >>> 16) & 0xFFFF;
                case 3 -> tank.getCapacity() & 0xFFFF;
                case 4 -> (tank.getCapacity() >>> 16) & 0xFFFF;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return tankCount * 5 + 1;
        }
    }

    private record EnergyPortData(EnergyPortBlockEntity port) implements ContainerData {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> port.getEnergyStored() & 0xFFFF;
                case 1 -> (port.getEnergyStored() >>> 16) & 0xFFFF;
                case 2 -> port.getMaxEnergyStored() & 0xFFFF;
                case 3 -> (port.getMaxEnergyStored() >>> 16) & 0xFFFF;
                case 4 -> port.getMaxEnergyTransfer() & 0xFFFF;
                case 5 -> (port.getMaxEnergyTransfer() >>> 16) & 0xFFFF;
                case 6 -> port.isAutoTransferEnabled() ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 7;
        }
    }
}
