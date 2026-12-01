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
            new Option(TranslateText.MEDIA_ADAPT_MODE), new Option(TranslateText.MEDIA_LYRIC_MODE))));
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
    private final BooleanSetting adaptCoverSetting =
            new BooleanSetting(TranslateText.MEDIA_ADAPT_COVER, this, true);
    private final BooleanSetting adaptLyricsSetting =
            new BooleanSetting(TranslateText.MEDIA_ADAPT_LYRICS, this, true);
    private final BooleanSetting adaptProgressSetting =
            new BooleanSetting(TranslateText.MEDIA_ADAPT_PROGRESS, this, true);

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

    public BooleanSetting getAdaptCoverSetting() {
        return adaptCoverSetting;
    }

    public BooleanSetting getAdaptLyricsSetting() {
        return adaptLyricsSetting;
    }

    public BooleanSetting getAdaptProgressSetting() {
        return adaptProgressSetting;
    }

    public SpotifyMediaSession getMediaSession() {
        return media;
    }

    public boolean isIslandMode() {
        return designSetting.getOption().getTranslate().equals(TranslateText.MEDIA_ISLAND_MODE);
    }

    public boolean isAdaptMode() {
        return designSetting.getOption().getTranslate().equals(TranslateText.MEDIA_ADAPT_MODE);
    }

    public boolean isLyricMode() {
        return designSetting.getOption().getTranslate().equals(TranslateText.MEDIA_LYRIC_MODE);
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
        boolean adapt = isAdaptMode();
        boolean island = !adapt && isIslandMode();
        boolean lyric = !adapt && !island && isLyricMode();
        boolean nothingToShow = !media.hasTrack()
                || (hidePausedSetting.isToggled() && !media.playing());
        // In the HUD editor the module has to stay visible even with no media at
        // all, otherwise there is nothing to grab and no way to place it.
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
        // Only the non-lyric modes size themselves here; the lyric pill is sized
        // by applyLyricSize() inside the NanoVG pass, where its text is measured.
        float designWidth = 0.0F;
        float designHeight = 0.0F;
        AdaptLyricsClient.LyricCue cue = null;
        if (adapt) {
            open = 1.0F;
            // The Adapt panel sizes itself inside the NanoVG pass (layout() then
            // applyAdaptSize): its width comes from the measured title, which
            // needs the font context that only exists in that pass.
        } else if (lyric) {
            lyricsClient.update(media);
            cue = lyricsClient.currentCue(media.positionSeconds());
            lyricRenderer.setArtHandle(media.artHandle());
            open = lyricRenderer.updateOpen(editor, !nothingToShow || placeholder);
        } else {
            open = renderer.updateIsland(editor, island);
            designWidth = SpotifyRenderer.WIDTH;
            // The placeholder always keeps the full card height so its size does not
            // jump between "no media" (compact) and "paused" (full) in the editor.
            designHeight = placeholder
                    ? SpotifyRenderer.HEIGHT_FULL
                    : renderer.designHeight(media, autoCollapseSetting.isToggled());
            if (island) {
                designWidth = lerp(SpotifyRenderer.ISLAND_W, SpotifyRenderer.WIDTH, open);
                designHeight = lerp(SpotifyRenderer.ISLAND_H, designHeight, open);
            }
        }
        if (!lyric && !adapt) {
            setWidth(Math.round(designWidth));
            setHeight((int) Math.ceil(designHeight));

            ScaledResolution resolution = new ScaledResolution(mc);
            if (!positionCustomized) {
                super.setX(Math.round(resolution.getScaledWidth() * 0.9922F - getWidth()));
                super.setY(Math.round(resolution.getScaledHeight() * 0.0783F));
            }

            // Island growth is one-way in x (the pill's left edge stays put), so a
            // card that was placed near the right edge can hang off the screen once
            // it expands from 214 to 240 px. HUDMod.reanchor only fixes that when the
            // mod sits within ANCHOR_SNAP of the edge, so clamp here as well.
            int maxX = Math.max(0, resolution.getScaledWidth() - getWidth());
            if (getX() > maxX) {
                super.setX(maxX);
            } else if (getX() < 0) {
                super.setX(0);
            }
        }

        // A placeholder has no cover to take an accent from, so it always uses the
        // client accent instead of the media session's fallback colour.
        boolean albumAccent = colourSetting.getOption().getTranslate().equals(TranslateText.MEDIA_ALBUM);
        int accent = albumAccent && !placeholder
                ? media.accentColour()
                : Mix.getInstance().getColorManager().getCurrentColor().getColor1().getRGB();

        if (blurSetting.isToggled() && !placeholder && !adapt && !lyric) {
            renderer.captureBackdrop(getX(), getY(), getWidth(), getHeight());
        }

        NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
        if (adapt) {
            if (placeholder) {
                boolean known = media.hasTrack() && !media.title().isEmpty();
                String title = known ? media.title() : TranslateText.MEDIA_SONG_CARD.getText();
                String subtitle = known ? media.artist() : TranslateText.MEDIA_SYSTEM_EMPTY.getText();
                nvg.setupAndDraw(() -> {
                    adaptRenderer.layout(null, false, adaptCoverSetting.isToggled(),
                            adaptProgressSetting.isToggled());
                    applyAdaptSize();
                    adaptRenderer.draw(this, null, scale, accent, editor,
                            getWidth(), getHeight(), adaptCoverSetting.isToggled(),
                            adaptProgressSetting.isToggled(), title, subtitle);
                });
            } else {
                nvg.setupAndDraw(() -> {
                    adaptRenderer.layout(media, adaptLyricsSetting.isToggled(),
                            adaptCoverSetting.isToggled(), adaptProgressSetting.isToggled());
                    applyAdaptSize();
                    adaptRenderer.draw(this, media, scale, accent, editor,
                            getWidth(), getHeight(), adaptCoverSetting.isToggled(),
                            adaptProgressSetting.isToggled(), null, null);
                });
            }
        } else if (lyric) {
            final AdaptLyricsClient.LyricCue finalCue = cue;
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
            // Paused-but-hidden still has a real track: show its text dimmed rather
            // than claiming nothing is playing.
            boolean known = media.hasTrack() && !media.title().isEmpty();
            String title = known ? media.title() : TranslateText.MEDIA_SONG_CARD.getText();
            String subtitle = known ? media.artist() : TranslateText.MEDIA_SYSTEM_EMPTY.getText();
            nvg.setupAndDraw(() -> renderer.drawPlaceholder(this, scale, accent, editor,
                    getWidth(), getHeight(), open, island, title, subtitle));
        } else {
            nvg.setupAndDraw(() -> renderer.draw(this, media, scale, accent, editor,
                    getWidth(), getHeight(), open, island));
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
