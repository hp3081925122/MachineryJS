package com.hp.machineryjs.block;

import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.ui.PortMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 流体输入/输出仓方块实体：支持多储罐配置、外部定向 Capability、自动推拉流体与清空操作。
 */
public class FluidPortBlockEntity extends PortBlockEntity {
    private static final int AUTO_TRANSFER_MB = 1000;

    private final FluidTank[] tanks;
    private final IFluidHandler internalHandler;
    private final IFluidHandler externalHandler;
    private LazyOptional<IFluidHandler> fluidCap;

    public FluidPortBlockEntity(BlockPos pos, BlockState state) {
        super(resolveType(state), pos, state);
        this.tanks = new FluidTank[spec.fluidTanks()];
        for (int i = 0; i < tanks.length; i++) {
            tanks[i] = new FluidTank(spec.fluidCapacity()) {
                @Override
                protected void onContentsChanged() {
                    setChanged();
                    notifyControllersContentChanged();
                }
            };
        }
        this.internalHandler = new MultiTankHandler(tanks, true, true);
        boolean isInput = spec.role() == PortRole.FLUID_INPUT;
        this.externalHandler = new MultiTankHandler(tanks, isInput, !isInput);
        this.fluidCap = LazyOptional.of(() -> externalHandler);
    }

    private static net.minecraft.world.level.block.entity.BlockEntityType<?> resolveType(BlockState state) {
        if (state.getBlock() instanceof PortBlock pb && pb.getPortSpec().role() == PortRole.FLUID_OUTPUT) {
            return MachineryRegistries.FLUID_OUTPUT_PORT_BE.get();
        }
        return MachineryRegistries.FLUID_INPUT_PORT_BE.get();
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.FLUID_HANDLER) {
            return fluidCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        fluidCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        fluidCap = LazyOptional.of(() -> externalHandler);
    }

    public int getTankCount() {
        return tanks.length;
    }

    public FluidTank getTank(int index) {
        return tanks[Math.max(0, Math.min(index, tanks.length - 1))];
    }

    public IFluidHandler getInternalHandler() {
        return internalHandler;
    }

    public IFluidHandler getExternalHandler() {
        return externalHandler;
    }

    public void clearTank(int index) {
        if (index >= 0 && index < tanks.length) {
            tanks[index].setFluid(FluidStack.EMPTY);
            setChanged();
            notifyControllersContentChanged();
        }
    }

    @Override
    protected void performAutoTransfer(Level level, BlockPos pos) {
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = pos.relative(dir);
            if (!level.isLoaded(neighborPos)) {
                continue;
            }
            BlockEntity neighborBe = level.getBlockEntity(neighborPos);
            if (neighborBe == null || neighborBe instanceof PortBlockEntity) {
                continue;
            }
            IFluidHandler neighbor = neighborBe.getCapability(ForgeCapabilities.FLUID_HANDLER, dir.getOpposite()).orElse(null);
            if (neighbor == null) {
                continue;
            }
            if (spec.role() == PortRole.FLUID_INPUT) {
                FluidStack moved = FluidUtil.tryFluidTransfer(internalHandler, neighbor, AUTO_TRANSFER_MB, true);
                if (!moved.isEmpty()) {
                    return;
                }
            } else {
                FluidStack moved = FluidUtil.tryFluidTransfer(neighbor, internalHandler, AUTO_TRANSFER_MB, true);
                if (!moved.isEmpty()) {
                    return;
                }
            }
        }
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PortMenus.FluidPortMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ListTag list = new ListTag();
        for (FluidTank tank : tanks) {
            CompoundTag tankTag = new CompoundTag();
            tank.writeToNBT(tankTag);
            list.add(tankTag);
        }
        tag.put("Tanks", list);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        ListTag list = tag.getList("Tanks", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(list.size(), tanks.length); i++) {
            tanks[i].readFromNBT(list.getCompound(i));
        }
    }

    private record MultiTankHandler(FluidTank[] tanks, boolean allowFill, boolean allowDrain) implements IFluidHandler {
        @Override
        public int getTanks() {
            return tanks.length;
        }

        @Override
        public @NotNull FluidStack getFluidInTank(int tank) {
            return tank >= 0 && tank < tanks.length ? tanks[tank].getFluid() : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank >= 0 && tank < tanks.length ? tanks[tank].getCapacity() : 0;
        }

        @Override
        public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
            return allowFill && tank >= 0 && tank < tanks.length && tanks[tank].isFluidValid(stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (!allowFill || resource.isEmpty()) {
                return 0;
            }
            int remaining = resource.getAmount();
            // 优先填充已存在同种流体的储罐，再填充空罐
            for (FluidTank tank : tanks) {
                if (!tank.isEmpty() && tank.getFluid().isFluidEqual(resource)) {
                    int filled = tank.fill(new FluidStack(resource, remaining), action);
                    remaining -= filled;
                    if (remaining <= 0) {
                        return resource.getAmount();
                    }
                }
            }
            for (FluidTank tank : tanks) {
                if (tank.isEmpty()) {
                    int filled = tank.fill(new FluidStack(resource, remaining), action);
                    remaining -= filled;
                    if (remaining <= 0) {
                        return resource.getAmount();
                    }
                }
            }
            return resource.getAmount() - remaining;
        }

        @Override
        public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
            if (!allowDrain || resource.isEmpty()) {
                return FluidStack.EMPTY;
            }
            int needed = resource.getAmount();
            FluidStack drainedTotal = FluidStack.EMPTY;
            for (FluidTank tank : tanks) {
                if (!tank.isEmpty() && tank.getFluid().isFluidEqual(resource)) {
                    FluidStack drained = tank.drain(new FluidStack(resource, needed), action);
                    if (!drained.isEmpty()) {
                        if (drainedTotal.isEmpty()) {
                            drainedTotal = drained.copy();
                        } else {
                            drainedTotal.grow(drained.getAmount());
                        }
                        needed -= drained.getAmount();
                        if (needed <= 0) {
                            break;
                        }
                    }
                }
            }
            return drainedTotal;
        }

        @Override
        public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
            if (!allowDrain || maxDrain <= 0) {
                return FluidStack.EMPTY;
            }
            for (FluidTank tank : tanks) {
                if (!tank.isEmpty()) {
                    return tank.drain(maxDrain, action);
                }
            }
            return FluidStack.EMPTY;
        }
    }
}
