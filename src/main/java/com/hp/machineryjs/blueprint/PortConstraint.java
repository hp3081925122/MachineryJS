package com.hp.machineryjs.blueprint;

import com.hp.machineryjs.port.PortRole;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 整台多方块对某一类仓室的数量上下限与可选分级约束。
 */
public record PortConstraint(
        PortRole role,
        int minCount,
        int maxCount,
        Set<String> allowedTiers
) {
    public PortConstraint {
        minCount = Math.max(0, minCount);
        maxCount = Math.max(minCount, maxCount);
        allowedTiers = allowedTiers == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(allowedTiers));
    }
}
