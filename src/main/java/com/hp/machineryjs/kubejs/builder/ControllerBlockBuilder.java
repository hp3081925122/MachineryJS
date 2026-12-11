package com.hp.machineryjs.kubejs.builder;

import com.hp.machineryjs.block.ControllerBlock;
import com.hp.machineryjs.port.ControllerSpec;
import com.hp.machineryjs.port.ItemDisplaySpec;
import com.hp.machineryjs.port.MachineryBlockRegistry;
import dev.latvian.mods.kubejs.block.BlockBuilder;
import dev.latvian.mods.kubejs.client.VariantBlockStateGenerator;
import dev.latvian.mods.kubejs.generator.KubeAssetGenerator;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/**
 * 多方块控制器方块构建器（StartupEvents.registry('block', e => e.create('...', 'machineryjs:controller'))）。
 */
public class ControllerBlockBuilder extends BlockBuilder {
    // 默认启用 formed/working 状态，确保成型换贴图与 GeckoLib 整体模型隐藏控制器自身方块开箱即用
    private transient boolean workingBlockState = true;
    private transient int controllerSlots = 0;
    private transient int slotLimit = 64;
    private transient boolean worldInteraction = false;
    private transient ItemDisplaySpec itemDisplay = ItemDisplaySpec.NONE;
    private transient boolean horizontalFacing = true;
    private transient @Nullable String formedTexture = null;
    private transient @Nullable String workingTexture = null;
    private transient @Nullable ResourceLocation formedModel = null;
    private transient @Nullable ResourceLocation workingModel = null;

    public ControllerBlockBuilder(ResourceLocation id) {
        super(id);
        this.hardness = 3.5F;
        this.resistance = 6.0F;
    }

    public ControllerBlockBuilder workingBlockState() {
        return workingBlockState(true);
    }

    public ControllerBlockBuilder workingBlockState(boolean enabled) {
        this.workingBlockState = enabled;
        return this;
    }

    public ControllerBlockBuilder controllerSlots(int count) {
        this.controllerSlots = Math.max(0, Math.min(27, count));
        return this;
    }

    /**
     * 设置控制器自带槽位的单格最大堆叠上限（如中央祭坛设为 1）。
     */
    public ControllerBlockBuilder slotLimit(int limit) {
        this.slotLimit = Math.max(1, Math.min(64, limit));
        return this;
    }

    /**
     * 开启控制器世界内直接右键放入/取出中心槽位物品（槽位为空时右键仍打开控制器界面）。
     */
    public ControllerBlockBuilder worldInteraction() {
        return worldInteraction(true);
    }

    public ControllerBlockBuilder worldInteraction(boolean enabled) {
        this.worldInteraction = enabled;
        if (enabled && this.controllerSlots <= 0) {
            this.controllerSlots = 1;
        }
        return this;
    }

    /**
     * 开启控制器上方 3D 悬浮物品渲染（展示控制器槽位 #0 的物品，原生渲染无需 GeckoLib）。
     */
    public ControllerBlockBuilder displayItem() {
        return displayItem(0.5D, 1.15D, 0.5D, 0.65D, true, true);
    }

    public ControllerBlockBuilder displayItem(double offsetX, double offsetY, double offsetZ) {
        return displayItem(offsetX, offsetY, offsetZ, 0.65D, true, true);
    }

    public ControllerBlockBuilder displayItem(double offsetX, double offsetY, double offsetZ, double scale) {
        return displayItem(offsetX, offsetY, offsetZ, scale, true, true);
    }

    public ControllerBlockBuilder displayItem(double offsetX, double offsetY, double offsetZ, double scale, boolean rotate, boolean bob) {
        if (this.controllerSlots <= 0) {
            this.controllerSlots = 1;
        }
        this.itemDisplay = ItemDisplaySpec.at(offsetX, offsetY, offsetZ, scale, rotate, bob);
        return this;
    }

    /**
     * 中央祭坛控制器一键预设：自动启用 1 个单格上限为 1 的中心槽位、直接右键存取与上方悬浮展示。
     */
    public ControllerBlockBuilder altar() {
        return altar(1.15D);
    }

    public ControllerBlockBuilder altar(double offsetY) {
        this.controllerSlots = Math.max(1, this.controllerSlots);
        this.slotLimit = 1;
        this.worldInteraction = true;
        this.itemDisplay = ItemDisplaySpec.at(0.5D, offsetY, 0.5D, 0.65D, true, true);
        return this;
    }

    public ControllerBlockBuilder facing(String mode) {
        this.horizontalFacing = mode == null || !"none".equalsIgnoreCase(mode.trim());
        return this;
    }

    public ControllerBlockBuilder noFacing() {
        this.horizontalFacing = false;
        return this;
    }

    public ControllerBlockBuilder formedTexture(String texture) {
        this.formedTexture = texture;
        this.workingBlockState = true;
        return this;
    }

    public ControllerBlockBuilder workingTexture(String texture) {
        this.workingTexture = texture;
        this.workingBlockState = true;
        return this;
    }

    public ControllerBlockBuilder formedModel(ResourceLocation model) {
        this.formedModel = model;
        this.workingBlockState = true;
        return this;
    }

    public ControllerBlockBuilder workingModel(ResourceLocation model) {
        this.workingModel = model;
        this.workingBlockState = true;
        return this;
    }

    public ControllerSpec buildSpec() {
        return new ControllerSpec(workingBlockState, controllerSlots, horizontalFacing, slotLimit, worldInteraction, itemDisplay);
    }

    @Override
    public Block createObject() {
        ControllerBlock block = new ControllerBlock(this, buildSpec());
        MachineryBlockRegistry.registerController(this.id, block);
        return block;
    }

    @Override
    protected void generateBlockModels(KubeAssetGenerator generator) {
        super.generateBlockModels(generator);
        if (formedTexture != null && formedModel == null) {
            ResourceLocation modelId = newID("block/", "_formed");
            generator.blockModel(modelId, m -> {
                m.parent(KubeAssetGenerator.CUBE_ALL_BLOCK_MODEL);
                m.texture("all", formedTexture);
            });
        }
        if (workingTexture != null && workingModel == null) {
            ResourceLocation modelId = newID("block/", "_working");
            generator.blockModel(modelId, m -> {
                m.parent(KubeAssetGenerator.CUBE_ALL_BLOCK_MODEL);
                m.texture("all", workingTexture);
            });
        }
    }

    @Override
    protected void generateBlockState(VariantBlockStateGenerator bs) {
        ResourceLocation baseModel = newID("block/", "");
        ResourceLocation fModel = formedModel != null ? formedModel
                : (formedTexture != null ? newID("block/", "_formed") : baseModel);
        ResourceLocation wModel = workingModel != null ? workingModel
                : (workingTexture != null ? newID("block/", "_working") : fModel);

        if (!horizontalFacing && !workingBlockState) {
            bs.simpleVariant("", baseModel);
            return;
        }
        if (!horizontalFacing) {
            bs.variant("formed=false,working=false", v -> v.model(baseModel));
            bs.variant("formed=true,working=false", v -> v.model(fModel));
            bs.variant("formed=false,working=true", v -> v.model(wModel));
            bs.variant("formed=true,working=true", v -> v.model(wModel));
            return;
        }

        String[] dirs = {"north", "east", "south", "west"};
        int[] yRot = {0, 90, 180, 270};
        for (int i = 0; i < dirs.length; i++) {
            String dir = dirs[i];
            int y = yRot[i];
            if (!workingBlockState) {
                bs.variant("facing=" + dir, v -> {
                    var model = v.model(baseModel);
                    if (y != 0) {
                        model.y(y);
                    }
                });
            } else {
                addFacingVariant(bs, "facing=" + dir + ",formed=false,working=false", baseModel, y);
                addFacingVariant(bs, "facing=" + dir + ",formed=true,working=false", fModel, y);
                addFacingVariant(bs, "facing=" + dir + ",formed=false,working=true", wModel, y);
                addFacingVariant(bs, "facing=" + dir + ",formed=true,working=true", wModel, y);
            }
        }
    }

    private static void addFacingVariant(VariantBlockStateGenerator bs, String key, ResourceLocation modelId, int y) {
        bs.variant(key, v -> {
            var model = v.model(modelId);
            if (y != 0) {
                model.y(y);
            }
        });
    }
}
