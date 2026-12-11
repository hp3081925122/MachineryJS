package com.hp.machineryjs.blueprint;

import com.hp.machineryjs.block.ControllerBlockEntity;
import com.hp.machineryjs.block.PortBlock;
import com.hp.machineryjs.port.MachineryBlockRegistry;
import com.hp.machineryjs.port.PortRole;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 生存/创造模式多方块辅助搭建器：
 * 按蓝图自底向上检查缺口，从玩家背包自动匹配并消耗对应结构方块与所需仓室进行摆放，
 * 绝不覆盖已有非可替换实体方块，并在动作栏给出简洁搭建结果反馈。
 */
public final class MultiblockAssistBuilder {
    public record BuildResult(
            int placedCount,
            int missingCount,
            int obstructedCount,
            @Nullable Component firstMissing,
            boolean formedAfter
    ) {
    }

    private record TargetCell(PatternCell cell, BlockPos worldPos) {
    }

    private MultiblockAssistBuilder() {
    }

    /**
     * 执行一次背包辅助搭建并向玩家推送结果提示。
     */
    public static BuildResult assistBuild(ServerLevel level, ServerPlayer player, ControllerBlockEntity controller) {
        MultiblockDefinition def = controller.getDefinition();
        if (def == null) {
            player.displayClientMessage(Component.translatable("machineryjs.cmd.no_definition"), true);
            return new BuildResult(0, 0, 0, null, false);
        }

        controller.forceValidateNow();
        if (controller.isFormed()) {
            player.displayClientMessage(Component.translatable("machineryjs.assist.already_formed"), true);
            return new BuildResult(0, 0, 0, null, true);
        }

        BlockPos ctrlPos = controller.getBlockPos();
        Direction facing = controller.getFacing();
        List<PatternCell> cells = def.getCells();
        List<TargetCell> ordered = new ArrayList<>(cells.size());
        for (PatternCell cell : cells) {
            if (cell.controllerCell() || cell.matcher().isAny() || cell.matcher().isAir()) {
                continue;
            }
            ordered.add(new TargetCell(cell, cell.toWorldPos(ctrlPos, facing)));
        }
        // 自底向上按层摆放，符合搭建直觉并避免重力方块悬空掉落
        ordered.sort(Comparator.comparingInt((TargetCell t) -> t.worldPos().getY())
                .thenComparingInt(t -> t.worldPos().getZ())
                .thenComparingInt(t -> t.worldPos().getX()));

        // 先统计当前结构内已正确摆放的各类仓室数量，确保辅助搭建优先满足各仓室下限且不超过上限
        Map<PortRole, Integer> portCounts = new EnumMap<>(PortRole.class);
        for (PortRole role : PortRole.values()) {
            portCounts.put(role, 0);
        }
        for (TargetCell target : ordered) {
            if (!level.isLoaded(target.worldPos())) {
                continue;
            }
            BlockState existing = level.getBlockState(target.worldPos());
            PortRole role = target.cell().matcher().matchesPort(existing);
            if (role != null && isPortTierAllowed(def, role, existing)) {
                portCounts.merge(role, 1, Integer::sum);
            }
        }

        boolean creative = player.getAbilities().instabuild;
        int placed = 0;
        int missing = 0;
        int obstructed = 0;
        Component firstMissing = null;
        SoundType lastSound = null;

        for (TargetCell target : ordered) {
            BlockPos pos = target.worldPos();
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockMatcher matcher = target.cell().matcher();
            BlockState existing = level.getBlockState(pos);
            if (matcher.matches(existing)) {
                PortRole existingRole = matcher.matchesPort(existing);
                if (existingRole == null || isPortTierAllowed(def, existingRole, existing)) {
                    continue;
                }
            }
            if (!existing.isAir() && !existing.canBeReplaced()) {
                obstructed++;
                if (firstMissing == null) {
                    firstMissing = matcher.describe();
                }
                continue;
            }
            if (!level.mayInteract(player, pos)) {
                obstructed++;
                continue;
            }

            BlockState toPlace = creative
                    ? pickCreativeState(def, matcher, portCounts)
                    : takeMatchingFromInventory(player.getInventory(), def, matcher, portCounts);

            if (toPlace != null) {
                level.setBlock(pos, toPlace, Block.UPDATE_ALL);
                PortRole placedRole = matcher.matchesPort(toPlace);
                if (placedRole != null) {
                    portCounts.merge(placedRole, 1, Integer::sum);
                }
                lastSound = toPlace.getSoundType(level, pos, player);
                placed++;
            } else {
                missing++;
                if (firstMissing == null) {
                    firstMissing = matcher.describe();
                }
            }
        }

        if (placed > 0) {
            if (!creative) {
                player.inventoryMenu.broadcastChanges();
            }
            if (lastSound != null) {
                level.playSound(
                        null,
                        ctrlPos,
                        lastSound.getPlaceSound(),
                        SoundSource.BLOCKS,
                        (lastSound.getVolume() + 1.0F) * 0.5F,
                        lastSound.getPitch() * 0.9F
                );
            }
        }

        controller.forceValidateNow();
        boolean formed = controller.isFormed();
        sendFeedback(player, placed, missing, obstructed, firstMissing, formed);
        return new BuildResult(placed, missing, obstructed, firstMissing, formed);
    }

    @Nullable
    private static BlockState pickCreativeState(
            MultiblockDefinition def,
            BlockMatcher matcher,
            Map<PortRole, Integer> portCounts
    ) {
        // 优先放置尚未满足最小数量要求的仓室，确保创造一键辅助搭建可直接成型
        for (PortRole role : matcher.getAllowedPorts()) {
            PortConstraint constraint = def.getPortConstraints().get(role);
            int minReq = constraint == null ? 0 : constraint.minCount();
            if (portCounts.getOrDefault(role, 0) < minReq) {
                for (PortBlock portBlock : MachineryBlockRegistry.getPortsByRole(role)) {
                    BlockState st = portBlock.defaultBlockState();
                    if (matcher.matchesPort(st) == role && isPortTierAllowed(def, role, st)) {
                        return st;
                    }
                }
            }
        }
        List<BlockState> states = matcher.getDisplayStates();
        return states.isEmpty() ? null : states.get(0);
    }

    @Nullable
    private static BlockState takeMatchingFromInventory(
            Inventory inv,
            MultiblockDefinition def,
            BlockMatcher matcher,
            Map<PortRole, Integer> portCounts
    ) {
        // 第一轮：若该格允许放置尚未达到最小数量下限的仓室，优先从背包取用对应仓室方块
        if (!matcher.getAllowedPorts().isEmpty()) {
            BlockState neededPort = findAndConsume(inv, stack -> {
                BlockState state = blockStateFromStack(stack, matcher);
                if (state == null) {
                    return null;
                }
                PortRole role = matcher.matchesPort(state);
                if (role == null || !isPortTierAllowed(def, role, state)) {
                    return null;
                }
                PortConstraint constraint = def.getPortConstraints().get(role);
                int minReq = constraint == null ? 0 : constraint.minCount();
                return portCounts.getOrDefault(role, 0) < minReq ? state : null;
            });
            if (neededPort != null) {
                return neededPort;
            }
        }

        // 第二轮：匹配并消耗普通结构基础方块（壳体、线圈、玻璃等）
        BlockState base = findAndConsume(inv, stack -> {
            BlockState state = blockStateFromStack(stack, matcher);
            if (state == null) {
                return null;
            }
            return matcher.matchesBaseBlock(state) ? state : null;
        });
        if (base != null) {
            return base;
        }

        // 第三轮：若基础方块不足，再尝试消耗未达上限的合法仓室方块
        if (!matcher.getAllowedPorts().isEmpty()) {
            return findAndConsume(inv, stack -> {
                BlockState state = blockStateFromStack(stack, matcher);
                if (state == null) {
                    return null;
                }
                PortRole role = matcher.matchesPort(state);
                if (role == null || !isPortTierAllowed(def, role, state)) {
                    return null;
                }
                PortConstraint constraint = def.getPortConstraints().get(role);
                int maxAllowed = constraint == null ? Integer.MAX_VALUE : constraint.maxCount();
                return portCounts.getOrDefault(role, 0) < maxAllowed ? state : null;
            });
        }
        return null;
    }

    @FunctionalInterface
    private interface StackMatcher {
        @Nullable
        BlockState match(ItemStack stack);
    }

    @Nullable
    private static BlockState findAndConsume(Inventory inv, StackMatcher matcher) {
        for (int i = 0; i < inv.items.size(); i++) {
            ItemStack stack = inv.items.get(i);
            if (stack.isEmpty()) {
                continue;
            }
            BlockState matched = matcher.match(stack);
            if (matched != null) {
                stack.shrink(1);
                return matched;
            }
        }
        for (int i = 0; i < inv.offhand.size(); i++) {
            ItemStack stack = inv.offhand.get(i);
            if (stack.isEmpty()) {
                continue;
            }
            BlockState matched = matcher.match(stack);
            if (matched != null) {
                stack.shrink(1);
                return matched;
            }
        }
        return null;
    }

    @Nullable
    private static BlockState blockStateFromStack(ItemStack stack, BlockMatcher matcher) {
        if (!(stack.getItem() instanceof BlockItem blockItem)) {
            return null;
        }
        BlockState state = blockItem.getBlock().defaultBlockState();
        if (!matcher.getRequiredProperties().isEmpty()) {
            state = matcher.applyProperties(state);
        }
        return state;
    }

    private static boolean isPortTierAllowed(MultiblockDefinition def, PortRole role, BlockState state) {
        PortConstraint constraint = def.getPortConstraints().get(role);
        if (constraint == null || constraint.allowedTiers().isEmpty()) {
            return true;
        }
        if (state.getBlock() instanceof PortBlock portBlock) {
            return constraint.allowedTiers().contains(portBlock.getPortSpec().tier());
        }
        return true;
    }

    private static void sendFeedback(
            ServerPlayer player,
            int placed,
            int missing,
            int obstructed,
            @Nullable Component firstMissing,
            boolean formed
    ) {
        if (formed && placed > 0) {
            player.displayClientMessage(Component.translatable("machineryjs.assist.formed", placed), true);
            return;
        }
        if (placed > 0 && missing > 0 && firstMissing != null) {
            player.displayClientMessage(Component.translatable("machineryjs.assist.partial", placed, missing, firstMissing), true);
            return;
        }
        if (placed > 0) {
            player.displayClientMessage(Component.translatable("machineryjs.assist.placed", placed), true);
            return;
        }
        if (missing > 0 && firstMissing != null) {
            player.displayClientMessage(Component.translatable("machineryjs.assist.missing", firstMissing, missing), true);
            return;
        }
        if (obstructed > 0) {
            player.displayClientMessage(Component.translatable("machineryjs.assist.obstructed", obstructed), true);
        }
    }
}
