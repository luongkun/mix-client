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
import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * Procedural SDF 9-slice shapes (hairline borders, AA rounded fills, Gaussian shadows,
 * radial glow), 8x8 MaterialSymbolsRounded.ttf icon atlas (exact Forge ModIcons glyphs),
 * and aspect-fill HD wallpaper renderer for Ornithe Fabric + Argentum/OpenGL.
 */
final class GlSdfShapes {

    private static final int TEX = 128;
    private static final float U1 = 48.0f / TEX;
    private static final float U2 = 80.0f / TEX;

    private static final int ICON_CELL = 64;
    private static final int ICON_COLS = 8;
    private static final int ICON_ROWS = 8;

    private static final String[] WALLPAPER_PATHS = {
            "/assets/mixclient/mainmenu/background-liquid.png",
            "/assets/mixclient/mainmenu/background-nebula.png",
            "/assets/mixclient/mainmenu/background-waves.png"
    };

    /** Exact Forge MaterialIcons Unicode codepoints from MaterialSymbolsRounded.ttf */
    private static final String[][] ICON_DEFS = {
            { "gear", "\ue8b8" },          { "search", "\ue8b6" },        { "close", "\ue5cd" },         { "keybind", "\ue312" },
            { "hud", "\ue9b0" },           { "back", "\ue5e0" },          { "home", "\ue9b2" },          { "modules", "\ue87b" },
            { "profile", "\uf0d3" },       { "cosmetics", "\uf19e" },     { "camera", "\ue412" },        { "sliders", "\ue429" },
            { "singleplayer", "\uf0d3" },  { "multiplayer", "\ue80b" },   { "power", "\uf8c7" },         { "wallpaper", "\ue1bc" },
            { "shield", "\ue9e0" },        { "heart", "\ue87e" },         { "potion", "\uea4b" },        { "monitor", "\uef5b" },
            { "mouse", "\ue323" },         { "wifi", "\ue63e" },          { "clock", "\uefd6" },         { "timer", "\ue425" },
            { "location", "\ue55c" },      { "compass", "\ue87a" },       { "speed", "\ue9e4" },         { "sun", "\ue430" },
            { "cloud", "\uf15c" },         { "lightbulb", "\ue90f" },     { "zoom", "\ue8ff" },          { "freelook", "\ue577" },
            { "tap", "\ue913" },           { "crosshair", "\ue55c" },     { "block", "\ue25f" },         { "water", "\ue798" },
            { "chat", "\ue0cb" },          { "spark", "\ue65f" },         { "folder", "\ue2c7" },        { "gamepad", "\uea28" },
            { "memory", "\ue322" },        { "server", "\ueb2f" },        { "group", "\uea21" },         { "pitch", "\uea16" },
            { "yaw", "\ue57c" },           { "sprint", "\ue316" },        { "sneak", "\ue313" },         { "jump", "\ueacf" },
            { "hitdelay", "\ue426" },      { "fire", "\uef55" },          { "reach", "\ue41c" },         { "calendar", "\uebcc" },
            { "info", "\ue88e" },          { "cube", "\uefc9" },          { "inventory", "\ue1a1" },     { "animation", "\ue71c" },
            { "color", "\ue3b8" },         { "walk", "\ue536" },          { "scoreboard", "\uebd0" },    { "vibration", "\ue62d" },
            { "hide", "\ue8f5" },          { "swing", "\ue9ec" },         { "farcam", "\uf080" },        { "biome", "\ue564" }
    };

    private static final Map<String, Integer> ICON_INDEX = new HashMap<>();
    static {
        for (int i = 0; i < ICON_DEFS.length; i++) {
            ICON_INDEX.put(ICON_DEFS[i][0], i);
        }
    }

    private static ResourceLocation fillTex;
    private static ResourceLocation outlineTex;
    private static ResourceLocation shadowTex;
    private static ResourceLocation radialTex;
    private static ResourceLocation iconAtlasTex;
    private static ResourceLocation brandMarkTex;
    private static ResourceLocation brandAppIconTex;
    private static boolean brandLoaded;
    private static final ResourceLocation[] wallpaperTex = new ResourceLocation[WALLPAPER_PATHS.length];
    private static final int[] wallpaperW = new int[WALLPAPER_PATHS.length];
    private static final int[] wallpaperH = new int[WALLPAPER_PATHS.length];
    private static final boolean[] wallpaperAttempted = new boolean[WALLPAPER_PATHS.length];
    private static final Map<String, ResourceLocation> SKIN_CACHE = new HashMap<>();
    private static boolean initialized;

    private GlSdfShapes() {
    }

    private static void ensureInit() {
        if (initialized) return;
        initialized = true;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) return;

        fillTex = uploadLinear(mc, "mixclient_sdf_fill", bakeRoundedFill());
        outlineTex = uploadLinear(mc, "mixclient_sdf_outline", bakeRoundedOutline());
        shadowTex = uploadLinear(mc, "mixclient_sdf_shadow", bakeGaussianShadow());
        radialTex = uploadLinear(mc, "mixclient_sdf_radial", bakeRadialGlow());
        iconAtlasTex = uploadLinear(mc, "mixclient_material_icons64", bakeMaterialIconAtlas());
    }

    private static ResourceLocation uploadLinear(Minecraft mc, String key, BufferedImage img) {
        DynamicTexture dyn = new DynamicTexture(img);
        ResourceLocation loc = mc.getTextureManager().getDynamicTextureLocation(key, dyn);
        mc.getTextureManager().bindTexture(loc);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        return loc;
    }

    private static ResourceLocation ensureWallpaper(int index) {
        int idx = ((index % WALLPAPER_PATHS.length) + WALLPAPER_PATHS.length) % WALLPAPER_PATHS.length;
        if (wallpaperAttempted[idx]) return wallpaperTex[idx];
        wallpaperAttempted[idx] = true;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) return null;
        try (InputStream in = GlSdfShapes.class.getResourceAsStream(WALLPAPER_PATHS[idx])) {
            if (in == null) return null;
            BufferedImage img = ImageIO.read(in);
            if (img == null) return null;
            wallpaperW[idx] = img.getWidth();
            wallpaperH[idx] = img.getHeight();
            wallpaperTex[idx] = uploadLinear(mc, "mixclient_wp_" + idx, img);
            return wallpaperTex[idx];
        } catch (Throwable ignored) {
            return null;
        }
    }

    /* ---------------- Procedural SDF Texture Bakers ---------------- */

    private static BufferedImage bakeRoundedFill() {
        BufferedImage img = new BufferedImage(TEX, TEX, BufferedImage.TYPE_INT_ARGB);
        double center = TEX * 0.5D;
        double half = 62.0D;
        double rad = 46.0D;
        for (int y = 0; y < TEX; y++) {
            for (int x = 0; x < TEX; x++) {
                double d = roundedBoxSdf(x + 0.5D - center, y + 0.5D - center, half, half, rad);
                double a = smoothstep(0.85D, -0.85D, d);
                img.setRGB(x, y, (clampByte((int) Math.round(a * 255.0D)) << 24) | 0x00FFFFFF);
            }
        }
        return img;
    }

    private static BufferedImage bakeRoundedOutline() {
        BufferedImage img = new BufferedImage(TEX, TEX, BufferedImage.TYPE_INT_ARGB);
        double center = TEX * 0.5D;
        double half = 62.0D;
        double rad = 46.0D;
        double halfStroke = 1.25D;
        for (int y = 0; y < TEX; y++) {
            for (int x = 0; x < TEX; x++) {
                double d = roundedBoxSdf(x + 0.5D - center, y + 0.5D - center, half, half, rad);
                double ring = Math.abs(d + halfStroke) - halfStroke;
                double a = smoothstep(0.90D, -0.90D, ring);
                img.setRGB(x, y, (clampByte((int) Math.round(a * 255.0D)) << 24) | 0x00FFFFFF);
            }
        }
        return img;
    }

    private static BufferedImage bakeGaussianShadow() {
        BufferedImage img = new BufferedImage(TEX, TEX, BufferedImage.TYPE_INT_ARGB);
        double center = TEX * 0.5D;
        double half = 34.0D;
        double rad = 16.0D;
        double sigma = 11.0D;
        for (int y = 0; y < TEX; y++) {
            for (int x = 0; x < TEX; x++) {
                double d = roundedBoxSdf(x + 0.5D - center, y + 0.5D - center, half, half, rad);
                double a = d <= 0.0D ? 1.0D
                        : Math.exp(-(d * d) / (2.0D * sigma * sigma)) * smoothstep(30.0D, 22.0D, d);
                img.setRGB(x, y, (clampByte((int) Math.round(a * 255.0D)) << 24) | 0x00FFFFFF);
            }
        }
        return img;
    }

    private static BufferedImage bakeRadialGlow() {
        BufferedImage img = new BufferedImage(TEX, TEX, BufferedImage.TYPE_INT_ARGB);
        double center = TEX * 0.5D;
        double maxR = 62.0D;
        for (int y = 0; y < TEX; y++) {
            for (int x = 0; x < TEX; x++) {
                double dist = Math.hypot(x + 0.5D - center, y + 0.5D - center) / maxR;
                double a = dist >= 1.0D ? 0.0D : Math.pow(1.0D - dist * dist, 2.4D);
                img.setRGB(x, y, (clampByte((int) Math.round(a * 255.0D)) << 24) | 0x00FFFFFF);
            }
        }
        return img;
    }

    /** Bakes all 64 Forge MaterialSymbolsRounded glyphs into an 8x8 512x512 atlas. */
    private static BufferedImage bakeMaterialIconAtlas() {
        BufferedImage img = new BufferedImage(ICON_CELL * ICON_COLS, ICON_CELL * ICON_ROWS, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setColor(Color.WHITE);

        Font iconFont = null;
        try (InputStream in = GlSdfShapes.class.getResourceAsStream("/assets/mixclient/fonts/MaterialSymbolsRounded.ttf")) {
            if (in != null) {
                iconFont = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(48.0f);
            }
        } catch (Throwable ignored) {
        }
        if (iconFont == null) {
            iconFont = new Font(Font.SANS_SERIF, Font.BOLD, 38);
        }
        g.setFont(iconFont);
        FontMetrics fm = g.getFontMetrics();

        for (int i = 0; i < ICON_DEFS.length && i < ICON_COLS * ICON_ROWS; i++) {
            int col = i % ICON_COLS;
            int row = i / ICON_COLS;
            String glyph = ICON_DEFS[i][1];
            int gw = fm.stringWidth(glyph);
            int cx = col * ICON_CELL + (ICON_CELL - gw) / 2;
            int cy = row * ICON_CELL + (ICON_CELL - fm.getHeight()) / 2 + fm.getAscent();
            g.drawString(glyph, cx, cy);
        }
        g.dispose();
        return img;
    }

    private static double roundedBoxSdf(double x, double y, double halfW, double halfH, double r) {
        double qx = Math.abs(x) - (halfW - r);
        double qy = Math.abs(y) - (halfH - r);
        return Math.hypot(Math.max(qx, 0.0D), Math.max(qy, 0.0D)) + Math.min(Math.max(qx, qy), 0.0D) - r;
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = Math.max(0.0D, Math.min(1.0D, (x - edge0) / (edge1 - edge0)));
        return t * t * (3.0D - 2.0D * t);
    }

    private static int clampByte(int v) {
        return Math.max(0, Math.min(255, v));
    }

    /* ---------------- Drawing Primitives ---------------- */

    static void drawWallpaper(int index, float x, float y, float w, float h,
                              float parallaxX, float parallaxY, float dimAlpha) {
        int idx = ((index % WALLPAPER_PATHS.length) + WALLPAPER_PATHS.length) % WALLPAPER_PATHS.length;
        ResourceLocation tex = ensureWallpaper(idx);
        if (tex == null || wallpaperW[idx] <= 0 || wallpaperH[idx] <= 0) {
            drawSmoothGradient(x, y, w, h, UiTheme.BACKDROP_TOP, UiTheme.BACKDROP_TOP,
                    UiTheme.BACKDROP_BOTTOM, UiTheme.BACKDROP_BOTTOM);
            return;
        }
        float overscan = 18f;
        float dw = w + overscan * 2f;
        float dh = h + overscan * 2f;
        float imgAspect = wallpaperW[idx] / (float) wallpaperH[idx];
        float boxAspect = dw / Math.max(1f, dh);
        float u0 = 0f, v0 = 0f, u1 = 1f, v1 = 1f;
        if (imgAspect > boxAspect) {
            float keep = boxAspect / imgAspect;
            u0 = (1f - keep) * 0.5f;
            u1 = 1f - u0;
        } else {
            float keep = imgAspect / boxAspect;
            v0 = (1f - keep) * 0.5f;
            v1 = 1f - v0;
        }
        float px = Math.max(-overscan, Math.min(overscan, parallaxX));
        float py = Math.max(-overscan, Math.min(overscan, parallaxY));
        float dx = x - overscan + px;
        float dy = y - overscan + py;

        Minecraft.getMinecraft().getTextureManager().bindTexture(tex);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        putTexColorVertex(wr, dx, dy + dh, u0, v1, 0xFFFFFFFF);
        putTexColorVertex(wr, dx + dw, dy + dh, u1, v1, 0xFFFFFFFF);
        putTexColorVertex(wr, dx + dw, dy, u1, v0, 0xFFFFFFFF);
        putTexColorVertex(wr, dx, dy, u0, v0, 0xFFFFFFFF);
        tess.draw();

        if (dimAlpha > 0.01f) {
            int topScrim = UiTheme.withAlpha(0xFF070910, clampByte(Math.round(dimAlpha * 0.72f * 255f)));
            int botScrim = UiTheme.withAlpha(0xFF05060C, clampByte(Math.round(dimAlpha * 1.10f * 255f)));
            drawSmoothGradient(x, y, w, h, topScrim, topScrim, botScrim, botScrim);
        }
        GlStateManager.enableAlpha();
    }

    static void drawSmoothGradient(float x, float y, float w, float h, int tl, int tr, int bl, int br) {
        if (w <= 0f || h <= 0f) return;
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        putColorVertex(wr, x, y + h, bl);
        putColorVertex(wr, x + w, y + h, br);
        putColorVertex(wr, x + w, y, tr);
        putColorVertex(wr, x, y, tl);
        tess.draw();

        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
    }

    static void drawRoundedFill(float x, float y, float w, float h, float radius,
                                int topLeft, int topRight, int bottomLeft, int bottomRight) {
        if (w <= 0f || h <= 0f) return;
        if (((topLeft >>> 24) | (topRight >>> 24) | (bottomLeft >>> 24) | (bottomRight >>> 24)) == 0) return;
        ensureInit();
        if (fillTex == null) return;
        float r = Math.max(0f, Math.min(radius, Math.min(w, h) * 0.5f));
        drawNineSlice(fillTex, x, y, w, h, r, topLeft, topRight, bottomLeft, bottomRight);
    }

    static void drawRoundedOutline(float x, float y, float w, float h, float radius, int topArgb, int bottomArgb) {
        if (w <= 1f || h <= 1f) return;
        if ((((topArgb >>> 24) & 0xFF) == 0) && (((bottomArgb >>> 24) & 0xFF) == 0)) return;
        ensureInit();
        if (outlineTex == null) return;
        float r = Math.max(2f, Math.min(radius, Math.min(w, h) * 0.5f));
        drawNineSlice(outlineTex, x, y, w, h, r, topArgb, topArgb, bottomArgb, bottomArgb);
    }

    static void drawDropShadow(float x, float y, float w, float h, float radius,
                               float spread, float offsetY, int argb) {
        if (w <= 0f || h <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        ensureInit();
        if (shadowTex == null) return;
        float pad = Math.max(2f, spread);
        float sx = x - pad;
        float sy = y - pad + offsetY;
        float sw = w + pad * 2f;
        float sh = h + pad * 2f;
        float slice = Math.min(Math.max(pad + radius * 0.65f, 6f), Math.min(sw, sh) * 0.5f);
        drawNineSlice(shadowTex, sx, sy, sw, sh, slice, argb, argb, argb, argb);
    }

    static void drawRadialGlow(float cx, float cy, float radius, int argb) {
        if (radius <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        ensureInit();
        if (radialTex == null) return;
        Minecraft.getMinecraft().getTextureManager().bindTexture(radialTex);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        putTexColorVertex(wr, cx - radius, cy + radius, 0f, 1f, argb);
        putTexColorVertex(wr, cx + radius, cy + radius, 1f, 1f, argb);
        putTexColorVertex(wr, cx + radius, cy - radius, 1f, 0f, argb);
        putTexColorVertex(wr, cx - radius, cy - radius, 0f, 0f, argb);
        tess.draw();

        GlStateManager.enableAlpha();
    }

    static void drawBrandMark(float x, float y, float size, int argb) {
        if (size <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        ensureBrandAssets();
        if (brandMarkTex == null) return;
        drawTexturedQuad(brandMarkTex, x, y, size, size, argb);
    }

    static void drawBrandAppIcon(float x, float y, float size, float alpha) {
        if (size <= 0f || alpha <= 0.01f) return;
        ensureBrandAssets();
        if (brandAppIconTex == null) return;
        int argb = (clampByte(Math.round(alpha * 255f)) << 24) | 0x00FFFFFF;
        drawTexturedQuad(brandAppIconTex, x, y, size, size, argb);
    }

    private static void ensureBrandAssets() {
        if (brandLoaded) return;
        brandLoaded = true;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) return;
        brandMarkTex = loadClasspathLinear(mc, "mixclient_brand_mark", "/assets/mixclient/textures/brand/mark_white.png");
        brandAppIconTex = loadClasspathLinear(mc, "mixclient_brand_appicon", "/assets/mixclient/textures/brand/app_icon.png");
    }

    private static ResourceLocation loadClasspathLinear(Minecraft mc, String key, String path) {
        try (InputStream in = GlSdfShapes.class.getResourceAsStream(path)) {
            if (in == null) return null;
            BufferedImage img = ImageIO.read(in);
            if (img == null) return null;
            return uploadLinear(mc, key, img);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void drawTexturedQuad(ResourceLocation tex, float x, float y, float w, float h, int argb) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(tex);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        putTexColorVertex(wr, x, y + h, 0f, 1f, argb);
        putTexColorVertex(wr, x + w, y + h, 1f, 1f, argb);
        putTexColorVertex(wr, x + w, y, 1f, 0f, argb);
        putTexColorVertex(wr, x, y, 0f, 0f, argb);
        tess.draw();

        GlStateManager.enableAlpha();
    }

    static void drawIcon(String name, float x, float y, float size, int argb) {
        if (name == null || size <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        Integer boxed = ICON_INDEX.get(name);
        int idx = boxed != null ? boxed : ICON_INDEX.getOrDefault("modules", 7);
        ensureInit();
        if (iconAtlasTex == null) return;

        int col = idx % ICON_COLS;
        int row = idx / ICON_COLS;
        float u0 = col / (float) ICON_COLS;
        float u1 = (col + 1) / (float) ICON_COLS;
        float v0 = row / (float) ICON_ROWS;
        float v1 = (row + 1) / (float) ICON_ROWS;

        Minecraft.getMinecraft().getTextureManager().bindTexture(iconAtlasTex);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        putTexColorVertex(wr, x, y + size, u0, v1, argb);
        putTexColorVertex(wr, x + size, y + size, u1, v1, argb);
        putTexColorVertex(wr, x + size, y, u1, v0, argb);
        putTexColorVertex(wr, x, y, u0, v0, argb);
        tess.draw();

        GlStateManager.enableAlpha();
    }

    private static void drawNineSlice(ResourceLocation texture, float x, float y, float w, float h, float slice,
                                      int tl, int tr, int bl, int br) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);

        float[] xs = { x, x + slice, x + w - slice, x + w };
        float[] ys = { y, y + slice, y + h - slice, y + h };
        float[] us = { 0f, U1, U2, 1f };
        float[] vs = { 0f, U1, U2, 1f };

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);

        for (int row = 0; row < 3; row++) {
            float y0 = ys[row];
            float y1 = ys[row + 1];
            if (y1 <= y0 + 0.001f) continue;
            float ty0 = (y0 - y) / h;
            float ty1 = (y1 - y) / h;
            int left0 = UiTheme.blend(tl, bl, ty0);
            int right0 = UiTheme.blend(tr, br, ty0);
            int left1 = UiTheme.blend(tl, bl, ty1);
            int right1 = UiTheme.blend(tr, br, ty1);

            for (int col = 0; col < 3; col++) {
                float x0 = xs[col];
                float x1 = xs[col + 1];
                if (x1 <= x0 + 0.001f) continue;
                float tx0 = (x0 - x) / w;
                float tx1 = (x1 - x) / w;
                int c00 = UiTheme.blend(left0, right0, tx0);
                int c10 = UiTheme.blend(left0, right0, tx1);
                int c01 = UiTheme.blend(left1, right1, tx0);
                int c11 = UiTheme.blend(left1, right1, tx1);

                putTexColorVertex(wr, x0, y1, us[col], vs[row + 1], c01);
                putTexColorVertex(wr, x1, y1, us[col + 1], vs[row + 1], c11);
                putTexColorVertex(wr, x1, y0, us[col + 1], vs[row], c10);
                putTexColorVertex(wr, x0, y0, us[col], vs[row], c00);
            }
        }
        tess.draw();

        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableAlpha();
    }

    static void drawPlayerHead(String username, float x, float y, float size, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0f)));
        if (a < 4 || size <= 0.5f) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) return;

        ResourceLocation skin = DefaultPlayerSkin.getDefaultSkinLegacy();
        if (username != null && !username.trim().isEmpty()) {
            String key = username.trim();
            ResourceLocation cached = SKIN_CACHE.get(key);
            if (cached == null) {
                try {
                    cached = AbstractClientPlayer.getLocationSkin(key);
                    AbstractClientPlayer.getDownloadImageSkin(cached, key);
                    SKIN_CACHE.put(key, cached);
                } catch (Throwable ignored) {
                    cached = skin;
                    SKIN_CACHE.put(key, cached);
                }
            }
            if (cached != null && mc.getTextureManager().getTexture(cached) != null) {
                skin = cached;
            }
        }

        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableAlpha();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(skin);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);

        int col = (a << 24) | 0x00FFFFFF;
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        /* Base 8x8 face layer (u: 8..16, v: 8..16 on 64x64 skin) */
        putTexColorVertex(wr, x, y + size, 8.0f / 64.0f, 16.0f / 64.0f, col);
        putTexColorVertex(wr, x + size, y + size, 16.0f / 64.0f, 16.0f / 64.0f, col);
        putTexColorVertex(wr, x + size, y, 16.0f / 64.0f, 8.0f / 64.0f, col);
        putTexColorVertex(wr, x, y, 8.0f / 64.0f, 8.0f / 64.0f, col);
        /* Hat 8x8 overlay layer (u: 40..48, v: 8..16) */
        float pad = 0.5f;
        putTexColorVertex(wr, x - pad, y + size + pad, 40.0f / 64.0f, 16.0f / 64.0f, col);
        putTexColorVertex(wr, x + size + pad, y + size + pad, 48.0f / 64.0f, 16.0f / 64.0f, col);
        putTexColorVertex(wr, x + size + pad, y - pad, 48.0f / 64.0f, 8.0f / 64.0f, col);
        putTexColorVertex(wr, x - pad, y - pad, 40.0f / 64.0f, 8.0f / 64.0f, col);
        tess.draw();

        GlStateManager.enableAlpha();
    }

    private static void putColorVertex(WorldRenderer wr, float x, float y, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        wr.pos(x, y, 0.0D).color(r, g, b, a).endVertex();
    }

    private static void putTexColorVertex(WorldRenderer wr, float x, float y, float u, float v, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        wr.pos(x, y, 0.0D).tex(u, v).color(r, g, b, a).endVertex();
    }
}
