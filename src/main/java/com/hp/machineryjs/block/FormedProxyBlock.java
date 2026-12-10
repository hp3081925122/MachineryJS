package com.hp.machineryjs.block;

import com.hp.machineryjs.network.MachineryNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;

/**
 * 多方块成型代理占位方块（不可见）：
 * - 在成型后替代普通原版/外模组结构方块，避免借助区块编译 Mixin 破坏 Sodium/Iris 兼容；
 * - 完整代理原方块的碰撞箱、硬度、抗爆、脚步声、发光度、精准掉落与创造中键取块；
 * - 右键任意代理块统一转发至所属控制器界面，破坏任意代理块时零刷物零吞块并完整还原其余方块。
 */
public class FormedProxyBlock extends Block implements EntityBlock {
    public FormedProxyBlock() {
        super(BlockBehaviour.Properties.of()
                .strength(2.0F, 6.0F)
                .noOcclusion()
                .noLootTable()
                .dynamicShape()
                .pushReaction(PushReaction.BLOCK)
                .isViewBlocking((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        BlockState orig = getOriginalStateSafe(level, pos);
        if (orig != null) {
            return orig.getShape(level, pos, context);
        }
        return Shapes.block();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        BlockState orig = getOriginalStateSafe(level, pos);
        if (orig != null) {
            return orig.getCollisionShape(level, pos, context);
        }
        return Shapes.block();
    }

    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        BlockState orig = getOriginalStateSafe(level, pos);
        return orig != null ? orig.getLightEmission(level, pos) : 0;
    }

    @Override
    public SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        BlockState orig = getOriginalStateSafe(level, pos);
        return orig != null ? orig.getSoundType(level, pos, entity) : super.getSoundType(state, level, pos, entity);
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        BlockState orig = getOriginalStateSafe(level, pos);
        return orig != null ? orig.getDestroyProgress(player, level, pos) : super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    public boolean canHarvestBlock(BlockState state, BlockGetter level, BlockPos pos, Player player) {
        BlockState orig = getOriginalStateSafe(level, pos);
        return orig != null ? orig.canHarvestBlock(level, pos, player) : super.canHarvestBlock(state, level, pos, player);
    }

    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        BlockState orig = getOriginalStateSafe(level, pos);
        return orig != null ? orig.getExplosionResistance(level, pos, explosion) : super.getExplosionResistance(state, level, pos, explosion);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        BlockState orig = getOriginalStateSafe(level, pos);
        return orig != null ? orig.getCloneItemStack(target, level, pos, player) : ItemStack.EMPTY;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof FormedProxyBlockEntity proxy) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        BlockPos ctrlPos = proxy.getControllerPos();
        if (ctrlPos != null && level.isLoaded(ctrlPos) && level.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity controller) {
            if (controller.isFormedOrSuspended()) {
                if (player.isShiftKeyDown()) {
                    controller.forceValidateNow();
                    MachineryNetwork.sendToggleHologram(serverPlayer, ctrlPos, controller.getMachineId(), controller.getFacing());
                    return InteractionResult.CONSUME;
                }
                // 右键多方块任意代理部分统一打开所属控制器界面
                controller.forceValidateNow();
                serverPlayer.openMenu(controller, buf -> buf.writeBlockPos(ctrlPos));
                controller.sendStateToPlayer(serverPlayer);
                return InteractionResult.CONSUME;
            }
        }
        // 孤立代理方块自愈：所属控制器已不存在或已失型时立即原地还原
        proxy.restoreSelfInPlace(level, pos);
        return InteractionResult.CONSUME;
    }

    @Override
    public void playerDestroy(
            Level level,
            Player player,
            BlockPos pos,
            BlockState state,
            @Nullable BlockEntity blockEntity,
            ItemStack tool
    ) {
        // 生存模式挖掉代理块时按原方块精确执行战利品掉落（支持精准采集/时运/工具等级，绝不掉落代理块自身）
        if (!level.isClientSide && blockEntity instanceof FormedProxyBlockEntity proxy) {
            BlockState orig = proxy.getOriginalState();
            if (orig != null && !orig.isAir() && !orig.is(this)) {
                orig.getBlock().playerDestroy(level, player, pos, orig, null, tool);
                return;
            }
        }
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
    }

    @Override
    protected void onExplosionHit(
            BlockState state,
            Level level,
            BlockPos pos,
            Explosion explosion,
            BiConsumer<ItemStack, BlockPos> dropConsumer
    ) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FormedProxyBlockEntity proxy && !proxy.isRestoring()) {
            BlockState orig = proxy.getOriginalState();
            BlockPos ctrlPos = proxy.getControllerPos();
            proxy.setRestoring(true);
            if (ctrlPos != null && level.isLoaded(ctrlPos) && level.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity controller) {
                controller.onProxyBroken(pos);
            }
            if (orig != null && !orig.isAir() && !orig.is(this)) {
                orig.onExplosionHit(level, pos, explosion, dropConsumer);
                return;
            }
        }
        super.onExplosionHit(state, level, pos, explosion, dropConsumer);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            if (level.getBlockEntity(pos) instanceof FormedProxyBlockEntity proxy && !proxy.isRestoring()) {
                proxy.setRestoring(true);
                BlockPos ctrlPos = proxy.getControllerPos();
                if (ctrlPos != null && level.isLoaded(ctrlPos) && level.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity controller) {
                    controller.onProxyBroken(pos);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected void neighborChanged(
            BlockState state,
            Level level,
            BlockPos pos,
            Block neighborBlock,
            BlockPos neighborPos,
            boolean movedByPiston
    ) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FormedProxyBlockEntity proxy && !proxy.isRestoring()) {
            BlockPos ctrlPos = proxy.getControllerPos();
            if (ctrlPos == null || (level.isLoaded(ctrlPos)
                    && !(level.getBlockEntity(ctrlPos) instanceof ControllerBlockEntity controller && controller.isFormedOrSuspended()))) {
                proxy.restoreSelfInPlace(level, pos);
            }
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FormedProxyBlockEntity(pos, state);
    }

    @Nullable
    private BlockState getOriginalStateSafe(BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof FormedProxyBlockEntity proxy) {
            BlockState orig = proxy.getOriginalState();
            if (orig != null && !orig.isAir() && !orig.is(this) && !orig.is(Blocks.AIR)) {
                return orig;
            }
        }
        return null;
    }
}
