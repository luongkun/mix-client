package mix.client.ornithe.ui;

import java.util.Locale;

/**
 * Accent and surface tokens shared by the Ornithe menu, mod menu, Edit HUD and HUD.
 * Reads {@code -Dmixclient.accent} synced from the Mix Client launcher so all 6
 * launcher themes carry straight into Fabric (Vulkan).
 */
public final class UiTheme {

    public static final int SURFACE = 0xEE121319;
    public static final int SURFACE_OPAQUE = 0xFF121319;
    public static final int SURFACE_HIGH = 0xFF1B1D26;
    public static final int SURFACE_ROW = 0xFF181A22;
    public static final int SURFACE_ROW_HOVER = 0xFF232633;
    public static final int GLASS_BG = 0xCC12141C;
    public static final int GLASS_BG_HOVER = 0xE01B1F2B;
    public static final int GLASS_BORDER = 0x26FFFFFF;
    public static final int GLASS_HIGHLIGHT = 0x1AFFFFFF;
    /** Backdrop behind modal panels. High opacity so underlying text never bleeds through. */
    public static final int DIM = 0xF208090E;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int TEXT_MUTED = 0xB3FFFFFF;
    public static final int TEXT_FAINT = 0x6BFFFFFF;
    public static final int ENABLED = 0xFF4BE2A1;
    public static final int DISABLED = 0x59FFFFFF;
    public static final int BACKDROP_TOP = 0xFF141620;
    public static final int BACKDROP_BOTTOM = 0xFF06070B;

    private static String accentId = "amethyst";
    private static int accent = 0xFF8C6EFF;
    private static int accentSecondary = 0xFF5D3FD3;
    private static int onAccent = 0xFFFFFFFF;

    static {
        applyAccent(System.getProperty("mixclient.accent"));
    }

    private UiTheme() {
    }

    /** Apply one of the 6 launcher accent theme IDs (case-insensitive). */
    public static void applyAccent(String raw) {
        if (raw == null) return;
        String id = raw.trim().toLowerCase(Locale.ROOT);
        switch (id) {
            case "silver":
                accentId = "silver";
                accent = 0xFFD2DDE8;
                accentSecondary = 0xFF7E94AA;
                onAccent = 0xFF0B0C10;
                break;
            case "cobalt":
                accentId = "cobalt";
                accent = 0xFF5EA8FF;
                accentSecondary = 0xFF2B6EF2;
                onAccent = 0xFF07111F;
                break;
            case "emerald":
                accentId = "emerald";
                accent = 0xFF4BE2A1;
                accentSecondary = 0xFF1A9E6F;
                onAccent = 0xFF071A12;
                break;
            case "amethyst":
                accentId = "amethyst";
                accent = 0xFFA97CFF;
                accentSecondary = 0xFF6B42E8;
                onAccent = 0xFFFFFFFF;
                break;
            case "crimson":
                accentId = "crimson";
                accent = 0xFFFF6B7A;
                accentSecondary = 0xFFD92B4B;
                onAccent = 0xFFFFFFFF;
                break;
            case "amber":
                accentId = "amber";
                accent = 0xFFFFC15E;
                accentSecondary = 0xFFE07A16;
                onAccent = 0xFF1A1005;
                break;
            default:
                break;
        }
    }

    public static String accentId() {
        return accentId;
    }

    public static int accent() {
        return accent;
    }

    public static int accentSecondary() {
        return accentSecondary;
    }

    public static int accentDim() {
        return withAlpha(accent, 0x66);
    }

    public static int accentSoft() {
        return withAlpha(accent, 0x2B);
    }

    public static int accentBorder() {
        return withAlpha(accent, 0x99);
    }

    public static int onAccent() {
        return onAccent;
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
