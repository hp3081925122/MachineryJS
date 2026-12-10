package com.hp.machineryjs.blueprint;

import com.hp.machineryjs.MachineryRegistries;
import com.hp.machineryjs.block.FormedProxyBlockEntity;
import com.hp.machineryjs.block.PortBlock;
import com.hp.machineryjs.block.PortBlockEntity;
import com.hp.machineryjs.port.PortRole;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 多方块结构匹配引擎：支持区块加载安全检查、弹性仓室归属校验与精准错误诊断。
 */
public final class MultiblockMatcher {
    private static final int MAX_REPORTED_ERRORS = 12;

    private MultiblockMatcher() {
    }

    /**
     * 检查多方块世界包围盒涉及的所有区块是否均已加载且处于可 tick 状态（绝不触发强制区块加载）。
     */
    public static boolean areAllChunksLoaded(Level level, MultiblockDefinition definition, BlockPos controllerPos, Direction facing) {
        MultiblockDefinition.WorldBounds bounds = definition.getWorldBounds(controllerPos, facing);
        int minChunkX = bounds.minX() >> 4;
        int maxChunkX = bounds.maxX() >> 4;
        int minChunkZ = bounds.minZ() >> 4;
        int maxChunkZ = bounds.maxZ() >> 4;
        ServerLevel serverLevel = level instanceof ServerLevel sl ? sl : null;
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!level.hasChunk(cx, cz)) {
                    return false;
                }
                if (serverLevel != null && !serverLevel.getChunkSource().isPositionTicking(ChunkPos.asLong(cx, cz))) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * 校验指定控制器周围是否构成完整的多方块结构（支持可变层数从最大叠层向下贪心匹配）。
     */
    public static ValidationResult validate(Level level, MultiblockDefinition definition, BlockPos controllerPos, Direction facing) {
        if (!areAllChunksLoaded(level, definition, controllerPos, facing)) {
            return ValidationResult.suspended(controllerPos);
        }

        RepeatableLayerSpec repeatable = definition.getRepeatableLayer();
        if (repeatable == null) {
            return validateForRepeat(level, definition, controllerPos, facing, 1);
        }

        // 从最大允许叠层向最小叠层贪心匹配，优先命中最高有效叠层数
        ValidationResult minFallback = null;
        for (int k = repeatable.maxRepeat(); k >= repeatable.minRepeat(); k--) {
            ValidationResult candidate = validateForRepeat(level, definition, controllerPos, facing, k);
            if (candidate.isFormed()) {
                return candidate;
            }
            if (k == repeatable.minRepeat()) {
                minFallback = candidate;
            }
        }
        return minFallback != null ? minFallback : validateForRepeat(level, definition, controllerPos, facing, repeatable.minRepeat());
    }

    private static ValidationResult validateForRepeat(
            Level level,
            MultiblockDefinition definition,
            BlockPos controllerPos,
            Direction facing,
            int repeatCount
    ) {
        List<PatternCell> cells = definition.getCellsForRepeat(repeatCount);
        List<BlockPos> offsets = definition.getRotatedOffsetsForRepeat(repeatCount, facing);
        Map<PortRole, List<BlockPos>> boundPorts = new EnumMap<>(PortRole.class);
        for (PortRole role : PortRole.values()) {
            boundPorts.put(role, new ArrayList<>());
        }
        Map<Character, List<BlockPos>> matchedSymbols = new HashMap<>();
        List<ValidationError> errors = new ArrayList<>();

        for (int i = 0; i < cells.size(); i++) {
            PatternCell cell = cells.get(i);
            if (cell.controllerCell()) {
                continue;
            }
            BlockMatcher matcher = cell.matcher();
            if (matcher.isAny()) {
                continue;
            }

            BlockPos worldPos = controllerPos.offset(offsets.get(i));
            BlockState rawState = level.getBlockState(worldPos);
            BlockState state = rawState;

            // 若该格为代理占位方块，先校验归属当前控制器再解包原方块参与结构匹配，严禁跨控制器窃取代理块
            if (rawState.is(MachineryRegistries.FORMED_PROXY_BLOCK.get())) {
                if (level.getBlockEntity(worldPos) instanceof FormedProxyBlockEntity proxy
                        && controllerPos.equals(proxy.getControllerPos())
                        && !proxy.getOriginalState().isAir()) {
                    state = proxy.getOriginalState();
                } else {
                    addError(errors, new ValidationError(
                            ValidationError.Kind.WRONG_BLOCK,
                            worldPos,
                            matcher.describe(),
                            rawState.getBlock().getName()
                    ));
                    continue;
                }
            }

            // 优先检测该位置是否作为允许的弹性仓室放置
            PortRole portRole = matcher.matchesPort(state);
            if (portRole != null) {
                PortConstraint constraint = definition.getPortConstraints().get(portRole);
                if (constraint != null && !constraint.allowedTiers().isEmpty()
                        && state.getBlock() instanceof PortBlock portBlock
                        && !constraint.allowedTiers().contains(portBlock.getPortSpec().tier())) {
                    addError(errors, new ValidationError(
                            ValidationError.Kind.WRONG_BLOCK,
                            worldPos,
                            matcher.describe(),
                            state.getBlock().getName()
                    ));
                    continue;
                }

                // 若禁止共享仓室，校验该仓室是否已被其他控制器独占绑定
                if (!definition.isAllowSharedPorts()) {
                    BlockEntity be = level.getBlockEntity(worldPos);
                    if (be instanceof PortBlockEntity portBe && portBe.isOccupiedByOther(controllerPos)) {
                        addError(errors, new ValidationError(
                                ValidationError.Kind.PORT_OCCUPIED,
                                worldPos,
                                portRole.getDisplayName(),
                                state.getBlock().getName()
                        ));
                        continue;
                    }
                }

                boundPorts.get(portRole).add(worldPos);
                matchedSymbols.computeIfAbsent(cell.symbol(), k -> new ArrayList<>()).add(worldPos);
                continue;
            }

            if (matcher.matches(state)) {
                matchedSymbols.computeIfAbsent(cell.symbol(), k -> new ArrayList<>()).add(worldPos);
                continue;
            }

            ValidationError.Kind errorKind = (!matcher.isAir() && state.isAir())
                    ? ValidationError.Kind.MISSING_BLOCK
                    : ValidationError.Kind.WRONG_BLOCK;
            addError(errors, new ValidationError(
                    errorKind,
                    worldPos,
                    matcher.describe(),
                    state.getBlock().getName()
            ));
        }

        // 核对各仓室角色的数量上下限约束
        for (PortConstraint constraint : definition.getPortConstraints().values()) {
            int actual = boundPorts.get(constraint.role()).size();
            if (actual < constraint.minCount()) {
                addError(errors, new ValidationError(
                        ValidationError.Kind.PORT_TOO_FEW,
                        controllerPos,
                        Component.literal(constraint.role().getDisplayName().getString() + " >= " + constraint.minCount()),
                        Component.literal(String.valueOf(actual))
                ));
            } else if (actual > constraint.maxCount()) {
                addError(errors, new ValidationError(
                        ValidationError.Kind.PORT_TOO_MANY,
                        controllerPos,
                        Component.literal(constraint.role().getDisplayName().getString() + " <= " + constraint.maxCount()),
                        Component.literal(String.valueOf(actual))
                ));
            }
        }

        if (!errors.isEmpty()) {
            return new ValidationResult(ValidationResult.Status.UNFORMED, boundPorts, matchedSymbols, errors, repeatCount);
        }
        return new ValidationResult(ValidationResult.Status.FORMED, boundPorts, matchedSymbols, List.of(), repeatCount);
    }

    private static void addError(List<ValidationError> errors, ValidationError error) {
        if (errors.size() < MAX_REPORTED_ERRORS) {
            errors.add(error);
        }
    }
}
