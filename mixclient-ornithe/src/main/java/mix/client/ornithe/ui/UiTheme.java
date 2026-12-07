package mix.client.ornithe.ui;

import java.util.Locale;

/**
 * Accent and surface tokens for the Ornithe/Fabric Argentum/OpenGL client.
 * Reads {@code -Dmixclient.accent} synced from the Mix Client launcher so all 6
 * launcher themes carry straight into the Ornithe menus and HUD.
 */
public final class UiTheme {

    public static final int SURFACE = 0xF0171D1B;
    public static final int SURFACE_OPAQUE = 0xFF171D1B;
    public static final int SURFACE_HIGH = 0xFF26302C;
    public static final int SURFACE_ROW = 0xFF202824;
    public static final int SURFACE_ROW_HOVER = 0xFF313E38;
    public static final int RAIL = 0xFF111714;
    public static final int LINE = 0xFF3A4841;
    public static final int DANGER = 0xFFFFAAA0;
    public static final int GLASS_BG = 0xCC12141C;
    public static final int GLASS_BG_HOVER = 0xE01B1F2B;
    public static final int GLASS_BORDER = 0x26FFFFFF;
    public static final int GLASS_HIGHLIGHT = 0x1AFFFFFF;
    /** Backdrop behind modal panels. High opacity so underlying text never bleeds through. */
    public static final int DIM = 0xF208090E;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int TEXT_MUTED = 0xFFAEB6CA;
    public static final int TEXT_FAINT = 0xFF7B839A;
    public static final int ENABLED = 0xFF4BE2A1;
    public static final int DISABLED = 0x59FFFFFF;
    public static final int BACKDROP_TOP = 0xFF141620;
    public static final int BACKDROP_BOTTOM = 0xFF06070B;

    public static final int STYLE_SOLID = 0;
    public static final int STYLE_BLUR = 1;
    public static final int STYLE_LIQUID_GLASS = 2;
    private static final String[] SURFACE_STYLE_LABELS = { "Solid", "Blur", "Liquid Glass" };

    public static final int FONT_MIX_MODERN = 0;
    public static final int FONT_GRIM_ROUNDED = 1;
    public static final int FONT_GRIM_CLEAN = 2;
    public static final int FONT_MISANS = 3;
    public static final int FONT_MINECRAFT = 4;
    private static final String[] FONT_STYLE_LABELS = {
            "Mix Modern", "Grim Rounded", "Grim Clean", "MiSans", "Minecraft"
    };

    private static String accentId = "pearl";
    private static int accent = 0xFFF0E1FF;
    private static int accentSecondary = 0xFFB1A5BD;
    private static int prevAccent = 0xFFF0E1FF;
    private static int prevAccentSecondary = 0xFFB1A5BD;
    private static long accentMorphStartNs = 0L;
    private static int onAccent = 0xFF0C0E14;
    private static int fontStyle = FONT_GRIM_ROUNDED;
    private static int fontEpoch = 1;
    private static int surfaceStyle = STYLE_SOLID;
    private static boolean inGameShaders = false;

    static {
        applyAccent(System.getProperty("mixclient.accent", "pearl"));
    }

    private UiTheme() {
    }

    /** Apply an OpenAdapt 3.1 Modern theme or legacy launcher accent ID (case-insensitive). */
    public static void applyAccent(String raw) {
        if (raw == null || raw.trim().isEmpty()) return;
        String id = raw.trim().toLowerCase(Locale.ROOT);
        switch (id) {
            case "pearl": setPair("pearl", 0xFFF0E1FF, 0xFFB1A5BD); break;
            case "adapt": setPair("adapt", 0xFF750891, 0xFFAA25D0); break;
            case "azure": case "cobalt": setPair("azure", 0xFF4C8EFF, 0xFF2B6EF2); break;
            case "violet": case "amethyst": setPair("violet", 0xFF8B6CDF, 0xFF5D3FD3); break;
            case "mint": case "emerald": setPair("mint", 0xFF18C49C, 0xFF0E8F72); break;
            case "rose": case "crimson": setPair("rose", 0xFFFF5F8F, 0xFFD92B4B); break;
            case "amber": setPair("amber", 0xFFFFA23A, 0xFFE07A16); break;
            case "graphite": case "silver": setPair("graphite", 0xFF8B95A6, 0xFF565E6B); break;
            case "spectrum": setPair("spectrum", 0xFF4C8EFF, 0xFFA97CFF); break;
            case "glacier": setPair("glacier", 0xFFA079F1, 0xFF474E71); break;
            case "lavender": setPair("lavender", 0xFF9873FD, 0xFFDCB1F3); break;
            case "ocean_breeze": setPair("ocean_breeze", 0xFF007867, 0xFF00B1B8); break;
            case "arctic_ice": setPair("arctic_ice", 0xFF69B9A1, 0xFFE0FFFF); break;
            case "white_peach": setPair("white_peach", 0xFFE44A73, 0xFFF8D3E0); break;
            case "royal_midnight": setPair("royal_midnight", 0xFF8A2BE2, 0xFF191970); break;
            case "crimson_ash": setPair("crimson_ash", 0xFFDC143C, 0xFF4A4A42); break;
            case "neon": setPair("neon", 0xFF39FF14, 0xFFFF00FF); break;
            case "citrus": setPair("citrus", 0xFFB7F700, 0xFF35D067); break;
            default: break;
        }
    }

    private static void setPair(String id, int primaryArgb, int secondaryArgb) {
        prevAccent = accent();
        prevAccentSecondary = accentSecondary();
        accentMorphStartNs = System.nanoTime();
        accentId = id;
        accent = (0xFF << 24) | (primaryArgb & 0x00FFFFFF);
        accentSecondary = (0xFF << 24) | (secondaryArgb & 0x00FFFFFF);
        int r = (accent >>> 16) & 0xFF;
        int g = (accent >>> 8) & 0xFF;
        int b = accent & 0xFF;
        double luma = 0.299 * r + 0.587 * g + 0.114 * b;
        onAccent = luma >= 158.0 ? 0xFF0C0E14 : 0xFFFFFFFF;
    }

    /**
     * Sync an arbitrary accent pair (e.g. a launcher-supplied custom accent)
     * into the shared theme tokens and compute high-contrast {@code onAccent} automatically.
     */
    public static void applyCustomAccent(String id, int primaryArgb, int secondaryArgb) {
        accentId = (id != null && !id.trim().isEmpty()) ? id.trim().toLowerCase(Locale.ROOT) : "custom";
        accent = (0xFF << 24) | (primaryArgb & 0x00FFFFFF);
        accentSecondary = (0xFF << 24) | (secondaryArgb & 0x00FFFFFF);
        int r = (accent >>> 16) & 0xFF;
        int g = (accent >>> 8) & 0xFF;
        int b = accent & 0xFF;
        double luma = 0.299 * r + 0.587 * g + 0.114 * b;
        onAccent = luma >= 158.0 ? 0xFF0B0C10 : 0xFFFFFFFF;
    }

    public static String accentId() {
        return accentId;
    }

    private static float accentMorphT() {
        if (accentMorphStartNs == 0L) return 1.0F;
        float raw = (System.nanoTime() - accentMorphStartNs) / 2.4E8F; // 240ms cubic ease-out
        if (raw >= 1.0F) return 1.0F;
        float inv = 1.0F - Math.max(0.0F, raw);
        return 1.0F - inv * inv * inv;
    }

    public static int accent() {
        if ("spectrum".equals(accentId)) {
            float hue = ((System.currentTimeMillis() % 25000L) / 25000.0f);
            return 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, 0.58f, 1.0f) & 0x00FFFFFF);
        }
        float t = accentMorphT();
        return t >= 0.999F ? accent : blend(prevAccent, accent, t);
    }

    public static int accentSecondary() {
        if ("spectrum".equals(accentId)) {
            float hue = (((System.currentTimeMillis() + 5000L) % 25000L) / 25000.0f);
            return 0xFF000000 | (java.awt.Color.HSBtoRGB(hue, 0.58f, 0.88f) & 0x00FFFFFF);
        }
        float t = accentMorphT();
        return t >= 0.999F ? accentSecondary : blend(prevAccentSecondary, accentSecondary, t);
    }

    public static int accentDim() {
        return withAlpha(accent(), 0x66);
    }

    public static int accentSoft() {
        return withAlpha(accent(), 0x2B);
    }

    public static int accentBorder() {
        return withAlpha(accent, 0x99);
    }

    public static int onAccent() {
        return onAccent;
    }

    public static boolean smoothFont() {
        return fontStyle != FONT_MINECRAFT;
    }

    public static void setSmoothFont(boolean enabled) {
        if (!enabled) {
            fontStyle = FONT_MINECRAFT;
        } else if (fontStyle == FONT_MINECRAFT) {
            fontStyle = FONT_MIX_MODERN;
        }
        fontEpoch++;
    }

    public static int fontStyle() {
        return fontStyle;
    }

    public static void setFontStyle(int style) {
        fontStyle = Math.max(FONT_MIX_MODERN, Math.min(FONT_MINECRAFT, style));
        fontEpoch++;
    }

    /** Bumped whenever text metrics can change, so callers may cache measured widths. */
    public static int fontEpoch() {
        return fontEpoch;
    }

    public static String fontStyleLabel() {
        return FONT_STYLE_LABELS[Math.max(0, Math.min(FONT_STYLE_LABELS.length - 1, fontStyle))];
    }

    public static int surfaceStyle() {
        return surfaceStyle;
    }

    public static void setSurfaceStyle(int style) {
        surfaceStyle = Math.max(STYLE_SOLID, Math.min(STYLE_LIQUID_GLASS, style));
    }

    public static String surfaceStyleLabel() {
        return SURFACE_STYLE_LABELS[Math.max(0, Math.min(2, surfaceStyle))];
    }

    public static boolean inGameShaders() {
        return inGameShaders;
    }

    public static void setInGameShaders(boolean enabled) {
        inGameShaders = enabled;
    }

    public static String fit(UiRenderer ui, String text, int width, boolean small) {
        if ((small ? ui.smallWidth(text) : ui.textWidth(text)) <= width) return text;
        String suffix = "...";
        int remaining = width - (small ? ui.smallWidth(suffix) : ui.textWidth(suffix));
        if (remaining <= 0) return "";
        for (int i = text.length() - 1; i > 0; i--) {
            if (Character.isHighSurrogate(text.charAt(i - 1))) continue;
            String prefix = text.substring(0, i);
            if ((small ? ui.smallWidth(prefix) : ui.textWidth(prefix)) <= remaining) return prefix + suffix;
        }
        return suffix;
    }

    public static int withAlpha(int argb, int alpha) {
        return ((alpha & 0xFF) << 24) | (argb & 0x00FFFFFF);
    }

    public static int blend(int from, int to, float amount) {
        float t = Math.max(0f, Math.min(1f, amount));
        int a = channel(from, 24) + Math.round((channel(to, 24) - channel(from, 24)) * t);
        int r = channel(from, 16) + Math.round((channel(to, 16) - channel(from, 16)) * t);
        int g = channel(from, 8) + Math.round((channel(to, 8) - channel(from, 8)) * t);
        int b = channel(from, 0) + Math.round((channel(to, 0) - channel(from, 0)) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int channel(int argb, int shift) {
        return (argb >>> shift) & 0xFF;
    }
}
