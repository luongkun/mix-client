package mix.client.mixui.gui.theme;

import java.awt.Color;

public final class DesignTokens {
    /*
     * Glass panel recipe, copied from Adapt+'s menu card (Glass.ACCENT_GLASS_FILL
     * = 0x590C0C10): one flat 35% fill, not a two-stop gradient. The heavier
     * gradient we had here (42% -> 52%) is what made our cards read as solid
     * slabs next to the reference.
     */
    public static final Color SURFACE_TOP = new Color(12, 12, 16, 89);
    public static final Color SURFACE_BOTTOM = new Color(12, 12, 16, 89);
    public static final Color SURFACE_TOP_HOVER = new Color(16, 16, 20, 99);
    public static final Color SURFACE_BOTTOM_HOVER = new Color(16, 16, 20, 99);
    /* HUD glass sits over the game, not over a blurred backdrop: Adapt+ uses 50%
       there (Glass.HUD_FILL = 0x800C0C10) instead of the menu's 35%. */
    public static final Color SURFACE_HUD = new Color(12, 12, 16, 128);
    public static final Color SURFACE_SOLID = new Color(15, 17, 26, 232);
    public static final Color SURFACE_RAISED = new Color(28, 31, 45, 224);
    public static final Color SURFACE_RECESSED = new Color(10, 12, 20, 176);

    public static final Color TEXT = new Color(246, 247, 251);
    public static final Color TEXT_VARIANT = new Color(180, 185, 199);
    public static final Color TEXT_MUTED = new Color(128, 134, 151);
    /* Single hairline (0x14-0x16 alpha in Adapt+), not a top/bottom pair. */
    public static final Color RIM_TOP = new Color(255, 255, 255, 21);
    public static final Color RIM_BOTTOM = new Color(255, 255, 255, 21);
    public static final Color RIM_TOP_HOVER = new Color(255, 255, 255, 31);
    public static final Color RIM_BOTTOM_HOVER = new Color(255, 255, 255, 31);
    /* 6% white at the top edge fading to nothing, as Adapt+'s fillSampledRoundedRect. */
    public static final Color SHEEN_TOP = new Color(255, 255, 255, 16);
    public static final Color SHEEN_MID = new Color(255, 255, 255, 0);
    public static final Color SHEEN_BOTTOM = new Color(255, 255, 255, 0);
    public static final Color INNER_HIGHLIGHT = new Color(255, 255, 255, 26);

    public static final float RADIUS_CONTROL = 10.0F;
    public static final float RADIUS_CARD = 14.0F;
    public static final float RADIUS_PANEL = 18.0F;
    public static final float RADIUS_PILL = 999.0F;
    public static final float SPACE_1 = 4.0F;
    public static final float SPACE_2 = 8.0F;
    public static final float SPACE_3 = 12.0F;
    public static final float SPACE_4 = 16.0F;
    public static final float SPACE_6 = 24.0F;
    public static final float TYPE_CAPTION = 7.5F;
    public static final float TYPE_BODY = 9.0F;
    public static final float TYPE_LABEL = 11.0F;
    public static final float TYPE_TITLE = 15.0F;
    public static final float TYPE_DISPLAY = 34.0F;
    public static final long MOTION_FAST_MS = 120L;
    public static final long MOTION_BASE_MS = 220L;
    public static final long MOTION_SLOW_MS = 320L;

    private DesignTokens() {
    }
}
