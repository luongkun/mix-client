package mix.client.mixui.gui.modmenu;

import java.awt.Color;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.theme.DesignTokens;
import mix.client.mixui.management.color.AccentColor;
import mix.client.mixui.management.color.Theme;

/**
 * Surface tokens for the module hub, tuned to the same look the Spotify song card
 * already uses: near-black flat layers, hairline outlines and muted greys.
 *
 * <p>The hub used to borrow Material 3's tinted elevations from the legacy
 * palette, which read as grey-blue cards on top of a glass panel. It now uses the
 * card's own structure -- #121212 background, #181818 containers, #1F1F1F/#282828
 * for raised states, 1px white-alpha hairlines (#B3B3B3 for secondary text) -- so
 * the menu and the Spotify module share one visual language. Light themes keep
 * the same structure on near-white paper, and liquid glass keeps a little
 * transparency so the blurred game still reads through the chrome. Accent colours
 * still come from the client, so a user theme changes the tint, not the layout.</p>
 */
public class ModMenuTheme {

	private static boolean silentLightMode = true;

	public static boolean isSilentLight() {
		return silentLightMode;
	}

	public static void toggleSilentLight() {
		silentLightMode = !silentLightMode;
	}

	public static Color silentBtnEnabledBg() {
		return silentLightMode ? new Color(20, 20, 23) : new Color(244, 245, 247);
	}

	public static Color silentBtnEnabledText() {
		return silentLightMode ? Color.WHITE : new Color(17, 19, 24);
	}

	public static Color silentBtnDisabledBg() {
		return silentLightMode ? new Color(232, 232, 236) : new Color(36, 41, 56);
	}

	public static Color silentBtnDisabledText() {
		return silentLightMode ? new Color(123, 127, 139) : new Color(140, 146, 164);
	}

	private static final Color DARK_SURFACE = new Color(18, 20, 28);
	private static final Color DARK_CONTAINER = new Color(25, 29, 40);
	private static final Color DARK_CONTAINER_LOW = new Color(14, 16, 23);
	private static final Color DARK_CONTAINER_HIGH = new Color(33, 38, 54);
	private static final Color DARK_CONTAINER_HIGHEST = new Color(42, 46, 64);

	private static final Color LIGHT_SURFACE = new Color(255, 255, 255);
	private static final Color LIGHT_CONTAINER = new Color(244, 244, 246);
	private static final Color LIGHT_CONTAINER_LOW = new Color(250, 250, 251);
	private static final Color LIGHT_CONTAINER_HIGH = new Color(235, 235, 239);
	private static final Color LIGHT_CONTAINER_HIGHEST = new Color(232, 232, 236);

	/** The menu panel itself. */
	public static Color surface() {
		if (isLiquidGlass()) {
			return new Color(DARK_SURFACE.getRed(), DARK_SURFACE.getGreen(), DARK_SURFACE.getBlue(), 232);
		}
		return isDark() ? DARK_SURFACE : LIGHT_SURFACE;
	}

	/** Cards, panels and pills that sit on top of the panel. */
	public static Color surfaceContainer() {
		if (isLiquidGlass()) {
			return new Color(DARK_CONTAINER.getRed(), DARK_CONTAINER.getGreen(), DARK_CONTAINER.getBlue(), 150);
		}
		return isDark() ? DARK_CONTAINER : LIGHT_CONTAINER;
	}

	/** Recessed areas: card bodies, icon tiles at rest, the nav rail. */
	public static Color surfaceContainerLow() {
		if (isLiquidGlass()) {
			return new Color(DARK_CONTAINER_LOW.getRed(), DARK_CONTAINER_LOW.getGreen(), DARK_CONTAINER_LOW.getBlue(), 120);
		}
		return isDark() ? DARK_CONTAINER_LOW : LIGHT_CONTAINER_LOW;
	}

	/** Hovered rows, chips and the back/reset buttons. */
	public static Color surfaceContainerHigh() {
		if (isLiquidGlass()) {
			return new Color(DARK_CONTAINER_HIGH.getRed(), DARK_CONTAINER_HIGH.getGreen(), DARK_CONTAINER_HIGH.getBlue(), 170);
		}
		return isDark() ? DARK_CONTAINER_HIGH : LIGHT_CONTAINER_HIGH;
	}

	/** The strongest step: toggle tracks, close buttons, small chips. */
	public static Color surfaceContainerHighest() {
		if (isLiquidGlass()) {
			return new Color(DARK_CONTAINER_HIGHEST.getRed(), DARK_CONTAINER_HIGHEST.getGreen(), DARK_CONTAINER_HIGHEST.getBlue(), 190);
		}
		return isDark() ? DARK_CONTAINER_HIGHEST : LIGHT_CONTAINER_HIGHEST;
	}

	public static Color onSurface() {
		return isDark() ? DesignTokens.TEXT : new Color(18, 18, 18);
	}

	public static Color onSurfaceVariant() {
		return isDark() ? DesignTokens.TEXT_VARIANT : new Color(90, 90, 90);
	}

	/** 1px card border -- Spotify's #292929 against #121212. */
	public static Color outline() {
		return isDark() ? DesignTokens.RIM_TOP : new Color(0, 0, 0, 26);
	}

	/** Even fainter divider lines inside a panel. */
	public static Color outlineVariant() {
		return isDark() ? DesignTokens.RIM_BOTTOM : new Color(0, 0, 0, 16);
	}

	public static Color primary() {
		return accent().getColor1();
	}

	public static Color secondary() {
		return accent().getColor2();
	}

	public static Color primaryContainer() {
		return applyAlpha(accent().getColor1(), isDark() ? 40 : 28);
	}

	public static Color onPrimaryContainer() {
		return isDark()
				? mix(accent().getColor1(), Color.WHITE, 0.55F)
				: mix(accent().getColor2(), Color.BLACK, 0.35F);
	}

	/** Readable ink colour on top of a filled primary accent chip/button. */
	public static Color onPrimary() {
		return onColor(primary());
	}

	/** Picks dark ink for bright accents (Silver/Amber/Mint) and white for deep accents. */
	public static Color onColor(Color background) {
		if (background == null) {
			return Color.WHITE;
		}
		double luminance = 0.299D * background.getRed()
				+ 0.587D * background.getGreen()
				+ 0.114D * background.getBlue();
		return luminance > 165.0D ? new Color(14, 17, 23) : Color.WHITE;
	}

	public static Color primaryBorder(int alpha) {
		return applyAlpha(primary(), alpha);
	}

	public static Color error() {
		return new Color(236, 72, 79);
	}

	public static Color success() {
		return new Color(30, 215, 96);
	}

	public static boolean isDark() {
		return !silentLightMode;
	}

	private static boolean isLiquidGlass() {
		return false;
	}

	public static Color applyAlpha(Color color, int alpha) {
		return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(0, Math.min(255, alpha)));
	}

	public static Color mix(Color a, Color b, float amount) {
		amount = Math.max(0.0F, Math.min(1.0F, amount));
		return new Color(
				(int) (a.getRed() + (b.getRed() - a.getRed()) * amount),
				(int) (a.getGreen() + (b.getGreen() - a.getGreen()) * amount),
				(int) (a.getBlue() + (b.getBlue() - a.getBlue()) * amount),
				(int) (a.getAlpha() + (b.getAlpha() - a.getAlpha()) * amount));
	}

	private static AccentColor accent() {
		return Mix.getInstance().getColorManager().getCurrentColor();
	}

	private static Theme theme() {
		return Mix.getInstance().getColorManager().getTheme();
	}
}
