package com.hp.machineryjs.recipe;

import com.hp.machineryjs.block.EnergyPortBlockEntity;
import com.hp.machineryjs.block.FluidPortBlockEntity;
import com.hp.machineryjs.block.ItemPortBlockEntity;
import com.hp.machineryjs.port.PortRole;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 已成型多方块的仓室聚合器：
 * 统一跨多个输入/输出物品总线、流体仓与能量仓执行并行度测算、原子扣料、产出落仓与 UI 汇总快照采集。
 */
public final class MultiblockPortAggregator {
    private final List<ItemPortBlockEntity> itemInputs;
    private final List<ItemPortBlockEntity> itemOutputs;
    private final List<FluidPortBlockEntity> fluidInputs;
    private final List<FluidPortBlockEntity> fluidOutputs;
    private final List<EnergyPortBlockEntity> energyInputs;
    private final List<EnergyPortBlockEntity> energyOutputs;

    private MultiblockPortAggregator(
            List<ItemPortBlockEntity> itemInputs,
            List<ItemPortBlockEntity> itemOutputs,
            List<FluidPortBlockEntity> fluidInputs,
            List<FluidPortBlockEntity> fluidOutputs,
            List<EnergyPortBlockEntity> energyInputs,
            List<EnergyPortBlockEntity> energyOutputs
    ) {
        this.itemInputs = itemInputs;
        this.itemOutputs = itemOutputs;
        this.fluidInputs = fluidInputs;
        this.fluidOutputs = fluidOutputs;
        this.energyInputs = energyInputs;
        this.energyOutputs = energyOutputs;
    }

    public static MultiblockPortAggregator collect(Level level, Map<PortRole, List<BlockPos>> boundPorts) {
        List<ItemPortBlockEntity> itemIn = new ArrayList<>();
        List<ItemPortBlockEntity> itemOut = new ArrayList<>();
        List<FluidPortBlockEntity> fluidIn = new ArrayList<>();
        List<FluidPortBlockEntity> fluidOut = new ArrayList<>();
        List<EnergyPortBlockEntity> energyIn = new ArrayList<>();
        List<EnergyPortBlockEntity> energyOut = new ArrayList<>();

        collectRole(level, boundPorts, PortRole.ITEM_INPUT, ItemPortBlockEntity.class, itemIn);
        collectRole(level, boundPorts, PortRole.ITEM_OUTPUT, ItemPortBlockEntity.class, itemOut);
        collectRole(level, boundPorts, PortRole.FLUID_INPUT, FluidPortBlockEntity.class, fluidIn);
        collectRole(level, boundPorts, PortRole.FLUID_OUTPUT, FluidPortBlockEntity.class, fluidOut);
        collectRole(level, boundPorts, PortRole.ENERGY_INPUT, EnergyPortBlockEntity.class, energyIn);
        collectRole(level, boundPorts, PortRole.ENERGY_OUTPUT, EnergyPortBlockEntity.class, energyOut);

        return new MultiblockPortAggregator(itemIn, itemOut, fluidIn, fluidOut, energyIn, energyOut);
    }

    private static <T> void collectRole(Level level, Map<PortRole, List<BlockPos>> map, PortRole role, Class<T> type, List<T> target) {
        List<BlockPos> positions = map.get(role);
        if (positions == null || positions.isEmpty()) {
            return;
        }
        for (BlockPos pos : positions) {
            if (level.isLoaded(pos) && type.isInstance(level.getBlockEntity(pos))) {
                target.add(type.cast(level.getBlockEntity(pos)));
            }
        }
    }

    public long getTotalInputEnergy() {
        long sum = 0L;
        for (EnergyPortBlockEntity port : energyInputs) {
            sum += port.getEnergyStored();
        }
        return sum;
    }

    public long getMaxInputEnergy() {
        long sum = 0L;
        for (EnergyPortBlockEntity port : energyInputs) {
            sum += port.getMaxEnergyStored();
        }
        return sum;
    }

    public long getTotalOutputEnergy() {
        long sum = 0L;
        for (EnergyPortBlockEntity port : energyOutputs) {
            sum += port.getEnergyStored();
        }
        return sum;
    }

    public long getMaxOutputEnergy() {
        long sum = 0L;
        for (EnergyPortBlockEntity port : energyOutputs) {
            sum += port.getMaxEnergyStored();
        }
        return sum;
    }

    public record FluidTankSnapshot(FluidStack fluid, int capacity) {
    }

    public List<FluidTankSnapshot> snapshotFluidTanks(boolean outputMode) {
        List<FluidPortBlockEntity> ports = outputMode ? fluidOutputs : fluidInputs;
        List<FluidTankSnapshot> list = new ArrayList<>();
        for (FluidPortBlockEntity port : ports) {
            for (int i = 0; i < port.getTankCount(); i++) {
                var tank = port.getTank(i);
                list.add(new FluidTankSnapshot(tank.getFluid().copy(), tank.getCapacity()));
            }
        }
        return list;
    }

    /**
     * 计算指定配方在当前仓室余量下可执行的最大并行批次数（0 表示材料/空间/一次性电量不足）。
     */
    public int computeMaxParallel(MultiblockRecipe recipe, int requestedMaxParallel, int energyPerTickEffective, int energyTotalEffective) {
        int maxP = Math.max(1, requestedMaxParallel);

        // 1. 校验一次性启动耗电与单 tick 耗电/发电余量
        if (energyTotalEffective > 0) {
            long stored = getTotalInputEnergy();
            int byTotal = (int) Math.min(maxP, stored / energyTotalEffective);
            if (byTotal <= 0) {
                return 0;
            }
            maxP = Math.min(maxP, byTotal);
        }
        if (energyPerTickEffective > 0) {
            if (getMaxInputEnergy() <= 0 || getTotalInputEnergy() < energyPerTickEffective) {
                return 0;
            }
            maxP = (int) Math.min(maxP, Math.max(1L, getTotalInputEnergy() / energyPerTickEffective));
        } else if (energyPerTickEffective < 0) {
            long freeOut = getMaxOutputEnergy() - getTotalOutputEnergy();
            if (freeOut < -energyPerTickEffective) {
                return 0;
            }
        }

        // 2. 在物品输入克隆快照上逐批测算可匹配的并行数（避免同标签多原料互相抢占）
        List<ItemStack> simItemInputs = cloneItemInputs();
        List<FluidStack> simFluidInputs = cloneFluidInputs();

        int affordable = 0;
        for (int batch = 0; batch < maxP; batch++) {
            if (!tryConsumeItemsSimulated(recipe.itemInputs(), simItemInputs)) {
                break;
            }
            if (!tryConsumeFluidsSimulated(recipe.fluidInputs(), simFluidInputs)) {
                break;
            }
            affordable++;
        }
        if (affordable <= 0) {
            return 0;
        }

        // 3. 反向校验输出仓是否能完整容纳 affordable 批次的确定与概率产出（最坏全中情形）
        while (affordable > 0 && !canFitOutputs(recipe, affordable)) {
            affordable--;
        }
        return affordable;
    }

    /**
     * 正式扣除 parallel 批次配方输入（催化项仅检验存在不扣除，概率消耗项按批次独立掷骰）。
     */
    public void consumeInputs(MultiblockRecipe recipe, int parallel, int energyTotalEffective, RandomSource random) {
        if (energyTotalEffective > 0) {
            consumeEnergy((long) energyTotalEffective * parallel);
        }
        for (SizedItemInput input : recipe.itemInputs()) {
            if (input.isCatalyst()) {
                continue;
            }
            int toConsume = 0;
            for (int b = 0; b < parallel; b++) {
                if (input.chance() >= 1.0F || random.nextFloat() < input.chance()) {
                    toConsume += input.count();
                }
            }
            if (toConsume > 0) {
                extractMatchingItems(input, toConsume);
            }
        }
        for (SizedFluidInput input : recipe.fluidInputs()) {
            if (input.isCatalyst()) {
                continue;
            }
            int toDrain = 0;
            for (int b = 0; b < parallel; b++) {
                if (input.chance() >= 1.0F || random.nextFloat() < input.chance()) {
                    toDrain += input.amount();
                }
            }
            if (toDrain > 0) {
                drainMatchingFluids(input, toDrain);
            }
        }
    }

    /**
     * 向输出仓写入配方产物（按批次掷概率骰）。
     */
    public void produceOutputs(MultiblockRecipe recipe, int parallel, RandomSource random) {
        for (ChanceItemOutput out : recipe.itemOutputs()) {
            int totalCount = 0;
            for (int b = 0; b < parallel; b++) {
                if (out.chance() >= 1.0F || random.nextFloat() < out.chance()) {
                    totalCount += out.stack().getCount();
                }
            }
            if (totalCount > 0) {
                insertItemOutput(out.stack(), totalCount);
            }
        }
        for (ChanceFluidOutput out : recipe.fluidOutputs()) {
            int totalMb = 0;
            for (int b = 0; b < parallel; b++) {
                if (out.chance() >= 1.0F || random.nextFloat() < out.chance()) {
                    totalMb += out.stack().getAmount();
                }
            }
            if (totalMb > 0) {
                insertFluidOutput(new FluidStack(out.stack(), totalMb));
            }
        }
    }

    public boolean consumeEnergy(long amount) {
        if (amount <= 0L) {
            return true;
        }
        if (getTotalInputEnergy() < amount) {
            return false;
        }
        long remaining = amount;
        for (EnergyPortBlockEntity port : energyInputs) {
            int take = (int) Math.min(Integer.MAX_VALUE, remaining);
            remaining -= port.extractInternal(take, false);
            if (remaining <= 0L) {
                return true;
            }
        }
        return remaining <= 0L;
    }

    public boolean produceEnergy(long amount) {
        if (amount <= 0L) {
            return true;
        }
        long free = getMaxOutputEnergy() - getTotalOutputEnergy();
        if (free < amount) {
            return false;
        }
        long remaining = amount;
        for (EnergyPortBlockEntity port : energyOutputs) {
            int put = (int) Math.min(Integer.MAX_VALUE, remaining);
            remaining -= port.receiveInternal(put, false);
            if (remaining <= 0L) {
                return true;
            }
        }
        return remaining <= 0L;
    }

    public boolean canFitOutputs(MultiblockRecipe recipe, int parallel) {
        if (!recipe.itemOutputs().isEmpty()) {
            if (itemOutputs.isEmpty()) {
                return false;
            }
            List<ItemStackHandler> clones = new ArrayList<>(itemOutputs.size());
            for (ItemPortBlockEntity port : itemOutputs) {
                ItemStackHandler inv = port.getInventory();
                int slotLimit = port.getSpec().slotLimit();
                ItemStackHandler copy = new ItemStackHandler(inv.getSlots()) {
                    @Override
                    public int getSlotLimit(int slot) {
                        return slotLimit;
                    }
                };
                for (int s = 0; s < inv.getSlots(); s++) {
                    copy.setStackInSlot(s, inv.getStackInSlot(s).copy());
                }
                clones.add(copy);
            }
            for (ChanceItemOutput out : recipe.itemOutputs()) {
                int remaining = out.stack().getCount() * parallel;
                int maxStack = Math.max(1, out.stack().getMaxStackSize());
                while (remaining > 0) {
                    int batchCount = Math.min(remaining, maxStack);
                    ItemStack toInsert = out.stack().copyWithCount(batchCount);
                    for (ItemStackHandler copy : clones) {
                        toInsert = ItemHandlerHelper.insertItemStacked(copy, toInsert, false);
                        if (toInsert.isEmpty()) {
                            break;
                        }
                    }
                    if (!toInsert.isEmpty()) {
                        return false;
                    }
                    remaining -= batchCount;
                }
            }
        }

        if (!recipe.fluidOutputs().isEmpty()) {
            if (fluidOutputs.isEmpty()) {
                return false;
            }
            List<FluidTankSim> tankSims = new ArrayList<>();
            for (FluidPortBlockEntity port : fluidOutputs) {
                for (int i = 0; i < port.getTankCount(); i++) {
                    var tank = port.getTank(i);
                    tankSims.add(new FluidTankSim(tank.getFluid().copy(), tank.getCapacity()));
                }
            }
            for (ChanceFluidOutput out : recipe.fluidOutputs()) {
                int remaining = out.stack().getAmount() * parallel;
                // 先灌同种流体储罐，再灌空罐
                for (FluidTankSim sim : tankSims) {
                    if (!sim.fluid.isEmpty() && sim.fluid.isFluidEqual(out.stack())) {
                        int canAdd = Math.min(remaining, sim.capacity - sim.fluid.getAmount());
                        sim.fluid.grow(canAdd);
                        remaining -= canAdd;
                        if (remaining <= 0) {
                            break;
                        }
                    }
                }
                if (remaining > 0) {
                    for (FluidTankSim sim : tankSims) {
                        if (sim.fluid.isEmpty()) {
                            int canAdd = Math.min(remaining, sim.capacity);
                            sim.fluid = new FluidStack(out.stack(), canAdd);
                            remaining -= canAdd;
                            if (remaining <= 0) {
                                break;
                            }
                        }
                    }
                }
                if (remaining > 0) {
                    return false;
                }
            }
        }

        return true;
    }

    private List<ItemStack> cloneItemInputs() {
        List<ItemStack> stacks = new ArrayList<>();
        for (ItemPortBlockEntity port : itemInputs) {
            ItemStackHandler inv = port.getInventory();
            for (int s = 0; s < inv.getSlots(); s++) {
                ItemStack st = inv.getStackInSlot(s);
                if (!st.isEmpty()) {
                    stacks.add(st.copy());
                }
            }
        }
        return stacks;
    }

    private List<FluidStack> cloneFluidInputs() {
        List<FluidStack> fluids = new ArrayList<>();
        for (FluidPortBlockEntity port : fluidInputs) {
            for (int i = 0; i < port.getTankCount(); i++) {
                FluidStack fs = port.getTank(i).getFluid();
                if (!fs.isEmpty()) {
                    fluids.add(fs.copy());
                }
            }
        }
        return fluids;
    }

    private static boolean tryConsumeItemsSimulated(List<SizedItemInput> inputs, List<ItemStack> pool) {
        if (inputs.isEmpty()) {
            return true;
        }
        for (SizedItemInput req : inputs) {
            int needed = req.count();
            if (req.isCatalyst()) {
                int found = 0;
                for (ItemStack stack : pool) {
                    if (!stack.isEmpty() && req.ingredient().test(stack)) {
                        found += stack.getCount();
                        if (found >= needed) {
                            break;
                        }
                    }
                }
                if (found < needed) {
                    return false;
                }
                continue;
            }
            for (ItemStack stack : pool) {
                if (!stack.isEmpty() && req.ingredient().test(stack)) {
                    int take = Math.min(needed, stack.getCount());
                    stack.shrink(take);
                    needed -= take;
                    if (needed <= 0) {
                        break;
                    }
                }
            }
            if (needed > 0) {
                return false;
            }
        }
        return true;
    }

    private static boolean tryConsumeFluidsSimulated(List<SizedFluidInput> inputs, List<FluidStack> pool) {
        if (inputs.isEmpty()) {
            return true;
        }
        for (SizedFluidInput req : inputs) {
            int needed = req.amount();
            if (req.isCatalyst()) {
                int found = 0;
                for (FluidStack fs : pool) {
                    if (!fs.isEmpty() && req.ingredient().test(fs)) {
                        found += fs.getAmount();
                        if (found >= needed) {
                            break;
                        }
                    }
                }
                if (found < needed) {
                    return false;
                }
                continue;
            }
            for (FluidStack fs : pool) {
                if (!fs.isEmpty() && req.ingredient().test(fs)) {
                    int take = Math.min(needed, fs.getAmount());
                    fs.shrink(take);
                    needed -= take;
                    if (needed <= 0) {
                        break;
                    }
                }
            }
            if (needed > 0) {
                return false;
            }
        }
        return true;
    }

    private void extractMatchingItems(SizedItemInput req, int totalToTake) {
        int remaining = totalToTake;
        for (ItemPortBlockEntity port : itemInputs) {
            ItemStackHandler inv = port.getInventory();
            for (int s = 0; s < inv.getSlots(); s++) {
                ItemStack st = inv.getStackInSlot(s);
                if (!st.isEmpty() && req.ingredient().test(st)) {
                    int take = Math.min(remaining, st.getCount());
                    inv.extractItem(s, take, false);
                    remaining -= take;
                    if (remaining <= 0) {
                        return;
                    }
                }
            }
        }
    }

    private void drainMatchingFluids(SizedFluidInput req, int totalToDrain) {
        int remaining = totalToDrain;
        for (FluidPortBlockEntity port : fluidInputs) {
            for (int i = 0; i < port.getTankCount(); i++) {
                var tank = port.getTank(i);
                FluidStack fs = tank.getFluid();
                if (!fs.isEmpty() && req.ingredient().test(fs)) {
                    int take = Math.min(remaining, fs.getAmount());
                    tank.drain(take, IFluidHandler.FluidAction.EXECUTE);
                    remaining -= take;
                    if (remaining <= 0) {
                        return;
                    }
                }
            }
        }
    }

    private void insertItemOutput(ItemStack template, int totalCount) {
        int remaining = totalCount;
        int maxStack = Math.max(1, template.getMaxStackSize());
        while (remaining > 0) {
            int batch = Math.min(remaining, maxStack);
            ItemStack toInsert = template.copyWithCount(batch);
            for (ItemPortBlockEntity port : itemOutputs) {
                toInsert = ItemHandlerHelper.insertItemStacked(port.getInventory(), toInsert, false);
                if (toInsert.isEmpty()) {
                    break;
                }
            }
            remaining -= batch;
        }
    }

    private void insertFluidOutput(FluidStack stack) {
        int remaining = stack.getAmount();
        for (FluidPortBlockEntity port : fluidOutputs) {
            int filled = port.getInternalHandler().fill(new FluidStack(stack, remaining), IFluidHandler.FluidAction.EXECUTE);
            remaining -= filled;
            if (remaining <= 0) {
                return;
            }
        }
    }

    private static final class FluidTankSim {
        FluidStack fluid;
        final int capacity;

        FluidTankSim(FluidStack fluid, int capacity) {
            this.fluid = fluid;
            this.capacity = capacity;
        }
    }
}
