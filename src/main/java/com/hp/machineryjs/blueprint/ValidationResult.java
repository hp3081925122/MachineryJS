package com.hp.machineryjs.blueprint;

import com.hp.machineryjs.port.PortRole;
import net.minecraft.core.BlockPos;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 一次多方块结构校验的完整输出：含是否成型、是否因未加载区块挂起、已绑定仓室与符号位置表及错误明细。
 */
public record ValidationResult(
        Status status,
        Map<PortRole, List<BlockPos>> boundPorts,
        Map<Character, List<BlockPos>> matchedSymbols,
        List<ValidationError> errors,
        int repeatCount
) {
    public enum Status {
        FORMED,
        UNFORMED,
        SUSPENDED
    }

    public ValidationResult {
        Map<PortRole, List<BlockPos>> portsCopy = new EnumMap<>(PortRole.class);
        for (PortRole role : PortRole.values()) {
            List<BlockPos> list = boundPorts == null ? null : boundPorts.get(role);
            portsCopy.put(role, list == null ? List.of() : List.copyOf(list));
        }
        boundPorts = Collections.unmodifiableMap(portsCopy);
        matchedSymbols = matchedSymbols == null ? Map.of() : Collections.unmodifiableMap(matchedSymbols);
        errors = errors == null ? List.of() : List.copyOf(errors);
        repeatCount = Math.max(1, repeatCount);
    }

    public ValidationResult(
            Status status,
            Map<PortRole, List<BlockPos>> boundPorts,
            Map<Character, List<BlockPos>> matchedSymbols,
            List<ValidationError> errors
    ) {
        this(status, boundPorts, matchedSymbols, errors, 1);
    }

    public boolean isFormed() {
        return status == Status.FORMED;
    }

    public boolean isSuspended() {
        return status == Status.SUSPENDED;
    }

    public static ValidationResult suspended(BlockPos controllerPos) {
        return new ValidationResult(
                Status.SUSPENDED,
                Map.of(),
                Map.of(),
                List.of(new ValidationError(
                        ValidationError.Kind.CHUNK_UNLOADED,
                        controllerPos,
                        net.minecraft.network.chat.Component.empty(),
                        net.minecraft.network.chat.Component.empty()
                )),
                1
        );
    }
}
