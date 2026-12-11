package com.hp.machineryjs.block;

import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.ui.PortMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * FE 能量输入/输出仓方块实体：支持定向外部 Capability、输出仓自动推送电量与控制器唤醒。
 */
public class EnergyPortBlockEntity extends PortBlockEntity {
    private int energy;
    private final IEnergyStorage externalStorage;
    private LazyOptional<IEnergyStorage> energyCap;

    public EnergyPortBlockEntity(BlockPos pos, BlockState state) {
        super(resolveType(state), pos, state);
        this.externalStorage = new ExternalEnergyStorage(this, spec.role() == PortRole.ENERGY_INPUT);
        this.energyCap = LazyOptional.of(() -> externalStorage);
    }

    private static net.minecraft.world.level.block.entity.BlockEntityType<?> resolveType(BlockState state) {
        if (state.getBlock() instanceof PortBlock pb && pb.getPortSpec().role() == PortRole.ENERGY_OUTPUT) {
            return MachineryRegistries.ENERGY_OUTPUT_PORT_BE.get();
        }
        return MachineryRegistries.ENERGY_INPUT_PORT_BE.get();
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY) {
            return energyCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> externalStorage);
    }

    public int getEnergyStored() {
        return energy;
    }

    public int getMaxEnergyStored() {
        return spec.energyCapacity();
    }

    public int getMaxEnergyTransfer() {
        return spec.maxEnergyTransfer();
    }

    public IEnergyStorage getExternalStorage() {
        return externalStorage;
    }

    /**
     * 供多方块机器内部扣除 FE 能量。
     */
    public int extractInternal(int maxExtract, boolean simulate) {
        if (maxExtract <= 0 || energy <= 0) {
            return 0;
        }
        int extracted = Math.min(energy, maxExtract);
        if (!simulate && extracted > 0) {
            energy -= extracted;
            setChanged();
        }
        return extracted;
    }

    /**
     * 供多方块机器内部产出 FE 能量（发电类配方）。
     */
    public int receiveInternal(int maxReceive, boolean simulate) {
        if (maxReceive <= 0 || energy >= spec.energyCapacity()) {
            return 0;
        }
        int received = Math.min(spec.energyCapacity() - energy, maxReceive);
        if (!simulate && received > 0) {
            energy += received;
            setChanged();
        }
        return received;
    }

    private int receiveExternal(int maxReceive, boolean simulate) {
        if (spec.role() != PortRole.ENERGY_INPUT || maxReceive <= 0) {
            return 0;
        }
        int received = Math.min(spec.energyCapacity() - energy, Math.min(spec.maxEnergyTransfer(), maxReceive));
        if (!simulate && received > 0) {
            boolean wasEmpty = energy == 0;
            energy += received;
            setChanged();
            if (wasEmpty) {
                notifyControllersContentChanged();
            }
        }
        return received;
    }

    private int extractExternal(int maxExtract, boolean simulate) {
        if (spec.role() != PortRole.ENERGY_OUTPUT || maxExtract <= 0) {
            return 0;
        }
        int extracted = Math.min(energy, Math.min(spec.maxEnergyTransfer(), maxExtract));
        if (!simulate && extracted > 0) {
            boolean wasFull = energy >= spec.energyCapacity();
            energy -= extracted;
            setChanged();
            if (wasFull) {
                notifyControllersContentChanged();
            }
        }
        return extracted;
    }

    @Override
    protected void performAutoTransfer(Level level, BlockPos pos) {
        if (spec.role() != PortRole.ENERGY_OUTPUT || energy <= 0) {
            return;
        }
        for (Direction dir : Direction.values()) {
            if (energy <= 0) {
                return;
            }
            BlockPos neighborPos = pos.relative(dir);
            if (!level.isLoaded(neighborPos)) {
                continue;
            }
            BlockEntity neighborBe = level.getBlockEntity(neighborPos);
            if (neighborBe == null || neighborBe instanceof PortBlockEntity) {
                continue;
            }
            IEnergyStorage neighbor = neighborBe.getCapability(ForgeCapabilities.ENERGY, dir.getOpposite()).orElse(null);
            if (neighbor == null || !neighbor.canReceive()) {
                continue;
            }
            int toSend = Math.min(energy, spec.maxEnergyTransfer());
            int accepted = neighbor.receiveEnergy(toSend, false);
            if (accepted > 0) {
                energy -= accepted;
                setChanged();
                notifyControllersContentChanged();
            }
        }
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PortMenus.EnergyPortMenu(containerId, playerInventory, this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Energy", energy);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.energy = Math.max(0, Math.min(spec.energyCapacity(), tag.getInt("Energy")));
    }

    private record ExternalEnergyStorage(EnergyPortBlockEntity owner, boolean inputOnly) implements IEnergyStorage {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            return inputOnly ? owner.receiveExternal(toReceive, simulate) : 0;
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return inputOnly ? 0 : owner.extractExternal(toExtract, simulate);
        }

        @Override
        public int getEnergyStored() {
            return owner.getEnergyStored();
        }

        @Override
        public int getMaxEnergyStored() {
            return owner.getMaxEnergyStored();
        }

        @Override
        public boolean canExtract() {
            return !inputOnly;
        }

        @Override
        public boolean canReceive() {
            return inputOnly;
        }
    }
}
