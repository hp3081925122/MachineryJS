package com.hp.machineryjs.block;

import com.hp.machineryjs.MachineryRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 多方块成型代理占位方块实体：
 * 持久化保存原方块的完整 BlockState 与所属控制器坐标，支持客户端同步（碰撞箱/挖掘速度/音效/中键取块）与防递归安全还原。
 */
public class FormedProxyBlockEntity extends BlockEntity {
    private @Nullable BlockPos controllerPos;
    private BlockState originalState = Blocks.AIR.defaultBlockState();
    private char symbol = ' ';
    private transient boolean restoring = false;

    public FormedProxyBlockEntity(BlockPos pos, BlockState state) {
        super(MachineryRegistries.FORMED_PROXY_BE.get(), pos, state);
    }

    public void configure(BlockPos controllerPos, BlockState originalState, char symbol) {
        this.controllerPos = controllerPos.immutable();
        this.originalState = originalState == null || originalState.is(MachineryRegistries.FORMED_PROXY_BLOCK.get())
                ? Blocks.AIR.defaultBlockState()
                : originalState;
        this.symbol = symbol;
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState self = getBlockState();
            level.sendBlockUpdated(worldPosition, self, self, Block.UPDATE_CLIENTS);
        }
    }

    @Nullable
    public BlockPos getControllerPos() {
        return controllerPos;
    }

    public BlockState getOriginalState() {
        return originalState;
    }

    public char getSymbol() {
        return symbol;
    }

    public boolean isRestoring() {
        return restoring;
    }

    public void setRestoring(boolean restoring) {
        this.restoring = restoring;
    }

    /**
     * 安全将当前代理位原地还原为所记录的原方块（用于控制器拆解或孤立代理自愈）。
     */
    public void restoreSelfInPlace(Level lvl, BlockPos pos) {
        if (lvl.isClientSide || restoring) {
            return;
        }
        restoring = true;
        BlockState target = originalState != null && !originalState.is(MachineryRegistries.FORMED_PROXY_BLOCK.get())
                ? originalState
                : Blocks.AIR.defaultBlockState();
        lvl.setBlock(pos, target, Block.UPDATE_ALL);
    }

    /**
     * 读取指定坐标的有效逻辑方块状态：若该格为代理占位方块，则解包返回其背后隐藏的原方块状态。
     */
    public static BlockState getEffectiveState(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(MachineryRegistries.FORMED_PROXY_BLOCK.get())
                && level.getBlockEntity(pos) instanceof FormedProxyBlockEntity proxy) {
            BlockState orig = proxy.getOriginalState();
            if (orig != null && !orig.isAir() && !orig.is(MachineryRegistries.FORMED_PROXY_BLOCK.get())) {
                return orig;
            }
        }
        return state;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (controllerPos != null) {
            tag.putLong("ControllerPos", controllerPos.asLong());
        }
        if (originalState != null && !originalState.isAir()) {
            tag.put("OriginalState", NbtUtils.writeBlockState(originalState));
        }
        tag.putInt("Symbol", symbol);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.controllerPos = tag.contains("ControllerPos") ? BlockPos.of(tag.getLong("ControllerPos")) : null;
        if (tag.contains("OriginalState")) {
            BlockState parsed = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("OriginalState"));
            this.originalState = parsed.is(MachineryRegistries.FORMED_PROXY_BLOCK.get())
                    ? Blocks.AIR.defaultBlockState()
                    : parsed;
        } else {
            this.originalState = Blocks.AIR.defaultBlockState();
        }
        this.symbol = (char) tag.getInt("Symbol");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            loadAdditional(tag, registries);
        }
    }
}
