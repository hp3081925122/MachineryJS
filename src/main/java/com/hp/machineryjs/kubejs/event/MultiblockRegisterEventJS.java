package com.hp.machineryjs.kubejs.event;

import com.hp.machineryjs.MachineryJS;
import com.hp.machineryjs.blueprint.BlockMatcher;
import com.hp.machineryjs.blueprint.EnergyLossPolicy;
import com.hp.machineryjs.blueprint.FormedModelSpec;
import com.hp.machineryjs.blueprint.MultiblockDefinition;
import com.hp.machineryjs.blueprint.MultiblockHooks;
import com.hp.machineryjs.blueprint.PatternCell;
import com.hp.machineryjs.blueprint.PortConstraint;
import com.hp.machineryjs.blueprint.RepeatableLayerSpec;
import com.hp.machineryjs.blueprint.WorkingSoundSpec;
import com.hp.machineryjs.port.MachineryBlockRegistry;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.ui.UiDefinition;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.script.ScriptManager;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.rhino.Callable;
import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.Scriptable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 多方块机器定义注册事件（server_scripts: MachineryEvents.multiblock），支持 /reload 热重载与明确报错诊断。
 */
public final class MultiblockRegisterEventJS extends EventJS {
    private final List<MachineBuilderJS> builders = new ArrayList<>();

    public MachineBuilderJS create(String machineId) {
        ResourceLocation id = ResourceLocation.tryParse(machineId);
        if (id == null) {
            throw new IllegalArgumentException("无效的多方块机器 ID：" + machineId);
        }
        MachineBuilderJS builder = new MachineBuilderJS(id);
        builders.add(builder);
        return builder;
    }

    public List<MultiblockDefinition> buildAll() {
        List<MultiblockDefinition> result = new ArrayList<>(builders.size());
        for (MachineBuilderJS builder : builders) {
            try {
                result.add(builder.build());
            } catch (Exception ex) {
                MachineryJS.LOGGER.error("[MachineryJS] Failed to build multiblock definition '{}': {}", builder.id, ex.getMessage());
                throw ex;
            }
        }
        return result;
    }

    /**
     * 单格符号匹配规则流式构建器。
     */
    public static final class KeyBuilderJS {
        private final BlockMatcher.Builder delegate = BlockMatcher.builder();

        public KeyBuilderJS block(String blockSpec) {
            delegate.block(blockSpec);
            return this;
        }

        public KeyBuilderJS tag(String tagId) {
            delegate.tag(tagId);
            return this;
        }

        public KeyBuilderJS property(String name, String value) {
            delegate.property(name, value);
            return this;
        }

        public KeyBuilderJS air() {
            delegate.air();
            return this;
        }

        public KeyBuilderJS any() {
            delegate.any();
            return this;
        }

        public KeyBuilderJS allowPort(String roleName) {
            delegate.allowPort(PortRole.parseOrThrow(roleName));
            return this;
        }

        public KeyBuilderJS allowPorts(Object roleListOrSingle) {
            if (roleListOrSingle instanceof CharSequence cs) {
                delegate.allowPort(PortRole.parseOrThrow(cs.toString()));
            } else if (roleListOrSingle instanceof Collection<?> col) {
                List<PortRole> roles = new ArrayList<>(col.size());
                for (Object item : col) {
                    roles.add(PortRole.parseOrThrow(String.valueOf(item)));
                }
                delegate.allowPorts(roles);
            } else {
                throw new IllegalArgumentException("allowPorts 参数必须是仓室角色字符串或字符串数组");
            }
            return this;
        }

        public KeyBuilderJS allowPortTiers(Object tiers) {
            if (tiers instanceof CharSequence cs) {
                delegate.allowPortTiers(List.of(cs.toString()));
            } else if (tiers instanceof Collection<?> col) {
                List<String> list = new ArrayList<>(col.size());
                for (Object item : col) {
                    list.add(String.valueOf(item));
                }
                delegate.allowPortTiers(list);
            }
            return this;
        }

        public KeyBuilderJS predicate(Predicate<BlockState> predicate, @Nullable String description) {
            delegate.predicate(predicate, description);
            return this;
        }

        public KeyBuilderJS description(String description) {
            delegate.description(description);
            return this;
        }

        BlockMatcher build() {
            return delegate.build();
        }
    }

    /**
     * 成型整体 GeckoLib 模型流式构建器（用于 .formedGeoModel(m => ...)）。
     */
    public static final class GeoModelBuilderJS {
        private @Nullable ResourceLocation geoModel;
        private @Nullable ResourceLocation texture;
        private @Nullable ResourceLocation animation;
        private String idleAnimation = "idle";
        private String workingAnimation = "working";
        private float offsetX = 0.0F;
        private float offsetY = 0.0F;
        private float offsetZ = 0.0F;
        private float scale = 1.0F;
        private boolean hideController = true;
        private boolean autoGlowing = false;
        private final Set<Character> hideSymbols = new LinkedHashSet<>();

        public GeoModelBuilderJS geo(String geoPath) {
            this.geoModel = FormedModelSpec.parseGeoPath(geoPath);
            return this;
        }

        public GeoModelBuilderJS texture(String texturePath) {
            this.texture = FormedModelSpec.parseTexturePath(texturePath);
            return this;
        }

        public GeoModelBuilderJS animation(@Nullable String animationPath) {
            this.animation = FormedModelSpec.parseAnimationPath(animationPath);
            return this;
        }

        public GeoModelBuilderJS idleAnimation(String name) {
            this.idleAnimation = name == null ? "" : name.trim();
            return this;
        }

        public GeoModelBuilderJS workingAnimation(String name) {
            this.workingAnimation = name == null ? "" : name.trim();
            return this;
        }

        public GeoModelBuilderJS offset(double x, double y, double z) {
            this.offsetX = (float) x;
            this.offsetY = (float) y;
            this.offsetZ = (float) z;
            return this;
        }

        public GeoModelBuilderJS scale(double scale) {
            this.scale = (float) scale;
            return this;
        }

        public GeoModelBuilderJS hideController(boolean hide) {
            this.hideController = hide;
            return this;
        }

        public GeoModelBuilderJS autoGlowing(boolean enabled) {
            this.autoGlowing = enabled;
            return this;
        }

        public GeoModelBuilderJS hideSymbols(Object symbolOrList) {
            if (symbolOrList instanceof CharSequence cs) {
                String s = cs.toString();
                for (int i = 0; i < s.length(); i++) {
                    hideSymbols.add(s.charAt(i));
                }
            } else if (symbolOrList instanceof Collection<?> col) {
                for (Object item : col) {
                    String s = String.valueOf(item);
                    if (!s.isEmpty()) {
                        hideSymbols.add(s.charAt(0));
                    }
                }
            } else {
                throw new IllegalArgumentException("hideSymbols 参数必须是符号字符串或字符数组");
            }
            return this;
        }

        FormedModelSpec build(ResourceLocation machineId) {
            if (geoModel == null) {
                throw new IllegalArgumentException("多方块 '" + machineId + "' 的 formedGeoModel 缺少 .geo(...) 模型路径");
            }
            if (texture == null) {
                throw new IllegalArgumentException("多方块 '" + machineId + "' 的 formedGeoModel 缺少 .texture(...) 贴图路径");
            }
            return new FormedModelSpec(
                    geoModel,
                    texture,
                    animation,
                    idleAnimation,
                    workingAnimation,
                    offsetX,
                    offsetY,
                    offsetZ,
                    scale,
                    hideController,
                    autoGlowing,
                    hideSymbols
            );
        }
    }

    /**
     * 单台多方块机器流式定义构建器。
     */
    public static final class MachineBuilderJS {
        private final ResourceLocation id;
        private ResourceLocation controllerId;
        private @Nullable Component displayName;
        private char controllerSymbol = '@';
        private final List<List<String>> layers = new ArrayList<>();
        private final Map<Character, BlockMatcher> symbolMap = new LinkedHashMap<>();
        private final Map<PortRole, PortConstraint> portConstraints = new EnumMap<>(PortRole.class);
        private boolean allowSharedPorts = false;
        private int workingTickInterval = 10;
        private int fallbackCheckInterval = 100;
        private int baseParallel = 1;
        private int repeatableLayerIndex = -1;
        private int repeatableMin = 1;
        private int repeatableMax = 1;
        private EnergyLossPolicy energyLossPolicy = EnergyLossPolicy.PAUSE;
        private @Nullable WorkingSoundSpec workingSound;
        private @Nullable FormedModelSpec formedModel;
        private @Nullable UiBuilderJS uiBuilder;

        private @Nullable Consumer<MachineContextJS> onForm;
        private @Nullable Consumer<MachineContextJS> onBreak;
        private @Nullable Consumer<MachineContextJS> beforeRecipe;
        private @Nullable BiFunction<MachineContextJS, Integer, Number> modifyDuration;
        private @Nullable BiFunction<MachineContextJS, Integer, Number> modifyParallel;
        private @Nullable BiFunction<MachineContextJS, Integer, Number> modifyEnergy;
        private @Nullable Consumer<MachineContextJS> onWorkingTick;
        private @Nullable Consumer<MachineContextJS> onFinish;

        MachineBuilderJS(ResourceLocation id) {
            this.id = id;
            this.controllerId = id;
        }

        public MachineBuilderJS controller(String controllerBlockId) {
            ResourceLocation parsed = ResourceLocation.tryParse(controllerBlockId);
            if (parsed == null) {
                throw new IllegalArgumentException("多方块 '" + id + "' 的控制器 ID 无效：" + controllerBlockId);
            }
            this.controllerId = parsed;
            return this;
        }

        public MachineBuilderJS controllerSymbol(String symbol) {
            if (symbol == null || symbol.length() != 1) {
                throw new IllegalArgumentException("控制器符号必须为单个字符：" + symbol);
            }
            this.controllerSymbol = symbol.charAt(0);
            return this;
        }

        public MachineBuilderJS displayName(Component name) {
            this.displayName = name;
            return this;
        }

        public MachineBuilderJS pattern(List<List<String>> layersInput) {
            this.layers.clear();
            if (layersInput == null || layersInput.isEmpty()) {
                throw new IllegalArgumentException("多方块 '" + id + "' 的 pattern 不能为空");
            }
            for (List<String> layer : layersInput) {
                if (layer == null || layer.isEmpty()) {
                    throw new IllegalArgumentException("多方块 '" + id + "' 存在空图层");
                }
                this.layers.add(List.copyOf(layer));
            }
            return this;
        }

        public MachineBuilderJS aisle(String... rows) {
            if (rows == null || rows.length == 0) {
                throw new IllegalArgumentException("aisle 图层行不能为空");
            }
            this.layers.add(List.of(rows));
            return this;
        }

        @SuppressWarnings("unchecked")
        public MachineBuilderJS where(String symbol, Object matcherOrConfigurer) {
            char ch = validateWhereSymbol(symbol);
            if (matcherOrConfigurer instanceof CharSequence cs) {
                symbolMap.put(ch, BlockMatcher.fromString(cs.toString()));
            } else if (matcherOrConfigurer instanceof Consumer<?> consumer) {
                KeyBuilderJS kb = new KeyBuilderJS();
                ((Consumer<KeyBuilderJS>) consumer).accept(kb);
                symbolMap.put(ch, kb.build());
            } else if (matcherOrConfigurer instanceof Callable callable) {
                KeyBuilderJS kb = new KeyBuilderJS();
                invokeJsCallback(callable, kb);
                symbolMap.put(ch, kb.build());
            } else {
                throw new IllegalArgumentException("多方块 '" + id + "' 符号 '" + ch + "' 的匹配规则必须是字符串或配置回调函数");
            }
            return this;
        }

        /**
         * 复用当前正在执行的 KubeJS 服务端 Rhino Context 直接调用 JS 回调，避免新建空 Context 导致 getTopCallOrThrow 异常。
         */
        private static void invokeJsCallback(Callable callable, Object arg) {
            ScriptManager manager = ScriptType.SERVER.manager.get();
            Context cx = manager != null && manager.context != null
                    ? manager.context
                    : ScriptManager.getCurrentContext();
            if (cx == null) {
                cx = Context.enter();
            }
            Scriptable scope = null;
            if (callable instanceof Scriptable s && s.getParentScope() != null) {
                scope = s.getParentScope();
            }
            if (scope == null && cx.hasTopCallScope()) {
                scope = cx.getTopCallScope();
            }
            if (scope == null && manager != null) {
                scope = manager.topLevelScope;
            }
            Object jsArg = Context.javaToJS(cx, arg, scope);
            cx.callSync(callable, scope, scope, new Object[]{jsArg});
        }

        private char validateWhereSymbol(String symbol) {
            if (symbol == null || symbol.length() != 1) {
                throw new IllegalArgumentException("多方块 '" + id + "' 的 where 符号必须为单字符：" + symbol);
            }
            char ch = symbol.charAt(0);
            if (ch == controllerSymbol) {
                throw new IllegalArgumentException("多方块 '" + id + "' 不需要为控制器符号 '" + ch + "' 重复定义 where");
            }
            return ch;
        }

        public MachineBuilderJS portLimit(String roleName, int minCount, int maxCount) {
            PortRole role = PortRole.parseOrThrow(roleName);
            PortConstraint existing = portConstraints.get(role);
            Set<String> tiers = existing == null ? Set.of() : existing.allowedTiers();
            portConstraints.put(role, new PortConstraint(role, minCount, maxCount, tiers));
            return this;
        }

        public MachineBuilderJS portTier(String roleName, Object tiers) {
            PortRole role = PortRole.parseOrThrow(roleName);
            Set<String> tierSet = new LinkedHashSet<>();
            if (tiers instanceof CharSequence cs) {
                tierSet.add(cs.toString().trim());
            } else if (tiers instanceof Collection<?> col) {
                for (Object item : col) {
                    tierSet.add(String.valueOf(item).trim());
                }
            }
            PortConstraint existing = portConstraints.get(role);
            int min = existing == null ? 0 : existing.minCount();
            int max = existing == null ? Integer.MAX_VALUE : existing.maxCount();
            portConstraints.put(role, new PortConstraint(role, min, max, tierSet));
            return this;
        }

        public MachineBuilderJS allowSharedPorts(boolean allow) {
            this.allowSharedPorts = allow;
            return this;
        }

        public MachineBuilderJS workingTickInterval(int ticks) {
            this.workingTickInterval = Math.max(1, ticks);
            return this;
        }

        public MachineBuilderJS fallbackCheckInterval(int ticks) {
            this.fallbackCheckInterval = Math.max(20, ticks);
            return this;
        }

        public MachineBuilderJS baseParallel(int parallel) {
            this.baseParallel = Math.max(1, parallel);
            return this;
        }

        /**
         * 指定蓝图中某一层（0 为最底层，不可包含控制器符号）可按 [minRepeat, maxRepeat] 纵向叠层。
         */
        public MachineBuilderJS repeatableLayer(int layerIndex, int minRepeat, int maxRepeat) {
            if (layerIndex < 0) {
                throw new IllegalArgumentException("多方块 '" + id + "' 的可重复层下标不能为负数：" + layerIndex);
            }
            if (minRepeat < 1 || maxRepeat < minRepeat || maxRepeat > RepeatableLayerSpec.MAX_ALLOWED_REPEAT) {
                throw new IllegalArgumentException(
                        "多方块 '" + id + "' 的叠层区间无效：[" + minRepeat + ", " + maxRepeat + "]（允许范围 1~" + RepeatableLayerSpec.MAX_ALLOWED_REPEAT + "）"
                );
            }
            this.repeatableLayerIndex = layerIndex;
            this.repeatableMin = minRepeat;
            this.repeatableMax = maxRepeat;
            return this;
        }

        /**
         * 配置运行中供电不足时的进度策略：'pause'（默认暂停）/ 'decay'（缓慢退进度）/ 'reset'（进度归零）。
         */
        public MachineBuilderJS onEnergyLoss(String policy) {
            this.energyLossPolicy = EnergyLossPolicy.parseOrThrow(policy);
            return this;
        }

        /**
         * 配置工作期间自动循环播放的音效简写。
         */
        public MachineBuilderJS workingSound(String soundId) {
            return workingSound(soundId, 0.6F, 1.0F, 20);
        }

        public MachineBuilderJS workingSound(String soundId, float volume, float pitch) {
            return workingSound(soundId, volume, pitch, 20);
        }

        public MachineBuilderJS workingSound(String soundId, float volume, float pitch, int intervalTicks) {
            ResourceLocation loc = ResourceLocation.tryParse(soundId == null ? "" : soundId.trim());
            if (loc == null) {
                throw new IllegalArgumentException("多方块 '" + id + "' 的工作音效 ID 无效：" + soundId);
            }
            this.workingSound = new WorkingSoundSpec(loc, volume, pitch, intervalTicks);
            return this;
        }

        /**
         * 配置多方块成型后的整体 GeckoLib 模型（简写：仅指定 .geo.json 与贴图，默认隐藏全部普通结构方块并保留仓室可见）。
         */
        public MachineBuilderJS formedGeoModel(String geoPath, String texturePath) {
            return formedGeoModel(geoPath, texturePath, null);
        }

        /**
         * 配置多方块成型后的整体 GeckoLib 模型（简写：指定 .geo.json、贴图与可选 .animation.json）。
         */
        public MachineBuilderJS formedGeoModel(String geoPath, String texturePath, @Nullable String animationPath) {
            this.formedModel = new FormedModelSpec(
                    FormedModelSpec.parseGeoPath(geoPath),
                    FormedModelSpec.parseTexturePath(texturePath),
                    FormedModelSpec.parseAnimationPath(animationPath),
                    "idle",
                    "working",
                    0.0F,
                    0.0F,
                    0.0F,
                    1.0F,
                    true,
                    false,
                    Set.of()
            );
            return this;
        }

        /**
         * 通过回调精细配置多方块成型后的整体 GeckoLib 模型（偏移、缩放、动画名、指定隐藏符号、自动发光层等）。
         */
        public MachineBuilderJS formedGeoModel(Consumer<GeoModelBuilderJS> configurer) {
            if (configurer == null) {
                throw new IllegalArgumentException("多方块 '" + id + "' 的 formedGeoModel 配置回调不能为空");
            }
            GeoModelBuilderJS mb = new GeoModelBuilderJS();
            configurer.accept(mb);
            this.formedModel = mb.build(id);
            return this;
        }

        public MachineBuilderJS ui(Consumer<UiBuilderJS> configurer) {
            UiBuilderJS builder = new UiBuilderJS();
            configurer.accept(builder);
            this.uiBuilder = builder;
            return this;
        }

        public MachineBuilderJS onForm(Consumer<MachineContextJS> hook) {
            this.onForm = hook;
            return this;
        }

        public MachineBuilderJS onBreak(Consumer<MachineContextJS> hook) {
            this.onBreak = hook;
            return this;
        }

        public MachineBuilderJS beforeRecipe(Consumer<MachineContextJS> hook) {
            this.beforeRecipe = hook;
            return this;
        }

        public MachineBuilderJS modifyDuration(BiFunction<MachineContextJS, Integer, Number> fn) {
            this.modifyDuration = fn;
            return this;
        }

        public MachineBuilderJS modifyParallel(BiFunction<MachineContextJS, Integer, Number> fn) {
            this.modifyParallel = fn;
            return this;
        }

        public MachineBuilderJS modifyEnergy(BiFunction<MachineContextJS, Integer, Number> fn) {
            this.modifyEnergy = fn;
            return this;
        }

        public MachineBuilderJS onWorkingTick(Consumer<MachineContextJS> hook) {
            this.onWorkingTick = hook;
            return this;
        }

        public MachineBuilderJS onFinish(Consumer<MachineContextJS> hook) {
            this.onFinish = hook;
            return this;
        }

        MultiblockDefinition build() {
            if (MachineryBlockRegistry.getController(controllerId) == null) {
                throw new IllegalArgumentException(
                        "多方块 '" + id + "' 指定的控制器方块 '" + controllerId + "' 未使用 'machineryjs:controller' 注册"
                );
            }
            if (layers.isEmpty()) {
                throw new IllegalArgumentException("多方块 '" + id + "' 缺少 pattern 蓝图定义");
            }

            // 校验各层行列一致性并定位唯一控制器符号 '@'
            int expectedRows = layers.get(0).size();
            int expectedCols = layers.get(0).get(0).length();
            if (expectedCols == 0) {
                throw new IllegalArgumentException("多方块 '" + id + "' 的蓝图行长度不能为 0");
            }

            int ctrlLayer = -1, ctrlRow = -1, ctrlCol = -1;
            for (int y = 0; y < layers.size(); y++) {
                List<String> rows = layers.get(y);
                if (rows.size() != expectedRows) {
                    throw new IllegalArgumentException(
                            "多方块 '" + id + "' 第 " + y + " 层行数 (" + rows.size() + ") 与第 0 层 (" + expectedRows + ") 不一致"
                    );
                }
                for (int r = 0; r < rows.size(); r++) {
                    String line = rows.get(r);
                    if (line.length() != expectedCols) {
                        throw new IllegalArgumentException(
                                "多方块 '" + id + "' 第 " + y + " 层第 " + r + " 行长度 (" + line.length() + ") 与首行 (" + expectedCols + ") 不一致"
                        );
                    }
                    for (int c = 0; c < line.length(); c++) {
                        if (line.charAt(c) == controllerSymbol) {
                            if (ctrlLayer >= 0) {
                                throw new IllegalArgumentException(
                                        "多方块 '" + id + "' 的蓝图中出现了多个控制器符号 '" + controllerSymbol + "'"
                                );
                            }
                            ctrlLayer = y;
                            ctrlRow = r;
                            ctrlCol = c;
                        }
                    }
                }
            }

            if (ctrlLayer < 0) {
                throw new IllegalArgumentException(
                        "多方块 '" + id + "' 的蓝图中缺少控制器符号 '" + controllerSymbol + "'"
                );
            }

            List<PatternCell> cells = new ArrayList<>(layers.size() * expectedRows * expectedCols);
            for (int y = 0; y < layers.size(); y++) {
                List<String> rows = layers.get(y);
                for (int r = 0; r < rows.size(); r++) {
                    String line = rows.get(r);
                    for (int c = 0; c < line.length(); c++) {
                        char ch = line.charAt(c);
                        int relX = c - ctrlCol;
                        int relY = y - ctrlLayer;
                        int relZ = r - ctrlRow;
                        if (ch == controllerSymbol) {
                            cells.add(new PatternCell(relX, relY, relZ, ch, true, BlockMatcher.any()));
                            continue;
                        }
                        BlockMatcher matcher = symbolMap.get(ch);
                        if (matcher == null) {
                            if (ch == ' ' || ch == '_') {
                                // 未显式指定空格或下划线时，默认视为任意方块（不约束）；如需强制空气可显式 where(' ', p => p.air())
                                matcher = BlockMatcher.any();
                            } else {
                                throw new IllegalArgumentException(
                                        "多方块 '" + id + "' 蓝图第 " + y + " 层第 " + r + " 行使用了未定义的符号 '" + ch + "'，请通过 .where('" + ch + "', ...) 定义"
                                );
                            }
                        }
                        cells.add(new PatternCell(relX, relY, relZ, ch, false, matcher));
                    }
                }
            }

            RepeatableLayerSpec repeatableSpec = null;
            if (repeatableLayerIndex >= 0) {
                if (repeatableLayerIndex >= layers.size()) {
                    throw new IllegalArgumentException(
                            "多方块 '" + id + "' 的可重复层下标 " + repeatableLayerIndex + " 超出蓝图总层数 " + layers.size()
                    );
                }
                if (repeatableLayerIndex == ctrlLayer) {
                    throw new IllegalArgumentException(
                            "多方块 '" + id + "' 的可重复层不能是控制器所在层（第 " + ctrlLayer + " 层）"
                    );
                }
                repeatableSpec = new RepeatableLayerSpec(repeatableLayerIndex - ctrlLayer, repeatableMin, repeatableMax);
            }

            UiDefinition ui = uiBuilder != null ? uiBuilder.buildDefinition() : null;
            MultiblockHooks hooks = new MultiblockHooks(
                    onForm,
                    onBreak,
                    beforeRecipe,
                    modifyDuration,
                    modifyParallel,
                    modifyEnergy,
                    onWorkingTick,
                    onFinish,
                    uiBuilder != null ? uiBuilder.getDynamicTexts() : Map.of(),
                    uiBuilder != null ? uiBuilder.getButtonHandlers() : Map.of()
            );

            return new MultiblockDefinition(
                    id,
                    controllerId,
                    displayName,
                    cells,
                    portConstraints,
                    allowSharedPorts,
                    workingTickInterval,
                    fallbackCheckInterval,
                    baseParallel,
                    repeatableSpec,
                    energyLossPolicy,
                    workingSound,
                    formedModel,
                    ui,
                    hooks
            );
        }
    }
}
