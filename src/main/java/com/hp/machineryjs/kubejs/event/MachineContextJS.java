package com.hp.machineryjs.kubejs.event;

import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.block.FormedProxyBlockEntity;
import com.hp.machineryjs.blueprint.PatternCell;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.recipe.MultiblockRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * 暴露给 KubeJS 多方块生命周期钩子与 UI 动态回调的机器运行上下文。
 */
public final class MachineContextJS {
    private final ControllerBlockEntity controller;
    private final @Nullable MultiblockRecipe recipe;
    private final @Nullable ResourceLocation recipeId;
    private boolean cancelled = false;
    private String cancelReason = "";

    public MachineContextJS(
            ControllerBlockEntity controller,
            @Nullable MultiblockRecipe recipe,
            @Nullable ResourceLocation recipeId
    ) {
        this.controller = controller;
        this.recipe = recipe;
        this.recipeId = recipeId;
    }

    public Level getLevel() {
        return controller.getLevel();
    }

    public BlockPos getPos() {
        return controller.getBlockPos();
    }

    public Direction getFacing() {
        return controller.getFacing();
    }

    public ResourceLocation getMachineId() {
        return controller.getMachineId();
    }

    public boolean isFormed() {
        return controller.isFormed();
    }

    public boolean isWorking() {
        return controller.isWorking();
    }

    public boolean isSuspended() {
        return controller.isSuspended();
    }

    public int getProgress() {
        return controller.getProgress();
    }

    public int getDuration() {
        return controller.getCurrentDuration();
    }

    public int getParallel() {
        return controller.getCurrentParallel();
    }

    /**
     * 获取当前已成型可变层数多方块的实际匹配叠层数（非可变层机器恒为 1）。
     */
    public int getRepeatCount() {
        return controller.getRepeatCount();
    }

    @Nullable
    public MultiblockRecipe getRecipe() {
        return recipe;
    }

    @Nullable
    public ResourceLocation getRecipeId() {
        return recipeId;
    }

    /**
     * 读取当前配方通过 .data({...}) 附加的自定义元数据键值表（便于通用 beforeRecipe 按配方门槛校验）。
     */
    public Map<String, Object> getRecipeData() {
        return recipe != null ? recipe.getDataMap() : Map.of();
    }

    @Nullable
    public Object getRecipeData(String key) {
        if (recipe == null || key == null) {
            return null;
        }
        return recipe.getDataMap().get(key);
    }

    /**
     * 可直接用 JS 点语法读写的持久化机器自定义数据表（自动随控制器 NBT 存档）。
     */
    public Map<String, Object> getMachineData() {
        return controller.getMachineDataMap();
    }

    /**
     * 统计蓝图指定符号匹配到的位置中，符合给定方块 ID 或 #标签 的方块数量（常用于线圈/散热等级判定）。
     */
    public int countMatched(String symbol, String blockOrTag) {
        if (symbol == null || symbol.isEmpty() || blockOrTag == null || blockOrTag.isBlank()) {
            return 0;
        }
        Level level = controller.getLevel();
        if (level == null) {
            return 0;
        }
        List<BlockPos> positions = controller.getMatchedSymbolPositions(symbol.charAt(0));
        if (positions.isEmpty()) {
            return 0;
        }
        String trimmed = blockOrTag.trim();
        int count = 0;
        if (trimmed.startsWith("#")) {
            ResourceLocation tagId = ResourceLocation.tryParse(trimmed.substring(1));
            if (tagId == null) {
                return 0;
            }
            TagKey<Block> tagKey = TagKey.create(Registries.BLOCK, tagId);
            for (BlockPos pos : positions) {
                if (level.isLoaded(pos) && FormedProxyBlockEntity.getEffectiveState(level, pos).is(tagKey)) {
                    count++;
                }
            }
        } else {
            ResourceLocation blockId = ResourceLocation.tryParse(trimmed);
            if (blockId == null) {
                return 0;
            }
            for (BlockPos pos : positions) {
                if (level.isLoaded(pos)) {
                    BlockState st = FormedProxyBlockEntity.getEffectiveState(level, pos);
                    if (BuiltInRegistries.BLOCK.getKey(st.getBlock()).equals(blockId)) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    /**
     * 读取控制器自带物品槽位中的物品（如升级芯片或中央祭坛核心物品）。
     */
    public ItemStack getControllerSlot(int index) {
        return controller.getControllerSlotStack(index);
    }

    /**
     * 修改或替换控制器自带物品槽位中的物品（常用于祭坛仪式完成时直接转化中心物品）。
     */
    public void setControllerSlot(int index, @Nullable ItemStack stack) {
        controller.setControllerSlotStack(index, stack == null ? ItemStack.EMPTY : stack);
    }

    /**
     * 以控制器局部相对坐标（自动随朝向旋转）在世界中生成一个静止悬浮掉落物（适用于仪式产物弹出）。
     */
    public void spawnItem(@Nullable ItemStack stack, double relX, double relY, double relZ) {
        if (stack == null || stack.isEmpty() || !(controller.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockPos offset = PatternCell.toWorldOffset(
                (int) Math.round(relX),
                (int) Math.round(relY),
                (int) Math.round(relZ),
                controller.getFacing()
        );
        double wx = controller.getBlockPos().getX() + 0.5 + offset.getX();
        double wy = controller.getBlockPos().getY() + 0.5 + offset.getY();
        double wz = controller.getBlockPos().getZ() + 0.5 + offset.getZ();
        ItemEntity entity = new ItemEntity(serverLevel, wx, wy, wz, stack.copy());
        entity.setDeltaMovement(0.0, 0.08, 0.0);
        entity.setDefaultPickUpDelay();
        serverLevel.addFreshEntity(entity);
    }

    /**
     * 获取已绑定至当前多方块的指定角色仓室坐标列表。
     */
    public List<BlockPos> getPorts(String roleName) {
        PortRole role = PortRole.tryParse(roleName);
        if (role == null) {
            return List.of();
        }
        return controller.getBoundPortPositions(role);
    }

    public long getTotalEnergy() {
        return controller.getCachedInputEnergy();
    }

    public long getMaxEnergy() {
        return controller.getCachedMaxInputEnergy();
    }

    /**
     * 以控制器局部相对坐标（自动随控制器朝向旋转）在世界中生成粒子。
     */
    public void spawnParticle(String particleId, double relX, double relY, double relZ, int count) {
        spawnParticle(particleId, relX, relY, relZ, count, 0.15, 0.15, 0.15, 0.02);
    }

    public void spawnParticle(
            String particleId,
            double relX,
            double relY,
            double relZ,
            int count,
            double dx,
            double dy,
            double dz,
            double speed
    ) {
        if (!(controller.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        ResourceLocation id = ResourceLocation.tryParse(particleId);
        if (id == null || !BuiltInRegistries.PARTICLE_TYPE.containsKey(id)) {
            return;
        }
        var type = BuiltInRegistries.PARTICLE_TYPE.get(id);
        if (!(type instanceof ParticleOptions options)) {
            return;
        }
        BlockPos offset = PatternCell.toWorldOffset(
                (int) Math.round(relX),
                (int) Math.round(relY),
                (int) Math.round(relZ),
                controller.getFacing()
        );
        double wx = controller.getBlockPos().getX() + 0.5 + offset.getX();
        double wy = controller.getBlockPos().getY() + 0.5 + offset.getY();
        double wz = controller.getBlockPos().getZ() + 0.5 + offset.getZ();
        serverLevel.sendParticles(options, wx, wy, wz, Math.max(1, Math.min(32, count)), dx, dy, dz, speed);
    }

    /**
     * 在控制器位置播放音效。
     */
    public void playSound(String soundId, float volume, float pitch) {
        if (!(controller.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        ResourceLocation id = ResourceLocation.tryParse(soundId);
        if (id == null || !BuiltInRegistries.SOUND_EVENT.containsKey(id)) {
            return;
        }
        SoundEvent sound = BuiltInRegistries.SOUND_EVENT.get(id);
        if (sound != null) {
            serverLevel.playSound(null, controller.getBlockPos(), sound, SoundSource.BLOCKS, volume, pitch);
        }
    }

    public void cancel() {
        cancel("");
    }

    public void cancel(String reason) {
        this.cancelled = true;
        this.cancelReason = reason == null ? "" : reason;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public void markDirty() {
        controller.markDataChanged();
    }
}
