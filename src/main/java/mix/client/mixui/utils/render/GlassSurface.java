package mix.client.mixui.utils.render;

import java.awt.Color;

import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import mix.client.mixui.gui.modmenu.GuiModMenu;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.gui.theme.DesignTokens;
import mix.client.mixui.management.nanovg.NanoVGManager;
import net.minecraft.client.Minecraft;

public final class GlassSurface {
    private GlassSurface() {
    }

    public static void draw(NanoVGManager nvg, float x, float y, float width, float height,
                            float radius, float hover, float active) {
        draw(nvg, x, y, width, height, radius, hover, active, 0, 0, 0, 0, 0);
    }

    public static void drawHud(NanoVGManager nvg, float x, float y, float width, float height,
                               float radius, float alpha) {
        float clamped = clamp(alpha);
        if (clamped <= 0.01F) {
            return;
        }
        /* Silent-style lightweight HUD card: 1 flat dark fill + 1 crisp rim (no shadow/sheen multi-pass). */
        nvg.drawRoundedRect(x, y, width, height, radius, scaleAlpha(DesignTokens.SURFACE_HUD, clamped));
        nvg.drawOutlineRoundedRect(x, y, width, height, radius, 1.0F,
                scaleAlpha(DesignTokens.RIM_TOP, clamped));
    }

    private static boolean useLightMenuSurface() {
        Minecraft mc = Minecraft.getMinecraft();
        return !ModMenuTheme.isDark() && mc != null && mc.currentScreen instanceof GuiModMenu;
    }

    public static void draw(NanoVGManager nvg, float x, float y, float width, float height,
                            float radius, float hover, float active, int backdrop,
                            float backdropX, float backdropY, float backdropWidth, float backdropHeight) {
        float amount = clamp(Math.max(hover, active));
        boolean lightMenu = useLightMenuSurface();
        if (backdrop > 0 && !lightMenu) {
            drawBackdrop(nvg, x, y, width, height, radius, backdrop,
                    backdropX, backdropY, backdropWidth, backdropHeight);
        }

        Color fill;
        Color border;
        if (lightMenu) {
            fill = lerp(ModMenuTheme.surfaceContainer(), ModMenuTheme.surfaceContainerHigh(), amount);
            border = ModMenuTheme.outline();
        } else {
            fill = lerp(backdrop > 0 ? DesignTokens.SURFACE_TOP : DesignTokens.SURFACE_HUD,
                    backdrop > 0 ? DesignTokens.SURFACE_TOP_HOVER : DesignTokens.SURFACE_HUD, amount);
            border = lerp(DesignTokens.RIM_TOP, DesignTokens.RIM_TOP_HOVER, amount);
        }
        nvg.drawRoundedRect(x, y, width, height, radius, fill);
        nvg.drawOutlineRoundedRect(x, y, width, height, radius, 1.0F, border);
    }

    public static void drawNested(NanoVGManager nvg, float x, float y, float width, float height,
                                  float radius, float hover, float active) {
        float amount = clamp(Math.max(hover, active));
        Color fill;
        Color border;
        if (useLightMenuSurface()) {
            fill = lerp(new Color(235, 235, 239), new Color(224, 224, 230), amount);
            border = new Color(0, 0, 0, 22);
        } else {
            fill = lerp(new Color(255, 255, 255, 18), new Color(255, 255, 255, 31), amount);
            border = lerp(new Color(255, 255, 255, 26), new Color(255, 255, 255, 31), amount);
        }
        nvg.drawRoundedRect(x, y, width, height, radius, fill);
        nvg.drawOutlineRoundedRect(x, y, width, height, radius, 1.0F, border);
    }

    private static void drawBackdrop(NanoVGManager nvg, float x, float y, float width, float height,
                                     float radius, int image, float imageX, float imageY,
                                     float imageWidth, float imageHeight) {
        long context = nvg.getContext();
        nvg.save();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            NVGPaint paint = NVGPaint.calloc(stack);
            NanoVG.nvgBeginPath(context);
            NanoVG.nvgRoundedRect(context, x, y, width, height, radius);
            float zoom = 1.12F;
            float centerX = x + width / 2.0F;
            float centerY = y + height / 2.0F;
            float zoomX = centerX - (centerX - imageX) * zoom;
            float zoomY = centerY - (centerY - imageY) * zoom;
            NanoVG.nvgImagePattern(context, zoomX, zoomY, imageWidth * zoom, imageHeight * zoom,
                    0.0F, image, 1.0F, paint);
            NanoVG.nvgFillPaint(context, paint);
            NanoVG.nvgFill(context);
        } finally {
            nvg.restore();
        }
    }

    private static Color lerp(Color from, Color to, float amount) {
        return new Color(
                Math.round(lerp(from.getRed(), to.getRed(), amount)),
                Math.round(lerp(from.getGreen(), to.getGreen(), amount)),
                Math.round(lerp(from.getBlue(), to.getBlue(), amount)),
                Math.round(lerp(from.getAlpha(), to.getAlpha(), amount)));
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    private static Color scaleAlpha(Color color, float factor) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(),
                Math.max(0, Math.min(255, Math.round(color.getAlpha() * factor))));
    }

    private static float clamp(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
