package mix.client.ornithe.ui;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;

/**
 * 1:1 Port of Grim Client 5.0's MTSDF (Multi-channel + True SDF) Font Engine.
 * Loads Grim's exact {@code assets/mixclient/grim/fonts.json.gz} packed IEEE-754 glyph metrics
 * and {@code assets/mixclient/grim/<FontName>.rgba.gz} raw RGBA8888 MTSDF atlases,
 * rendered through Grim's exact {@code msdf_mask-fragment.glsl} shader in {@link GlShaderEngine}.
 */
public final class GrimMsdfFont {

    private static final Logger LOGGER = LogManager.getLogger("MixClient");

    private static final class Glyph {
        final float advance;
        final float planeLeft;
        final float planeTop;
        final float planeWidth;
        final float planeHeight;
        final float u0, v0, u1, v1;

        Glyph(float advance, float planeLeft, float planeTop, float planeWidth, float planeHeight,
              float u0, float v0, float u1, float v1) {
            this.advance = advance;
            this.planeLeft = planeLeft;
            this.planeTop = planeTop;
            this.planeWidth = planeWidth;
            this.planeHeight = planeHeight;
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
        }
    }

    private static final class AtlasData {
        final String name;
        final int width;
        final int height;
        final float distanceRange;
        final float lineHeight;
        final float ascender;
        final Map<Integer, Glyph> glyphs = new HashMap<>();
        int glTexId = 0;
        boolean uploadAttempted = false;
        boolean uploadFailed = false;

        AtlasData(String name, int width, int height, float distanceRange, float lineHeight, float ascender) {
            this.name = name;
            this.width = width;
            this.height = height;
            this.distanceRange = distanceRange;
            this.lineHeight = lineHeight;
            this.ascender = ascender;
        }

        boolean ensureTexture() {
            if (uploadAttempted) return !uploadFailed && glTexId != 0;
            uploadAttempted = true;
            String path = "/assets/mixclient/grim/" + name + ".rgba.gz";
            try (InputStream raw = GrimMsdfFont.class.getResourceAsStream(path)) {
                if (raw == null) {
                    uploadFailed = true;
                    return false;
                }
                int expected = width * height * 4;
                byte[] bytes = readAllBytes(new GZIPInputStream(new BufferedInputStream(raw, 32768)), expected);
                if (bytes.length < expected) {
                    uploadFailed = true;
                    return false;
                }
                ByteBuffer buf = ByteBuffer.allocateDirect(expected).order(ByteOrder.nativeOrder());
                buf.put(bytes, 0, expected);
                buf.flip();

                int tex = GL11.glGenTextures();
                GlStateManager.bindTexture(tex);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0,
                        GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                GlStateManager.bindTexture(0);
                glTexId = tex;
                LOGGER.info("[MixClient] Loaded Grim MSDF atlas {} ({}x{}, {} glyphs)", name, width, height, glyphs.size());
                return true;
            } catch (Throwable err) {
                uploadFailed = true;
                LOGGER.warn("[MixClient] Failed to load Grim MSDF atlas {}: {}", name, err.getMessage());
                return false;
            }
        }
    }

    private static final Map<String, AtlasData> ATLASES = new HashMap<>();
    private static final Map<Integer, GrimMsdfFont> ICON_CACHE = new HashMap<>();
    private static boolean manifestLoaded = false;
    private static final GrimMsdfFont GRIM_ICONS = new GrimMsdfFont("Icons", 12.0f, 0.02f);

    /** Renders a single MSDF icon glyph from Grim's exact {@code Icons.rgba.gz} atlas (cached per size, zero per-frame alloc). */
    public static boolean drawGrimIcon(int codepoint, float x, float y, float size, int argb, float viewScale) {
        if (!GRIM_ICONS.ready()) return false;
        AtlasData a = GRIM_ICONS.atlas();
        if (a == null) return false;
        Glyph g = a.glyphs.get(codepoint);
        if (g == null) return false;
        int key = Math.max(10, Math.round(size * 10.0f));
        GrimMsdfFont sized = ICON_CACHE.get(key);
        if (sized == null) {
            sized = new GrimMsdfFont("Icons", key / 10.0f, 0.02f);
            ICON_CACHE.put(key, sized);
        }
        sized.draw(String.valueOf((char) codepoint), x, y, argb, false, viewScale);
        return true;
    }

    /** Maps Mix Client UI icon names to Grim's verified {@code Icons.rgba.gz} MSDF codepoints. */
    public static boolean drawNamedGrimIcon(String name, float x, float y, float size, int argb, float viewScale) {
        if (name == null) return false;
        int cp;
        switch (name) {
            case "back": cp = 59911; break;
            case "check": cp = 59918; break;
            case "cps": case "mouse": cp = 59927; break;
            case "clock": cp = 59928; break;
            case "close": cp = 59930; break;
            case "potion": cp = 59935; break;
            case "fire": cp = 59939; break;
            case "eye": case "render": cp = 59940; break;
            case "gear": cp = 59943; break;
            case "modules": cp = 59946; break;
            case "camera": cp = 59947; break;
            case "keystrokes": case "keybind": cp = 59951; break;
            case "scoreboard": cp = 59956; break;
            case "coords": cp = 59958; break;
            case "search": cp = 59960; break;
            case "wardrobe": case "palette": cp = 59964; break;
            case "hud": cp = 59977; break;
            case "refresh": cp = 59979; break;
            case "shield": case "armor": cp = 59982; break;
            case "settings": case "sliders": cp = 59983; break;
            case "spark": cp = 59984; break;
            case "sound": cp = 59985; break;
            case "star": cp = 59987; break;
            case "target": case "crosshair": cp = 59989; break;
            case "profile": case "user": cp = 59995; break;
            case "ping": cp = 59996; break;
            default: return false;
        }
        return drawGrimIcon(cp, x, y, size, argb, viewScale);
    }

    private final String fontName;
    private final float emSize;
    private final float thickness;

    public GrimMsdfFont(String fontName, float emSize, float thickness) {
        this.fontName = fontName;
        this.emSize = emSize;
        this.thickness = thickness;
    }

    private static void ensureManifest() {
        if (manifestLoaded) return;
        manifestLoaded = true;
        try (InputStream raw = GrimMsdfFont.class.getResourceAsStream("/assets/mixclient/grim/fonts.json.gz")) {
            if (raw == null) return;
            try (InputStreamReader reader = new InputStreamReader(new GZIPInputStream(new BufferedInputStream(raw, 32768)), StandardCharsets.UTF_8)) {
                JsonObject root = new JsonParser().parse(reader).getAsJsonObject();
                JsonArray fonts = root.getAsJsonArray("fonts");
                for (JsonElement el : fonts) {
                    JsonObject fo = el.getAsJsonObject();
                    String name = fo.get("name").getAsString();
                    int w = fo.get("width").getAsInt();
                    int h = fo.get("height").getAsInt();
                    JsonArray fm = fo.getAsJsonArray("metrics");
                    float distRange = unpackFloat(fm.get(0).getAsLong());
                    float lineH = unpackFloat(fm.get(1).getAsLong());
                    float asc = unpackFloat(fm.get(2).getAsLong());
                    AtlasData data = new AtlasData(name, w, h, distRange, lineH, asc);
                    JsonArray glyphs = fo.getAsJsonArray("glyphs");
                    for (JsonElement gel : glyphs) {
                        JsonObject go = gel.getAsJsonObject();
                        int cp = go.get("codepoint").getAsInt();
                        JsonArray gm = go.getAsJsonArray("metrics");
                        data.glyphs.put(cp, new Glyph(
                                unpackFloat(gm.get(0).getAsLong()),
                                unpackFloat(gm.get(1).getAsLong()),
                                unpackFloat(gm.get(2).getAsLong()),
                                unpackFloat(gm.get(3).getAsLong()),
                                unpackFloat(gm.get(4).getAsLong()),
                                unpackFloat(gm.get(5).getAsLong()),
                                unpackFloat(gm.get(6).getAsLong()),
                                unpackFloat(gm.get(7).getAsLong()),
                                unpackFloat(gm.get(8).getAsLong())
                        ));
                    }
                    ATLASES.put(name, data);
                }
            }
        } catch (Throwable err) {
            LOGGER.warn("[MixClient] Failed to parse Grim fonts.json.gz: {}", err.getMessage());
        }
    }

    private static float unpackFloat(long unsignedBits) {
        return Float.intBitsToFloat((int) (unsignedBits & 0xFFFFFFFFL));
    }

    private static byte[] readAllBytes(InputStream in, int initialCapacity) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(4096, initialCapacity));
        byte[] buf = new byte[32768];
        int n;
        while ((n = in.read(buf)) >= 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private AtlasData atlas() {
        ensureManifest();
        return ATLASES.get(fontName);
    }

    public boolean ready() {
        if (!GlShaderEngine.isMsdfAvailable()) return false;
        AtlasData a = atlas();
        return a != null && a.ensureTexture();
    }

    public int fontHeight() {
        AtlasData a = atlas();
        if (a == null) return Math.round(emSize * 1.15f);
        return Math.max(6, Math.round(emSize * a.lineHeight));
    }

    public int width(String text) {
        if (text == null || text.isEmpty()) return 0;
        AtlasData a = atlas();
        if (a == null) return Math.round(text.length() * emSize * 0.55f);
        float total = 0.0f;
        Glyph fallback = a.glyphs.get((int) '?');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00A7' && i + 1 < text.length()) {
                i++;
                continue;
            }
            Glyph g = a.glyphs.get((int) c);
            if (g == null) g = fallback;
            if (g != null) total += g.advance * emSize;
        }
        return Math.round(total);
    }

    public void draw(String text, float x, float y, int argb, boolean shadow, float viewScale) {
        if (text == null || text.isEmpty()) return;
        int alpha = (argb >>> 24) & 0xFF;
        if (alpha < 3) return;
        AtlasData a = atlas();
        if (a == null || !a.ensureTexture()) return;

        if (shadow) {
            int shArgb = ((Math.round(alpha * 0.55f) & 0xFF) << 24) | 0x0005070C;
            drawPass(a, text, x + 0.65f, y + 0.65f, shArgb, viewScale);
        }
        drawPass(a, text, x, y, argb, viewScale);
    }

    private void drawPass(AtlasData a, String text, float x, float y, int argb, float viewScale) {
        Minecraft mc = Minecraft.getMinecraft();
        int guiScale = GlShaderEngine.cachedGuiScale(mc);
        /* Effective screen pixel range for MTSDF anti-aliasing (matches Grim msdf_mask-fragment.glsl) */
        float pxPerEm = emSize * Math.max(0.5f, viewScale * guiScale);
        float screenPxRange = Math.max(1.5f, a.distanceRange * (pxPerEm / 48.0f));

        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableTexture2D();
        GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        GlStateManager.bindTexture(a.glTexId);

        if (!GlShaderEngine.beginMsdfFont(screenPxRange, thickness, 0.52f, argb)) {
            GlStateManager.enableAlpha();
            return;
        }

        float penX = x;
        float baselineY = y + a.ascender * emSize + 1.0f;
        Glyph fallback = a.glyphs.get((int) '?');

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\u00A7' && i + 1 < text.length()) {
                i++;
                continue;
            }
            Glyph g = a.glyphs.get((int) c);
            if (g == null) g = fallback;
            if (g == null) continue;

            if (g.planeWidth > 0.0001f && g.planeHeight > 0.0001f) {
                float gx0 = penX + g.planeLeft * emSize;
                float gy0 = baselineY - g.planeTop * emSize;
                float gx1 = gx0 + g.planeWidth * emSize;
                float gy1 = gy0 + g.planeHeight * emSize;
                wr.pos(gx0, gy1, 0.0D).tex(g.u0, g.v1).endVertex();
                wr.pos(gx1, gy1, 0.0D).tex(g.u1, g.v1).endVertex();
                wr.pos(gx1, gy0, 0.0D).tex(g.u1, g.v0).endVertex();
                wr.pos(gx0, gy0, 0.0D).tex(g.u0, g.v0).endVertex();
            }
            penX += g.advance * emSize;
        }
        tess.draw();

        GlShaderEngine.endMsdfFont();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableAlpha();
    }
}
