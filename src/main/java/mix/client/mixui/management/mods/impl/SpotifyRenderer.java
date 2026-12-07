package mix.client.mixui.management.mods.impl;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;

import org.lwjgl.BufferUtils;
import org.lwjgl.input.Mouse;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.nanovg.NanoVG;
import org.lwjgl.nanovg.NanoVGGL2;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import mix.client.mixui.Mix;
import mix.client.mixui.management.music.systemmedia.SpotifyMediaSession;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.utils.animation.Motion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

public final class SpotifyRenderer {

    public static final float WIDTH = 240.0F;
    /** Card without the clock row (SMTC has not reported a duration yet). */
    public static final float HEIGHT_COMPACT = 56.0F;
    /**
     * Full card: title, artist and the clock/progress row.
     *
     * <p>75 rather than 73 so the 42 px cover (top inset 10) ends at 52 and the
     * clock row starts at height - 17 = 58: a 6 px gap in design units, 3.6 px
     * at 0.6 scale, instead of the 2 px (1.2 px) the taller cover used to leave.</p>
     */
    public static final float HEIGHT_FULL = 75.0F;

    private static final float ART = 42.0F;
    private static final float INSET = 10.0F;
    private static final float RADIUS = 12.0F;
    /** Cover corner: a squircle on the card, a circle on the pill (fraction of
     *  the cover's own size, so the radius stays right at any scale). */
    private static final float ART_RADIUS_CARD = 0.23F;
    private static final int PANEL_FILL = 0xD1080808;
    private static final int PANEL_FILL_OPAQUE = 0xE8080808;
    private static final float FONT_TITLE = 15.0F;
    private static final float FONT_ARTIST = 12.0F;
    private static final float FONT_TIME = 11.0F;
    /** Pill: 214 x 34 ~ 6.3:1, matching the reference island layout. */
    public static final float ISLAND_W = 214.0F;
    public static final float ISLAND_H = 34.0F;
    private static final float ISLAND_ART = 28.0F;
    /** Pill inset for the cover: (34 - 28) / 2, so top, bottom and left are equal. */
    private static final float ISLAND_PAD = 3.0F;
    /** The text column and the equalizer keep a little more room from the edge. */
    private static final float ISLAND_TEXT_PAD = 7.0F;
    private static final float ISLAND_FONT = 14.0F;
    private static final float ISLAND_ARTIST_FONT = 10.5F;
    private static final long ISLAND_HOLD_MS = 4000L;
    private static final float EQ_W = 13.0F;
    private static final float EQ_GAP = 6.0F;

    private static final ResourceLocation BLUR_LOCATION =
            new ResourceLocation("mixclient", "gui/spotify_blur");

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Motion islandMotion = new Motion(0.0F);
    private final NVGColor color = NVGColor.create();
    private final NVGColor innerColor = NVGColor.create();
    private final NVGPaint paint = NVGPaint.create();
    private final float[] ascender = new float[1];
    private final float[] descender = new float[1];
    private final float[] lineHeight = new float[1];
    private final Map<String, Float> widthCache = new HashMap<>();
    private final IntBuffer viewport = BufferUtils.createIntBuffer(4);

    private long islandFrameNanos;
    private boolean compactForced;
    private DynamicTexture blurTexture;
    private int blurImage;
    private int blurWidth;
    private int blurHeight;
    private long lastBlurAt;
    private int lastX;
    private int lastY;
    private int lastW;
    private int lastH;
    private long lastDrawAt;
    private float lastOpen;
    private String lastTitle = "";
    private long lastChangeAt;

    public void trackChange(SpotifyMediaSession media) {
        if (!media.title().equals(lastTitle)) {
            lastTitle = media.title();
            lastChangeAt = System.currentTimeMillis();
        }
    }

    public float designHeight(SpotifyMediaSession media, boolean autoCollapse) {
        boolean tall = media.durationSeconds() > 0.0D;
        boolean collapsed = autoCollapse && System.currentTimeMillis() - lastChangeAt > 6000L;
        return tall && !collapsed ? HEIGHT_FULL : HEIGHT_COMPACT;
    }

    public void forceCompactForTest() {
        compactForced = true;
        lastChangeAt = 0;
    }

    public float updateIsland(boolean editor, boolean island) {
        if (compactForced) {
            return 0.0F;
        }
        long now = System.nanoTime();
        float dt = islandFrameNanos == 0L ? 0.016F : (now - islandFrameNanos) / 1.0E9F;
        islandFrameNanos = now;

        float target = 1.0F;
        if (island) {
            long sinceChange = System.currentTimeMillis() - lastChangeAt;
            target = editor || sinceChange < ISLAND_HOLD_MS || isHovered() ? 1.0F : 0.0F;
        }
        islandMotion.target(target);
        float open = islandMotion.update(dt, 320.0F, 28.0F);
        return Math.max(0.0F, Math.min(1.0F, open));
    }

    public void captureBackdrop(float x, float y, float width, float height) {
        long now = System.currentTimeMillis();
        if (now - lastBlurAt < 50L) {
            return;
        }
        lastBlurAt = now;

        ByteBuffer buffer = null;
        int previousFramebuffer = -1;
        try {
            ScaledResolution resolution = new ScaledResolution(mc);
            int factor = resolution.getScaleFactor();
            int dx = Math.max(0, (int) (x * factor));
            int dy = Math.max(0, mc.displayHeight - (int) ((y + height) * factor));
            int dw = Math.min(mc.displayWidth - dx, Math.max(1, (int) (width * factor)));
            int dh = Math.min(mc.displayHeight - dy, Math.max(1, (int) (height * factor)));
            if (dw <= 0 || dh <= 0) {
                return;
            }

            // MixUI renders into its own FBOs, and on menu frames one of those is
            // still bound here: the raw readback was then the previous frame's UI
            // (the card blurring itself) or a stale buffer instead of the scene.
            // Bind the game's framebuffer for the read and put everything back.
            viewport.clear();
            GL11.glGetInteger(GL11.GL_VIEWPORT, viewport);
            previousFramebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
            bindSceneFramebuffer();

            buffer = MemoryUtil.memAlloc(Math.multiplyExact(Math.multiplyExact(dw, dh), 4));
            GL11.glReadPixels(dx, dy, dw, dh, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);

            int step = 6;
            int sw = Math.max(1, dw / step);
            int sh = Math.max(1, dh / step);
            int[] pixels = new int[sw * sh];
            for (int row = 0; row < sh; row++) {
                for (int column = 0; column < sw; column++) {
                    int r = 0, g = 0, b = 0, count = 0;
                    for (int sy = 0; sy < step; sy++) {
                        int py = row * step + sy;
                        if (py >= dh) {
                            break;
                        }
                        for (int sx = 0; sx < step; sx++) {
                            int px = column * step + sx;
                            if (px >= dw) {
                                break;
                            }
                            int index = ((dh - 1 - py) * dw + px) * 4;
                            r += buffer.get(index) & 0xFF;
                            g += buffer.get(index + 1) & 0xFF;
                            b += buffer.get(index + 2) & 0xFF;
                            count++;
                        }
                    }
                    if (count == 0) {
                        count = 1;
                    }
                    pixels[row * sw + column] = 0xFF000000
                            | ((r / count) << 16) | ((g / count) << 8) | (b / count);
                }
            }

            BufferedImage image = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, sw, sh, pixels, 0, sw);

            // This runs every 50 ms, so keep one texture and one NVG image while
            // the capture size is stable: allocating a fresh DynamicTexture (and
            // a fresh image handle) each time churned ~20 GL textures per second
            // and left the old textures behind. A new pair is only built when the
            // card/pill actually changes size, and the old GL texture is freed.
            if (blurTexture != null && (blurWidth != sw || blurHeight != sh)) {
                blurTexture.deleteGlTexture();
                blurTexture = null;
            }

            if (blurTexture == null) {
                blurTexture = new DynamicTexture(image);
                blurWidth = sw;
                blurHeight = sh;
                mc.getTextureManager().loadTexture(BLUR_LOCATION, blurTexture);
                if (blurImage > 0) {
                    NanoVG.nvgDeleteImage(Mix.getInstance().getNanoVGManager().getContext(), blurImage);
                    blurImage = 0;
                }
                blurImage = NanoVGGL2.nvglCreateImageFromHandle(
                        Mix.getInstance().getNanoVGManager().getContext(),
                        blurTexture.getGlTextureId(), sw, sh, NanoVGGL2.NVG_IMAGE_NODELETE);
            } else {
                int[] data = blurTexture.getTextureData();
                if (data != null && data.length == pixels.length) {
                    System.arraycopy(pixels, 0, data, 0, pixels.length);
                    blurTexture.updateDynamicTexture();
                }
            }
        } catch (Throwable ignored) {
            if (blurImage > 0) {
                NanoVG.nvgDeleteImage(Mix.getInstance().getNanoVGManager().getContext(), blurImage);
                blurImage = 0;
            }
        } finally {
            if (previousFramebuffer >= 0) {
                OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previousFramebuffer);
                // Through GlStateManager so its viewport cache stays in sync with GL.
                GlStateManager.viewport(viewport.get(0), viewport.get(1),
                        viewport.get(2), viewport.get(3));
            }
            if (buffer != null) {
                MemoryUtil.memFree(buffer);
            }
        }
    }

    public void draw(SpotifyMod mod, SpotifyMediaSession media, float scale, int accent,
                     boolean editor, float width, float height, float open, boolean island) {
        drawInternal(mod, media, mod.getX(), mod.getY(), scale, accent, editor, width, height, open, island, null, null, null);
    }

    public void draw(SpotifyMod mod, SpotifyMediaSession media, float scale, int accent,
                     boolean editor, float width, float height, float open, boolean island, String liveLyric) {
        drawInternal(mod, media, mod.getX(), mod.getY(), scale, accent, editor, width, height, open, island, null, null, liveLyric);
    }

    public void drawAt(SpotifyMod mod, SpotifyMediaSession media, float x, float y, float scale, int accent,
                       boolean editor, float width, float height, float open, boolean island, String liveLyric) {
        drawInternal(mod, media, x, y, scale, accent, editor, width, height, open, island, null, null, liveLyric);
    }

    /**
     * HUD-editor stand-in: the same panel, art slot and two text rows, but with
     * no media behind it. Drawn while the editor is open and there is nothing to
     * show, so the module can still be found, dragged and positioned.
     */
    public void drawPlaceholder(SpotifyMod mod, float scale, int accent, boolean editor,
                                float width, float height, float open, boolean island,
                                String title, String subtitle) {
        drawInternal(mod, null, mod.getX(), mod.getY(), scale, accent, editor, width, height, open, island, title, subtitle, null);
    }

    private void drawInternal(SpotifyMod mod, SpotifyMediaSession media, float x, float y, float scale, int accent,
                              boolean editor, float width, float height, float open, boolean island,
                              String placeholderTitle, String placeholderSubtitle, String liveLyric) {
        boolean placeholder = placeholderTitle != null;
        if (!placeholder) {
            trackChange(media);
        }
        lastOpen = open;
        NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
        long context = nvg.getContext();

        remember(x, y, width, height);

        float radius = island ? lerp(ISLAND_H * 0.5F * scale, RADIUS * scale, open) : RADIUS * scale;
        float pad = lerp(ISLAND_PAD, INSET, open) * scale;
        float textPad = lerp(ISLAND_TEXT_PAD, INSET, open) * scale;
        float artSize = lerp(ISLAND_ART, ART, open) * scale;

        // Keep the shadow tight: a 12 px halo at 40% black read as a blurry
        // fringe around the panel, worst on the small pill where it is a big
        // share of the card. The pill gets a faint 5 px edge, the full card a
        // slightly stronger 8 px one.
        float shadowSpread = lerp(5.0F, 8.0F, open) * scale;
        int shadowAlpha = Math.round(lerp(0x2A, 0x40, open));
        drawShadow(context, x, y, width, height, radius, shadowSpread, shadowAlpha << 24);

        // The placeholder never uses the backdrop: it is drawn in the editor, over
        // a menu, where the captured image would be stale or unrelated.
        boolean blurred = mod.isBlurEnabled() && !placeholder && blurImage > 0;
        if (blurred) {
            fillImageRect(context, x, y, width, height, radius, blurImage);
        }
        roundRect(context, x, y, width, height, radius, blurred ? PANEL_FILL : PANEL_FILL_OPAQUE);
        roundRectStroke(context, x + 0.5F, y + 0.5F, width - 1.0F, height - 1.0F,
                radius, 1.0F, 0x10FFFFFF);

        float artX = x + pad;
        // Centred when the box cannot afford the full inset (the 56 px compact
        // card, and the pill where the centred value equals its left margin);
        // otherwise the card's 10 px top inset.
        float centredArtY = (height - artSize) / 2.0F;
        float artY = y + (height - artSize < 2.0F * INSET * scale
                ? centredArtY
                : lerp(centredArtY, INSET * scale, open));
        // A circle on the pill, a squircle on the card: the radius is a share of
        // the cover itself, not a fixed pixel count, so it survives scaling.
        float artRadius = island
                ? lerp(artSize * 0.5F, artSize * ART_RADIUS_CARD, open)
                : artSize * ART_RADIUS_CARD;
        drawArt(context, artX, artY, artSize, accent, artRadius,
                placeholder ? 0 : media.artHandle());

        float textX = artX + artSize + lerp(7.0F, INSET, open) * scale;
        float textRight = x + width - textPad;
        float titleSize = lerp(ISLAND_FONT, FONT_TITLE, open) * scale;
        float artistSize = lerp(ISLAND_ARTIST_FONT, FONT_ARTIST, open) * scale;
        float titleHeight = textHeight(context, titleSize);
        float artistHeight = textHeight(context, artistSize);

        // The pill stacks both rows (title over artist) and keeps them there at
        // every size; the card keeps its own rows. Both are blended by the island
        // open amount so growing out of the pill does not jump.
        float stackedGap = 1.0F * scale;
        float stackedHeight = titleHeight + stackedGap + artistHeight;
        float stackedTitleY = y + (height - stackedHeight) / 2.0F;
        float titleY = lerp(stackedTitleY, y + 12.0F * scale, open);
        float artistY = lerp(stackedTitleY + titleHeight + stackedGap, y + 31.0F * scale, open);
        // The pill always shows the artist; the card fades it in while expanding.
        float detail = island ? 1.0F : Math.max(0.0F, Math.min(1.0F, (open - 0.35F) / 0.65F));

        float room = textRight - textX;
        float withBars = room - (EQ_W + EQ_GAP) * scale;
        boolean showEq = !placeholder && withBars >= 40.0F * scale;
        float titleMax = Math.max(4.0F * scale, showEq ? withBars : room);
        if (room > 6.0F * scale) {
            String title = fit(context, titleSize, placeholder ? placeholderTitle : media.title(),
                    titleMax);
            text(context, titleSize, title, textX, titleY,
                    placeholder ? 0xFFB9BEC6 : 0xFFDDDDDE);
        }

        boolean showIslandLyric = island && !placeholder && liveLyric != null && !liveLyric.isEmpty();
        String artistText = showIslandLyric ? liveLyric : (placeholder ? placeholderSubtitle : media.artist());
        if (detail > 0.01F) {
            String artist = fit(context, artistSize, artistText, titleMax);
            if (!artist.isEmpty()) {
                int subColor = showIslandLyric ? lerpToWhite(accent, 0.72F) : 0xFF999999;
                text(context, artistSize, artist, textX, artistY,
                        withAlpha(subColor, Math.round(255.0F * detail)));
            }
        }

        if (showEq) {
            drawEqualizer(context, textRight,
                    y + lerp((height - 11.0F * scale) / 2.0F, 12.0F * scale, open), scale, accent);
        }

        // Only in the full-height card: the compact layout (56 px) has no room
        // under the artist row, and designHeight() drops to it when the duration
        // is unknown or auto-collapse fired. Gating on the drawn height keeps the
        // clock from landing on the artist in either case.
        boolean tallCard = !placeholder && media.durationSeconds() > 0.0D
                && height >= HEIGHT_FULL * scale - 2.0F;
        if (detail > 0.01F && tallCard) {
            int clockAlpha = Math.round(128.0F * detail);
            float timeX = x + 10.0F * scale;
            float timeY = y + height - 17.0F * scale;
            float gap = 6.0F * scale;
            String elapsed = clock(media.positionSeconds());
            String total = clock(media.durationSeconds());
            float elapsedWidth = textWidth(context, FONT_TIME * scale, elapsed);
            float totalWidth = textWidth(context, FONT_TIME * scale, total);

            text(context, FONT_TIME * scale, elapsed, timeX, timeY,
                    withAlpha(0xFFFFFF, clockAlpha));
            text(context, FONT_TIME * scale, total, textRight - totalWidth, timeY,
                    withAlpha(0xFFFFFF, clockAlpha));

            float barX = timeX + elapsedWidth + gap;
            float barWidth = (textRight - totalWidth - gap) - barX;
            float barY = timeY + 3.0F * scale;
            float barHeight = 5.0F * scale;
            if (barWidth > 2.0F) {
                roundRect(context, barX, barY, barWidth, barHeight, barHeight * 0.5F,
                        withAlpha(0xFFFFFF, Math.max(1, clockAlpha / 5)));
                float filled = barWidth * Math.max(0.0F, Math.min(1.0F, media.progress()));
                if (filled > 0.5F) {
                    roundRect(context, barX, barY, filled, barHeight, barHeight * 0.5F,
                            withAlpha(lerpToWhite(accent, 0.35F), Math.round(255.0F * detail)));
                }
            }
        }

        if (editor) {
            roundRectStroke(context, x - 1.0F, y - 1.0F, width + 2.0F, height + 2.0F,
                    radius, 1.0F, withAlpha(accent, 200));
        }
    }

    /** Binds the game's own framebuffer, or the window when FBOs are disabled. */
    private void bindSceneFramebuffer() {
        if (OpenGlHelper.isFramebufferEnabled() && mc.getFramebuffer() != null) {
            mc.getFramebuffer().bindFramebuffer(true);
        } else {
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, 0);
        }
    }

    private void drawArt(long context, float x, float y, float size, int accent,
                         float radius, int image) {
        if (image > 0) {
            fillImageRect(context, x, y, size, size, radius, image);
            return;
        }
        roundRect(context, x, y, size, size, radius, withAlpha(accent, 55));
        circle(context, x + size / 2.0F, y + size / 2.0F, size * 0.16F, withAlpha(accent, 220));
    }

    private void drawEqualizer(long context, float right, float top, float scale, int accent) {
        float barWidth = 3.0F * scale;
        float radius = 1.5F * scale;
        float pitch = 5.0F * scale;
        float maxHeight = 11.0F * scale;
        float left = right - EQ_W * scale;
        double time = System.nanoTime() / 1.0E9D;
        float[] speed = { 7.1F, 9.3F, 5.7F };
        float[] offset = { 0.0F, 1.3F, 2.6F };
        int colour = withAlpha(accent, 255);

        for (int i = 0; i < 3; i++) {
            float wave = (float) ((Math.sin(speed[i] * time + offset[i]) + 1.0D) * 0.5D);
            float height = (wave * 0.7F + 0.3F) * maxHeight;
            roundRect(context, left + i * pitch, top + maxHeight - height,
                    barWidth, height, radius, colour);
        }
    }

    private void drawShadow(long context, float x, float y, float width, float height,
                            float radius, float spread, int colour) {
        setColor(colour);
        innerColor.r(color.r());
        innerColor.g(color.g());
        innerColor.b(color.b());
        innerColor.a(color.a());
        setColor(0x00000000);
        NanoVG.nvgBoxGradient(context, x, y, width, height, radius, spread, innerColor, color, paint);
        NanoVG.nvgBeginPath(context);
        NanoVG.nvgRect(context, x - spread, y - spread, width + spread * 2.0F, height + spread * 2.0F);
        NanoVG.nvgFillPaint(context, paint);
        NanoVG.nvgFill(context);
    }

    private void fillImageRect(long context, float x, float y, float width, float height,
                               float radius, int image) {
        NanoVG.nvgImagePattern(context, x, y, width, height, 0.0F, image, 1.0F, paint);
        NanoVG.nvgBeginPath(context);
        NanoVG.nvgRoundedRect(context, x, y, width, height, radius);
        NanoVG.nvgFillPaint(context, paint);
        NanoVG.nvgFill(context);
    }

    private void roundRect(long context, float x, float y, float width, float height,
                           float radius, int colour) {
        if (width < 0.0F || height < 0.0F) {
            return;
        }
        NanoVG.nvgBeginPath(context);
        NanoVG.nvgRoundedRect(context, x, y, width, height, radius);
        NanoVG.nvgFillColor(context, setColor(colour));
        NanoVG.nvgFill(context);
    }

    private void roundRectStroke(long context, float x, float y, float width, float height,
                                 float radius, float thickness, int colour) {
        NanoVG.nvgBeginPath(context);
        NanoVG.nvgRoundedRect(context, x, y, width, height, radius);
        NanoVG.nvgStrokeWidth(context, thickness);
        NanoVG.nvgStrokeColor(context, setColor(colour));
        NanoVG.nvgStroke(context);
    }

    private void circle(long context, float x, float y, float radius, int colour) {
        NanoVG.nvgBeginPath(context);
        NanoVG.nvgCircle(context, x, y, radius);
        NanoVG.nvgFillColor(context, setColor(colour));
        NanoVG.nvgFill(context);
    }

    private NVGColor setColor(int colour) {
        color.r(((colour >> 16) & 0xFF) / 255.0F);
        color.g(((colour >> 8) & 0xFF) / 255.0F);
        color.b(((colour & 0xFF)) / 255.0F);
        color.a(((colour >>> 24) & 0xFF) / 255.0F);
        return color;
    }

    private float textHeight(long context, float size) {
        useFont(context, size);
        NanoVG.nvgTextMetrics(context, ascender, descender, lineHeight);
        return ascender[0] - descender[0];
    }

    private float textWidth(long context, float size, String text) {
        if (text == null || text.isEmpty()) {
            return 0.0F;
        }
        String key = size + "\u0000" + text;
        Float cached = widthCache.get(key);
        if (cached != null) {
            return cached;
        }
        useFont(context, size);
        float[] bounds = new float[4];
        NanoVG.nvgTextBounds(context, 0.0F, 0.0F, text, bounds);
        float width = bounds[2] - bounds[0];
        if (widthCache.size() > 4096) {
            widthCache.clear();
        }
        widthCache.put(key, width);
        return width;
    }

    private void text(long context, float size, String text, float x, float top, int colour) {
        if (text == null || text.isEmpty()) {
            return;
        }
        useFont(context, size);
        NanoVG.nvgTextMetrics(context, ascender, descender, lineHeight);
        NanoVG.nvgFillColor(context, setColor(colour));
        NanoVG.nvgText(context, x, top + ascender[0], text);
    }

    private void useFont(long context, float size) {
        NanoVG.nvgFontFace(context, Fonts.SPOTIFY.getName());
        NanoVG.nvgFontSize(context, size);
        NanoVG.nvgTextAlign(context, NanoVG.NVG_ALIGN_LEFT | NanoVG.NVG_ALIGN_BASELINE);
    }

    private String fit(long context, float size, String text, float maxWidth) {
        if (text == null) {
            return "";
        }
        if (textWidth(context, size, text) <= maxWidth) {
            return text;
        }
        String trimmed = text;
        while (trimmed.length() > 1 && textWidth(context, size, trimmed + "...") > maxWidth) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed + "...";
    }

    private boolean isHovered() {
        if (mc.currentScreen == null) {
            return false;
        }
        ScaledResolution resolution = new ScaledResolution(mc);
        int factor = Math.max(1, resolution.getScaleFactor());
        float mouseX = Mouse.getX() / (float) factor;
        float mouseY = resolution.getScaledHeight() - Mouse.getY() / (float) factor - 1.0F;
        return mouseX >= lastX && mouseX <= lastX + lastW
                && mouseY >= lastY && mouseY <= lastY + lastH;
    }

    private void remember(float x, float y, float width, float height) {
        lastDrawAt = System.currentTimeMillis();
        lastX = Math.round(x);
        lastY = Math.round(y);
        lastW = Math.round(width);
        lastH = Math.round(height);
    }

    public int[] bounds() {
        return new int[] { lastX, lastY, lastW, lastH };
    }

    public boolean isVisible() {
        return System.currentTimeMillis() - lastDrawAt < 250L;
    }

    public float open() {
        return lastOpen;
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    private static String clock(double seconds) {
        if (seconds <= 0.0D) {
            return "0:00";
        }
        int total = (int) Math.floor(seconds);
        return (total / 60) + ":" + (total % 60 < 10 ? "0" : "") + (total % 60);
    }

    private static int lerpToWhite(int colour, float amount) {
        int r = (colour >> 16) & 0xFF;
        int g = (colour >> 8) & 0xFF;
        int b = colour & 0xFF;
        r = (int) (r + (255 - r) * amount);
        g = (int) (g + (255 - g) * amount);
        b = (int) (b + (255 - b) * amount);
        return (colour & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    private static int withAlpha(int colour, int alpha) {
        return (colour & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }
}
