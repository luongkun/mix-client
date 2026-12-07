package mix.client.mixui.management.mods.impl;

import java.util.ArrayList;
import java.util.Arrays;

import mix.client.mixui.Mix;
import mix.client.mixui.management.event.EventTarget;
import mix.client.mixui.management.event.impl.EventRender2D;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.HUDMod;
import mix.client.mixui.management.mods.settings.impl.BooleanSetting;
import mix.client.mixui.management.mods.settings.impl.ComboSetting;
import mix.client.mixui.management.mods.settings.impl.NumberSetting;
import mix.client.mixui.management.mods.settings.impl.combo.Option;
import mix.client.mixui.management.music.systemmedia.AdaptLyricsClient;
import mix.client.mixui.management.music.systemmedia.SpotifyMediaSession;
import mix.client.mixui.management.nanovg.NanoVGManager;
import net.minecraft.client.gui.ScaledResolution;

public class SpotifyMod extends HUDMod {

    private final ComboSetting designSetting = new ComboSetting(TranslateText.DESIGN, this,
            TranslateText.MEDIA_CARD_MODE, new ArrayList<Option>(Arrays.asList(
            new Option(TranslateText.MEDIA_CARD_MODE), new Option(TranslateText.MEDIA_ISLAND_MODE),
            new Option(TranslateText.MEDIA_BOTH_MODE))));
    private final BooleanSetting autoCollapseSetting =
            new BooleanSetting(TranslateText.MEDIA_AUTO_COLLAPSE, this, false);
    /**
     * Size table: 0.4 – 1.6 in 0.05 steps, with 0.6 as the default so the card
     * sits at reading size without the user having to shrink it first.
     */
    private final NumberSetting scaleSetting =
            new NumberSetting(TranslateText.SCALE, this, 0.6D, 0.4D, 1.6D, false);
    private final ComboSetting colourSetting = new ComboSetting(TranslateText.MEDIA_COLOUR, this,
            TranslateText.MEDIA_ALBUM, new ArrayList<Option>(Arrays.asList(
            new Option(TranslateText.MEDIA_ALBUM), new Option(TranslateText.MEDIA_ACCENT))));
    private final BooleanSetting blurSetting =
            new BooleanSetting(TranslateText.MEDIA_BLUR_BACKGROUND, this, true);
    private final BooleanSetting hidePausedSetting =
            new BooleanSetting(TranslateText.MEDIA_HIDE_WHEN_PAUSED, this, true);
    private final BooleanSetting islandTimeSetting =
            new BooleanSetting(TranslateText.MEDIA_ISLAND_TIME, this, true);
    private final BooleanSetting islandPingSetting =
            new BooleanSetting(TranslateText.MEDIA_ISLAND_PING, this, true);

    private final SpotifyMediaSession media = new SpotifyMediaSession();
    private final SpotifyRenderer renderer = new SpotifyRenderer();
    /**
     * One LRCLIB worker per Spotify module.  Adapt and Island Lyrics share it, so
     * switching between the two modes reuses the lyrics already fetched instead
     * of running a second download thread for the same track.
     */
    private final AdaptLyricsClient lyricsClient = new AdaptLyricsClient();
    private final SpotifyAdaptRenderer adaptRenderer = new SpotifyAdaptRenderer(lyricsClient);
    private final SpotifyIslandLyricsRenderer lyricRenderer = new SpotifyIslandLyricsRenderer();
    private boolean positionCustomized;
    private boolean anchorCaptured;
    private boolean migratingScale;

    public SpotifyMod() {
        super(TranslateText.MEDIA_SONG_CARD, TranslateText.MEDIA_SONG_CARD_DESCRIPTION);

        ScaledResolution resolution = new ScaledResolution(mc);
        int width = Math.round(SpotifyRenderer.WIDTH);
        int height = Math.round(SpotifyRenderer.HEIGHT_COMPACT);
        super.setX(Math.round(resolution.getScaledWidth() * 0.9922F - width));
        super.setY(Math.round(resolution.getScaledHeight() * 0.0783F));
        setWidth(width);
        setHeight(height);
        setScale(quantizeScale(0.6F));
        positionCustomized = false;
        setToggled(true);
    }

    public ComboSetting getDesignSetting() {
        return designSetting;
    }

    public NumberSetting getScaleSetting() {
        return scaleSetting;
    }

    public SpotifyRenderer getRenderer() {
        return renderer;
    }

    public SpotifyAdaptRenderer getAdaptRenderer() {
        return adaptRenderer;
    }

    public SpotifyIslandLyricsRenderer getLyricRenderer() {
        return lyricRenderer;
    }

    public boolean isIslandTimeEnabled() {
        return islandTimeSetting.isToggled();
    }

    public boolean isIslandPingEnabled() {
        return islandPingSetting.isToggled();
    }

    /** Kept for UiCapture compatibility; not registered as separate settings. */
    public BooleanSetting getAdaptCoverSetting() {
        return islandTimeSetting;
    }

    public BooleanSetting getAdaptLyricsSetting() {
        return islandTimeSetting;
    }

    public BooleanSetting getAdaptProgressSetting() {
        return islandPingSetting;
    }

    public SpotifyMediaSession getMediaSession() {
        return media;
    }

    public boolean isIslandMode() {
        return designSetting.getOption().getTranslate().equals(TranslateText.MEDIA_ISLAND_MODE);
    }

    public boolean isBothMode() {
        return designSetting.getOption().getTranslate().equals(TranslateText.MEDIA_BOTH_MODE);
    }

    public boolean isAdaptMode() {
        return false;
    }

    public boolean isLyricMode() {
        return isIslandMode();
    }

    public boolean isBlurEnabled() {
        return blurSetting.isToggled();
    }

    @Override
    public void setX(int x) {
        super.setX(x);
        positionCustomized = true;
    }

    @Override
    public void setY(int y) {
        super.setY(y);
        positionCustomized = true;
    }

    @Override
    public void setScale(float scale) {
        float value = quantizeScale(scale);
        super.setScale(value);
        migratingScale = true;
        if (scaleSetting != null) {
            scaleSetting.setValue(value);
        }
    }

    @EventTarget
    public void onRender2D(EventRender2D event) {
        if (mc.theWorld == null || mc.thePlayer == null) {
            return;
        }
        if (mc.currentScreen != null && !isEditing()) {
            return;
        }

        media.update();
        boolean editor = isEditing();
        boolean both = isBothMode();
        boolean island = !both && isIslandMode();
        boolean nothingToShow = !media.hasTrack()
                || (hidePausedSetting.isToggled() && !media.playing());
        boolean placeholder = editor && nothingToShow;
        if (nothingToShow && !placeholder) {
            return;
        }

        if (migratingScale) {
            if (scaleSetting.getValueFloat() == 1.0F && getScale() != 1.0F) {
                scaleSetting.setValue(getScale());
            }
            migratingScale = false;
        }

        float configuredScale = quantizeScale(scaleSetting.getValueFloat());
        if (Math.abs(getScale() - configuredScale) > 0.0001F) {
            super.setScale(configuredScale);
            scaleSetting.setValue(configuredScale);
        }

        float scale = getScale();
        float open;
        float islandOpen = 1.0F;
        float designWidth = 0.0F;
        float designHeight = 0.0F;
        AdaptLyricsClient.LyricCue cue = null;

        if (island) {
            lyricsClient.update(media);
            cue = lyricsClient.currentCue(media.positionSeconds());
            lyricRenderer.setArtHandle(media.artHandle());
            open = lyricRenderer.updateOpen(editor, !nothingToShow || placeholder);
        } else {
            if (both && !placeholder) {
                lyricsClient.update(media);
                cue = lyricsClient.currentCue(media.positionSeconds());
                lyricRenderer.setArtHandle(media.artHandle());
                islandOpen = lyricRenderer.updateOpen(false, true);
            }
            open = 1.0F;
            designWidth = SpotifyRenderer.WIDTH;
            designHeight = placeholder
                    ? SpotifyRenderer.HEIGHT_FULL
                    : renderer.designHeight(media, autoCollapseSetting.isToggled());

            setWidth(Math.round(designWidth));
            setHeight((int) Math.ceil(designHeight));

            ScaledResolution resolution = new ScaledResolution(mc);
            if (!positionCustomized) {
                super.setX(Math.round(resolution.getScaledWidth() * 0.9922F - getWidth()));
                super.setY(Math.round(resolution.getScaledHeight() * 0.0783F));
            }
            int maxX = Math.max(0, resolution.getScaledWidth() - getWidth());
            if (getX() > maxX) {
                super.setX(maxX);
            } else if (getX() < 0) {
                super.setX(0);
            }
        }

        boolean albumAccent = colourSetting.getOption().getTranslate().equals(TranslateText.MEDIA_ALBUM);
        int accent = albumAccent && !placeholder
                ? media.accentColour()
                : Mix.getInstance().getColorManager().getCurrentColor().getColor1().getRGB();

        if (blurSetting.isToggled() && !placeholder && !island) {
            renderer.captureBackdrop(getX(), getY(), getWidth(), getHeight());
        }

        NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
        final AdaptLyricsClient.LyricCue finalCue = cue;
        final float finalIslandOpen = islandOpen;
        if (island) {
            if (placeholder) {
                boolean known = media.hasTrack() && !media.title().isEmpty();
                String title = known ? media.title() : TranslateText.MEDIA_SONG_CARD.getText();
                nvg.setupAndDraw(() -> {
                    lyricRenderer.prepare(null, null);
                    applyLyricSize();
                    lyricRenderer.drawPlaceholder(this, scale, accent, editor,
                            getWidth(), getHeight(), open, title);
                });
            } else {
                nvg.setupAndDraw(() -> {
                    lyricRenderer.prepare(media, finalCue);
                    applyLyricSize();
                    lyricRenderer.draw(this, media, scale, accent, editor,
                            getWidth(), getHeight(), open);
                });
            }
        } else if (placeholder) {
            boolean known = media.hasTrack() && !media.title().isEmpty();
            String title = known ? media.title() : TranslateText.MEDIA_SONG_CARD.getText();
            String subtitle = known ? media.artist() : TranslateText.MEDIA_SYSTEM_EMPTY.getText();
            nvg.setupAndDraw(() -> renderer.drawPlaceholder(this, scale, accent, editor,
                    getWidth(), getHeight(), 1.0F, false, title, subtitle));
        } else if (both) {
            ScaledResolution res = new ScaledResolution(mc);
            nvg.setupAndDraw(() -> {
                renderer.draw(this, media, scale, accent, editor,
                        getWidth(), getHeight(), 1.0F, false, null);
                lyricRenderer.prepare(media, finalCue);
                float islandW = lyricRenderer.designWidth() * scale;
                float islandH = lyricRenderer.designHeight() * scale;
                float islandX = (res.getScaledWidth() - islandW) * 0.5F;
                float islandY = 6.0F;
                lyricRenderer.drawAt(this, islandX, islandY, scale, accent, false,
                        islandW, islandH, finalIslandOpen, isIslandTimeEnabled(), isIslandPingEnabled());
            });
        } else {
            nvg.setupAndDraw(() -> renderer.draw(this, media, scale, accent, editor,
                    getWidth(), getHeight(), 1.0F, false, null));
        }
        if (!anchorCaptured) {
            captureAnchor();
            anchorCaptured = true;
        }
    }

    /**
     * Applies the lyric pill's freshly measured width in the same frame it is
     * drawn.  {@link SpotifyIslandLyricsRenderer#prepare} updates the width
     * spring, but it has to run inside the NanoVG pass for text measurement, so
     * sizing it from the pre-draw block always used the previous line's width
     * and clipped the first frame after a lyric change.
     */
    private void applyLyricSize() {
        applyMeasuredSize(lyricRenderer.designWidth(), lyricRenderer.designHeight());
    }

    /** Adapt sizes itself from the measured title, inside the NanoVG pass. */
    private void applyAdaptSize() {
        applyMeasuredSize(adaptRenderer.designWidth(), adaptRenderer.designHeight());
    }

    private void applyMeasuredSize(float designWidth, float designHeight) {
        setWidth(Math.round(designWidth));
        setHeight((int) Math.ceil(designHeight));

        ScaledResolution resolution = new ScaledResolution(mc);
        // The lyric branch is the only place that sizes this pill, so it also owns
        // the default right-edge placement that the other modes do before drawing.
        if (!positionCustomized) {
            super.setX(Math.round(resolution.getScaledWidth() * 0.9922F - getWidth()));
            super.setY(Math.round(resolution.getScaledHeight() * 0.0783F));
        }

        // Growing in x is one-way (the pill's left edge stays put), so a pill that
        // sits near the right edge has to be pulled back with its new width.
        int maxX = Math.max(0, resolution.getScaledWidth() - getWidth());
        if (getX() > maxX) {
            super.setX(maxX);
        } else if (getX() < 0) {
            super.setX(0);
        }
    }

    private static float quantizeScale(float scale) {
        return Math.max(0.4F, Math.min(1.6F, Math.round(scale * 20.0F) / 20.0F));
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }
}
