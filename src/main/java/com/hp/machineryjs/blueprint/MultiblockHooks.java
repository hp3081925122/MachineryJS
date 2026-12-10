package com.hp.machineryjs.blueprint;

import com.hp.machineryjs.kubejs.event.MachineContextJS;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 单台多方块机器挂载的全部 KubeJS 生命周期钩子与 UI 动态回调。
 */
public final class MultiblockHooks {
    public static final MultiblockHooks EMPTY = new MultiblockHooks(
            null, null, null, null, null, null, null, null, Map.of(), Map.of()
    );

    private final @Nullable Consumer<MachineContextJS> onForm;
    private final @Nullable Consumer<MachineContextJS> onBreak;
    private final @Nullable Consumer<MachineContextJS> beforeRecipe;
    private final @Nullable BiFunction<MachineContextJS, Integer, Number> modifyDuration;
    private final @Nullable BiFunction<MachineContextJS, Integer, Number> modifyParallel;
    private final @Nullable BiFunction<MachineContextJS, Integer, Number> modifyEnergy;
    private final @Nullable Consumer<MachineContextJS> onWorkingTick;
    private final @Nullable Consumer<MachineContextJS> onFinish;
    private final Map<String, Function<MachineContextJS, Object>> dynamicTexts;
    private final Map<String, Consumer<MachineContextJS>> buttonHandlers;

    public MultiblockHooks(
            @Nullable Consumer<MachineContextJS> onForm,
            @Nullable Consumer<MachineContextJS> onBreak,
            @Nullable Consumer<MachineContextJS> beforeRecipe,
            @Nullable BiFunction<MachineContextJS, Integer, Number> modifyDuration,
            @Nullable BiFunction<MachineContextJS, Integer, Number> modifyParallel,
            @Nullable BiFunction<MachineContextJS, Integer, Number> modifyEnergy,
            @Nullable Consumer<MachineContextJS> onWorkingTick,
            @Nullable Consumer<MachineContextJS> onFinish,
            Map<String, Function<MachineContextJS, Object>> dynamicTexts,
            Map<String, Consumer<MachineContextJS>> buttonHandlers
    ) {
        this.onForm = onForm;
        this.onBreak = onBreak;
        this.beforeRecipe = beforeRecipe;
        this.modifyDuration = modifyDuration;
        this.modifyParallel = modifyParallel;
        this.modifyEnergy = modifyEnergy;
        this.onWorkingTick = onWorkingTick;
        this.onFinish = onFinish;
        this.dynamicTexts = Collections.unmodifiableMap(new LinkedHashMap<>(dynamicTexts));
        this.buttonHandlers = Collections.unmodifiableMap(new LinkedHashMap<>(buttonHandlers));
    }

    @Nullable
    public Consumer<MachineContextJS> onForm() {
        return onForm;
    }

    @Nullable
    public Consumer<MachineContextJS> onBreak() {
        return onBreak;
    }

    @Nullable
    public Consumer<MachineContextJS> beforeRecipe() {
        return beforeRecipe;
    }

    @Nullable
    public BiFunction<MachineContextJS, Integer, Number> modifyDuration() {
        return modifyDuration;
    }

    @Nullable
    public BiFunction<MachineContextJS, Integer, Number> modifyParallel() {
        return modifyParallel;
    }

    @Nullable
    public BiFunction<MachineContextJS, Integer, Number> modifyEnergy() {
        return modifyEnergy;
    }

    @Nullable
    public Consumer<MachineContextJS> onWorkingTick() {
        return onWorkingTick;
    }

    @Nullable
    public Consumer<MachineContextJS> onFinish() {
        return onFinish;
    }

    public Map<String, Function<MachineContextJS, Object>> dynamicTexts() {
        return dynamicTexts;
    }

    public Map<String, Consumer<MachineContextJS>> buttonHandlers() {
        return buttonHandlers;
    }
}
