package mix.client.mixui.management.mods.impl;

import java.util.HashMap;
import java.util.Map;

import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;

import mix.client.mixui.Mix;
import mix.client.mixui.management.music.systemmedia.AdaptLyricsClient;
import mix.client.mixui.management.music.systemmedia.SpotifyMediaSession;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.utils.animation.Motion;
import mix.client.mixui.utils.animation.Spring;
import net.minecraft.client.Minecraft;

/**
 * Island Lyrics mode — a Dynamic-Island-style pill that shows the current
 * Spotify lyric line with a letter-by-letter reveal animation.
 *
 * <p>Ported from Larp Client's {@code IslandLyricsPreview} to MixUI's NanoVG
 * pipeline.  Three phases are rendered:
 * <ul>
 *   <li>{@code IDLE} — pulsing accent circle, no media or auto-collapsed</li>
 *   <li>{@code SONG} — "title · artist" when no timed lyrics are available</li>
 *   <li>{@code LYRIC} — current line with per-character reveal + progress</li>
 * </ul>
 */
public final class SpotifyIslandLyricsRenderer {

    public static final float HEIGHT = 34.0F;
    public static final float MIN_WIDTH = 120.0F;
    private static final float ART_SIZE = 28.0F;
    private static final float PAD = 3.0F;
    private static final float FONT_SIZE = 13.0F;
    private static final float SONG_FONT_SIZE = 11.0F;
    private static final float RADIUS = 12.0F;
    private static final int PANEL_FILL = 0xE8080808;

    private static final int LYRIC_COLOUR = 0xFFDDDDDE;
    private static final int SONG_COLOUR = 0xFFAAAAAA;

    private enum Phase { IDLE, SONG, LYRIC }

    private static final class Snapshot {
        final Phase kind;
        final String text;
        final String key;
        final boolean playing;

        Snapshot(Phase kind, String text, String key, boolean playing) {
            this.kind = kind;
            this.text = text;
            this.key = key;
            this.playing = playing;
        }

        static final Snapshot IDLE = new Snapshot(Phase.IDLE, "", "idle", false);
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Motion openMotion = new Motion(0.0F);
    private final Spring widthSpring = new Spring(MIN_WIDTH, 170.0F, 19.0F);
    private final Spring alphaSpring = new Spring(0.0F, 90.0F, 18.0F);
    /**
     * The reveal is driven by the cue's own playback progress, not by a spring:
     * a line finishes uncovering {@link #REVEAL_SECONDS} of playback after its
     * LRC timestamp.  A spring started its ~0.25 s run whenever the renderer
     * noticed the change, so the line lagged the audio, and entering a song
     * mid-line replayed the animation from empty.  This is how the Adapt panel
     * behaves: the new line is there on its timestamp.
     */
    private static final double REVEAL_SECONDS = 0.12D;
    /** Held during instrumental gaps, matching the Adapt panel's marker. */
    private static final String GAP_TEXT = "\u2022 \u2022 \u2022";
    private final NVGColor color = NVGColor.create();
    private final NVGColor innerColor = NVGColor.create();
    private final NVGPaint paint = NVGPaint.create();
    private final float[] ascender = new float[1];
    private final float[] descender = new float[1];
    private final Map<String, Float> widthCache = new HashMap<>();

    private Snapshot current = Snapshot.IDLE;
    private float reveal = 1.0F;
    private long lastFrameNanos;
    private long lastPrepareNanos;
    private double rotation;
    private String lastKey = "";
    private int currentArtHandle;

    public float designHeight() {
        return HEIGHT;
    }

    public float designWidth() {
        return Math.max(MIN_WIDTH, widthSpring.value);
    }

    public void setArtHandle(int handle) {
        currentArtHandle = handle;
    }

    public float updateOpen(boolean editor, boolean active) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016F : (now - lastFrameNanos) / 1.0E9F;
        lastFrameNanos = now;

        // The pill stays fully open for as long as it has content.  It used to
        // collapse four seconds after the last line change, which shrank the
        // radius in the middle of a long line and never matched the Larp source.
        openMotion.target(active ? 1.0F : 0.0F);
        float open = openMotion.update(dt, 320.0F, 28.0F);
        return Math.max(0.0F, Math.min(1.0F, open));
    }

    /**
     * Update snapshot/animation state.  Must be called inside a NanoVG draw
     * pass because {@link #measureWidth} uses the NanoVG context for text
     * measurement.
     */
    public void prepare(SpotifyMediaSession media, AdaptLyricsClient.LyricCue cue) {
        Snapshot next;
        String key;

        if (media == null || !media.hasTrack()) {
            next = Snapshot.IDLE;
            key = "idle";
        } else {
            // The key has to carry the track as well as the line index: keying on
            // the index alone kept the previous song's line on screen when the
            // next track happened to start on the same index (usually 0).
            String trackKey = media.title() + "\u0000" + media.artist();
            // A blank LRC entry keeps the LYRIC phase with the gap marker; falling
            // back to "title · artist" mid-song made the pill flip away from the
            // lyrics on every instrumental break.
            if (cue != null && cue.index >= 0) {
                next = new Snapshot(Phase.LYRIC, cue.text.isEmpty() ? GAP_TEXT : cue.text,
                        "l" + trackKey + "\u001f" + cue.index, media.playing());
                key = next.key;
            } else {
                String song = media.artist().isEmpty()
                        ? media.title()
                        : media.title() + "  \u00b7  " + media.artist();
                next = new Snapshot(Phase.SONG, song, "s" + trackKey, media.playing());
                key = next.key;
            }
        }

        boolean changed = !key.equals(lastKey);
        if (changed) {
            current = next;
            lastKey = key;
        } else {
            current = next;
        }

        reveal = cue == null || cue.index < 0 || cue.gap
                ? 1.0F
                : Math.max(0.0F, Math.min(1.0F, (float) (cue.elapsed / REVEAL_SECONDS)));

        long ctx = Mix.getInstance().getNanoVGManager().getContext();
        float targetWidth = next.kind == Phase.IDLE
                ? MIN_WIDTH
                : measureWidth(ctx, next.text, next.kind == Phase.LYRIC ? FONT_SIZE : SONG_FONT_SIZE);
        if (changed && next.kind != Phase.IDLE) {
            // A new line has to be legible immediately.  Growing the pill with the
            // spring meant the wider text stayed ellipsized for the first ~0.2 s of
            // every line, so the width jumps straight to the measured value and the
            // spring only smooths mode entry / idle transitions.
            widthSpring.snap(targetWidth);
        } else {
            widthSpring.target(targetWidth);
            widthSpring.update();
        }

        float targetAlpha = next.kind == Phase.IDLE ? 0.0F : 1.0F;
        alphaSpring.target(targetAlpha);
        alphaSpring.update();

        if (next.playing) {
            // Per-second spin, not per frame: the old 0.005 rad per draw pass ran
            // ~1.8x faster on a 144 Hz display than on 60 Hz.  0.3 rad/s keeps the
            // slow, subtle rotation the port shipped with.
            long now = System.nanoTime();
            float dt = lastPrepareNanos == 0L ? 0.016F : (now - lastPrepareNanos) / 1.0E9F;
            lastPrepareNanos = now;
            rotation = (rotation + Math.min(0.1F, dt) * 0.3F) % (Math.PI * 2.0);
        }
    }

    /** True when the pill is currently rendering an LRC line (not the song title). */
    public boolean isShowingLyric() {
        return current.kind == Phase.LYRIC;
    }

    /** Text of the line on screen; used by the smoke harness to check cue timing. */
    public String shownText() {
        return current.text;
    }

    public void draw(SpotifyMod mod, SpotifyMediaSession media, float scale, int accent,
                     boolean editor, float width, float height, float open) {
        drawInternal(mod, scale, accent, editor, width, height, open, null);
    }

    public void drawPlaceholder(SpotifyMod mod, float scale, int accent, boolean editor,
                                float width, float height, float open, String title) {
        drawInternal(mod, scale, accent, editor, width, height, open, title);
    }

    private void drawInternal(SpotifyMod mod, float scale, int accent,
                              boolean editor, float width, float height, float open,
                              String placeholderTitle) {
        boolean placeholder = placeholderTitle != null;
        NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
        long ctx = nvg.getContext();
        float x = mod.getX();
        float y = mod.getY();

        // A Dynamic-Island pill: full height/2 corners at rest.  Blending from the
        // card radius keeps the entrance animation, but settling on RADIUS (12)
        // left the 34 px pill with visibly flattened ends.
        float radius = lerp(RADIUS * scale, HEIGHT * 0.5F * scale, open);
        float alpha = alphaSpring.value;
        float revealed = Math.max(0.0F, Math.min(1.0F, reveal));

        drawShadow(ctx, x, y, width, height, radius, 5.0F * scale, 0x2A000000);
        roundRect(ctx, x, y, width, height, radius, PANEL_FILL);
        roundRectStroke(ctx, x + 0.5F, y + 0.5F, width - 1.0F, height - 1.0F,
                radius, 1.0F, 0x10FFFFFF);

        float contentAlpha = placeholder ? 1.0F : alpha;
        if (contentAlpha < 0.02F && !placeholder) {
            float pulse = 0.5F + 0.5F * (float) Math.sin(System.nanoTime() / 9.0E8);
            float logoSize = lerp(4.0F, 8.0F, pulse) * scale;
            drawCircle(ctx, x + width / 2.0F, y + height / 2.0F,
                    logoSize / 2.0F, withAlpha(accent, Math.round(140 + 80 * pulse)));
        } else {
            NanoVG.nvgSave(ctx);
            NanoVG.nvgScissor(ctx, x + 2.0F, y, width - 4.0F, height);
            try {
                drawContent(ctx, current, x, y, width, height,
                        scale, accent, contentAlpha, revealed, placeholder, placeholderTitle);
            } finally {
                NanoVG.nvgResetScissor(ctx);
                NanoVG.nvgRestore(ctx);
            }
        }

        if (editor) {
            roundRectStroke(ctx, x - 1.0F, y - 1.0F, width + 2.0F, height + 2.0F,
                    radius, 1.0F, withAlpha(accent, 200));
        }
    }

    private void drawContent(long ctx, Snapshot snap, float x, float y, float width, float height,
                             float scale, int accent, float alpha,
                             float reveal, boolean placeholder, String placeholderTitle) {
        if (alpha < 0.01F && !placeholder) {
            return;
        }
        float centerY = y + height / 2.0F;

        if (placeholder) {
            float fontSize = SONG_FONT_SIZE * scale;
            String text = placeholderTitle == null || placeholderTitle.isEmpty()
                    ? "\u2014"
                    : fit(ctx, fontSize, placeholderTitle, width - 8.0F * scale);
            float textX = x + (width - textWidth(ctx, fontSize, text)) / 2.0F;
            text(ctx, fontSize, text, textX, centerY, withAlpha(SONG_COLOUR, Math.round(255 * alpha)));
            return;
        }

        drawAlbumArt(ctx, x + PAD * scale + ART_SIZE * scale / 2.0F, centerY, scale, accent, alpha);
        // The bars span 13 px and must stay right of the text column, which ends
        // 26 px before the edge: anchored at -22 they reached back to -35 and
        // covered the last characters of a full-width lyric line.
        drawBars(ctx, x + width - 9.0F * scale, centerY, scale, accent, snap.playing, alpha);

        float textX = x + (PAD + ART_SIZE + 7.0F) * scale;
        float textRight = x + width - 26.0F * scale;
        float maxTextWidth = textRight - textX;
        if (maxTextWidth < 8.0F * scale) {
            return;
        }

        float fontSize = (snap.kind == Phase.LYRIC ? FONT_SIZE : SONG_FONT_SIZE) * scale;
        int textColor = snap.kind == Phase.LYRIC ? LYRIC_COLOUR : SONG_COLOUR;
        int alphaByte = Math.round(255 * alpha);

        if (snap.kind == Phase.LYRIC && reveal < 1.0F && alpha > 0.01F) {
            drawLyricReveal(ctx, snap.text, textX, centerY, fontSize, textColor, alphaByte,
                    reveal, maxTextWidth);
        } else {
            String display = fit(ctx, fontSize, snap.text, maxTextWidth);
            float tx = textX;
            if (snap.kind == Phase.LYRIC) {
                float tw = textWidth(ctx, fontSize, display);
                tx = textX + Math.max(0.0F, (maxTextWidth - tw) / 2.0F);
            }
            text(ctx, fontSize, display, tx, centerY, withAlpha(textColor, alphaByte));
        }
    }

    private void drawLyricReveal(long ctx, String text, float x, float centerY, float fontSize,
                                  int colour, int alpha, float reveal, float maxWidth) {
        float totalWidth = textWidth(ctx, fontSize, text);
        if (totalWidth < 1.0F) {
            return;
        }
        float fit = totalWidth > maxWidth ? maxWidth / totalWidth : 1.0F;
        float drawX = x + Math.max(0.0F, (maxWidth - totalWidth * fit) / 2.0F);
        float revealWidth = totalWidth * fit * reveal;

        useFont(ctx, fontSize);
        float baseline = centerY + (ascender[0] + descender[0]) / 2.0F;

        NanoVG.nvgSave(ctx);
        NanoVG.nvgScissor(ctx, drawX - 2.0F, centerY - fontSize, revealWidth + 4.0F, fontSize * 2.0F);
        try {
            NanoVG.nvgFillColor(ctx, setColor(withAlpha(colour, alpha)));
            NanoVG.nvgText(ctx, drawX, baseline, text);
        } finally {
            NanoVG.nvgResetScissor(ctx);
            NanoVG.nvgRestore(ctx);
        }
    }

    private void drawAlbumArt(long ctx, float cx, float cy, float scale, int accent, float alpha) {
        float size = ART_SIZE * scale;
        float radius = size * 0.5F;

        NanoVG.nvgSave(ctx);
        NanoVG.nvgTranslate(ctx, cx, cy);
        if (rotation != 0.0) {
            NanoVG.nvgRotate(ctx, (float) rotation);
        }
        if (currentArtHandle > 0) {
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgCircle(ctx, 0, 0, radius);
            NanoVG.nvgImagePattern(ctx, -radius, -radius, size, size, 0.0F, currentArtHandle, 1.0F, paint);
            NanoVG.nvgFillPaint(ctx, paint);
            NanoVG.nvgFill(ctx);
        } else {
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgCircle(ctx, 0, 0, radius);
            NanoVG.nvgFillColor(ctx, setColor(withAlpha(accent, Math.round(55 * alpha))));
            NanoVG.nvgFill(ctx);
            NanoVG.nvgBeginPath(ctx);
            NanoVG.nvgCircle(ctx, 0, 0, radius * 0.3F);
            NanoVG.nvgFillColor(ctx, setColor(withAlpha(accent, Math.round(220 * alpha))));
            NanoVG.nvgFill(ctx);
        }
        NanoVG.nvgRestore(ctx);
    }

    private void drawBars(long ctx, float right, float centerY, float scale, int accent,
                          boolean playing, float alpha) {
        float barW = 2.5F * scale;
        float gap = 1.0F * scale;
        float maxH = 11.0F * scale;
        double time = System.nanoTime() / 1.0E9D;
        int colour = withAlpha(accent, Math.round(255 * alpha));
        float left = right - 4 * (barW + gap);
        for (int i = 0; i < 4; i++) {
            float h = playing
                    ? (float) (3.0 + 5.0 * Math.abs(Math.sin(time * (2.6 + i * 1.1) + i * 1.7))) * scale
                    : 2.5F * scale;
            h = Math.max(2.0F * scale, Math.min(maxH, h));
            roundRect(ctx, left + i * (barW + gap), centerY - h / 2.0F,
                    barW, h, barW * 0.5F, colour);
        }
    }

    private float measureWidth(long ctx, String text, float fontSize) {
        float tw = textWidth(ctx, fontSize, text);
        // The text column starts at (PAD + ART_SIZE + 7) and ends 26 px before
        // the right edge, i.e. it needs text + 64 px.  The old 62 left every
        // full-width line two units short, so `fit` always appended "...".
        return clamp(tw + 68.0F, MIN_WIDTH, 400.0F);
    }

    private float textWidth(long ctx, float size, String text) {
        if (text == null || text.isEmpty()) {
            return 0.0F;
        }
        String key = size + "\u0000" + text;
        Float cached = widthCache.get(key);
        if (cached != null) {
            return cached;
        }
        useFont(ctx, size);
        float[] bounds = new float[4];
        NanoVG.nvgTextBounds(ctx, 0.0F, 0.0F, text, bounds);
        float w = bounds[2] - bounds[0];
        if (widthCache.size() > 4096) {
            widthCache.clear();
        }
        widthCache.put(key, w);
        return w;
    }

    private void text(long ctx, float size, String text, float x, float centerY, int colour) {
        if (text == null || text.isEmpty()) {
            return;
        }
        useFont(ctx, size);
        NanoVG.nvgFillColor(ctx, setColor(colour));
        float baseline = centerY + (ascender[0] + descender[0]) / 2.0F;
        NanoVG.nvgText(ctx, x, baseline, text);
    }

    private void useFont(long ctx, float size) {
        NanoVG.nvgFontFace(ctx, Fonts.SPOTIFY.getName());
        NanoVG.nvgFontSize(ctx, size);
        NanoVG.nvgTextAlign(ctx, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_BASELINE);
        NanoVG.nvgTextMetrics(ctx, ascender, descender, null);
    }

    private String fit(long ctx, float size, String text, float maxWidth) {
        if (text == null) {
            return "";
        }
        if (textWidth(ctx, size, text) <= maxWidth) {
            return text;
        }
        String trimmed = text;
        while (trimmed.length() > 1 && textWidth(ctx, size, trimmed + "...") > maxWidth) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed + "...";
    }

    private void drawShadow(long ctx, float x, float y, float width, float height,
                            float radius, float spread, int colour) {
        setColor(colour);
        innerColor.r(color.r());
        innerColor.g(color.g());
        innerColor.b(color.b());
        innerColor.a(color.a());
        setColor(0x00000000);
        NanoVG.nvgBoxGradient(ctx, x, y, width, height, radius, spread, innerColor, color, paint);
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRect(ctx, x - spread, y - spread, width + spread * 2.0F, height + spread * 2.0F);
        NanoVG.nvgFillPaint(ctx, paint);
        NanoVG.nvgFill(ctx);
    }

    private void roundRect(long ctx, float x, float y, float width, float height,
                           float radius, int colour) {
        if (width < 0.0F || height < 0.0F) {
            return;
        }
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRoundedRect(ctx, x, y, width, height, radius);
        NanoVG.nvgFillColor(ctx, setColor(colour));
        NanoVG.nvgFill(ctx);
    }

    private void roundRectStroke(long ctx, float x, float y, float width, float height,
                                 float radius, float thickness, int colour) {
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgRoundedRect(ctx, x, y, width, height, radius);
        NanoVG.nvgStrokeWidth(ctx, thickness);
        NanoVG.nvgStrokeColor(ctx, setColor(colour));
        NanoVG.nvgStroke(ctx);
    }

    private void drawCircle(long ctx, float x, float y, float radius, int colour) {
        NanoVG.nvgBeginPath(ctx);
        NanoVG.nvgCircle(ctx, x, y, radius);
        NanoVG.nvgFillColor(ctx, setColor(colour));
        NanoVG.nvgFill(ctx);
    }

    private NVGColor setColor(int colour) {
        color.r(((colour >> 16) & 0xFF) / 255.0F);
        color.g(((colour >> 8) & 0xFF) / 255.0F);
        color.b((colour & 0xFF) / 255.0F);
        color.a(((colour >>> 24) & 0xFF) / 255.0F);
        return color;
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int withAlpha(int colour, int alpha) {
        return (colour & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }
}