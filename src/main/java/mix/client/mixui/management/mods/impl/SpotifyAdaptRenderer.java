package mix.client.mixui.management.mods.impl;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;

import mix.client.mixui.Mix;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.music.systemmedia.AdaptLyricsClient;
import mix.client.mixui.management.music.systemmedia.SpotifyMediaSession;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;

public final class SpotifyAdaptRenderer {
    /** Width when nothing is measured yet; also the narrowest the panel gets. */
    public static final float WIDTH = 164.0F;
    /** Long titles grow the panel up to here, then they are ellipsized. */
    public static final float MAX_WIDTH = 300.0F;
    public static final float BASE_HEIGHT = 46.0F;
    private static final float INSET = 6.0F;
    private static final float COVER = 36.0F;
    private static final float LINE_HEIGHT = 11.0F;
    private static final float LYRIC_TOP = 4.0F;
    private static final float LYRIC_BOTTOM = 3.0F;
    private static final float TITLE_TOP = 6.0F;
    private static final float ARTIST_TOP = 19.0F;
    private static final float CLOCK_TOP = 31.0F;
    private static final float CLOCK_GAP = 5.0F;
    /** Shortest progress track drawn between the two clock labels. */
    private static final float MIN_BAR = 26.0F;

    /*
     * Typography follows the song card (SpotifyRenderer), scaled by the smaller
     * card: 164 / 240 = 0.68, so title 15 -> 11, artist 12 -> 9, time 11 -> 8.
     * They used to be Poppins at 9 / 7.5 / 7, which read as a different widget
     * next to the card and the pill; every Spotify mode now uses SF at the same
     * title : artist : time ratio.
     */
    private static final float FONT_TITLE = 12.0F;
    private static final float FONT_ARTIST = 10.0F;
    private static final float FONT_TIME = 8.5F;
    private static final float FONT_LYRIC = 10.0F;
    private static final float FONT_LYRIC_NEXT = 9.5F;
    private static final float FONT_LYRIC_DIM = 9.0F;
    /* Same panel fill as the card and the lyric pill: the panel used a glass
     * surface, which read as a different widget on the same HUD. */
    private static final int PANEL_FILL = 0xE8080808;
    private static final int MUTED = 0xFFB4B4B4;
    private static final int LYRIC_NEXT = 0xFF9A9A9A;
    private static final int LYRIC_DIM = 0xFF6A6A6A;

    /** Shared with the module, so Adapt and Island Lyrics use one worker. */
    private final AdaptLyricsClient lyricsClient;
    private List<AdaptLyricsClient.Line> lyricLines = new ArrayList<>();
    private float panelWidth = WIDTH;
    private float panelHeight = BASE_HEIGHT;

    public SpotifyAdaptRenderer(AdaptLyricsClient lyricsClient) {
        this.lyricsClient = lyricsClient;
    }

    /**
     * Measures the panel for this frame: lyric rows first (they set the height),
     * then the widest of the title, the artist and the clock row, capped at
     * {@link #MAX_WIDTH}.  Must run inside the NanoVG pass, because the widths
     * come from the font context.
     */
    public void layout(SpotifyMediaSession media, boolean lyricsEnabled, boolean showCover,
                       boolean showProgress) {
        boolean hasTrack = media != null && media.hasTrack();
        if (lyricsEnabled && hasTrack) {
            // update() has to run before lines(): it starts the LRCLIB fetch for a
            // new track, and lines() is what reads the result.
            lyricsClient.update(media);
            lyricLines = lyricsClient.lines(media.positionSeconds());
        } else {
            lyricLines = new ArrayList<>();
        }
        panelHeight = BASE_HEIGHT + (lyricLines.isEmpty() ? 0.0F
                : LYRIC_TOP + lyricLines.size() * LINE_HEIGHT + LYRIC_BOTTOM);

        long context = Mix.getInstance().getNanoVGManager().getContext();
        boolean art = showCover && hasTrack && media.artHandle() > 0;
        float left = art ? INSET * 2.0F + COVER : INSET;
        float room = 0.0F;
        if (hasTrack) {
            room = Math.max(textWidth(context, FONT_TITLE, media.title()),
                    textWidth(context, FONT_ARTIST, media.artist()));
            if (showProgress && media.durationSeconds() > 0.0D) {
                room = Math.max(room, clockRowWidth(context, FONT_TIME,
                        clock(media.positionSeconds()), clock(media.durationSeconds())));
            }
        }
        float wanted = left + room + INSET;
        panelWidth = Math.max(WIDTH, Math.min(MAX_WIDTH, wanted));
    }

    public float designWidth() {
        return panelWidth;
    }

    public float designHeight() {
        return panelHeight;
    }

    public void draw(SpotifyMod mod, SpotifyMediaSession media, float scale, int accent,
                     boolean editor, float width, float height, boolean showCover,
                     boolean showProgress, String placeholderTitle, String placeholderSubtitle) {
        NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
        long context = nvg.getContext();
        float x = mod.getX();
        float y = mod.getY();
        float radius = 10.0F * scale;
        boolean placeholder = placeholderTitle != null;

        nvg.drawShadow(x, y, width, height, radius);
        nvg.drawRoundedRect(x, y, width, height, radius, color(PANEL_FILL));
        nvg.drawOutlineRoundedRect(x + 0.5F, y + 0.5F, width - 1.0F, height - 1.0F,
                radius, 1.0F, new Color(255, 255, 255, 16));

        if (placeholder) {
            String title = placeholderTitle.isEmpty()
                    ? TranslateText.NOTHING_IS_PLAYING.getText() : placeholderTitle;
            nvg.drawCenteredText(fit(nvg, FONT_ARTIST * scale, title, (width - INSET * 2F * scale)),
                    x + width / 2.0F, y + (height - FONT_ARTIST * scale) / 2.0F,
                    color(MUTED), FONT_ARTIST * scale, Fonts.SPOTIFY);
            if (editor) {
                nvg.drawOutlineRoundedRect(x - 1.0F, y - 1.0F, width + 2.0F, height + 2.0F,
                        radius, 1.0F, new Color((accent >> 16) & 0xFF, (accent >> 8) & 0xFF,
                        accent & 0xFF, 200));
            }
            return;
        }

        boolean art = showCover && media.artHandle() > 0;
        float left = art ? INSET * 2.0F + COVER : INSET;
        float textX = x + left * scale;
        float textRight = x + width - INSET * scale;
        if (art) {
            drawImage(context, x + INSET * scale, y + INSET * scale,
                    COVER * scale, COVER * scale, 4.0F * scale, media.artHandle());
        }

        String title = fit(nvg, FONT_TITLE * scale, media.title(), textRight - textX);
        String artist = fit(nvg, FONT_ARTIST * scale, media.artist(), textRight - textX);
        nvg.drawText(title, textX, y + TITLE_TOP * scale, Color.WHITE,
                FONT_TITLE * scale, Fonts.SPOTIFY);
        nvg.drawText(artist, textX, y + ARTIST_TOP * scale, color(MUTED),
                FONT_ARTIST * scale, Fonts.SPOTIFY);

        if (showProgress && media.durationSeconds() > 0.0D) {
            // One row, the way the song card does it: elapsed on the left, total on
            // the right, the bar strictly between them.  The bar used to be laid
            // across the whole text column at its own y, which put it right on top
            // of the "0:48 / 3:46" labels.
            float size = FONT_TIME * scale;
            String elapsed = clock(media.positionSeconds());
            String total = clock(media.durationSeconds());
            float elapsedWidth = nvg.getTextWidth(elapsed, size, Fonts.SPOTIFY);
            float totalWidth = nvg.getTextWidth(total, size, Fonts.SPOTIFY);
            nvg.drawText(elapsed, textX, y + CLOCK_TOP * scale, color(LYRIC_NEXT),
                    size, Fonts.SPOTIFY);
            nvg.drawText(total, textRight - totalWidth, y + CLOCK_TOP * scale,
                    color(LYRIC_NEXT), size, Fonts.SPOTIFY);

            float barLeft = textX + elapsedWidth + CLOCK_GAP * scale;
            float barRight = textRight - totalWidth - CLOCK_GAP * scale;
            float barWidth = barRight - barLeft;
            if (barWidth >= 2.0F * scale) {
                float barHeight = 2.5F * scale;
                float barY = y + (CLOCK_TOP + FONT_TIME / 2.0F) * scale - barHeight / 2.0F;
                float amount = Math.max(0.0F, Math.min(1.0F, media.progress()));
                nvg.drawRoundedRect(barLeft, barY, barWidth, barHeight, barHeight * 0.5F,
                        new Color(255, 255, 255, 51));
                if (amount > 0.0F) {
                    nvg.drawRoundedRect(barLeft, barY,
                            Math.max(barHeight, barWidth * amount), barHeight,
                            barHeight * 0.5F, new Color((accent >> 16) & 0xFF,
                            (accent >> 8) & 0xFF, accent & 0xFF, 255));
                }
            }
        }

        if (!lyricLines.isEmpty()) {
            nvg.drawRect(x + INSET * scale, y + (BASE_HEIGHT - 1.0F) * scale,
                    width - INSET * 2.0F * scale, 0.5F * scale,
                    new Color(255, 255, 255, 20));
            float lyricWidth = width - INSET * 2.0F * scale;
            for (int i = 0; i < lyricLines.size(); i++) {
                AdaptLyricsClient.Line line = lyricLines.get(i);
                int colour = line.depth == 0 ? Color.WHITE.getRGB()
                        : line.depth == 1 ? LYRIC_NEXT : LYRIC_DIM;
                float size = (line.depth == 0 ? FONT_LYRIC
                        : line.depth == 1 ? FONT_LYRIC_NEXT : FONT_LYRIC_DIM) * scale;
                nvg.drawText(fit(nvg, size, line.text, lyricWidth),
                        x + INSET * scale,
                        y + (BASE_HEIGHT + LYRIC_TOP + i * LINE_HEIGHT) * scale,
                        new Color((colour >> 16) & 0xFF, (colour >> 8) & 0xFF,
                                colour & 0xFF, 255), size, Fonts.SPOTIFY);
            }
        }

        if (editor) {
            nvg.drawOutlineRoundedRect(x - 1.0F, y - 1.0F, width + 2.0F, height + 2.0F,
                    radius, 1.0F, new Color((accent >> 16) & 0xFF, (accent >> 8) & 0xFF,
                    accent & 0xFF, 200));
        }
    }

    public int lyricLineCount() {
        return lyricLines.size();
    }

    private float clockRowWidth(long context, float size, String elapsed, String total) {
        return textWidth(context, size, elapsed) + CLOCK_GAP + MIN_BAR + CLOCK_GAP
                + textWidth(context, size, total);
    }

    private static float textWidth(long context, float size, String text) {
        if (text == null || text.isEmpty()) {
            return 0.0F;
        }
        float[] bounds = new float[4];
        NanoVG.nvgFontFace(context, Fonts.SPOTIFY.getName());
        NanoVG.nvgFontSize(context, size);
        NanoVG.nvgTextBounds(context, 0.0F, 0.0F, text, bounds);
        return bounds[2] - bounds[0];
    }

    private static void drawImage(long context, float x, float y, float width, float height,
                                  float radius, int image) {
        NVGPaint paint = NVGPaint.calloc();
        try {
            NanoVG.nvgBeginPath(context);
            NanoVG.nvgRoundedRect(context, x, y, width, height, radius);
            NanoVG.nvgImagePattern(context, x, y, width, height, 0.0F, image, 1.0F, paint);
            NanoVG.nvgFillPaint(context, paint);
            NanoVG.nvgFill(context);
        } finally {
            paint.free();
        }
    }

    private static String fit(NanoVGManager nvg, float size, String text, float maxWidth) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        if (nvg.getTextWidth(text, size, Fonts.SPOTIFY) <= maxWidth) {
            return text;
        }
        String trimmed = text;
        while (trimmed.length() > 1
                && nvg.getTextWidth(trimmed + "...", size, Fonts.SPOTIFY) > maxWidth) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed + "...";
    }

    private static Color color(int colour) {
        return new Color((colour >> 16) & 0xFF, (colour >> 8) & 0xFF,
                colour & 0xFF, (colour >>> 24) & 0xFF);
    }

    private static String clock(double seconds) {
        int total = Math.max(0, (int) Math.floor(seconds));
        return total / 60 + ":" + (total % 60 < 10 ? "0" : "") + (total % 60);
    }
}
