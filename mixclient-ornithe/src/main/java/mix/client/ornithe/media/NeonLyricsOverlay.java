package mix.client.ornithe.media;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import mix.client.ornithe.ui.Spring;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

/**
 * Ported from {@code NeonLyrics} ({@code Island.java} + {@code FloatWords.java} + {@code LyricTiming.java}):
 * <ul>
 *   <li><b>Dynamic Island</b>: top-center Spring-animated pill with crisp circular live album cover
 *       (optional smooth vinyl spin), syllable-weighted active-word highlight pill (snappy Spring
 *       + horizontal scroll window so it NEVER lags or disappears on long lines), and 4-bar equalizer.</li>
 *   <li><b>Floating Screen Lyrics</b>: stylish 1-2 word lyric chunks popping around the
 *       horizon/crosshair with pop-in scale, subtle tilt rotation, upward drift, and smooth fade.</li>
 * </ul>
 */
public final class NeonLyricsOverlay {

    private static final Spring ISLAND_W = new Spring(140.0F, 240.0F, 26.0F);
    private static final Spring HL_X = new Spring(0.0F, 520.0F, 40.0F);
    private static final Spring HL_W = new Spring(24.0F, 520.0F, 40.0F);
    private static final Spring SCROLL_X = new Spring(0.0F, 140.0F, 22.0F);
    private static final SimpleDateFormat CLOCK_FMT = new SimpleDateFormat("HH:mm");
    private static long cachedClockSec = -1L;
    private static String cachedClockStr = "00:00";
    private static boolean hlInit;
    private static int lastIslandLine = -1;
    private static float lastCardX, lastCardY, lastCardW, lastCardH, lastCardScale = 1.0F;
    private static long lastCardDrawMs;

    /**
     * Handles direct mouse clicks on the Grim Music Card's Prev (<<), Play/Pause (||), and Next (>>) controls
     * when Chat or any screen is open.
     */
    public static boolean handleCardClick(int mx, int my) {
        if (System.currentTimeMillis() - lastCardDrawMs > 300L || lastCardW <= 1.0F) return false;
        float sc = Math.max(0.5F, lastCardScale);
        float lx = lastCardX + (mx - lastCardX) / sc;
        float ly = lastCardY + (my - lastCardY) / sc;
        if (lx < lastCardX || lx > lastCardX + lastCardW || ly < lastCardY || ly > lastCardY + lastCardH) {
            return false;
        }
        float ctrlY = lastCardY + lastCardH - 15.0F;
        if (Math.abs(ly - ctrlY) > 10.0F) return false;
        float midX = lastCardX + lastCardW * 0.5F;
        if (Math.abs(lx - (midX - 24.0F)) <= 10.0F) {
            MediaBridge.sendCommand("prev");
            return true;
        }
        if (Math.abs(lx - midX) <= 10.0F) {
            MediaBridge.sendCommand("toggle");
            return true;
        }
        if (Math.abs(lx - (midX + 24.0F)) <= 10.0F) {
            MediaBridge.sendCommand("next");
            return true;
        }
        return false;
    }

    /* 12 balanced screen slots around the crosshair (normalized offsets in screen % from center) */
    private static final float[][] FLOAT_SLOTS = {
            { -0.22F, -0.07F }, {  0.19F, -0.11F }, { -0.08F, -0.17F }, {  0.14F,  0.09F },
            { -0.25F,  0.07F }, {  0.09F, -0.05F }, { -0.15F,  0.12F }, {  0.24F, -0.02F },
            {  0.02F, -0.21F }, { -0.19F, -0.01F }, {  0.15F, -0.16F }, { -0.09F,  0.08F }
    };

    private static final class FloatingChunk {
        final String text;
        final float slotX;
        final float slotY;
        final float tiltDeg;
        final long spawnMs;
        long goneMs;

        FloatingChunk(String text, float slotX, float slotY, float tiltDeg, long spawnMs) {
            this.text = text;
            this.slotX = slotX;
            this.slotY = slotY;
            this.tiltDeg = tiltDeg;
            this.spawnMs = spawnMs;
        }
    }

    private static final List<FloatingChunk> FLOATING = new ArrayList<>();
    private static final Random RNG = new Random();
    private static String lastFloatTrack = "";
    private static int lastFloatLine = -1;
    private static int lastFloatChunk = -1;
    private static int lastSlot = -1;
    private static int prevSlot = -1;

    private NeonLyricsOverlay() {
    }

    /**
     * Grim-style Dynamic Island pill with optional left Clock (HH:mm), right 5-bar Signal Ping,
     * rounded-square album cover, Track Title or Synced Lyrics, and 5-bar centered waveform.
     */
    public static void drawGrimIsland(Minecraft mc, UiRenderer r, int screenW, int topY,
                                      boolean showCover, boolean showTime, boolean showPing, boolean showLyrics,
                                      boolean barsSynced, boolean editing, int offsetMs, float hudOpacity) {
        MediaBridge.TrackState ts = MediaBridge.current();
        mix.client.ornithe.ui.ToastManager.IslandActivity activity = editing
                ? null : mix.client.ornithe.ui.ToastManager.activeIslandActivity();
        boolean hasActivity = (activity != null);
        boolean hasMusic = !hasActivity && (ts != null);
        boolean playing = hasMusic && ts.playing;
        boolean brightBg = mix.client.ornithe.hud.HudUtilitySuite.isBrightBackground(mc);
        long nowNs = System.nanoTime();

        List<MediaBridge.LyricLine> lines = MediaBridge.lyrics();
        String displayText;
        String[] chunks = null;
        int activeChunkIdx = -1;
        int currentLineIdx = -1;

        if (hasActivity) {
            String msg = (activity.message != null && !activity.message.isEmpty())
                    ? (activity.title + "  \u00B7  " + activity.message) : activity.title;
            displayText = msg;
        } else if (!hasMusic) {
            if (editing) {
                displayText = "Mix Client  \u00B7  Music Preview";
            } else {
                String srv = (mc != null && mc.getCurrentServerData() != null && mc.getCurrentServerData().serverIP != null)
                        ? ("Playing on " + mc.getCurrentServerData().serverIP)
                        : ("Singleplayer  \u00B7  " + Minecraft.getDebugFPS() + " FPS");
                displayText = "Mix Client  \u00B7  " + srv;
            }
        } else if (showLyrics && !lines.isEmpty()) {
            long pos = ts.livePositionMs() + offsetMs + 140L;
            int li = findLineIndex(lines, pos);
            if (li >= 0 && li < lines.size()) {
                MediaBridge.LyricLine cur = lines.get(li);
                long end = (li + 1 < lines.size()) ? lines.get(li + 1).timeMs : (cur.timeMs + 4800L);
                if (pos <= end + 400L && !cur.text.isEmpty()) {
                    displayText = cur.text;
                    chunks = splitIntoChunks(displayText);
                    currentLineIdx = li;
                    float lineProg = Math.max(0.0F, Math.min(0.999F, (pos - cur.timeMs) / (float) Math.max(300L, end - cur.timeMs)));
                    activeChunkIdx = pickWeightedChunkIndex(chunks, lineProg);
                } else {
                    displayText = ts.title;
                }
            } else {
                displayText = ts.title;
            }
        } else {
            displayText = ts.title;
        }

        int leftPad = (hasActivity || showCover) ? 19 : 8;
        int rightPad = hasActivity ? 14 : 20;
        int maxVisibleTextW = hasActivity
                ? Math.max(84, Math.min(144, screenW - 140))
                : Math.max(72, Math.min(92, screenW - 150));
        int fullTextW = measureSmallText(mc, r, displayText, false);
        int visibleTextW = Math.min(maxVisibleTextW, fullTextW);
        float maxPillW = hasActivity ? 178.0F : 130.0F;
        float targetW = Math.max(88.0F, Math.min(maxPillW, leftPad + visibleTextW + rightPad));
        float pillW = ISLAND_W.target(targetW).update();
        float pillH = 15.5F;
        float x = (screenW - pillW) * 0.5F;
        float y = topY;

        /* Flanking Left: Live Clock HH:mm (cached per second, zero per-frame Date allocation) */
        int statusCol = brightBg ? 0xEB10131A : 0xF2F5F8FF;
        if (showTime) {
            long sec = System.currentTimeMillis() / 1000L;
            if (sec != cachedClockSec) {
                cachedClockSec = sec;
                cachedClockStr = CLOCK_FMT.format(new Date(sec * 1000L));
            }
            int cw = r.smallWidth(cachedClockStr);
            r.smallText(cachedClockStr, x - 7.0F - cw, y + (pillH - r.smallHeight()) * 0.5F + 0.5F, statusCol, !brightBg);
        }

        /* Flanking Right: Compact 5-Bar iOS Signal Ping Icon */
        if (showPing) {
            int pingMs = getLivePingMs(mc);
            int filledBars = pingToBars(pingMs);
            float sigX = x + pillW + 7.0F;
            float sigBaseY = y + pillH * 0.5F + 3.6F;
            int activeCol = statusCol;
            int dimCol = brightBg ? 0x4410131A : 0x44FFFFFF;
            for (int b = 0; b < 5; b++) {
                float bh = 2.2F + b * 1.25F;
                r.roundedRect(sigX + b * 2.3F, sigBaseY - bh, 1.55F, bh, 0.75F, b < filledBars ? activeCol : dimCol);
            }
        }

        /* Sleek rounded Dynamic Island pill (flat dark translucent, zero blur, zero shadow) */
        int bgAlpha = Math.max(0x48, Math.min(0xC0, Math.round(0x8C * Math.max(0.30F, hudOpacity))));
        int pillTint = (bgAlpha << 24);
        r.roundedRect(x, y, pillW, pillH, pillH * 0.5F, pillTint);

        /* Left: Grim Dynamic Island Activity Icon OR 10.5x10.5 Rounded-Square Cover Thumbnail */
        if (hasActivity) {
            float covSz = 10.5F;
            float cx = x + 3.0F;
            float cy = y + (pillH - covSz) * 0.5F;
            r.roundedRect(cx, cy, covSz, covSz, covSz * 0.5F, UiTheme.withAlpha(activity.color, 0x3A));
            r.icon(activity.icon, cx + 1.8F, cy + 1.8F, 6.9F, activity.color);
        } else if (showCover) {
            float covSz = 10.5F;
            float cx = x + 3.0F;
            float cy = y + (pillH - covSz) * 0.5F;
            if (!hasMusic) {
                r.roundedRect(cx, cy, covSz, covSz, 2.6F, 0xDD171B24);
                r.brandMark(cx + 1.8F, cy + 1.8F, 6.9F, 0xFFFFFFFF);
            } else if (!MediaBridge.drawCover(cx, cy, covSz)) {
                r.roundedRect(cx, cy, covSz, covSz, 2.6F, 0xCC1B202C);
                r.icon("spark", cx + 1.8F, cy + 1.8F, 6.9F, UiTheme.accent());
            }
        }

        /* Center: Track Title or Synced Lyrics in crisp TrueType Vietnamese font */
        float clipX = x + leftPad - 1.5F;
        float clipW = Math.max(20.0F, pillW - leftPad - rightPad + 2.0F);
        float textY = y + (pillH - r.smallHeight()) * 0.5F + 0.5F;

        r.pushScissor(clipX, y + 1.0F, clipW, pillH - 2.0F);

        if (chunks != null && activeChunkIdx >= 0) {
            boolean forceUnicode = needsFallbackFont(displayText);
            int prefixW = 0;
            for (int i = 0; i < activeChunkIdx; i++) {
                prefixW += measureSmallText(mc, r, chunks[i] + " ", forceUnicode);
            }
            int activeW = measureSmallText(mc, r, chunks[activeChunkIdx], forceUnicode);

            float maxScroll = Math.max(0.0F, fullTextW - (clipW - 6.0F));
            float desiredScroll = 0.0F;
            if (maxScroll > 1.0F) {
                desiredScroll = Math.max(0.0F, Math.min(maxScroll, prefixW + activeW * 0.5F - clipW * 0.5F));
            }
            if (currentLineIdx != lastIslandLine) {
                lastIslandLine = currentLineIdx;
                SCROLL_X.snap(desiredScroll);
                hlInit = false;
            }
            float curScroll = SCROLL_X.target(desiredScroll).update();
            float textX = x + leftPad - curScroll;

            float targetRelX = prefixW - 2.5F;
            float targetHlW = activeW + 5.0F;
            if (!hlInit) {
                HL_X.snap(targetRelX);
                HL_W.snap(targetHlW);
                hlInit = true;
            }
            float curHlX = textX + HL_X.target(targetRelX).update();
            float curHlW = HL_W.target(targetHlW).update();

            r.roundedHGradient(curHlX, y + 2.8F, curHlW, pillH - 5.6F, 4.0F,
                    UiTheme.withAlpha(UiTheme.accent(), 0x7A),
                    UiTheme.withAlpha(UiTheme.accentSecondary(), 0x5C));

            float drawX = textX;
            for (int i = 0; i < chunks.length; i++) {
                String part = chunks[i];
                int col = (i == activeChunkIdx) ? 0xFFFFFFFF : (i < activeChunkIdx ? 0xFFD5DCE8 : 0x999AA4B8);
                drawSmallText(mc, r, part, drawX, textY, col, false, forceUnicode);
                drawX += measureSmallText(mc, r, part + " ", forceUnicode);
            }
        } else {
            hlInit = false;
            lastIslandLine = -1;
            drawSmallText(mc, r, displayText, x + leftPad, textY, 0xFFF4F6FA, false, false);
        }

        r.popScissor();

        /* Right: Live Activity remaining indicator OR Grim 5-Bar Centered Audio Waveform */
        if (hasActivity) {
            float rem = Math.max(0.05F, 1.0F - activity.progress);
            float dotSz = 5.0F;
            float dx = x + pillW - 9.5F;
            float dy = y + (pillH - dotSz) * 0.5F;
            r.roundedRect(dx, dy, dotSz, dotSz, dotSz * 0.5F, UiTheme.withAlpha(activity.color, Math.round(0x45 + 0xB0 * rem)));
        } else {
            int waveCol = playing
                    ? (barsSynced ? MediaBridge.coverAccentRgb() : UiTheme.blend(0xFFE0C8A8, UiTheme.accent(), 0.35F))
                    : 0x6694A3B8;
            drawWaveform5(r, x + pillW - 15.5F, y + pillH * 0.5F, playing, nowNs, waveCol, 0.78F);
        }
    }

    /**
     * Grim 1:1 Now Playing Card (156x68 compact charcoal card with 26x26 rounded album art,
     * crisp TrueType Vietnamese Title + Artist/Lyric with smooth right-edge fade, 5-bar waveform,
     * 3.2px rounded progress bar, and bold 13px << || >> controls).
     */
    public static void drawGrimCard(Minecraft mc, UiRenderer r, int x, int y, int w, int h,
                                    boolean showCover, boolean showProgress, boolean showLyrics,
                                    boolean barsSynced, boolean selected, boolean hovered, boolean editing,
                                    int offsetMs, float hudOpacity) {
        MediaBridge.TrackState ts = MediaBridge.current();
        if (ts == null && !editing) return;

        boolean playing = ts == null || ts.playing;
        long nowNs = System.nanoTime();
        /* Minimal flat dark translucent square box (zero blur, zero shadow, max FPS) */
        int bgAlpha = Math.max(0x48, Math.min(0xC0, Math.round(0x8C * Math.max(0.30F, hudOpacity))));
        lastCardX = x;
        lastCardY = y;
        lastCardW = w;
        lastCardH = h;
        lastCardScale = mix.client.ornithe.MixLite.get().effectiveWidgetScale(mix.client.ornithe.MixLite.Module.MEDIA_PLAYER_HUD);
        lastCardDrawMs = System.currentTimeMillis();
        int cardTint = (bgAlpha << 24);
        boolean showBg = mix.client.ornithe.MixLite.get().hudBackground()
                && mix.client.ornithe.MixLite.get().hudStyle() != 1;
        if (showBg) {
            r.rect(x, y, w, h, cardTint);
        }
        if (selected || hovered) {
            r.outline(x, y, w, h, selected ? UiTheme.accent() : 0x55FFFFFF);
        }

        /* Top Row: 26x26 Rounded-Square Album Art (no harsh border) + TrueType Title/Artist + 5-Bar Waveform */
        int textLeft = x + 8;
        if (showCover) {
            float covSz = 26.0F;
            float cx = x + 8.0F;
            float cy = y + 7.0F;
            if (ts == null || !MediaBridge.drawCover(cx, cy, covSz)) {
                r.roundedRect(cx, cy, covSz, covSz, 5.0F, 0xCC181C26);
                r.icon("spark", cx + 6.5F, cy + 6.5F, 13.0F, UiTheme.accent());
            }
            textLeft = x + 40;
        }

        String title = ts != null ? ts.title : "Midnight City";
        String subLine = ts != null ? (ts.artist.isEmpty() ? "Playing" : ts.artist) : "M83";
        if (ts != null && showLyrics) {
            List<MediaBridge.LyricLine> lines = MediaBridge.lyrics();
            if (!lines.isEmpty()) {
                long pos = ts.livePositionMs() + offsetMs + 140L;
                int li = findLineIndex(lines, pos);
                if (li >= 0 && li < lines.size() && !lines.get(li).text.isEmpty()) {
                    subLine = lines.get(li).text;
                }
            }
        }

        int maxTextW = Math.max(36, (x + w - 24) - textLeft);
        r.pushScissor(textLeft, y + 5.0F, maxTextW, 28.0F);
        drawText(mc, r, title, textLeft, y + 9.5F, 0xFFF5F7FB, false);
        drawSmallText(mc, r, subLine, textLeft, y + 20.5F, 0xFF8E96A8, false, false);
        r.popScissor();

        /* Top-Right: Crisp 5-Bar Centered Waveform (Grim MusicPlayer Bars Color Mode: Synced / Static) */
        int cardWaveCol = playing
                ? (barsSynced ? MediaBridge.coverAccentRgb() : 0xFFEAEFF8)
                : 0x669BA3B4;
        drawWaveform5(r, x + w - 19.5F, y + 16.5F, playing, nowNs, cardWaveCol, 0.80F);

        /* Middle Row: Elapsed + 3.2px Rounded Progress Track + Remaining Time (exact Grim 1:1) */
        if (showProgress) {
            long pos = ts != null ? Math.max(0L, ts.livePositionMs()) : 200_000L;
            long dur = ts != null ? Math.max(0L, ts.durationMs) : 293_000L;
            float ratio = dur > 0L ? Math.max(0.0F, Math.min(1.0F, pos / (float) dur)) : 0.0F;
            long rem = dur > pos ? (dur - pos) : 0L;

            String leftTime = formatClock(pos);
            String rightTime = dur > 0L ? formatClock(rem) : "0:00";
            int lw = r.smallWidth(leftTime);
            int rw = r.smallWidth(rightTime);
            float rowY = y + 37.5F;

            r.smallText(leftTime, x + 8.5F, rowY, 0xFF8A92A4, false);
            r.smallText(rightTime, x + w - 8.5F - rw, rowY, 0xFF8A92A4, false);

            float barX = x + 12.5F + lw;
            float barW = Math.max(20.0F, (x + w - 12.5F - rw) - barX);
            float barY = rowY + 2.4F;
            r.roundedRect(barX, barY, barW, 3.2F, 1.6F, 0x5C545D6E);
            if (ratio > 0.005F) {
                r.roundedRect(barX, barY, Math.max(4.0F, barW * ratio), 3.2F, 1.6F, 0xFFD4D9E2);
            }
        }

        /* Bottom Row: Bold Grim 1:1 MSDF Icons (13px <<, 13.5px ||/>, 13px >>, 9px repeat) */
        float ctrlY = y + h - 13.5F;
        float midX = x + w * 0.5F;
        boolean useMsdfIcons = UiTheme.inGameShaders() && mix.client.ornithe.ui.GrimMsdfFont.drawGrimIcon(59912, midX - 33.5F, ctrlY - 6.5F, 13.0F, 0xFFF5F7FB, lastCardScale);
        if (!useMsdfIcons) {
            drawPrevIcon(midX - 27.0F, ctrlY, 0xFFF5F7FB);
        }
        if (playing) {
            if (!useMsdfIcons || !mix.client.ornithe.ui.GrimMsdfFont.drawGrimIcon(59966, midX - 6.75F, ctrlY - 6.75F, 13.5F, 0xFFFFFFFF, lastCardScale)) {
                r.roundedRect(midX - 4.5F, ctrlY - 5.5F, 3.2F, 11.0F, 1.1F, 0xFFFFFFFF);
                r.roundedRect(midX + 1.3F, ctrlY - 5.5F, 3.2F, 11.0F, 1.1F, 0xFFFFFFFF);
            }
        } else {
            if (!useMsdfIcons || !mix.client.ornithe.ui.GrimMsdfFont.drawGrimIcon(59972, midX - 6.75F, ctrlY - 6.75F, 13.5F, 0xFFFFFFFF, lastCardScale)) {
                drawPlayIcon(midX, ctrlY, 0xFFFFFFFF);
            }
        }
        if (!useMsdfIcons || !mix.client.ornithe.ui.GrimMsdfFont.drawGrimIcon(59942, midX + 20.5F, ctrlY - 6.5F, 13.0F, 0xFFF5F7FB, lastCardScale)) {
            drawNextIcon(midX + 27.0F, ctrlY, 0xFFF5F7FB);
        }
        if (!useMsdfIcons || !mix.client.ornithe.ui.GrimMsdfFont.drawGrimIcon(59979, x + w - 20.5F, ctrlY - 4.5F, 9.0F, 0x889BA3B4, lastCardScale)) {
            r.icon("refresh", x + w - 20.5F, ctrlY - 4.0F, 8.5F, 0x809BA3B4);
        }
    }

    private static void drawWaveform5(UiRenderer r, float x, float midY, boolean playing, long nowNs, int col, float scale) {
        double t = nowNs / 1.0E9D;
        float[] weights = { 0.48F, 0.95F, 0.72F, 0.42F, 0.30F };
        for (int b = 0; b < 5; b++) {
            float barH = (playing
                    ? (1.8F + (6.2F * weights[b]) * (float) (0.35D + 0.65D * Math.sin(t * (7.0D + b * 1.65D) + b * 1.3D)))
                    : (1.6F + weights[b] * 1.1F)) * scale;
            r.roundedRect(x + b * (2.6F * scale), midY - barH * 0.5F, 1.4F * scale, barH, 0.7F * scale, col);
        }
    }

    private static void drawPrevIcon(float cx, float cy, int argb) {
        drawTriangle(cx - 4.8F, cy, cx + 0.4F, cy + 3.8F, cx + 0.4F, cy - 3.8F, argb);
        drawTriangle(cx + 0.2F, cy, cx + 5.4F, cy + 3.8F, cx + 5.4F, cy - 3.8F, argb);
    }

    private static void drawNextIcon(float cx, float cy, int argb) {
        drawTriangle(cx - 5.4F, cy - 3.8F, cx - 5.4F, cy + 3.8F, cx - 0.2F, cy, argb);
        drawTriangle(cx - 0.4F, cy - 3.8F, cx - 0.4F, cy + 3.8F, cx + 4.8F, cy, argb);
    }

    private static void drawPlayIcon(float cx, float cy, int argb) {
        drawTriangle(cx - 3.6F, cy - 5.0F, cx - 3.6F, cy + 5.0F, cx + 4.6F, cy, argb);
    }

    private static void drawTriangle(float x1, float y1, float x2, float y2, float x3, float y3, int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255.0F;
        float red = ((argb >>> 16) & 0xFF) / 255.0F;
        float g = ((argb >>> 8) & 0xFF) / 255.0F;
        float b = (argb & 0xFF) / 255.0F;
        GlStateManager.disableCull();
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(red, g, b, a);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION);
        wr.pos(x1, y1, 0.0D).endVertex();
        wr.pos(x2, y2, 0.0D).endVertex();
        wr.pos(x3, y3, 0.0D).endVertex();
        tess.draw();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();
        GlStateManager.enableCull();
    }

    private static int getLivePingMs(Minecraft mc) {
        if (mc == null || mc.thePlayer == null || mc.getNetHandler() == null) return 0;
        if (mc.isSingleplayer()) return 0;
        NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        return info != null ? Math.max(0, info.getResponseTime()) : 0;
    }

    private static int pingToBars(int ms) {
        if (ms <= 55) return 5;
        if (ms <= 105) return 4;
        if (ms <= 165) return 3;
        if (ms <= 240) return 2;
        return 1;
    }

    private static String formatClock(long ms) {
        if (ms < 0L) ms = 0L;
        long sec = ms / 1000L;
        return (sec / 60L) + ":" + String.format(Locale.ROOT, "%02d", sec % 60L);
    }

    /**
     * ShowTheLyrics 2.2.2 1:1 On-Screen Lyrics Renderer:
     * supports all 11 built-in presets, 3 layout modes (Lines / Words / Scatter),
     * 5 HUD spots (Bottom / Top / Center / Left / Right + Alternate Sides),
     * 5 appear animations (Fade / Pop / Rise / Wave / Typewriter),
     * 5 idle motions (None / Float / Pulse / Sway / Wave),
     * 4 color modes (Solid / Gradient / Rainbow Flow / Album Cover),
     * Soft/Strong glow halo, 4-way dark outline, drop shadow, uppercase, and twinkling sparkles.
     */
    private static int lastStlLine = -1;
    private static long lastStlLineSpawnMs = 0L;

    public static void drawShowTheLyricsScreen(Minecraft mc, UiRenderer r, int screenW, int screenH,
                                               int offsetMs, float userScale,
                                               int spot, int layoutMode, int appearAnim, int idleAnim,
                                               int colorMode, int primaryRgb, int secondaryRgb,
                                               int glowMode, boolean uppercase, boolean dropShadow,
                                               boolean outline, boolean sparkle, boolean alternateSides) {
        if (mc == null || mc.thePlayer == null || mc.currentScreen != null) return;
        if (layoutMode == 2) {
            drawFloatingWordsStyled(mc, r, screenW, screenH, offsetMs, userScale,
                    colorMode, primaryRgb, secondaryRgb, glowMode, uppercase, dropShadow, outline, sparkle);
            return;
        }

        MediaBridge.TrackState ts = MediaBridge.current();
        List<MediaBridge.LyricLine> lines = MediaBridge.lyrics();
        if (ts == null || !ts.playing || lines.isEmpty()) return;

        long now = System.currentTimeMillis();
        long pos = ts.livePositionMs() + offsetMs + 140L;
        int li = findLineIndex(lines, pos);
        if (li < 0 || li >= lines.size()) return;
        MediaBridge.LyricLine cur = lines.get(li);
        long end = (li + 1 < lines.size()) ? lines.get(li + 1).timeMs : (cur.timeMs + 4800L);
        if (pos > end + 450L || cur.text == null || cur.text.trim().isEmpty()) return;

        if (li != lastStlLine) {
            lastStlLine = li;
            lastStlLineSpawnMs = now;
        }
        float lineAge = Math.max(0.0F, (now - lastStlLineSpawnMs) / 1000.0F);
        float lineProg = Math.max(0.0F, Math.min(0.999F, (pos - cur.timeMs) / (float) Math.max(300L, end - cur.timeMs)));
        float timeSec = now / 1000.0F;

        String rawText = cur.text.trim();
        if (layoutMode == 1) {
            String[] chunks = splitIntoChunks(rawText);
            int ci = pickWeightedChunkIndex(chunks, lineProg);
            rawText = chunks[Math.max(0, Math.min(chunks.length - 1, ci))];
        }
        String text = uppercase ? rawText.toUpperCase(Locale.ROOT) : rawText;

        /* Appear animation */
        float alpha = 1.0F;
        float animScale = 1.0F;
        float animY = 0.0F;
        float animTilt = 0.0F;
        if (appearAnim == 0) { // Fade
            alpha = smoothstep(0.0F, 0.28F, lineAge);
        } else if (appearAnim == 1) { // Pop
            float p = smoothstep(0.0F, 0.24F, lineAge);
            alpha = p;
            animScale = 0.78F + 0.22F * p + (float) Math.sin(p * Math.PI) * 0.10F;
        } else if (appearAnim == 2) { // Rise
            float p = smoothstep(0.0F, 0.30F, lineAge);
            alpha = p;
            animY = (1.0F - p) * 12.0F;
        } else if (appearAnim == 3) { // Wave
            float p = smoothstep(0.0F, 0.28F, lineAge);
            alpha = p;
            animY = (float) Math.sin(timeSec * 5.0F) * 2.5F;
        } else if (appearAnim == 4) { // Typewriter
            int chars = Math.max(1, Math.min(text.length(), Math.round(text.length() * Math.min(1.0F, lineAge * 3.8F))));
            text = text.substring(0, chars);
        }

        /* Idle motion */
        if (idleAnim == 1) { // Float
            animY += (float) Math.sin(timeSec * 2.4F) * 3.0F;
        } else if (idleAnim == 2) { // Pulse
            animScale *= 1.0F + (float) Math.sin(timeSec * 4.5F) * 0.045F;
        } else if (idleAnim == 3) { // Sway
            animTilt = (float) Math.sin(timeSec * 2.0F) * 2.2F;
        } else if (idleAnim == 4) { // Wave
            animY += (float) Math.sin(timeSec * 4.2F) * 2.8F;
            animTilt = (float) Math.cos(timeSec * 2.6F) * 1.4F;
        }

        /* Spot + Alternate Sides */
        float bx, by;
        int effSpot = spot;
        if (alternateSides && (spot == 3 || spot == 4 || spot == 0 || spot == 1)) {
            effSpot = (li % 2 == 0) ? 3 : 4;
        }
        switch (effSpot) {
            case 1: bx = screenW * 0.5F; by = 46.0F; break;                  // Top
            case 2: bx = screenW * 0.5F; by = screenH * 0.5F + 26.0F; break; // Center
            case 3: bx = screenW * 0.22F; by = screenH * 0.56F; break;       // Left
            case 4: bx = screenW * 0.78F; by = screenH * 0.56F; break;       // Right
            default: bx = screenW * 0.5F; by = screenH - 54.0F; break;       // Bottom
        }

        int rgb = resolveLyricsRgb(colorMode, primaryRgb, secondaryRgb, timeSec, lineProg);
        drawStyledLyricString(mc, r, text, bx, by + animY, userScale * animScale, animTilt,
                rgb, alpha, glowMode, dropShadow, outline, sparkle, timeSec);
    }

    private static int resolveLyricsRgb(int colorMode, int primaryRgb, int secondaryRgb, float timeSec, float prog) {
        if (colorMode == 1) { // Gradient
            float t = 0.5F + 0.5F * (float) Math.sin(timeSec * 2.2F + prog * 3.14F);
            return UiTheme.blend(0xFF000000 | primaryRgb, 0xFF000000 | secondaryRgb, t) & 0x00FFFFFF;
        }
        if (colorMode == 2) { // Rainbow Flow
            float hue = (timeSec * 0.22F + prog * 0.35F) % 1.0F;
            return java.awt.Color.HSBtoRGB(hue, 0.58F, 0.98F) & 0x00FFFFFF;
        }
        if (colorMode == 3) { // Album Cover
            return MediaBridge.coverAccentRgb() & 0x00FFFFFF;
        }
        return primaryRgb & 0x00FFFFFF;
    }

    private static void drawStyledLyricString(Minecraft mc, UiRenderer r, String text,
                                              float cx, float cy, float scale, float tiltDeg,
                                              int rgb, float alpha, int glowMode, boolean dropShadow,
                                              boolean outline, boolean sparkle, float timeSec) {
        int a255 = Math.max(6, Math.min(255, Math.round(alpha * 255.0F)));
        int col = (a255 << 24) | (rgb & 0x00FFFFFF);
        int tw = measureText(mc, r, text);
        float tx = -tw * 0.5F;
        float ty = -4.5F;

        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, cy, 0.0F);
        if (Math.abs(tiltDeg) > 0.05F) GlStateManager.rotate(tiltDeg, 0.0F, 0.0F, 1.0F);
        GlStateManager.scale(scale, scale, 1.0F);

        if (glowMode > 0) {
            int ga = Math.round(a255 * (glowMode == 2 ? 0.34F : 0.18F));
            int glowCol = (ga << 24) | (rgb & 0x00FFFFFF);
            float spread = glowMode == 2 ? 1.5F : 0.95F;
            drawText(mc, r, text, tx - spread, ty, glowCol, false);
            drawText(mc, r, text, tx + spread, ty, glowCol, false);
            drawText(mc, r, text, tx, ty - spread, glowCol, false);
            drawText(mc, r, text, tx, ty + spread, glowCol, false);
        }

        if (outline) {
            int oa = Math.round(a255 * 0.88F);
            int outCol = (oa << 24) | 0x00101014;
            drawText(mc, r, text, tx - 0.85F, ty, outCol, false);
            drawText(mc, r, text, tx + 0.85F, ty, outCol, false);
            drawText(mc, r, text, tx, ty - 0.85F, outCol, false);
            drawText(mc, r, text, tx, ty + 0.85F, outCol, false);
        }

        drawText(mc, r, text, tx, ty, col, dropShadow);

        if (sparkle && a255 > 40) {
            for (int i = 0; i < 4; i++) {
                float phase = (timeSec * 2.8F + i * 1.57F);
                float glint = Math.max(0.0F, (float) Math.sin(phase));
                if (glint < 0.25F) continue;
                float sx = tx + (tw * (0.12F + i * 0.25F)) + (float) Math.cos(timeSec + i) * 3.0F;
                float sy = ty - 2.0F + ((i % 2 == 0) ? -2.5F : 10.5F);
                int sa = Math.round(a255 * glint * 0.85F);
                int scol = (sa << 24) | 0x00FFFFFF;
                float sz = 1.2F + glint * 1.8F;
                r.rect(sx - sz, sy - 0.4F, sz * 2.0F, 0.8F, scol);
                r.rect(sx - 0.4F, sy - sz, 0.8F, sz * 2.0F, scol);
            }
        }
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void drawFloatingWordsStyled(Minecraft mc, UiRenderer r, int screenW, int screenH,
                                                int offsetMs, float userScale,
                                                int colorMode, int primaryRgb, int secondaryRgb,
                                                int glowMode, boolean uppercase, boolean dropShadow,
                                                boolean outline, boolean sparkle) {
        long now = System.currentTimeMillis();
        MediaBridge.TrackState ts = MediaBridge.current();
        List<MediaBridge.LyricLine> lines = MediaBridge.lyrics();
        boolean live = (ts != null && ts.playing && !lines.isEmpty());
        if (live) {
            long pos = ts.livePositionMs() + offsetMs + 140L;
            int li = findLineIndex(lines, pos);
            if (li >= 0 && li < lines.size()) {
                MediaBridge.LyricLine cur = lines.get(li);
                long end = (li + 1 < lines.size()) ? lines.get(li + 1).timeMs : (cur.timeMs + 4800L);
                if (pos <= end + 300L && !cur.text.trim().isEmpty()) {
                    String[] chunks = splitIntoChunks(cur.text);
                    float prog = Math.max(0.0F, Math.min(0.999F, (pos - cur.timeMs) / (float) Math.max(300L, end - cur.timeMs)));
                    int ci = pickWeightedChunkIndex(chunks, prog);
                    if (li != lastFloatLine || ci != lastFloatChunk) {
                        for (FloatingChunk w : FLOATING) {
                            if (w.goneMs == 0L) w.goneMs = now;
                        }
                        int slot = pickSlot();
                        float tilt = (RNG.nextFloat() * 10.0F) - 5.0F;
                        String txt = uppercase ? chunks[ci].toUpperCase(Locale.ROOT) : chunks[ci];
                        FLOATING.add(new FloatingChunk(txt, FLOAT_SLOTS[slot][0], FLOAT_SLOTS[slot][1], tilt, now));
                        if (FLOATING.size() > 6) FLOATING.remove(0);
                        lastFloatLine = li;
                        lastFloatChunk = ci;
                    }
                }
            }
        }
        if (!live) {
            for (FloatingChunk w : FLOATING) {
                if (w.goneMs == 0L) w.goneMs = now;
            }
        }
        float fadeMs = 2000.0F;
        FLOATING.removeIf(w -> w.goneMs != 0L && (now - w.goneMs) > fadeMs);

        float cx = screenW * 0.5F;
        float cy = screenH * 0.5F;
        float timeSec = now / 1000.0F;
        for (FloatingChunk w : FLOATING) {
            float age = Math.max(0.0F, (now - w.spawnMs) / 1000.0F);
            float pop = smoothstep(0.0F, 0.22F, age);
            boolean active = (w.goneMs == 0L);
            float fade = active ? 1.0F : Math.max(0.0F, 1.0F - (now - w.goneMs) / fadeMs);
            float alpha = pop * fade * (active ? 0.96F : 0.48F);
            if (alpha <= 0.03F) continue;
            float scale = userScale * (active ? (0.85F + 0.42F * pop) : (0.76F + 0.14F * fade));
            float px = cx + w.slotX * screenW;
            float py = cy + w.slotY * screenH - age * 7.0F;
            int rgb = active ? resolveLyricsRgb(colorMode, primaryRgb, secondaryRgb, timeSec, age * 0.2F) : 0xB8C2D4;
            drawStyledLyricString(mc, r, w.text, px, py, scale, w.tiltDeg,
                    rgb, alpha, active ? glowMode : 0, dropShadow, outline, active && sparkle, timeSec);
        }
    }

    /** Draws NeonLyrics-style floating word chunks popping around the screen in-game. */
    public static void drawFloatingWords(Minecraft mc, UiRenderer r, int screenW, int screenH,
                                         int offsetMs, float userScale) {
        if (mc == null || mc.thePlayer == null || mc.currentScreen != null) return;
        MediaBridge.TrackState ts = MediaBridge.current();
        List<MediaBridge.LyricLine> lines = MediaBridge.lyrics();
        long now = System.currentTimeMillis();

        boolean live = false;
        if (ts != null && ts.playing && !lines.isEmpty()) {
            String key = ts.key();
            if (!key.equals(lastFloatTrack)) {
                lastFloatTrack = key;
                FLOATING.clear();
                lastFloatLine = -1;
                lastFloatChunk = -1;
            }
            long pos = ts.livePositionMs() + offsetMs + 150L;
            int li = findLineIndex(lines, pos);
            if (li >= 0 && li < lines.size()) {
                MediaBridge.LyricLine cur = lines.get(li);
                long end = (li + 1 < lines.size()) ? lines.get(li + 1).timeMs : (cur.timeMs + 4800L);
                if (pos <= end + 450L && !cur.text.isEmpty()) {
                    live = true;
                    String[] chunks = splitIntoChunks(cur.text);
                    float prog = Math.max(0.0F, Math.min(0.999F, (pos - cur.timeMs) / (float) Math.max(300L, end - cur.timeMs)));
                    int ci = pickWeightedChunkIndex(chunks, prog);
                    if (li != lastFloatLine || ci != lastFloatChunk) {
                        for (FloatingChunk w : FLOATING) {
                            if (w.goneMs == 0L) w.goneMs = now;
                        }
                        int slot = pickSlot();
                        float tilt = (RNG.nextFloat() * 10.0F) - 5.0F;
                        String upper = chunks[ci].toUpperCase(Locale.ROOT);
                        FLOATING.add(new FloatingChunk(upper, FLOAT_SLOTS[slot][0], FLOAT_SLOTS[slot][1], tilt, now));
                        if (FLOATING.size() > 6) FLOATING.remove(0);
                        lastFloatLine = li;
                        lastFloatChunk = ci;
                    }
                }
            }
        }

        if (!live) {
            for (FloatingChunk w : FLOATING) {
                if (w.goneMs == 0L) w.goneMs = now;
            }
        }

        float fadeMs = 2000.0F;
        Iterator<FloatingChunk> it = FLOATING.iterator();
        while (it.hasNext()) {
            FloatingChunk w = it.next();
            if (w.goneMs != 0L && (now - w.goneMs) > fadeMs) {
                it.remove();
            }
        }

        float cx = screenW * 0.5F;
        float cy = screenH * 0.5F;
        for (FloatingChunk w : FLOATING) {
            float age = Math.max(0.0F, (now - w.spawnMs) / 1000.0F);
            float pop = smoothstep(0.0F, 0.22F, age);
            boolean active = (w.goneMs == 0L);
            float fade = active ? 1.0F : Math.max(0.0F, 1.0F - (now - w.goneMs) / fadeMs);
            float alpha = pop * fade * (active ? 0.96F : 0.48F);
            if (alpha <= 0.03F) continue;

            float scale = userScale * (active ? (0.85F + 0.42F * pop) : (0.76F + 0.14F * fade));
            float driftY = -age * 7.0F;
            float px = cx + w.slotX * screenW;
            float py = cy + w.slotY * screenH + driftY;

            int a255 = Math.max(8, Math.min(255, Math.round(alpha * 255.0F)));
            int col = active ? ((a255 << 24) | 0x00FFFFFF) : ((a255 << 24) | 0x00B8C2D4);

            GlStateManager.pushMatrix();
            GlStateManager.translate(px, py, 0.0F);
            GlStateManager.rotate(w.tiltDeg, 0.0F, 0.0F, 1.0F);
            GlStateManager.scale(scale, scale, 1.0F);
            int tw = measureText(mc, r, w.text);
            drawText(mc, r, w.text, -tw * 0.5F, -4.0F, col, true);
            GlStateManager.popMatrix();
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** Syllable/character-weighted chunk picker matching NeonLyrics LyricTiming cadence. */
    private static int pickWeightedChunkIndex(String[] chunks, float lineProg) {
        if (chunks.length <= 1) return 0;
        float total = 0.0F;
        float[] weights = new float[chunks.length];
        for (int i = 0; i < chunks.length; i++) {
            String c = chunks[i];
            float w = Math.max(1.5F, c.length() * 0.65F);
            char last = c.charAt(c.length() - 1);
            if (last == ',' || last == '.' || last == '!' || last == '?' || last == ')') {
                w += 1.8F;
            }
            weights[i] = w;
            total += w;
        }
        float target = lineProg * total;
        float acc = 0.0F;
        for (int i = 0; i < chunks.length; i++) {
            acc += weights[i];
            if (target <= acc) return i;
        }
        return chunks.length - 1;
    }

    private static int pickSlot() {
        int slot = RNG.nextInt(FLOAT_SLOTS.length);
        for (int tries = 0; tries < 8 && (slot == lastSlot || slot == prevSlot); tries++) {
            slot = RNG.nextInt(FLOAT_SLOTS.length);
        }
        prevSlot = lastSlot;
        lastSlot = slot;
        return slot;
    }

    private static int findLineIndex(List<MediaBridge.LyricLine> lines, long pos) {
        int idx = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).timeMs <= pos) idx = i;
            else break;
        }
        return idx;
    }

    /** Groups words into punchy 1-2 word chunks (exact NeonLyrics cadence). */
    private static String[] splitIntoChunks(String text) {
        String[] words = text.trim().split("\\s+");
        if (words.length <= 2) return new String[] { text.trim() };
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < words.length) {
            if (i + 1 < words.length && (words[i].length() + words[i + 1].length() <= 13)) {
                out.add(words[i] + " " + words[i + 1]);
                i += 2;
            } else {
                out.add(words[i]);
                i++;
            }
        }
        return out.toArray(new String[0]);
    }

    private static boolean needsFallbackFont(String s) {
        return !mix.client.ornithe.ui.GlFontRenderer.supportsText(s);
    }

    private static int measureText(Minecraft mc, UiRenderer r, String s) {
        return measureText(mc, r, s, false);
    }

    private static int measureText(Minecraft mc, UiRenderer r, String s, boolean forceUnicode) {
        if (s == null || s.isEmpty()) return 0;
        if ((forceUnicode || needsFallbackFont(s)) && mc != null && mc.fontRendererObj != null) {
            return mc.fontRendererObj.getStringWidth(s);
        }
        return r.textWidth(s);
    }

    private static int measureSmallText(Minecraft mc, UiRenderer r, String s, boolean forceUnicode) {
        if (s == null || s.isEmpty()) return 0;
        if ((forceUnicode || needsFallbackFont(s)) && mc != null && mc.fontRendererObj != null) {
            return mc.fontRendererObj.getStringWidth(s);
        }
        return r.smallWidth(s);
    }

    private static String trimText(Minecraft mc, UiRenderer r, String s, int maxW) {
        if (s == null) return "";
        if (measureText(mc, r, s) <= maxW) return s;
        int end = s.length();
        while (end > 1 && measureText(mc, r, s.substring(0, end) + "..") > maxW) end--;
        return s.substring(0, Math.max(1, end)) + "..";
    }

    private static String trimSmallText(Minecraft mc, UiRenderer r, String s, int maxW) {
        if (s == null) return "";
        if (measureSmallText(mc, r, s, false) <= maxW) return s;
        int end = s.length();
        while (end > 1 && measureSmallText(mc, r, s.substring(0, end) + "..", false) > maxW) end--;
        return s.substring(0, Math.max(1, end)) + "..";
    }

    private static void drawText(Minecraft mc, UiRenderer r, String s, float x, float y, int color, boolean shadow) {
        drawText(mc, r, s, x, y, color, shadow, false);
    }

    private static void drawText(Minecraft mc, UiRenderer r, String s, float x, float y, int color, boolean shadow, boolean forceUnicode) {
        if (s == null || s.isEmpty()) return;
        if ((forceUnicode || needsFallbackFont(s)) && mc != null && mc.fontRendererObj != null) {
            mc.fontRendererObj.drawString(s, x, y, color, shadow);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        } else {
            r.text(s, x, y, color, shadow);
        }
    }

    private static void drawSmallText(Minecraft mc, UiRenderer r, String s, float x, float y, int color, boolean shadow, boolean forceUnicode) {
        if (s == null || s.isEmpty()) return;
        if ((forceUnicode || needsFallbackFont(s)) && mc != null && mc.fontRendererObj != null) {
            mc.fontRendererObj.drawString(s, x, y, color, shadow);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        } else {
            r.smallText(s, x, y, color, shadow);
        }
    }

    private static float smoothstep(float a, float b, float x) {
        float t = Math.max(0.0F, Math.min(1.0F, (x - a) / (b - a)));
        return t * t * (3.0F - 2.0F * t);
    }
}
