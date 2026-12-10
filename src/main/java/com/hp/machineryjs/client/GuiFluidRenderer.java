package com.hp.machineryjs.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * 客户端界面绘制辅助：提供原版风格不透明主面板、姿态感知裁剪以及流体槽静态贴图染色平铺绘制。
 */
public final class GuiFluidRenderer {
    private GuiFluidRenderer() {
    }

    /**
     * 绘制原版风格不透明浅灰容器主窗口（#C6C6C6 底色 + 外黑框 + 左上高光 + 右下阴影），
     * 保证容器界面的深灰文字与 HPSlib 凹陷子面板/槽位框在任意世界背景下均清晰可读。
     */
    public static void drawWindowBackground(GuiGraphics g, int x, int y, int width, int height) {
        if (width < 8 || height < 8) {
            return;
        }
        int x2 = x + width;
        int y2 = y + height;
        // 主底色填充
        g.fill(x + 1, y + 1, x2 - 1, y2 - 1, 0xFFC6C6C6);
        // 外圈黑色圆角描边
        g.fill(x + 2, y, x2 - 2, y + 1, 0xFF000000);
        g.fill(x + 2, y2 - 1, x2 - 2, y2, 0xFF000000);
        g.fill(x, y + 2, x + 1, y2 - 2, 0xFF000000);
        g.fill(x2 - 1, y + 2, x2, y2 - 2, 0xFF000000);
        g.fill(x + 1, y + 1, x + 2, y + 2, 0xFF000000);
        g.fill(x2 - 2, y + 1, x2 - 1, y + 2, 0xFF000000);
        g.fill(x + 1, y2 - 2, x + 2, y2 - 1, 0xFF000000);
        g.fill(x2 - 2, y2 - 2, x2 - 1, y2 - 1, 0xFF000000);
        // 左上白色高光倒角
        g.fill(x + 2, y + 1, x2 - 2, y + 3, 0xFFFFFFFF);
        g.fill(x + 1, y + 2, x + 3, y2 - 2, 0xFFFFFFFF);
        g.fill(x + 3, y + 3, x + 4, y + 4, 0xFFFFFFFF);
        // 右下深灰阴影倒角
        g.fill(x + 2, y2 - 3, x2 - 2, y2 - 1, 0xFF555555);
        g.fill(x2 - 3, y + 2, x2 - 1, y2 - 2, 0xFF555555);
        g.fill(x2 - 4, y2 - 4, x2 - 3, y2 - 3, 0xFF555555);
        // 右上与左下过渡灰点
        g.fill(x2 - 3, y + 1, x2 - 2, y + 2, 0xFFC6C6C6);
        g.fill(x2 - 2, y + 2, x2 - 1, y + 3, 0xFFC6C6C6);
        g.fill(x + 1, y2 - 3, x + 2, y2 - 2, 0xFFC6C6C6);
        g.fill(x + 2, y2 - 2, x + 3, y2 - 1, 0xFFC6C6C6);
    }

    /**
     * 按当前 PoseStack 矩阵将局部矩形变换到屏幕 GUI 坐标后开启 Scissor 裁剪，兼容 JEI/EMI 平移矩阵与任意 GUI Scale。
     */
    public static void enableTransformedScissor(GuiGraphics guiGraphics, int x, int y, int width, int height) {
        Matrix4f mat = guiGraphics.pose().last().pose();
        Vector4f tl = mat.transform(new Vector4f(x, y, 0.0F, 1.0F));
        Vector4f br = mat.transform(new Vector4f(x + width, y + height, 0.0F, 1.0F));
        int sx0 = Math.round(Math.min(tl.x, br.x));
        int sy0 = Math.round(Math.min(tl.y, br.y));
        int sx1 = Math.round(Math.max(tl.x, br.x));
        int sy1 = Math.round(Math.max(tl.y, br.y));
        guiGraphics.enableScissor(sx0, sy0, sx1, sy1);
    }

    public static void drawFluidBar(GuiGraphics guiGraphics, FluidStack fluid, int capacity, int x, int y, int width, int height) {
        if (fluid == null || fluid.isEmpty() || capacity <= 0 || width <= 0 || height <= 0) {
            return;
        }
        int fillHeight = Math.max(1, Math.min(height, (int) Math.round(height * (fluid.getAmount() / (double) capacity))));
        int startY = y + height - fillHeight;

        IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(fluid.getFluid());
        ResourceLocation stillTex = ext.getStillTexture(fluid);
        if (stillTex == null) {
            return;
        }
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(stillTex);
        int tint = ext.getTintColor(fluid);
        float a = ((tint >>> 24) & 0xFF) / 255.0F;
        if (a <= 0.0F) {
            a = 1.0F;
        }
        float r = ((tint >>> 16) & 0xFF) / 255.0F;
        float g = ((tint >>> 8) & 0xFF) / 255.0F;
        float b = (tint & 0xFF) / 255.0F;

        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(r, g, b, a);
        enableTransformedScissor(guiGraphics, x, startY, width, y + height - startY);
        for (int ty = startY; ty < y + height; ty += 16) {
            for (int tx = x; tx < x + width; tx += 16) {
                guiGraphics.blit(tx, ty, 0, 16, 16, sprite);
            }
        }
        guiGraphics.disableScissor();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public static String formatFe(long fe) {
        if (fe >= 1_000_000_000L) {
            return String.format("%.2f GFE", fe / 1_000_000_000.0);
        }
        if (fe >= 1_000_000L) {
            return String.format("%.2f MFE", fe / 1_000_000.0);
        }
        if (fe >= 1_000L) {
            return String.format("%.1f kFE", fe / 1_000.0);
        }
        return fe + " FE";
    }
}
