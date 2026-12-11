package com.hp.machineryjs.block;

import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.blueprint.MultiblockAssistBuilder;
import com.hp.machineryjs.blueprint.MultiblockRegistry;
import com.hp.machineryjs.compat.geckolib.GeckoLibCompat;
import com.hp.machineryjs.kubejs.builder.ControllerBlockBuilder;
import com.hp.machineryjs.network.MachineryNetwork;
import com.hp.machineryjs.port.ControllerSpec;
import dev.latvian.mods.kubejs.block.custom.BasicKubeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 多方块控制器方块：支持水平朝向、可选 formed/working 方块状态、潜行右键切换全息投影与普通右键打开控制器界面。
 */
public class ControllerBlock extends BasicKubeBlock implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");
    public static final BooleanProperty WORKING = BooleanProperty.create("working");

    // 构造期 createBlockStateDefinition 会先于子类字段赋值运行，因此通过静态线程局部槽临时传递配置
    private static final ThreadLocal<ControllerSpec> INIT_SPEC = new ThreadLocal<>();

    private final ControllerSpec controllerSpec;

    public ControllerBlock(ControllerBlockBuilder builder, ControllerSpec spec) {
        super(stashSpec(builder, spec));
        INIT_SPEC.remove();
        this.controllerSpec = spec;

        BlockState state = this.defaultBlockState();
        if (spec.horizontalFacing() && state.hasProperty(FACING)) {
            state = state.setValue(FACING, Direction.NORTH);
        }
        if (spec.workingBlockState()) {
            if (state.hasProperty(FORMED)) {
                state = state.setValue(FORMED, false);
            }
            if (state.hasProperty(WORKING)) {
                state = state.setValue(WORKING, false);
            }
        }
        registerDefaultState(state);
    }

    private static ControllerBlockBuilder stashSpec(ControllerBlockBuilder builder, ControllerSpec spec) {
        INIT_SPEC.set(spec);
        return builder;
    }

    public ControllerSpec getControllerSpec() {
        return controllerSpec;
    }

    public Direction getFacing(BlockState state) {
        if (state.hasProperty(FACING)) {
            return state.getValue(FACING);
        }
        return Direction.SOUTH;
    }

    private boolean isHiddenByFormedGeo(BlockState state) {
        return state.hasProperty(FORMED)
                && state.getValue(FORMED)
                && GeckoLibCompat.isLoaded()
                && MultiblockRegistry.shouldHideControllerOnForm(BuiltInRegistries.BLOCK.getKey(this));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        if (isHiddenByFormedGeo(state)) {
            return RenderShape.ENTITYBLOCK_ANIMATED;
        }
        return super.getRenderShape(state);
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        if (isHiddenByFormedGeo(state)) {
            return Shapes.empty();
        }
        return super.getOcclusionShape(state, level, pos);
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        if (isHiddenByFormedGeo(state)) {
            return 1.0F;
        }
        return super.getShadeBrightness(state, level, pos);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        ControllerSpec spec = INIT_SPEC.get();
        if (spec == null) {
            return;
        }
        if (spec.horizontalFacing()) {
            builder.add(FACING);
        }
        if (spec.workingBlockState()) {
            builder.add(FORMED, WORKING);
        }
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        if (state == null) {
            state = defaultBlockState();
        }
        if (controllerSpec.horizontalFacing() && state.hasProperty(FACING)) {
            state = state.setValue(FACING, context.getHorizontalDirection().getOpposite());
        }
        return state;
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        if (controllerSpec.horizontalFacing() && state.hasProperty(FACING)) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }
        return super.rotate(state, rotation);
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        if (controllerSpec.horizontalFacing() && state.hasProperty(FACING)) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }
        return super.mirror(state, mirror);
    }

    @Override
    public ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit
    ) {
        // 手持任意方块对未成型控制器潜行右键：自动从背包消耗匹配方块辅助搭建多方块
        if (hand == InteractionHand.MAIN_HAND && player.isSecondaryUseActive() && stack.getItem() instanceof BlockItem) {
            if (state.hasProperty(FORMED) && state.getValue(FORMED)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            if (level instanceof ServerLevel serverLevel
                    && player instanceof ServerPlayer serverPlayer
                    && level.getBlockEntity(pos) instanceof ControllerBlockEntity controller) {
                if (controller.isFormed()) {
                    return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
                }
                MultiblockAssistBuilder.assistBuild(serverLevel, serverPlayer, controller);
                return ItemInteractionResult.CONSUME;
            }
        }
        // 开启祭坛世界交互时：普通右键手持物品直接放入控制器槽位
        if (!player.isSecondaryUseActive()
                && controllerSpec.worldInteraction()
                && controllerSpec.controllerSlots() > 0
                && !stack.isEmpty()) {
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            if (level.getBlockEntity(pos) instanceof ControllerBlockEntity controller) {
                controller.tryWorldInsert(player, hand, stack);
                return ItemInteractionResult.CONSUME;
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof ControllerBlockEntity controller) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        // 潜行右键：立即刷新结构校验并切换世界全息投影
        if (player.isShiftKeyDown()) {
            controller.forceValidateNow();
            MachineryNetwork.sendToggleHologram(serverPlayer, pos, controller.getMachineId(), getFacing(state));
            return InteractionResult.CONSUME;
        }
        // 开启祭坛世界交互时：空手右键优先取出中心物品；槽位为空则正常打开控制器界面查看状态/辅助搭建
        if (controllerSpec.worldInteraction()
                && controllerSpec.controllerSlots() > 0
                && controller.tryWorldExtract(player, InteractionHand.MAIN_HAND)) {
            return InteractionResult.CONSUME;
        }
        // 普通右键：打开控制器菜单并推送最新状态快照
        controller.forceValidateNow();
        serverPlayer.openMenu(controller, buf -> buf.writeBlockPos(pos));
        controller.sendStateToPlayer(serverPlayer);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            if (level.getBlockEntity(pos) instanceof ControllerBlockEntity controller) {
                controller.onDestroyed(level, pos);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ControllerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return type == MachineryRegistries.CONTROLLER_BE.get()
                ? (lvl, p, st, be) -> ControllerBlockEntity.serverTick(lvl, p, st, (ControllerBlockEntity) be)
                : null;
    }
}
