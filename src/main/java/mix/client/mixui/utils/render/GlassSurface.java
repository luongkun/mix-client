package mix.client.mixui.utils.render;

import java.awt.Color;

import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.system.MemoryStack;

import mix.client.mixui.gui.theme.DesignTokens;
import mix.client.mixui.management.nanovg.NanoVGManager;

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
        nvg.drawShadow(x, y, width, height, radius, Math.max(1, Math.round(3.0F * clamped)));
        nvg.drawRoundedRect(x, y, width, height, radius, scaleAlpha(DesignTokens.SURFACE_HUD, clamped));
        nvg.drawVerticalGradientRoundedRect(x, y, width, height, radius,
                scaleAlpha(DesignTokens.SHEEN_TOP, clamped), DesignTokens.SHEEN_MID);
        nvg.drawOutlineRoundedRect(x, y, width, height, radius, 1.0F,
                scaleAlpha(DesignTokens.RIM_TOP, clamped));
    }

    public static void draw(NanoVGManager nvg, float x, float y, float width, float height,
                            float radius, float hover, float active, int backdrop,
                            float backdropX, float backdropY, float backdropWidth, float backdropHeight) {
        float amount = clamp(Math.max(hover, active));
        if (backdrop > 0) {
            nvg.drawShadow(x, y, width, height, radius, 4);
            drawBackdrop(nvg, x, y, width, height, radius, backdrop,
                    backdropX, backdropY, backdropWidth, backdropHeight);
        }

        Color fill = lerp(backdrop > 0 ? DesignTokens.SURFACE_TOP : DesignTokens.SURFACE_HUD,
                backdrop > 0 ? DesignTokens.SURFACE_TOP_HOVER : DesignTokens.SURFACE_HUD, amount);
        nvg.drawRoundedRect(x, y, width, height, radius, fill);
        nvg.drawVerticalGradientRoundedRect(x, y, width, height, radius,
                DesignTokens.SHEEN_TOP, DesignTokens.SHEEN_MID);
        nvg.drawOutlineRoundedRect(x, y, width, height, radius, 1.0F,
                lerp(DesignTokens.RIM_TOP, DesignTokens.RIM_TOP_HOVER, amount));
    }

    public static void drawNested(NanoVGManager nvg, float x, float y, float width, float height,
                                  float radius, float hover, float active) {
        /* Adapt+ row/button states: a 7% white tile at rest, 12% on hover (its
           0x1FFFFFFF row highlight). Nothing at rest would erase the play ring
           and the account dots, which have no label to fall back on. */
        float amount = clamp(Math.max(hover, active));
        Color fill = lerp(new Color(255, 255, 255, 18), new Color(255, 255, 255, 31), amount);
        nvg.drawRoundedRect(x, y, width, height, radius, fill);
        nvg.drawOutlineRoundedRect(x, y, width, height, radius, 1.0F,
                lerp(new Color(255, 255, 255, 26), new Color(255, 255, 255, 31), amount));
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
