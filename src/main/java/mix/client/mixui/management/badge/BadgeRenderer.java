package mix.client.mixui.management.badge;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import mix.client.mixui.logger.MixLogger;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

/** The same chip layout in NanoVG panels and vanilla world-space labels. */
public final class BadgeRenderer {
    public static final int LABEL_SPACE = 12;
    private static final Map<String, ResourceLocation> TEXTURES = new HashMap<String, ResourceLocation>();
    private static Font iconFont;
    private BadgeRenderer() { }

    public static void draw(NanoVGManager nvg, Badge badge, float x, float y, float size) {
        if (badge == null) return;
        Color tint = new Color(badge.tint);
        nvg.drawCircle(x + size / 2F, y + size / 2F, size / 2F,
                new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 46));
        nvg.drawOutlineRoundedRect(x, y, size, size, size / 2F, Math.max(0.5F, size / 24F),
                new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 140));
        nvg.drawCenteredTextMid(badge.glyph, x + size / 2F, y + size / 2F, tint, size * 0.67F, Fonts.MATERIAL);
    }

    public static void drawVanilla(Badge badge, int x, int y, float alpha) {
        if (badge == null) return;
        ResourceLocation texture = TEXTURES.get(badge.id);
        if (texture == null) {
            texture = createTexture(badge);
            TEXTURES.put(badge.id, texture);
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        GlStateManager.color(1F, 1F, 1F, alpha);
        Gui.drawModalRectWithCustomSizedTexture(x, y, 0F, 0F, 9, 9, 9F, 9F);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    private static ResourceLocation createTexture(Badge badge) {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Color tint = new Color(badge.tint);
            graphics.setColor(new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), 46));
            graphics.fillOval(2, 2, 60, 60);
            graphics.setColor(tint);
            graphics.drawOval(2, 2, 60, 60);
            if (iconFont == null) {
                try (InputStream input = BadgeRenderer.class.getResourceAsStream(
                        "/assets/minecraft/mixclient/fonts/MaterialSymbolsRounded.ttf")) {
                    if (input == null) throw new java.io.IOException("Badge icon font is missing");
                    iconFont = Font.createFont(Font.TRUETYPE_FONT, input).deriveFont(42F);
                }
            }
            GlyphVector glyph = iconFont.createGlyphVector(graphics.getFontRenderContext(), badge.glyph);
            Rectangle2D bounds = glyph.getVisualBounds();
            graphics.drawGlyphVector(glyph, (float) (32 - bounds.getCenterX()),
                    (float) (32 - bounds.getCenterY()));
        } catch (Exception exception) {
            MixLogger.error("Failed to rasterize badge icon", exception);
        } finally {
            graphics.dispose();
        }
        return Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation(
                "mix-badge-" + badge.id, new DynamicTexture(image));
    }
}
