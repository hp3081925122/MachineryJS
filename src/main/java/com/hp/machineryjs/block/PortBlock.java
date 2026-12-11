package com.hp.machineryjs.block;

import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.kubejs.builder.PortBlockBuilder;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.port.PortSpec;
import dev.latvian.mods.kubejs.block.custom.BasicKubeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

/**
 * 通用多方块仓室方块：根据 PortRole 自动挂载物品/流体/FE 能量方块实体、桶交互与默认存储界面。
 */
public class PortBlock extends BasicKubeBlock implements EntityBlock {
    private final PortSpec portSpec;

    public PortBlock(PortBlockBuilder builder, PortSpec portSpec) {
        super(builder);
        this.portSpec = portSpec;
    }

    public PortSpec getPortSpec() {
        return portSpec;
    }

    @Override
    public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // 物品仓开启祭坛/基座世界交互时：普通右键直接放物（输入仓）或取走成品（输出仓），不弹出工业界面
        if (portSpec.role().getCategory() == PortRole.Category.ITEM
                && portSpec.worldInteraction()
                && !player.isSecondaryUseActive()
                && !stack.isEmpty()) {
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            if (level.getBlockEntity(pos) instanceof ItemPortBlockEntity itemPort) {
                if (portSpec.role() == PortRole.ITEM_INPUT) {
                    itemPort.tryWorldInsert(player, hand, stack);
                } else {
                    itemPort.tryWorldExtract(player, hand);
                }
                return ItemInteractionResult.CONSUME;
            }
        }
        // 流体仓支持手持流体容器（铁桶/流体储罐）快捷灌入或抽取
        if (portSpec.role().getCategory() == PortRole.Category.FLUID && !stack.isEmpty()) {
            if (!level.isClientSide && FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection())) {
                return ItemInteractionResult.CONSUME;
            }
            if (level.isClientSide && FluidUtil.getFluidHandler(stack).isPresent()) {
                return ItemInteractionResult.SUCCESS;
            }
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (portSpec.role().getCategory() == PortRole.Category.ITEM
                && portSpec.worldInteraction()
                && !player.isShiftKeyDown()) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            if (level.getBlockEntity(pos) instanceof ItemPortBlockEntity itemPort) {
                itemPort.tryWorldExtract(player, InteractionHand.MAIN_HAND);
                return InteractionResult.CONSUME;
            }
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof PortBlockEntity portBe && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(portBe, buf -> buf.writeBlockPos(pos));
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof PortBlockEntity portBe) {
                portBe.onDestroyed(level, pos);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return switch (portSpec.role()) {
            case ITEM_INPUT, ITEM_OUTPUT -> new ItemPortBlockEntity(pos, state);
            case FLUID_INPUT, FLUID_OUTPUT -> new FluidPortBlockEntity(pos, state);
            case ENERGY_INPUT, ENERGY_OUTPUT -> new EnergyPortBlockEntity(pos, state);
        };
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        BlockEntityType<?> expected = MachineryRegistries.portEntityType(portSpec.role());
        return type == expected
                ? (lvl, p, st, be) -> PortBlockEntity.serverTick(lvl, p, st, (PortBlockEntity) be)
                : null;
    }
}
