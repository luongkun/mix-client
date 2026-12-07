package mix.client.ornithe.ui;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.opengl.GL11;

/**
 * Clean Dark Matte {@link UiRenderer} for Ornithe Fabric + Argentum/OpenGL:
 * native Minecraft pixel typography ({@link FontRenderer}), MaterialSymbolsRounded
 * 64-icon atlas, hairline SDF 9-slice borders, and aspect-fill HD wallpaper parallax.
 */
public final class GlCompatUiRenderer implements UiRenderer {

    private static final float SCALE_DISPLAY = 2.00f;
    private static final float SCALE_TITLE = 1.50f;
    private static final float SCALE_REGULAR = 1.00f;
    private static final float SCALE_SMALL = 1.00f;

    /* Every HUD widget measures its label several times per frame. Text is static
       far more often than it changes, so widths are memoised per font generation
       instead of re-walking the MSDF atlas per call. */
    private static final Map<String, Integer> SMALL_WIDTHS = new HashMap<>();
    private static final Map<String, Integer> REGULAR_WIDTHS = new HashMap<>();
    private static final Map<String, Integer> TITLE_WIDTHS = new HashMap<>();
    private static int widthEpoch = -1;

    private static void syncWidthEpoch() {
        int epoch = UiTheme.fontEpoch();
        if (epoch == widthEpoch) return;
        widthEpoch = epoch;
        SMALL_WIDTHS.clear();
        REGULAR_WIDTHS.clear();
        TITLE_WIDTHS.clear();
    }

    private static int cachedWidth(Map<String, Integer> cache, String value, java.util.function.ToIntFunction<String> measure) {
        if (value == null || value.isEmpty()) return 0;
        if (cache.size() > 2048) cache.clear();
        Integer known = cache.get(value);
        if (known != null) return known;
        int width = measure.applyAsInt(value);
        cache.put(value, width);
        return width;
    }

    /* Grim 1:1 MTSDF Font Atlases (loaded directly from Grim's fonts.json.gz + *.rgba.gz) */
    private static final GrimMsdfFont GRIM_MSDF_ROUND_DISPLAY = new GrimMsdfFont("Rounded-Bold", 19.5f, 0.02f);
    private static final GrimMsdfFont GRIM_MSDF_ROUND_TITLE = new GrimMsdfFont("Rounded-Bold", 13.6f, 0.02f);
    private static final GrimMsdfFont GRIM_MSDF_ROUND_REG = new GrimMsdfFont("Rounded-Bold", 9.8f, 0.01f);
    private static final GrimMsdfFont GRIM_MSDF_ROUND_SMALL = new GrimMsdfFont("Text-Semibold", 8.5f, 0.01f);

    private static final GrimMsdfFont GRIM_MSDF_CLEAN_DISPLAY = new GrimMsdfFont("Text-Bold", 19.5f, 0.02f);
    private static final GrimMsdfFont GRIM_MSDF_CLEAN_TITLE = new GrimMsdfFont("Text-Semibold", 13.6f, 0.01f);
    private static final GrimMsdfFont GRIM_MSDF_CLEAN_REG = new GrimMsdfFont("Text-Medium", 9.8f, 0.01f);
    private static final GrimMsdfFont GRIM_MSDF_CLEAN_SMALL = new GrimMsdfFont("Text-Regular", 8.5f, 0.01f);

    private GrimMsdfFont activeMsdfDisplay() {
        if (!allowInGameSdfShader()) return null;
        int fs = UiTheme.fontStyle();
        if (fs == UiTheme.FONT_GRIM_ROUNDED) return GRIM_MSDF_ROUND_DISPLAY;
        if (fs == UiTheme.FONT_GRIM_CLEAN) return GRIM_MSDF_CLEAN_DISPLAY;
        return null;
    }

    private GrimMsdfFont activeMsdfTitle() {
        if (!allowInGameSdfShader()) return null;
        int fs = UiTheme.fontStyle();
        if (fs == UiTheme.FONT_GRIM_ROUNDED) return GRIM_MSDF_ROUND_TITLE;
        if (fs == UiTheme.FONT_GRIM_CLEAN) return GRIM_MSDF_CLEAN_TITLE;
        return null;
    }

    private GrimMsdfFont activeMsdfRegular() {
        if (!allowInGameSdfShader()) return null;
        int fs = UiTheme.fontStyle();
        if (fs == UiTheme.FONT_GRIM_ROUNDED) return GRIM_MSDF_ROUND_REG;
        if (fs == UiTheme.FONT_GRIM_CLEAN) return GRIM_MSDF_CLEAN_REG;
        return null;
    }

    private GrimMsdfFont activeMsdfSmall() {
        if (!allowInGameSdfShader()) return null;
        int fs = UiTheme.fontStyle();
        if (fs == UiTheme.FONT_GRIM_ROUNDED) return GRIM_MSDF_ROUND_SMALL;
        if (fs == UiTheme.FONT_GRIM_CLEAN) return GRIM_MSDF_CLEAN_SMALL;
        return null;
    }

    /* Mix Modern (Poppins + Inter) */
    private static final GlFontRenderer SANS_DISPLAY = new GlFontRenderer("poppins-bold.ttf", 20.0f, "mix_poppins_display");
    private static final GlFontRenderer SANS_DISPLAY_BLOOM = new GlFontRenderer("poppins-bold.ttf", 20.0f, "mix_poppins_display_bloom", 3.5f);
    private static final GlFontRenderer SANS_TITLE = new GlFontRenderer("poppins-semibold.ttf", 14.0f, "mix_poppins_title");
    private static final GlFontRenderer SANS_TITLE_BLOOM = new GlFontRenderer("poppins-semibold.ttf", 14.0f, "mix_poppins_title_bloom", 2.4f);
    private static final GlFontRenderer SANS_REGULAR = new GlFontRenderer("inter-semibold.ttf", 10.2f, "mix_inter_regular");
    private static final GlFontRenderer SANS_SMALL = new GlFontRenderer("inter-regular.ttf", 8.8f, "mix_inter_small");

    /* Grim Rounded (Poppins Bold / Semibold throughout — Rounded-Bold aesthetic) */
    private static final GlFontRenderer GRIM_RND_REGULAR = new GlFontRenderer("poppins-semibold.ttf", 9.8f, "mix_grim_rnd_regular");
    private static final GlFontRenderer GRIM_RND_SMALL = new GlFontRenderer("poppins-semibold.ttf", 8.4f, "mix_grim_rnd_small");

    /* Grim Clean (Inter Semibold / Regular — SF Pro / Text-Semibold aesthetic) */
    private static final GlFontRenderer GRIM_CLN_DISPLAY = new GlFontRenderer("inter-semibold.ttf", 19.5f, "mix_grim_cln_display");
    private static final GlFontRenderer GRIM_CLN_DISPLAY_BLOOM = new GlFontRenderer("inter-semibold.ttf", 19.5f, "mix_grim_cln_display_bloom", 3.2f);
    private static final GlFontRenderer GRIM_CLN_TITLE = new GlFontRenderer("inter-semibold.ttf", 13.8f, "mix_grim_cln_title");
    private static final GlFontRenderer GRIM_CLN_TITLE_BLOOM = new GlFontRenderer("inter-semibold.ttf", 13.8f, "mix_grim_cln_title_bloom", 2.2f);

    /* MiSans (MiSans Demibold / Medium) */
    private static final GlFontRenderer MISANS_DISPLAY = new GlFontRenderer("MiSans-Demibold.ttf", 19.5f, "mix_misans_display");
    private static final GlFontRenderer MISANS_DISPLAY_BLOOM = new GlFontRenderer("MiSans-Demibold.ttf", 19.5f, "mix_misans_display_bloom", 3.2f);
    private static final GlFontRenderer MISANS_TITLE = new GlFontRenderer("MiSans-Demibold.ttf", 13.8f, "mix_misans_title");
    private static final GlFontRenderer MISANS_TITLE_BLOOM = new GlFontRenderer("MiSans-Demibold.ttf", 13.8f, "mix_misans_title_bloom", 2.2f);
    private static final GlFontRenderer MISANS_REGULAR = new GlFontRenderer("MiSans-Demibold.ttf", 10.2f, "mix_misans_regular");
    private static final GlFontRenderer MISANS_SMALL = new GlFontRenderer("MiSans-Medium.ttf", 8.8f, "mix_misans_small");

    private static GlFontRenderer activeDisplayFont() {
        switch (UiTheme.fontStyle()) {
            case UiTheme.FONT_GRIM_CLEAN: return GRIM_CLN_DISPLAY;
            case UiTheme.FONT_MISANS: return MISANS_DISPLAY;
            default: return SANS_DISPLAY;
        }
    }

    private static GlFontRenderer activeDisplayBloom() {
        switch (UiTheme.fontStyle()) {
            case UiTheme.FONT_GRIM_CLEAN: return GRIM_CLN_DISPLAY_BLOOM;
            case UiTheme.FONT_MISANS: return MISANS_DISPLAY_BLOOM;
            default: return SANS_DISPLAY_BLOOM;
        }
    }

    private static GlFontRenderer activeTitleFont() {
        switch (UiTheme.fontStyle()) {
            case UiTheme.FONT_GRIM_CLEAN: return GRIM_CLN_TITLE;
            case UiTheme.FONT_MISANS: return MISANS_TITLE;
            default: return SANS_TITLE;
        }
    }

    private static GlFontRenderer activeTitleBloom() {
        switch (UiTheme.fontStyle()) {
            case UiTheme.FONT_GRIM_CLEAN: return GRIM_CLN_TITLE_BLOOM;
            case UiTheme.FONT_MISANS: return MISANS_TITLE_BLOOM;
            default: return SANS_TITLE_BLOOM;
        }
    }

    private static GlFontRenderer activeRegularFont() {
        switch (UiTheme.fontStyle()) {
            case UiTheme.FONT_GRIM_ROUNDED: return GRIM_RND_REGULAR;
            case UiTheme.FONT_MISANS: return MISANS_REGULAR;
            default: return SANS_REGULAR;
        }
    }

    private static GlFontRenderer activeSmallFont() {
        switch (UiTheme.fontStyle()) {
            case UiTheme.FONT_GRIM_ROUNDED: return GRIM_RND_SMALL;
            case UiTheme.FONT_MISANS: return MISANS_SMALL;
            default: return SANS_SMALL;
        }
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Deque<int[]> scissorStack = new ArrayDeque<>();

    private float scissorOffsetX = 0f;
    private float scissorOffsetY = 0f;
    private float scissorScale = 1f;

    private ScaledResolution cachedSr;
    private int cachedSrW = -1, cachedSrH = -1, cachedSrGs = -1;

    private ScaledResolution scaled() {
        int dw = mc.displayWidth;
        int dh = mc.displayHeight;
        int gs = mc.gameSettings != null ? mc.gameSettings.guiScale : 0;
        if (cachedSr == null || dw != cachedSrW || dh != cachedSrH || gs != cachedSrGs) {
            cachedSr = new ScaledResolution(mc);
            cachedSrW = dw;
            cachedSrH = dh;
            cachedSrGs = gs;
        }
        return cachedSr;
    }

    @Override
    public int width() {
        return scaled().getScaledWidth();
    }

    @Override
    public int height() {
        return scaled().getScaledHeight();
    }

    @Override
    public void setScissorTransform(float offsetX, float offsetY, float scale) {
        this.scissorOffsetX = offsetX;
        this.scissorOffsetY = offsetY;
        this.scissorScale = scale <= 0.001f ? 1f : scale;
    }

    @Override
    public void wallpaper(int index, float x, float y, float width, float height,
                          float parallaxX, float parallaxY, float dimAlpha) {
        GlSdfShapes.drawWallpaper(index, x, y, width, height, parallaxX, parallaxY, dimAlpha);
    }

    @Override
    public void nebulaBackdrop(float x, float y, float width, float height, float parallaxX, float parallaxY) {
        if (!GlShaderEngine.drawGpuNebula(x, y, width, height, parallaxX, parallaxY)) {
            GlNebulaBackdrop.drawNebula(x, y, width, height, parallaxX, parallaxY);
        }
    }

    @Override
    public boolean captureBackdrop() {
        return GlShaderEngine.captureScreenBackdrop();
    }

    @Override
    public boolean frostedGlass(float x, float y, float width, float height, float radius,
                                float alpha, float lensZoom, float blurPx, int tintArgb) {
        return GlShaderEngine.drawFrostedGlassPanel(x, y, width, height, radius, alpha, lensZoom, blurPx,
                tintArgb, scissorOffsetX, scissorOffsetY, scissorScale);
    }

    @Override
    public void frostedBackdrop(float x, float y, float width, float height,
                                float screenW, float screenH, float alpha, float lensZoom) {
        GlNebulaBackdrop.drawFrostedGlass(x, y, width, height, screenW, screenH, alpha, lensZoom);
    }

    @Override
    public void rect(float x, float y, float width, float height, int argb) {
        if (width <= 0f || height <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        GlSdfShapes.drawSmoothGradient(x, y, width, height, argb, argb, argb, argb);
    }

    private boolean allowInGameSdfShader() {
        /* Always use Grim MTSDF font, 1-pass Shadow, and Squircle SDF consistently whether Chat/Menu is open or closed */
        return true;
    }

    @Override
    public void roundedRect(float x, float y, float width, float height, float radius, int argb) {
        if (width <= 0f || height <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        if (radius <= 0.5f) {
            rect(x, y, width, height, argb);
            return;
        }
        if (!allowInGameSdfShader() || !GlShaderEngine.drawSdfRoundedFill(x, y, width, height, radius, argb, argb, argb, argb, scissorScale)) {
            GlSdfShapes.drawRoundedFill(x, y, width, height, radius, argb, argb, argb, argb);
        }
    }

    @Override
    public void roundedRectCorners(float x, float y, float width, float height,
                                   float rTL, float rTR, float rBR, float rBL, int argb) {
        if (width <= 0f || height <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        if (!allowInGameSdfShader() || !GlShaderEngine.drawGrimShape(x, y, width, height,
                rTL, rTR, rBR, rBL, argb, argb, 0, 0, 0f, scissorScale)) {
            roundedRect(x, y, width, height, Math.max(Math.max(rTL, rTR), Math.max(rBR, rBL)), argb);
        }
    }

    @Override
    public void unifiedPanel(float x, float y, float width, float height, float radius,
                             int fillTop, int fillBot, int strokeTop, int strokeBot) {
        if (width <= 0f || height <= 0f) return;
        if (!allowInGameSdfShader() || !GlShaderEngine.drawGrimShape(x, y, width, height,
                radius, radius, radius, radius, fillTop, fillBot, strokeTop, strokeBot, 1.0f, scissorScale)) {
            roundedGradient(x, y, width, height, radius, fillTop, fillBot);
            roundedOutline3D(x, y, width, height, radius, strokeTop, strokeBot);
        }
    }

    @Override
    public boolean beginMaskedLayer(float x, float y, float width, float height, float radius, float opacity) {
        if (!allowInGameSdfShader()) return false;
        return GlShaderEngine.beginMaskedLayer(x, y, width, height, radius, opacity,
                scissorOffsetX, scissorOffsetY, scissorScale);
    }

    @Override
    public void endMaskedLayer() {
        GlShaderEngine.endMaskedLayer();
    }

    @Override
    public boolean beginBloomPass() {
        if (!allowInGameSdfShader()) return false;
        return GlShaderEngine.beginBloomPass();
    }

    @Override
    public void endBloomPass(float intensity, float chromaticGlow, float behindContent) {
        GlShaderEngine.endBloomPassAndComposite(intensity, chromaticGlow, behindContent);
    }

    @Override
    public void roundedGradient(float x, float y, float width, float height, float radius, int topArgb, int bottomArgb) {
        if (width <= 0f || height <= 0f) return;
        if (radius <= 0.5f) {
            gradient(x, y, width, height, topArgb, bottomArgb);
            return;
        }
        if (!allowInGameSdfShader() || !GlShaderEngine.drawSdfRoundedFill(x, y, width, height, radius, topArgb, topArgb, bottomArgb, bottomArgb, scissorScale)) {
            GlSdfShapes.drawRoundedFill(x, y, width, height, radius, topArgb, topArgb, bottomArgb, bottomArgb);
        }
    }

    @Override
    public void roundedHGradient(float x, float y, float width, float height, float radius, int leftArgb, int rightArgb) {
        if (width <= 0f || height <= 0f) return;
        if (radius <= 0.5f) {
            hGradient(x, y, width, height, leftArgb, rightArgb);
            return;
        }
        if (!allowInGameSdfShader() || !GlShaderEngine.drawSdfRoundedFill(x, y, width, height, radius, leftArgb, rightArgb, leftArgb, rightArgb, scissorScale)) {
            GlSdfShapes.drawRoundedFill(x, y, width, height, radius, leftArgb, rightArgb, leftArgb, rightArgb);
        }
    }

    @Override
    public void roundedOutline(float x, float y, float width, float height, float radius, int argb) {
        roundedOutline3D(x, y, width, height, radius, argb, argb);
    }

    @Override
    public void roundedOutline3D(float x, float y, float width, float height, float radius, int topArgb, int bottomArgb) {
        if (width <= 1.5f || height <= 1.5f) return;
        if (radius <= 0.5f) {
            outline(x, y, width, height, topArgb);
            return;
        }
        if (!allowInGameSdfShader() || !GlShaderEngine.drawSdfRoundedOutline(x, y, width, height, radius, topArgb, bottomArgb, scissorScale)) {
            GlSdfShapes.drawRoundedOutline(x, y, width, height, radius, topArgb, bottomArgb);
        }
    }

    @Override
    public void dropShadow(float x, float y, float width, float height, float radius,
                           float spread, float offsetY, int argb) {
        /* Disabled in lightweight flat-box FPS mode (zero shadow draw calls) */
    }

    @Override
    public void radialGlow(float centerX, float centerY, float radius, int argb) {
        GlSdfShapes.drawRadialGlow(centerX, centerY, radius, argb);
    }

    @Override
    public void cursorGlow(float x, float y, float width, float height,
                           float mouseX, float mouseY, float radius, int argb) {
        if (width <= 0f || height <= 0f || ((argb >>> 24) & 0xFF) == 0) return;
        pushScissor(x, y, width, height);
        GlSdfShapes.drawRadialGlow(mouseX, mouseY, radius, argb);
        popScissor();
    }

    @Override
    public void icon(String name, float x, float y, float size, int argb) {
        int fs = UiTheme.fontStyle();
        if (allowInGameSdfShader() && (fs == UiTheme.FONT_GRIM_CLEAN || fs == UiTheme.FONT_GRIM_ROUNDED)
                && GrimMsdfFont.drawNamedGrimIcon(name, x, y, size, argb, scissorScale)) {
            return;
        }
        GlSdfShapes.drawIcon(name, x, y, size, argb);
    }

    @Override
    public void brandMark(float x, float y, float size, int argb) {
        GlSdfShapes.drawBrandMark(x, y, size, argb);
    }

    @Override
    public void brandAppIcon(float x, float y, float size, float alpha) {
        GlSdfShapes.drawBrandAppIcon(x, y, size, alpha);
    }

    @Override
    public void playerHead(String username, float x, float y, float size, float alpha) {
        GlSdfShapes.drawPlayerHead(username, x, y, size, alpha);
    }

    @Override
    public void glassCard(float x, float y, float width, float height, float radius, boolean hovered, boolean active) {
        glassCard(x, y, width, height, radius, hovered, active, 1.0f);
    }

    @Override
    public void glassCard(float x, float y, float width, float height, float radius,
                          boolean hovered, boolean active, float opacity) {
        float clamped = Math.max(0.05f, Math.min(1.0f, opacity));
        int style = UiTheme.surfaceStyle();

        int bgColor = active
                ? UiTheme.blend(0xFF171A23, UiTheme.accent(), hovered ? 0.14f : 0.08f)
                : (hovered ? 0xFF1C202B : 0xFF151821);

        if (style == UiTheme.STYLE_LIQUID_GLASS) {
            /* Real GPU Liquid Glass in menus; crystal-rim glass on in-game HUD */
            int tintAlpha = Math.round((active ? 0xA8 : 0x8E) * clamped);
            int tintArgb = UiTheme.withAlpha(bgColor, tintAlpha);
            boolean drewGpu = allowInGameSdfShader() && radius > 0.5f
                    && GlShaderEngine.drawLiquidGlassPanel(x, y, width, height, radius, clamped, tintArgb,
                            scissorOffsetX, scissorOffsetY, scissorScale);
            if (!drewGpu) {
                if (!allowInGameSdfShader() || !GlShaderEngine.drawSdfRoundedFill(x, y, width, height, radius, tintArgb, tintArgb, tintArgb, tintArgb, scissorScale)) {
                    GlSdfShapes.drawRoundedFill(x, y, width, height, radius, tintArgb, tintArgb, tintArgb, tintArgb);
                }
                /* Subtle Liquid Glass top caustic glint band */
                int glintTop = UiTheme.withAlpha(0xFFFFFFFF, Math.round(0x28 * clamped));
                int glintBot = 0x00FFFFFF;
                float sheenH = Math.max(3f, Math.min(10f, height * 0.34f));
                GlSdfShapes.drawRoundedFill(x + 1f, y + 1f, Math.max(1f, width - 2f), sheenH,
                        Math.max(1f, radius - 1f), glintTop, glintTop, glintBot, glintBot);
            }
            int topBorder = active
                    ? UiTheme.withAlpha(UiTheme.accent(), Math.round((hovered ? 0xF0 : 0xCC) * clamped))
                    : UiTheme.withAlpha(hovered ? 0xFFFFFFFF : 0xFFE6EEFF, Math.round((hovered ? 0x88 : 0x62) * clamped));
            int botBorder = active
                    ? UiTheme.withAlpha(UiTheme.accentSecondary(), Math.round((hovered ? 0xB8 : 0x80) * clamped))
                    : UiTheme.withAlpha(0xFFB8C8E8, Math.round((hovered ? 0x44 : 0x2C) * clamped));
            if (!allowInGameSdfShader() || !GlShaderEngine.drawSdfRoundedOutline(x, y, width, height, radius, topBorder, botBorder, scissorScale)) {
                GlSdfShapes.drawRoundedOutline(x, y, width, height, radius, topBorder, botBorder);
            }
            return;
        }

        /* Solid = high-opacity crisp matte; Blur = balanced translucent frosted matte */
        int baseAlpha = (style == UiTheme.STYLE_SOLID) ? 0xF4 : 0xD8;
        int bgAlpha = Math.round(baseAlpha * clamped);
        int fillArgb = UiTheme.withAlpha(bgColor, bgAlpha);

        /* Crisp 1px layered matte border with subtle top specular highlight */
        int topBorder = active
                ? UiTheme.withAlpha(UiTheme.accent(), Math.round((hovered ? 0xD8 : 0xA4) * clamped))
                : UiTheme.withAlpha(hovered ? 0xFF475068 : 0xFF33394C, Math.round(0xFF * clamped));
        int botBorder = active
                ? UiTheme.withAlpha(UiTheme.accentSecondary(), Math.round((hovered ? 0xA0 : 0x68) * clamped))
                : UiTheme.withAlpha(hovered ? 0xFF2E3446 : 0xFF212635, Math.round(0xFF * clamped));

        /* Grim 1:1 single-pass unified Squircle fill + 1.0px hairline stroke (zero alpha seam, 1 draw call) */
        if (!allowInGameSdfShader() || !GlShaderEngine.drawGrimShape(x, y, width, height,
                radius, radius, radius, radius, fillArgb, fillArgb, topBorder, botBorder, 1.0f, scissorScale)) {
            GlSdfShapes.drawRoundedFill(x, y, width, height, radius, fillArgb, fillArgb, fillArgb, fillArgb);
            GlSdfShapes.drawRoundedOutline(x, y, width, height, radius, topBorder, botBorder);
        }
    }

    @Override
    public void gradient(float x, float y, float width, float height, int topArgb, int bottomArgb) {
        GlSdfShapes.drawSmoothGradient(x, y, width, height, topArgb, topArgb, bottomArgb, bottomArgb);
    }

    @Override
    public void hGradient(float x, float y, float width, float height, int leftArgb, int rightArgb) {
        GlSdfShapes.drawSmoothGradient(x, y, width, height, leftArgb, rightArgb, leftArgb, rightArgb);
    }

    @Override
    public void outline(float x, float y, float width, float height, int argb) {
        rect(x, y, width, 1f, argb);
        rect(x, y + height - 1f, width, 1f, argb);
        rect(x, y + 1f, 1f, height - 2f, argb);
        rect(x + width - 1f, y + 1f, 1f, height - 2f, argb);
    }

    @Override
    public void pushScissor(float x, float y, float width, float height) {
        int guiScale = Math.max(1, scaled().getScaleFactor());
        float rx = scissorOffsetX + x * scissorScale;
        float ry = scissorOffsetY + y * scissorScale;
        float rw = width * scissorScale;
        float rh = height * scissorScale;

        int sx = Math.max(0, round(rx * guiScale));
        int sy = Math.max(0, mc.displayHeight - round((ry + rh) * guiScale));
        int sw = Math.max(0, round(rw * guiScale));
        int sh = Math.max(0, round(rh * guiScale));
        if (!scissorStack.isEmpty()) {
            int[] parent = scissorStack.peek();
            int x1 = Math.max(parent[0], sx);
            int y1 = Math.max(parent[1], sy);
            int x2 = Math.min(parent[0] + parent[2], sx + sw);
            int y2 = Math.min(parent[1] + parent[3], sy + sh);
            sx = x1;
            sy = y1;
            sw = Math.max(0, x2 - x1);
            sh = Math.max(0, y2 - y1);
        }
        scissorStack.push(new int[] { sx, sy, sw, sh });
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(sx, sy, sw, sh);
    }

    @Override
    public void popScissor() {
        if (!scissorStack.isEmpty()) scissorStack.pop();
        if (scissorStack.isEmpty()) {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        } else {
            int[] prev = scissorStack.peek();
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(prev[0], prev[1], prev[2], prev[3]);
        }
    }

    private void drawMcFont(String value, float x, float y, int argb, boolean shadow, float scale) {
        if (value == null || value.isEmpty() || mc == null || mc.fontRendererObj == null) return;
        if (((argb >>> 24) & 0xFF) < 4) return;
        FontRenderer fr = mc.fontRendererObj;
        GlStateManager.pushMatrix();
        GlStateManager.translate(Math.round(x), Math.round(y), 0f);
        if (Math.abs(scale - 1.0f) > 0.001f) {
            GlStateManager.scale(scale, scale, 1.0f);
        }
        fr.drawString(value, 0f, 0f, argb, shadow);
        GlStateManager.popMatrix();
    }

    private int mcWidth(String value, float scale) {
        if (value == null || value.isEmpty() || mc == null || mc.fontRendererObj == null) return 0;
        return Math.round(mc.fontRendererObj.getStringWidth(value) * scale);
    }

    @Override
    public void displayText(String value, float x, float y, int argb, boolean shadow) {
        GrimMsdfFont msdf = activeMsdfDisplay();
        if (msdf != null && msdf.ready()) {
            msdf.draw(value, x, y, argb, shadow, scissorScale);
            return;
        }
        GlFontRenderer font = activeDisplayFont();
        GlFontRenderer bloom = activeDisplayBloom();
        if (UiTheme.smoothFont() && font.ready()) {
            int alpha = (argb >>> 24) & 0xFF;
            if (bloom.ready() && alpha > 16) {
                int bloomCol = UiTheme.withAlpha(UiTheme.blend(argb, UiTheme.accent(), 0.35f), Math.round(alpha * 0.44f));
                bloom.draw(value, x, y, bloomCol, false);
            }
            font.draw(value, x, y, argb, shadow);
            return;
        }
        drawMcFont(value, x, y, argb, shadow, SCALE_DISPLAY);
    }

    @Override
    public void displayCentered(String value, float centerX, float y, int argb, boolean shadow) {
        if (value == null || value.isEmpty()) return;
        displayText(value, centerX - displayWidth(value) / 2f, y, argb, shadow);
    }

    @Override
    public int displayWidth(String value) {
        GrimMsdfFont msdf = activeMsdfDisplay();
        if (msdf != null && msdf.ready()) return msdf.width(value);
        GlFontRenderer font = activeDisplayFont();
        if (UiTheme.smoothFont() && font.ready()) return font.width(value);
        return mcWidth(value, SCALE_DISPLAY);
    }

    @Override
    public int displayHeight() {
        GrimMsdfFont msdf = activeMsdfDisplay();
        if (msdf != null && msdf.ready()) return msdf.fontHeight();
        GlFontRenderer font = activeDisplayFont();
        if (UiTheme.smoothFont() && font.ready()) return font.fontHeight();
        return Math.round(9f * SCALE_DISPLAY);
    }

    @Override
    public void text(String value, float x, float y, int argb, boolean shadow) {
        GrimMsdfFont msdf = activeMsdfRegular();
        if (msdf != null && msdf.ready()) {
            msdf.draw(value, x, y, argb, shadow, scissorScale);
            return;
        }
        GlFontRenderer font = activeRegularFont();
        if (UiTheme.smoothFont() && font.ready()) {
            font.draw(value, x, y, argb, shadow);
            return;
        }
        drawMcFont(value, x, y, argb, shadow, SCALE_REGULAR);
    }

    @Override
    public void textCentered(String value, float centerX, float y, int argb, boolean shadow) {
        if (value == null || value.isEmpty()) return;
        text(value, centerX - textWidth(value) / 2f, y, argb, shadow);
    }

    @Override
    public int textWidth(String value) {
        syncWidthEpoch();
        return cachedWidth(REGULAR_WIDTHS, value, this::measureTextWidth);
    }

    private int measureTextWidth(String value) {
        GrimMsdfFont msdf = activeMsdfRegular();
        if (msdf != null && msdf.ready()) return msdf.width(value);
        GlFontRenderer font = activeRegularFont();
        if (UiTheme.smoothFont() && font.ready()) return font.width(value);
        return mcWidth(value, SCALE_REGULAR);
    }

    @Override
    public int fontHeight() {
        GrimMsdfFont msdf = activeMsdfRegular();
        if (msdf != null && msdf.ready()) return msdf.fontHeight();
        GlFontRenderer font = activeRegularFont();
        if (UiTheme.smoothFont() && font.ready()) return font.fontHeight();
        return 9;
    }

    @Override
    public void titleText(String value, float x, float y, int argb, boolean shadow) {
        GrimMsdfFont msdf = activeMsdfTitle();
        if (msdf != null && msdf.ready()) {
            msdf.draw(value, x, y, argb, shadow, scissorScale);
            return;
        }
        GlFontRenderer font = activeTitleFont();
        GlFontRenderer bloom = activeTitleBloom();
        if (UiTheme.smoothFont() && font.ready()) {
            int alpha = (argb >>> 24) & 0xFF;
            if (bloom.ready() && alpha > 16) {
                int bloomCol = UiTheme.withAlpha(UiTheme.blend(argb, UiTheme.accent(), 0.30f), Math.round(alpha * 0.38f));
                bloom.draw(value, x, y, bloomCol, false);
            }
            font.draw(value, x, y, argb, shadow);
            return;
        }
        drawMcFont(value, x, y, argb, shadow, SCALE_TITLE);
    }

    @Override
    public void titleCentered(String value, float centerX, float y, int argb, boolean shadow) {
        if (value == null || value.isEmpty()) return;
        titleText(value, centerX - titleWidth(value) / 2f, y, argb, shadow);
    }

    @Override
    public int titleWidth(String value) {
        syncWidthEpoch();
        return cachedWidth(TITLE_WIDTHS, value, this::measureTitleWidth);
    }

    private int measureTitleWidth(String value) {
        GrimMsdfFont msdf = activeMsdfTitle();
        if (msdf != null && msdf.ready()) return msdf.width(value);
        GlFontRenderer font = activeTitleFont();
        if (UiTheme.smoothFont() && font.ready()) return font.width(value);
        return mcWidth(value, SCALE_TITLE);
    }

    @Override
    public int titleHeight() {
        GrimMsdfFont msdf = activeMsdfTitle();
        if (msdf != null && msdf.ready()) return msdf.fontHeight();
        GlFontRenderer font = activeTitleFont();
        if (UiTheme.smoothFont() && font.ready()) return font.fontHeight();
        return Math.round(9f * SCALE_TITLE);
    }

    @Override
    public void smallText(String value, float x, float y, int argb, boolean shadow) {
        GrimMsdfFont msdf = activeMsdfSmall();
        if (msdf != null && msdf.ready()) {
            msdf.draw(value, x, y, argb, shadow, scissorScale);
            return;
        }
        GlFontRenderer font = activeSmallFont();
        if (UiTheme.smoothFont() && font.ready()) {
            font.draw(value, x, y, argb, shadow);
            return;
        }
        drawMcFont(value, x, y, argb, shadow, SCALE_SMALL);
    }

    @Override
    public void smallCentered(String value, float centerX, float y, int argb, boolean shadow) {
        if (value == null || value.isEmpty()) return;
        smallText(value, centerX - smallWidth(value) / 2f, y, argb, shadow);
    }

    @Override
    public int smallWidth(String value) {
        syncWidthEpoch();
        return cachedWidth(SMALL_WIDTHS, value, this::measureSmallWidth);
    }

    private int measureSmallWidth(String value) {
        GrimMsdfFont msdf = activeMsdfSmall();
        if (msdf != null && msdf.ready()) return msdf.width(value);
        GlFontRenderer font = activeSmallFont();
        if (UiTheme.smoothFont() && font.ready()) return font.width(value);
        return mcWidth(value, SCALE_SMALL);
    }

    @Override
    public int smallHeight() {
        GrimMsdfFont msdf = activeMsdfSmall();
        if (msdf != null && msdf.ready()) return msdf.fontHeight();
        GlFontRenderer font = activeSmallFont();
        if (UiTheme.smoothFont() && font.ready()) return font.fontHeight();
        return Math.round(9f * SCALE_SMALL);
    }

    private static int round(float value) {
        return Math.round(value);
    }
}
