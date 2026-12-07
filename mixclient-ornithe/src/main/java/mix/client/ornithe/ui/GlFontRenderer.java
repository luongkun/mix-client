package mix.client.ornithe.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;

/**
 * Shared 2x-oversampled TrueType font atlas rendered through vanilla Minecraft
 * {@link DynamicTexture} + {@link Tessellator} quads, making it 100% compatible
 * with both OpenGL (Forge) and Argentum/OpenGL (Fabric), with zero NanoVG/LWJGL3 dependency.
 */
public final class GlFontRenderer {

    private static final Logger LOGGER = LogManager.getLogger("MixClient");
    private static final float OVERSAMPLE = 2.0f;
    private static final int ATLAS_SIZE = 1024;
    private static final int PAD = 3;
    private static final String EXTRA_CHARS_STR =
            "\u00B7\u00D7\u00B0\u2022\u2039\u203A\u2190\u2192\u2013\u2014\u2026"
            + "\u00C0\u00C1\u00C2\u00C3\u00C8\u00C9\u00CA\u00CC\u00CD\u00D2\u00D3\u00D4\u00D5\u00D9\u00DA\u00DD"
            + "\u00E0\u00E1\u00E2\u00E3\u00E8\u00E9\u00EA\u00EC\u00ED\u00F2\u00F3\u00F4\u00F5\u00F9\u00FA\u00FD"
            + "\u0102\u0103\u0110\u0111\u0128\u0129\u0168\u0169\u01A0\u01A1\u01AF\u01B0"
            + "\u1EA0\u1EA1\u1EA2\u1EA3\u1EA4\u1EA5\u1EA6\u1EA7\u1EA8\u1EA9\u1EAA\u1EAB\u1EAC\u1EAD\u1EAE\u1EAF"
            + "\u1EB0\u1EB1\u1EB2\u1EB3\u1EB4\u1EB5\u1EB6\u1EB7\u1EB8\u1EB9\u1EBA\u1EBB\u1EBC\u1EBD\u1EBE\u1EBF"
            + "\u1EC0\u1EC1\u1EC2\u1EC3\u1EC4\u1EC5\u1EC6\u1EC7\u1EC8\u1EC9\u1ECA\u1ECB\u1ECC\u1ECD\u1ECE\u1ECF"
            + "\u1ED0\u1ED1\u1ED2\u1ED3\u1ED4\u1ED5\u1ED6\u1ED7\u1ED8\u1ED9\u1EDA\u1EDB\u1EDC\u1EDD\u1EDE\u1EDF"
            + "\u1EE0\u1EE1\u1EE2\u1EE3\u1EE4\u1EE5\u1EE6\u1EE7\u1EE8\u1EE9\u1EEA\u1EEB\u1EEC\u1EED\u1EEE\u1EEF"
            + "\u1EF0\u1EF1\u1EF2\u1EF3\u1EF4\u1EF5\u1EF6\u1EF7\u1EF8\u1EF9";
    private static final char[] EXTRA_CHARS = EXTRA_CHARS_STR.toCharArray();

    /** Returns true if every char in {@code s} is covered by the baked TrueType atlas (ASCII + Vietnamese). */
    public static boolean supportsText(String s) {
        if (s == null || s.isEmpty()) return true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 32 && c <= 126) continue;
            if (EXTRA_CHARS_STR.indexOf(c) >= 0) continue;
            return false;
        }
        return true;
    }

    private static final class Glyph {
        final float u0, v0, u1, v1;
        final float width, height;
        final float advance;

        Glyph(float u0, float v0, float u1, float v1, float width, float height, float advance) {
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
            this.width = width;
            this.height = height;
            this.advance = advance;
        }
    }

    private final String fontFileName;
    private final float pointSize;
    private final String textureKey;
    private final float bloomRadius;
    private final Map<Character, Glyph> glyphs = new HashMap<>();

    private ResourceLocation textureLocation;
    private float lineHeight;
    private boolean initialized;
    private boolean failed;

    public GlFontRenderer(String fontFileName, float pointSize, String textureKey) {
        this(fontFileName, pointSize, textureKey, 0.0f);
    }

    public GlFontRenderer(String fontFileName, float pointSize, String textureKey, float bloomRadius) {
        this.fontFileName = fontFileName;
        this.pointSize = pointSize;
        this.textureKey = textureKey;
        this.bloomRadius = Math.max(0.0f, bloomRadius);
    }

    private InputStream openFontStream() {
        String[] candidates = {
            "/assets/mixclient/fonts/" + fontFileName,
            "/assets/minecraft/mixclient/fonts/" + fontFileName
        };
        for (String path : candidates) {
            InputStream stream = GlFontRenderer.class.getResourceAsStream(path);
            if (stream != null) return stream;
        }
        return null;
    }

    private void ensureLoaded() {
        if (initialized || failed) return;
        initialized = true;
        try {
            Font base;
            try (InputStream stream = openFontStream()) {
                if (stream == null) {
                    throw new IllegalStateException("Missing font resource: " + fontFileName);
                }
                base = Font.createFont(Font.TRUETYPE_FONT, stream);
            }
            Font awtFont = base.deriveFont(Font.PLAIN, pointSize * OVERSAMPLE);
            Font fallbackFont = new Font("Segoe UI", Font.PLAIN, Math.max(8, Math.round(pointSize * OVERSAMPLE)));

            int blurPad = bloomRadius > 0.1f ? (int) Math.ceil(bloomRadius * OVERSAMPLE * 1.8f) : 0;
            int atlasDim = (pointSize >= 18.0f || blurPad > 0) ? 2048 : ATLAS_SIZE;
            int pad = PAD + blurPad;

            BufferedImage atlas = new BufferedImage(atlasDim, atlasDim, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = atlas.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setFont(awtFont);
            g.setColor(Color.WHITE);

            FontMetrics metrics = g.getFontMetrics(awtFont);
            FontMetrics fallbackMetrics = g.getFontMetrics(fallbackFont);
            int ascent = metrics.getAscent();
            int cellH = metrics.getHeight() + 2 + blurPad * 2;
            lineHeight = (metrics.getHeight() + 2) / OVERSAMPLE;

            int x = pad;
            int y = pad;
            StringBuilder charset = new StringBuilder();
            for (char c = 32; c <= 126; c++) charset.append(c);
            for (char c : EXTRA_CHARS) charset.append(c);

            for (int i = 0; i < charset.length(); i++) {
                char c = charset.charAt(i);
                boolean useFallback = !awtFont.canDisplay(c) && fallbackFont.canDisplay(c);
                Font useFont = useFallback ? fallbackFont : awtFont;
                FontMetrics useMetrics = useFallback ? fallbackMetrics : metrics;
                int advancePx = Math.max(1, useMetrics.charWidth(c));
                int drawW = advancePx + 4 + blurPad * 2;
                if (x + drawW + pad >= atlasDim) {
                    x = pad;
                    y += cellH + pad;
                }
                if (y + cellH + pad >= atlasDim) break;

                g.setFont(useFont);
                g.drawString(String.valueOf(c), x + 1 + blurPad, y + ascent + blurPad);
                float u0 = x / (float) atlasDim;
                float v0 = y / (float) atlasDim;
                float u1 = (x + drawW) / (float) atlasDim;
                float v1 = (y + cellH) / (float) atlasDim;
                glyphs.put(c, new Glyph(u0, v0, u1, v1, drawW / OVERSAMPLE, cellH / OVERSAMPLE, advancePx / OVERSAMPLE));
                x += drawW + pad;
            }
            g.dispose();

            if (bloomRadius > 0.1f) {
                applyAlphaGaussianBlur(atlas, bloomRadius * OVERSAMPLE);
            }

            DynamicTexture dyn = new DynamicTexture(atlas);
            textureLocation = Minecraft.getMinecraft().getTextureManager()
                    .getDynamicTextureLocation(textureKey, dyn);
            GlStateManager.bindTexture(dyn.getGlTextureId());
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        } catch (Throwable error) {
            failed = true;
            LOGGER.warn("[MixClient] MiSans font atlas init failed for {}", fontFileName, error);
        }
    }

    public boolean ready() {
        ensureLoaded();
        return !failed && textureLocation != null;
    }

    public int fontHeight() {
        ensureLoaded();
        if (failed) return Minecraft.getMinecraft().fontRendererObj.FONT_HEIGHT;
        return Math.max(6, Math.round(lineHeight));
    }

    public int width(String text) {
        if (text == null || text.isEmpty()) return 0;
        ensureLoaded();
        if (failed) return Minecraft.getMinecraft().fontRendererObj.getStringWidth(text);
        float total = 0f;
        Glyph fallback = glyphs.get('?');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            Glyph g = glyphs.get(c);
            if (g == null) g = fallback;
            if (g != null) total += g.advance;
        }
        return Math.round(total);
    }

    public void draw(String text, float x, float y, int argb, boolean shadow) {
        if (text == null || text.isEmpty()) return;
        ensureLoaded();
        if (failed || textureLocation == null) {
            if (shadow) {
                Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(text, Math.round(x), Math.round(y), argb);
            } else {
                Minecraft.getMinecraft().fontRendererObj.drawString(text, Math.round(x), Math.round(y), argb, false);
            }
            return;
        }
        if (shadow) {
            int alpha = (argb >>> 24) & 0xFF;
            int shadowColor = (Math.max(0, (int) (alpha * 0.55f)) << 24);
            drawInternal(text, x + 0.75f, y + 0.75f, shadowColor);
        }
        drawInternal(text, x, y, argb);
    }

    private void drawInternal(String text, float x, float y, int argb) {
        int a = (argb >>> 24) & 0xFF;
        if (a == 0) return;
        int r = (argb >>> 16) & 0xFF;
        int gCol = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;

        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        Minecraft.getMinecraft().getTextureManager().bindTexture(textureLocation);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);

        float blurShift = bloomRadius > 0.1f ? (float) Math.ceil(bloomRadius * OVERSAMPLE * 1.8f) / OVERSAMPLE : 0.0f;
        float cursorX = x - blurShift;
        float topY = y - 1.0f - blurShift;
        Glyph fallback = glyphs.get('?');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            Glyph glyph = glyphs.get(c);
            if (glyph == null) glyph = fallback;
            if (glyph == null) continue;
            if (c != ' ') {
                float gx = cursorX - 0.5f;
                float gw = glyph.width;
                float gh = glyph.height;
                wr.pos(gx, topY + gh, 0.0D).tex(glyph.u0, glyph.v1).color(r, gCol, b, a).endVertex();
                wr.pos(gx + gw, topY + gh, 0.0D).tex(glyph.u1, glyph.v1).color(r, gCol, b, a).endVertex();
                wr.pos(gx + gw, topY, 0.0D).tex(glyph.u1, glyph.v0).color(r, gCol, b, a).endVertex();
                wr.pos(gx, topY, 0.0D).tex(glyph.u0, glyph.v0).color(r, gCol, b, a).endVertex();
            }
            cursorX += glyph.advance;
        }
        tess.draw();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void applyAlphaGaussianBlur(BufferedImage img, float sigma) {
        int w = img.getWidth();
        int h = img.getHeight();
        int rad = Math.max(1, Math.min(14, (int) Math.ceil(sigma * 1.6f)));
        float[] kernel = new float[rad * 2 + 1];
        float sum = 0f;
        float denom = 2f * sigma * sigma;
        for (int i = -rad; i <= rad; i++) {
            float v = (float) Math.exp(-(i * i) / denom);
            kernel[i + rad] = v;
            sum += v;
        }
        for (int i = 0; i < kernel.length; i++) kernel[i] /= sum;

        int[] pixels = img.getRGB(0, 0, w, h, null, 0, w);
        float[] src = new float[w * h];
        float[] tmp = new float[w * h];
        for (int i = 0; i < pixels.length; i++) {
            src[i] = ((pixels[i] >>> 24) & 0xFF) / 255.0f;
        }
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                float acc = 0f;
                for (int k = -rad; k <= rad; k++) {
                    int nx = Math.max(0, Math.min(w - 1, x + k));
                    acc += src[row + nx] * kernel[k + rad];
                }
                tmp[row + x] = acc;
            }
        }
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                float acc = 0f;
                for (int k = -rad; k <= rad; k++) {
                    int ny = Math.max(0, Math.min(h - 1, y + k));
                    acc += tmp[ny * w + x] * kernel[k + rad];
                }
                int a = Math.max(0, Math.min(255, Math.round(acc * 255.0f)));
                pixels[row + x] = (a << 24) | 0x00FFFFFF;
            }
        }
        img.setRGB(0, 0, w, h, pixels, 0, w);
    }
}
