package com.hp.machineryjs.blueprint;

import java.util.Locale;

/**
 * 多方块运行期间供电不足时的进度处理策略。
 */
public enum EnergyLossPolicy {
    /**
     * 暂停推进，保留当前进度且不吞料（默认）。
     */
    PAUSE,
    /**
     * 每 tick 缓慢回退进度（每缺电 1 tick 回退 2 tick，最低归零），不吞料。
     */
    DECAY,
    /**
     * 断电时直接将当前配方进度归零，待供电恢复后重新开始推进，不吞料。
     */
    RESET;

    public static EnergyLossPolicy parseOrThrow(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("缺电策略不能为空，可选值：pause / decay / reset");
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "pause" -> PAUSE;
            case "decay" -> DECAY;
            case "reset" -> RESET;
            default -> throw new IllegalArgumentException("未知的缺电策略 '" + raw + "'，可选值：pause / decay / reset");
        };
    }
}
