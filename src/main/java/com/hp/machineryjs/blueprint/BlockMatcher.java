package com.hp.machineryjs.blueprint;

import com.hp.machineryjs.block.PortBlock;
import com.hp.machineryjs.port.MachineryBlockRegistry;
import com.hp.machineryjs.port.PortRole;
import com.hp.machineryjs.port.PortSpec;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 多方块单格方块与弹性仓室匹配谓词：支持精确方块、方块标签、属性约束、空气、任意格与弹性仓室替换。
 */
public final class BlockMatcher {
    public enum Kind {
        ANY,
        AIR,
        CONSTRAINED
    }

    private final Kind kind;
    private final Set<ResourceLocation> allowedBlocks;
    private final Set<TagKey<Block>> allowedTags;
    private final Map<String, String> requiredProperties;
    private final Set<PortRole> allowedPorts;
    private final Set<String> allowedPortTiers;
    private final @Nullable Predicate<BlockState> customPredicate;
    private final @Nullable String customDescription;

    private BlockMatcher(
            Kind kind,
            Set<ResourceLocation> allowedBlocks,
            Set<TagKey<Block>> allowedTags,
            Map<String, String> requiredProperties,
            Set<PortRole> allowedPorts,
            Set<String> allowedPortTiers,
            @Nullable Predicate<BlockState> customPredicate,
            @Nullable String customDescription
    ) {
        this.kind = kind;
        this.allowedBlocks = Collections.unmodifiableSet(new LinkedHashSet<>(allowedBlocks));
        this.allowedTags = Collections.unmodifiableSet(new LinkedHashSet<>(allowedTags));
        this.requiredProperties = Collections.unmodifiableMap(new LinkedHashMap<>(requiredProperties));
        this.allowedPorts = allowedPorts.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(allowedPorts));
        this.allowedPortTiers = Collections.unmodifiableSet(new LinkedHashSet<>(allowedPortTiers));
        this.customPredicate = customPredicate;
        this.customDescription = customDescription;
    }

    public static BlockMatcher any() {
        return new BlockMatcher(Kind.ANY, Set.of(), Set.of(), Map.of(), Set.of(), Set.of(), null, null);
    }

    public static BlockMatcher air() {
        return new BlockMatcher(Kind.AIR, Set.of(), Set.of(), Map.of(), Set.of(), Set.of(), null, null);
    }

    public static Builder builder() {
        return new Builder();
    }

    public Kind getKind() {
        return kind;
    }

    public boolean isAny() {
        return kind == Kind.ANY;
    }

    public boolean isAir() {
        return kind == Kind.AIR;
    }

    public Set<PortRole> getAllowedPorts() {
        return allowedPorts;
    }

    public Set<String> getAllowedPortTiers() {
        return allowedPortTiers;
    }

    public Set<ResourceLocation> getAllowedBlocks() {
        return allowedBlocks;
    }

    public Set<TagKey<Block>> getAllowedTags() {
        return allowedTags;
    }

    public Map<String, String> getRequiredProperties() {
        return requiredProperties;
    }

    /**
     * 判断指定方块状态是否符合当前匹配规则（包括基础结构方块与弹性仓室规则）。
     */
    public boolean matches(BlockState state) {
        if (kind == Kind.ANY) {
            return true;
        }
        if (kind == Kind.AIR) {
            return state.isAir();
        }
        if (matchesPort(state) != null) {
            return true;
        }
        if (matchesBaseBlock(state)) {
            return true;
        }
        return customPredicate != null && customPredicate.test(state);
    }

    /**
     * 若目标方块为允许替换的仓室，返回对应仓室角色；否则返回 null。
     */
    @Nullable
    public PortRole matchesPort(BlockState state) {
        if (allowedPorts.isEmpty()) {
            return null;
        }
        if (!(state.getBlock() instanceof PortBlock portBlock)) {
            return null;
        }
        PortSpec spec = portBlock.getPortSpec();
        if (!allowedPorts.contains(spec.role())) {
            return null;
        }
        if (!allowedPortTiers.isEmpty() && !allowedPortTiers.contains(spec.tier())) {
            return null;
        }
        return spec.role();
    }

    /**
     * 判断是否为普通结构方块（不含仓室替换）。
     */
    public boolean matchesBaseBlock(BlockState state) {
        if (kind == Kind.ANY) {
            return true;
        }
        if (kind == Kind.AIR) {
            return state.isAir();
        }
        boolean blockMatched = false;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (allowedBlocks.contains(id)) {
            blockMatched = true;
        } else {
            for (TagKey<Block> tag : allowedTags) {
                if (state.is(tag)) {
                    blockMatched = true;
                    break;
                }
            }
        }
        if (!blockMatched) {
            return false;
        }
        return matchesProperties(state);
    }

    private boolean matchesProperties(BlockState state) {
        if (requiredProperties.isEmpty()) {
            return true;
        }
        for (Map.Entry<String, String> entry : requiredProperties.entrySet()) {
            Property<?> property = state.getBlock().getStateDefinition().getProperty(entry.getKey());
            if (property == null) {
                return false;
            }
            Optional<?> parsed = property.getValue(entry.getValue());
            if (parsed.isEmpty() || !state.getValue(property).equals(parsed.get())) {
                return false;
            }
        }
        return true;
    }

    /**
     * 收集用于客户端全息投影与 JEI/EMI 3D 展示的候选方块状态列表。
     */
    public List<BlockState> getDisplayStates() {
        if (kind == Kind.ANY || kind == Kind.AIR) {
            return List.of();
        }
        List<BlockState> states = new ArrayList<>();
        Set<ResourceLocation> seen = new LinkedHashSet<>();

        for (ResourceLocation blockId : allowedBlocks) {
            if (seen.add(blockId) && BuiltInRegistries.BLOCK.containsKey(blockId)) {
                Block block = BuiltInRegistries.BLOCK.get(blockId);
                if (block != Blocks.AIR) {
                    states.add(applyProperties(block.defaultBlockState()));
                }
            }
        }

        for (TagKey<Block> tag : allowedTags) {
            BuiltInRegistries.BLOCK.getTag(tag).ifPresent(named -> named.forEach(holder -> {
                Block block = holder.value();
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
                if (seen.add(id) && block != Blocks.AIR) {
                    states.add(applyProperties(block.defaultBlockState()));
                }
            }));
        }

        // 若该格仅配置了仓室而无基础方块，则展示对应的仓室方块
        if (states.isEmpty() && !allowedPorts.isEmpty()) {
            for (PortRole role : allowedPorts) {
                for (PortBlock portBlock : MachineryBlockRegistry.getPortsByRole(role)) {
                    if (!allowedPortTiers.isEmpty() && !allowedPortTiers.contains(portBlock.getPortSpec().tier())) {
                        continue;
                    }
                    ResourceLocation id = BuiltInRegistries.BLOCK.getKey(portBlock);
                    if (seen.add(id)) {
                        states.add(portBlock.defaultBlockState());
                    }
                }
            }
        }

        return states;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private BlockState applyProperties(BlockState base) {
        BlockState current = base;
        for (Map.Entry<String, String> entry : requiredProperties.entrySet()) {
            Property prop = current.getBlock().getStateDefinition().getProperty(entry.getKey());
            if (prop != null) {
                Optional<?> parsed = prop.getValue(entry.getValue());
                if (parsed.isPresent()) {
                    current = current.setValue(prop, (Comparable) parsed.get());
                }
            }
        }
        return current;
    }

    /**
     * 生成面向玩家的简洁可读描述，用于报错诊断与结构提示。
     */
    public Component describe() {
        if (customDescription != null && !customDescription.isEmpty()) {
            return Component.literal(customDescription);
        }
        if (kind == Kind.AIR) {
            return Component.translatable("machineryjs.matcher.air");
        }
        if (kind == Kind.ANY) {
            return Component.translatable("machineryjs.matcher.any");
        }
        List<BlockState> preview = getDisplayStates();
        if (!preview.isEmpty()) {
            Component first = preview.get(0).getBlock().getName();
            if (allowedPorts.isEmpty()) {
                return preview.size() > 1
                        ? Component.translatable("machineryjs.matcher.or_more", first, preview.size() - 1)
                        : first;
            }
            return Component.translatable("machineryjs.matcher.or_port", first);
        }
        if (!allowedPorts.isEmpty()) {
            PortRole firstRole = allowedPorts.iterator().next();
            return allowedPorts.size() > 1
                    ? Component.translatable("machineryjs.matcher.or_more", firstRole.getDisplayName(), allowedPorts.size() - 1)
                    : firstRole.getDisplayName();
        }
        if (!allowedTags.isEmpty()) {
            return Component.literal("#" + allowedTags.iterator().next().location());
        }
        return Component.translatable("machineryjs.matcher.unknown");
    }

    /**
     * 解析简洁字符串规则（支持 "minecraft:stone"、"#c:storage_blocks/iron"、"minecraft:furnace[lit=true]"）。
     */
    public static BlockMatcher fromString(String spec) {
        return builder().parse(spec).build();
    }

    public static final class Builder {
        private Kind kind = Kind.CONSTRAINED;
        private final Set<ResourceLocation> allowedBlocks = new LinkedHashSet<>();
        private final Set<TagKey<Block>> allowedTags = new LinkedHashSet<>();
        private final Map<String, String> requiredProperties = new LinkedHashMap<>();
        private final Set<PortRole> allowedPorts = EnumSet.noneOf(PortRole.class);
        private final Set<String> allowedPortTiers = new LinkedHashSet<>();
        private @Nullable Predicate<BlockState> customPredicate;
        private @Nullable String customDescription;

        public Builder any() {
            this.kind = Kind.ANY;
            return this;
        }

        public Builder air() {
            this.kind = Kind.AIR;
            return this;
        }

        public Builder block(String blockSpec) {
            return parse(blockSpec);
        }

        public Builder block(ResourceLocation blockId) {
            this.kind = Kind.CONSTRAINED;
            this.allowedBlocks.add(blockId);
            return this;
        }

        public Builder tag(String tagId) {
            this.kind = Kind.CONSTRAINED;
            String clean = tagId.startsWith("#") ? tagId.substring(1).trim() : tagId.trim();
            ResourceLocation loc = ResourceLocation.tryParse(clean);
            if (loc == null) {
                throw new IllegalArgumentException("无效的方块标签 ID：" + tagId);
            }
            this.allowedTags.add(TagKey.create(Registries.BLOCK, loc));
            return this;
        }

        public Builder property(String name, String value) {
            this.requiredProperties.put(name.trim(), value.trim());
            return this;
        }

        public Builder allowPorts(Collection<PortRole> roles) {
            this.kind = Kind.CONSTRAINED;
            this.allowedPorts.addAll(roles);
            return this;
        }

        public Builder allowPort(PortRole role) {
            this.kind = Kind.CONSTRAINED;
            this.allowedPorts.add(role);
            return this;
        }

        public Builder allowPortTiers(Collection<String> tiers) {
            for (String tier : tiers) {
                if (tier != null && !tier.isBlank()) {
                    this.allowedPortTiers.add(tier.trim());
                }
            }
            return this;
        }

        public Builder predicate(Predicate<BlockState> predicate, @Nullable String description) {
            this.kind = Kind.CONSTRAINED;
            this.customPredicate = predicate;
            this.customDescription = description;
            return this;
        }

        public Builder description(String description) {
            this.customDescription = description;
            return this;
        }

        public Builder parse(String raw) {
            if (raw == null || raw.isBlank()) {
                throw new IllegalArgumentException("方块匹配规则不能为空");
            }
            String trimmed = raw.trim();
            if ("air".equalsIgnoreCase(trimmed) || "minecraft:air".equalsIgnoreCase(trimmed)) {
                return air();
            }
            if ("any".equalsIgnoreCase(trimmed) || "*".equals(trimmed)) {
                return any();
            }
            int bracketStart = trimmed.indexOf('[');
            String base = trimmed;
            if (bracketStart >= 0 && trimmed.endsWith("]")) {
                base = trimmed.substring(0, bracketStart).trim();
                String propsBody = trimmed.substring(bracketStart + 1, trimmed.length() - 1).trim();
                if (!propsBody.isEmpty()) {
                    for (String pair : propsBody.split(",")) {
                        int eq = pair.indexOf('=');
                        if (eq <= 0 || eq == pair.length() - 1) {
                            throw new IllegalArgumentException("无效的方块状态属性片段：" + pair);
                        }
                        requiredProperties.put(pair.substring(0, eq).trim(), pair.substring(eq + 1).trim());
                    }
                }
            }
            if (base.startsWith("#")) {
                return tag(base);
            }
            ResourceLocation id = ResourceLocation.tryParse(base);
            if (id == null) {
                throw new IllegalArgumentException("无效的方块 ID：" + raw);
            }
            if (!BuiltInRegistries.BLOCK.containsKey(id)) {
                throw new IllegalArgumentException("找不到已注册的方块 ID：" + id);
            }
            this.kind = Kind.CONSTRAINED;
            this.allowedBlocks.add(id);
            return this;
        }

        public BlockMatcher build() {
            return new BlockMatcher(
                    kind,
                    allowedBlocks,
                    allowedTags,
                    requiredProperties,
                    allowedPorts,
                    allowedPortTiers,
                    customPredicate,
                    customDescription
            );
        }
    }
}
