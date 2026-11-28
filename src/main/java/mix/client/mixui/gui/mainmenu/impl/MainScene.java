package mix.client.mixui.gui.mainmenu.impl;

import java.awt.Color;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.GuiEditHUD;
import mix.client.mixui.gui.GuiFixConnecting;
import mix.client.mixui.gui.mainmenu.GuiMixMainMenu;
import mix.client.mixui.gui.mainmenu.MainMenuScene;
import mix.client.mixui.gui.mainmenu.impl.WardrobeScene;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.music.Music;
import mix.client.mixui.management.music.MusicManager;
import mix.client.mixui.management.music.systemmedia.SystemMediaBridge;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import mix.client.mixui.management.nanovg.font.Icon;
import mix.client.mixui.management.profile.mainmenu.LastServerStore;
import mix.client.mixui.utils.animation.simple.SimpleAnimation;
import mix.client.mixui.utils.mouse.MouseUtils;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.storage.SaveFormatComparator;

/**
 * Lock-screen style main menu.
 *
 * <p>Redrawn to the 18:49 mockup: a much larger clock, narrower floating cards,
 * a ring-shaped play button on the continue card, bare transport glyphs on the
 * music card and a four icon dock (settings / edit HUD / wardrobe / quit).</p>
 *
 * Layout is computed from the top of each element. NanoVGManager.drawText and
 * drawCenteredText treat y as the TOP of a box that is `size` tall (they add
 * size/2 internally and align MIDDLE), so every child is placed by adding the
 * previous element's full height — never a baseline estimate.
 */
public class MainScene extends MainMenuScene {

    /*
     * Geometry is measured off the mockup and converted to NanoVG units with the
     * menu's effective scale (~1.65x at 1600x900): the cards are wide but short,
     * the type is roughly two thirds of what the hub uses, and the dock is a thin
     * pill with bare glyphs instead of icon tiles.
     */
    private static final float CLOCK_SIZE = 58F;
    private static final float CLOCK_TO_BUTTONS = 12F;
    private static final float BUTTON_WIDTH = 104F;
    private static final float BUTTON_HEIGHT = 20F;
    private static final float BUTTON_GAP = 9F;
    private static final float SECTION_GAP = 8F;
    private static final float CONTINUE_WIDTH = 210F;
    private static final float CONTINUE_HEIGHT = 34F;
    private static final float MUSIC_WIDTH = 220F;
    private static final float MUSIC_HEIGHT = 88F;

    private static final float CONTINUE_PAD = 7F;
    private static final float CONTINUE_ART = 19F;

    private static final float MUSIC_PAD = 9F;
    private static final float MUSIC_ART = 28F;
    private static final float MUSIC_BAR_Y = 52F;
    private static final float MUSIC_BAR_HEIGHT = 2.5F;
    private static final float MUSIC_CONTROL_Y = 66F;
    private static final float MUSIC_CONTROL_SIZE = 12F;
    private static final float MUSIC_CONTROL_SPREAD = 20F;

    private static final float DOCK_SIZE = 13F;
    private static final float DOCK_GAP = 9F;
    private static final float DOCK_PADDING = 9F;
    private static final float DOCK_HEIGHT = 22F;
    /* settings · edit HUD · wardrobe · quit */
    private static final String[] DOCK_ICONS = {Icon.SETTINGS, Icon.PENCIL, Icon.USER, Icon.X};

    private static final Color CLOCK_COLOR = new Color(232, 234, 240);
    private static Color cardFill() {
        return ModMenuTheme.applyAlpha(ModMenuTheme.surfaceContainer(), 232);
    }
    private static final Color AMBER = new Color(238, 196, 108);
    private static final Color AMBER_DEEP = new Color(168, 118, 42);
    private static final Color GLASS_EDGE = new Color(255, 255, 255, 26);
    private static final Color TRACK_FILL = new Color(255, 255, 255, 230);
    private static final Color CLOSE_HOVER = new Color(214, 78, 88, 200);

    private final SimpleAnimation continueHover = new SimpleAnimation();
    private final SimpleAnimation continuePlayHover = new SimpleAnimation();
    private final SimpleAnimation musicPreviousHover = new SimpleAnimation();
    private final SimpleAnimation musicPlayHover = new SimpleAnimation();
    private final SimpleAnimation musicNextHover = new SimpleAnimation();
    private final SimpleAnimation[] dockHover = {
            new SimpleAnimation(), new SimpleAnimation(), new SimpleAnimation(), new SimpleAnimation()
    };

    private List<SaveFormatComparator> saves;
    private LastServerStore.Data lastServer;
    private long savesReadAt;

    public MainScene(GuiMixMainMenu parent) {
        super(parent);
    }

    @Override
    public void initGui() {
        readEntries();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (System.currentTimeMillis() - savesReadAt > 30000L) {
            readEntries();
        }
        NanoVGManager nvg = Mix.getInstance().getNanoVGManager();
        nvg.setupAndDraw(() -> {
            ScaledResolution sr = new ScaledResolution(mc);
            drawNanoVG(nvg, mouseX, mouseY, sr);
        });
    }

    private void drawNanoVG(NanoVGManager nvg, int mouseX, int mouseY, ScaledResolution sr) {
        Layout layout = layout(sr);
        float centerX = sr.getScaledWidth() / 2F;

        nvg.drawCenteredText(new SimpleDateFormat("HH:mm").format(new Date()), centerX,
                layout.clockTop, CLOCK_COLOR, CLOCK_SIZE, Fonts.VIET_MEDIUM);

        float leftX = centerX - BUTTON_WIDTH - BUTTON_GAP / 2F;
        float rightX = centerX + BUTTON_GAP / 2F;
        drawModeButton(nvg, mouseX, mouseY, leftX, layout.buttonsY, Icon.USER, TranslateText.SINGLEPLAYER.getText());
        drawModeButton(nvg, mouseX, mouseY, rightX, layout.buttonsY, Icon.USERS, TranslateText.MULTIPLAYER.getText());

        if (layout.showContinue) {
            drawContinueCard(nvg, mouseX, mouseY, centerX, layout.continueY);
        }
        if (layout.showMusic) {
            drawMusicCard(nvg, mouseX, mouseY, centerX, layout.musicY, layout.music);
        }
        drawDock(nvg, mouseX, mouseY, sr);
    }

    private void drawModeButton(NanoVGManager nvg, int mouseX, int mouseY, float x, float y,
                                String icon, String label) {
        boolean hovered = MouseUtils.isInside(mouseX, mouseY, x, y, BUTTON_WIDTH, BUTTON_HEIGHT);
        float radius = BUTTON_HEIGHT / 2F;
        nvg.drawRoundedRect(x, y, BUTTON_WIDTH, BUTTON_HEIGHT, radius,
                hovered ? ModMenuTheme.surfaceContainerHigh() : cardFill());
        nvg.drawOutlineRoundedRect(x, y, BUTTON_WIDTH, BUTTON_HEIGHT, radius, 1F, GLASS_EDGE);

        float labelWidth = nvg.getTextWidth(label, 8F, Fonts.VIET_MEDIUM);
        float contentWidth = 9F + 5F + labelWidth;
        float startX = x + (BUTTON_WIDTH - contentWidth) / 2F;
        nvg.drawCenteredText(icon, startX + 4.5F, y + (BUTTON_HEIGHT - 9F) / 2F,
                hovered ? Color.WHITE : ModMenuTheme.onSurfaceVariant(), 9F, Fonts.ICON);
        nvg.drawText(label, startX + 9F + 5F, y + (BUTTON_HEIGHT - 8F) / 2F,
                hovered ? Color.WHITE : ModMenuTheme.onSurface(), 8F, Fonts.VIET_MEDIUM);
    }

    private void drawContinueCard(NanoVGManager nvg, int mouseX, int mouseY, float centerX, float y) {
        float x = centerX - CONTINUE_WIDTH / 2F;
        String name = lastServer != null ? lastServer.name : newestSave().getDisplayName();
        long played = lastServer != null ? lastServer.lastPlayed : newestSave().getLastTimePlayed();
        boolean hovered = MouseUtils.isInside(mouseX, mouseY, x, y, CONTINUE_WIDTH, CONTINUE_HEIGHT);
        continueHover.setAnimation(hovered ? 1F : 0F, 14);

        nvg.drawRoundedRect(x, y, CONTINUE_WIDTH, CONTINUE_HEIGHT, 10F,
                hovered ? ModMenuTheme.surfaceContainerHigh() : cardFill());
        nvg.drawOutlineRoundedRect(x, y, CONTINUE_WIDTH, CONTINUE_HEIGHT, 10F, 1F, GLASS_EDGE);

        /* The mockup's monogram is a faint tile with amber letters, not a filled
           amber block: it stays quiet next to the clock. */
        float artY = y + (CONTINUE_HEIGHT - CONTINUE_ART) / 2F;
        nvg.drawRoundedRect(x + CONTINUE_PAD, artY, CONTINUE_ART, CONTINUE_ART, 6F,
                new Color(255, 255, 255, 16));
        nvg.drawOutlineRoundedRect(x + CONTINUE_PAD, artY, CONTINUE_ART, CONTINUE_ART, 6F, 1F,
                new Color(255, 255, 255, 22));
        String initial = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase();
        nvg.drawCenteredText(initial, x + CONTINUE_PAD + CONTINUE_ART / 2F, artY + (CONTINUE_ART - 9F) / 2F,
                AMBER, 9F, Fonts.VIET_DEMIBOLD);

        float textX = x + CONTINUE_PAD + CONTINUE_ART + 8F;
        String meta = TranslateText.MENU_CONTINUE.getText() + "  ·  " + relativeLabel(played);
        nvg.drawText(meta, textX, y + 6F, ModMenuTheme.onSurfaceVariant(), 6F, Fonts.VIET_REGULAR);
        String shown = nvg.getLimitText(name, 8.5F, Fonts.VIET_MEDIUM, CONTINUE_WIDTH - 70F);
        nvg.drawText(shown, textX, y + 15F, ModMenuTheme.onSurface(), 8.5F, Fonts.VIET_MEDIUM);

        /* ring play button: outlined disc, no filled tile (mockup) */
        float playSize = 20F;
        float playX = x + CONTINUE_WIDTH - CONTINUE_PAD - playSize;
        float playY = y + (CONTINUE_HEIGHT - playSize) / 2F;
        boolean playHover = MouseUtils.isInside(mouseX, mouseY, playX, playY, playSize, playSize);
        continuePlayHover.setAnimation(playHover ? 1F : 0F, 14);
        nvg.drawRoundedRect(playX, playY, playSize, playSize, playSize / 2F,
                playHover ? ModMenuTheme.surfaceContainerHighest() : new Color(255, 255, 255, 10));
        nvg.drawOutlineRoundedRect(playX, playY, playSize, playSize, playSize / 2F, 1F,
                playHover ? Color.WHITE : GLASS_EDGE);
        nvg.drawCenteredText(Icon.PLAY, playX + playSize / 2F, playY + (playSize - 8F) / 2F,
                playHover ? Color.WHITE : ModMenuTheme.onSurface(), 8F, Fonts.ICON);
    }

    private void drawMusicCard(NanoVGManager nvg, int mouseX, int mouseY, float centerX, float y, MusicView music) {
        float x = centerX - MUSIC_WIDTH / 2F;
        nvg.drawRoundedRect(x, y, MUSIC_WIDTH, MUSIC_HEIGHT, 12F, cardFill());
        nvg.drawOutlineRoundedRect(x, y, MUSIC_WIDTH, MUSIC_HEIGHT, 12F, 1F, GLASS_EDGE);

        float artX = x + MUSIC_PAD;
        float artY = y + MUSIC_PAD;
        if (music.cover != null && music.cover.isFile()) {
            nvg.drawRoundedImage(music.cover, artX, artY, MUSIC_ART, MUSIC_ART, 9F);
        } else {
            nvg.drawRoundedImage(new ResourceLocation("mixclient/music.png"), artX, artY, MUSIC_ART, MUSIC_ART, 9F);
        }

        float textX = artX + MUSIC_ART + 9F;
        float textRight = x + MUSIC_WIDTH - MUSIC_PAD;
        nvg.drawText(nvg.getLimitText(music.title, 8.5F, Fonts.VIET_MEDIUM, textRight - textX),
                textX, y + 11F, ModMenuTheme.onSurface(), 8.5F, Fonts.VIET_MEDIUM);
        nvg.drawText(nvg.getLimitText(music.artist, 7F, Fonts.VIET_REGULAR, textRight - textX),
                textX, y + 21F, ModMenuTheme.onSurfaceVariant(), 7F, Fonts.VIET_REGULAR);

        float barX = x + MUSIC_PAD;
        float barY = y + MUSIC_BAR_Y;
        float barWidth = MUSIC_WIDTH - MUSIC_PAD * 2F;
        nvg.drawRoundedRect(barX, barY, barWidth, MUSIC_BAR_HEIGHT, MUSIC_BAR_HEIGHT / 2F,
                new Color(255, 255, 255, 46));
        float fraction = music.duration > 0D ? Math.max(0F, Math.min(1F, (float) (music.position / music.duration))) : 0F;
        if (fraction > 0F) {
            float filled = Math.max(4F, barWidth * fraction);
            nvg.drawRoundedRect(barX, barY, filled, MUSIC_BAR_HEIGHT, MUSIC_BAR_HEIGHT / 2F, TRACK_FILL);
            nvg.drawRoundedRect(barX + filled - 4F, barY - 1.5F, 4F, MUSIC_BAR_HEIGHT + 3F,
                    (MUSIC_BAR_HEIGHT + 3F) / 2F, TRACK_FILL);
        }
        nvg.drawText(formatClock(music.position), barX, barY + 5F,
                ModMenuTheme.onSurfaceVariant(), 6F, Fonts.VIET_REGULAR);
        String end = formatClock(music.duration);
        nvg.drawText(end, barX + barWidth - nvg.getTextWidth(end, 6F, Fonts.VIET_REGULAR), barY + 5F,
                ModMenuTheme.onSurfaceVariant(), 6F, Fonts.VIET_REGULAR);

        float controlY = y + MUSIC_CONTROL_Y;
        float center = x + MUSIC_WIDTH / 2F;
        drawMusicButton(nvg, mouseX, mouseY, center - MUSIC_CONTROL_SPREAD - MUSIC_CONTROL_SIZE / 2F,
                controlY, Icon.BACK, musicPreviousHover);
        drawMusicButton(nvg, mouseX, mouseY, center - MUSIC_CONTROL_SIZE / 2F,
                controlY, music.playing ? Icon.PAUSE : Icon.PLAY, musicPlayHover);
        drawMusicButton(nvg, mouseX, mouseY, center + MUSIC_CONTROL_SPREAD - MUSIC_CONTROL_SIZE / 2F,
                controlY, Icon.FORWARD, musicNextHover);
    }

    /**
     * Bare glyphs, no filled tiles: the mockup's transport row is three icons on
     * the card surface that only brighten on hover.
     */
    private void drawMusicButton(NanoVGManager nvg, int mouseX, int mouseY, float x, float y,
                                 String icon, SimpleAnimation hover) {
        boolean hovered = MouseUtils.isInside(mouseX, mouseY, x, y, MUSIC_CONTROL_SIZE, MUSIC_CONTROL_SIZE);
        hover.setAnimation(hovered ? 1F : 0F, 14);
        nvg.drawRoundedRect(x, y, MUSIC_CONTROL_SIZE, MUSIC_CONTROL_SIZE, MUSIC_CONTROL_SIZE / 2F,
                hovered ? new Color(255, 255, 255, 18) : new Color(0, 0, 0, 0));
        nvg.drawCenteredText(icon, x + MUSIC_CONTROL_SIZE / 2F, y + (MUSIC_CONTROL_SIZE - 9F) / 2F,
                hovered ? Color.WHITE : ModMenuTheme.onSurfaceVariant(), 9F, Fonts.ICON);
    }

    private void drawDock(NanoVGManager nvg, int mouseX, int mouseY, ScaledResolution sr) {
        String[] icons = DOCK_ICONS;
        float width = dockWidth(icons.length);
        float x = sr.getScaledWidth() / 2F - width / 2F;
        float y = dockTop(sr);
        nvg.drawRoundedRect(x, y, width, DOCK_HEIGHT, DOCK_HEIGHT / 2F, cardFill());
        nvg.drawOutlineRoundedRect(x, y, width, DOCK_HEIGHT, DOCK_HEIGHT / 2F, 1F, GLASS_EDGE);

        float iconY = y + (DOCK_HEIGHT - DOCK_SIZE) / 2F;
        float iconX = x + DOCK_PADDING;
        for (int i = 0; i < icons.length; i++) {
            boolean hovered = MouseUtils.isInside(mouseX, mouseY, iconX, iconY, DOCK_SIZE, DOCK_SIZE);
            dockHover[i].setAnimation(hovered ? 1F : 0F, 14);
            /* bare glyphs, as in the mockup: no per-icon tiles */
            Color color = i == icons.length - 1 && hovered ? CLOSE_HOVER
                    : hovered ? Color.WHITE : ModMenuTheme.onSurfaceVariant();
            nvg.drawCenteredText(icons[i], iconX + DOCK_SIZE / 2F, iconY + (DOCK_SIZE - 11F) / 2F,
                    color, 11F, Fonts.ICON);
            iconX += DOCK_SIZE + DOCK_GAP;
        }
    }

    private static float dockWidth(int count) {
        return count * DOCK_SIZE + (count - 1) * DOCK_GAP + DOCK_PADDING * 2F;
    }

    private static float dockTop(ScaledResolution sr) {
        return sr.getScaledHeight() - DOCK_HEIGHT - 14F;
    }

    @Override
    public void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0) {
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        Layout layout = layout(sr);
        float centerX = sr.getScaledWidth() / 2F;

        float leftX = centerX - BUTTON_WIDTH - BUTTON_GAP / 2F;
        float rightX = centerX + BUTTON_GAP / 2F;
        if (MouseUtils.isInside(mouseX, mouseY, leftX, layout.buttonsY, BUTTON_WIDTH, BUTTON_HEIGHT)) {
            mc.displayGuiScreen(new GuiSelectWorld(getParent()));
            return;
        }
        if (MouseUtils.isInside(mouseX, mouseY, rightX, layout.buttonsY, BUTTON_WIDTH, BUTTON_HEIGHT)) {
            mc.displayGuiScreen(new GuiMultiplayer(getParent()));
            return;
        }

        if (layout.showContinue) {
            float x = centerX - CONTINUE_WIDTH / 2F;
            if (MouseUtils.isInside(mouseX, mouseY, x, layout.continueY, CONTINUE_WIDTH, CONTINUE_HEIGHT)) {
                if (lastServer != null) {
                    mc.displayGuiScreen(new GuiFixConnecting(getParent(), mc,
                            new ServerData(lastServer.name, lastServer.ip, false)));
                } else {
                    mc.displayGuiScreen(new GuiSelectWorld(getParent()));
                }
                return;
            }
        }

        if (layout.showMusic) {
            float x = centerX - MUSIC_WIDTH / 2F;
            float center = x + MUSIC_WIDTH / 2F;
            float controlY = layout.musicY + MUSIC_CONTROL_Y;
            if (MouseUtils.isInside(mouseX, mouseY, center - MUSIC_CONTROL_SPREAD - MUSIC_CONTROL_SIZE / 2F,
                    controlY, MUSIC_CONTROL_SIZE, MUSIC_CONTROL_SIZE)) {
                controlMusic(layout.music, -1);
                return;
            }
            if (MouseUtils.isInside(mouseX, mouseY, center - MUSIC_CONTROL_SIZE / 2F, controlY,
                    MUSIC_CONTROL_SIZE, MUSIC_CONTROL_SIZE)) {
                controlMusic(layout.music, 0);
                return;
            }
            if (MouseUtils.isInside(mouseX, mouseY, center + MUSIC_CONTROL_SPREAD - MUSIC_CONTROL_SIZE / 2F,
                    controlY, MUSIC_CONTROL_SIZE, MUSIC_CONTROL_SIZE)) {
                controlMusic(layout.music, 1);
                return;
            }
            float barX = x + MUSIC_PAD;
            float barY = layout.musicY + MUSIC_BAR_Y;
            float barWidth = MUSIC_WIDTH - MUSIC_PAD * 2F;
            if (!layout.music.system && MouseUtils.isInside(mouseX, mouseY, barX, barY - 5F, barWidth, 14F)
                    && layout.music.duration > 0D) {
                Mix.getInstance().getMusicManager()
                        .seek((mouseX - barX) / barWidth * layout.music.duration);
                return;
            }
        }

        String[] icons = DOCK_ICONS;
        float width = dockWidth(icons.length);
        float x = sr.getScaledWidth() / 2F - width / 2F;
        float y = dockTop(sr);
        float iconY = y + (DOCK_HEIGHT - DOCK_SIZE) / 2F;
        float iconX = x + DOCK_PADDING;
        for (int i = 0; i < icons.length; i++) {
            if (MouseUtils.isInside(mouseX, mouseY, iconX, iconY, DOCK_SIZE, DOCK_SIZE)) {
                if (i == 0) {
                    mc.displayGuiScreen(new GuiOptions(getParent(), mc.gameSettings));
                } else if (i == 1) {
                    mc.displayGuiScreen(new GuiEditHUD(getParent()));
                } else if (i == 2) {
                    setCurrentScene(getSceneByClass(WardrobeScene.class));
                } else {
                    mc.shutdown();
                }
                return;
            }
            iconX += DOCK_SIZE + DOCK_GAP;
        }
    }

    private Layout layout(ScaledResolution sr) {
        MusicView music = currentMusicView();
        boolean showContinue = hasContinue();
        boolean showMusic = music != null;

        float content = CLOCK_SIZE + CLOCK_TO_BUTTONS + BUTTON_HEIGHT + SECTION_GAP;
        if (showContinue) {
            content += CONTINUE_HEIGHT + SECTION_GAP;
        }
        if (showMusic) {
            content += MUSIC_HEIGHT;
        }

        float dockTop = dockTop(sr);
        float available = dockTop - 16F;
        if (content > available && showMusic) {
            /* a cramped screen keeps clock + buttons + continue and drops music */
            showMusic = false;
            content = CLOCK_SIZE + CLOCK_TO_BUTTONS + BUTTON_HEIGHT + SECTION_GAP;
            if (showContinue) {
                content += CONTINUE_HEIGHT + SECTION_GAP;
            }
        }

        float top = (sr.getScaledHeight() - content) / 2F;
        top = Math.max(16F, Math.min(top, dockTop - content));

        Layout out = new Layout();
        out.showContinue = showContinue;
        out.showMusic = showMusic;
        out.music = music;
        out.clockTop = top;
        out.buttonsY = top + CLOCK_SIZE + CLOCK_TO_BUTTONS;
        out.continueY = out.buttonsY + BUTTON_HEIGHT + SECTION_GAP;
        out.musicY = out.continueY + (showContinue ? CONTINUE_HEIGHT + SECTION_GAP : 0F);
        return out;
    }

    private MusicView currentMusicView() {
        Mix instance = Mix.getInstance();
        SystemMediaBridge bridge = instance.getSystemMediaBridge();
        SystemMediaBridge.Snapshot snapshot = bridge == null ? null : bridge.getSnapshot();
        if (snapshot != null && snapshot.present) {
            MusicView view = new MusicView();
            view.system = true;
            view.title = snapshot.title;
            view.artist = snapshot.artist.isEmpty() ? snapshot.appLabel() : snapshot.artist;
            view.cover = bridge.getCoverFile();
            view.position = snapshot.position();
            view.duration = snapshot.duration;
            view.playing = snapshot.playing;
            return view;
        }

        MusicManager manager = instance.getMusicManager();
        if (manager != null && manager.isLoaded()) {
            Music track = manager.getCurrentMusic();
            if (track != null) {
                MusicView view = new MusicView();
                view.title = track.getName();
                view.artist = "Mix Client";
                view.cover = track.getIcon();
                view.position = manager.getCurrentTime();
                view.duration = manager.getEndTime();
                view.playing = manager.isPlaying();
                return view;
            }
        }
        return null;
    }

    private void controlMusic(MusicView music, int action) {
        Mix instance = Mix.getInstance();
        if (music.system) {
            SystemMediaBridge bridge = instance.getSystemMediaBridge();
            if (bridge == null) {
                return;
            }
            if (action < 0) {
                bridge.previous();
            } else if (action > 0) {
                bridge.next();
            } else {
                bridge.togglePlayPause();
            }
            return;
        }
        MusicManager manager = instance.getMusicManager();
        if (manager == null) {
            return;
        }
        if (action < 0) {
            manager.back();
        } else if (action > 0) {
            manager.next();
        } else {
            manager.switchPlayBack();
        }
    }

    private boolean hasContinue() {
        return lastServer != null || newestSave() != null;
    }

    private void readEntries() {
        savesReadAt = System.currentTimeMillis();
        lastServer = LastServerStore.load();
        try {
            List<SaveFormatComparator> list = mc.getSaveLoader().getSaveList();
            Collections.sort(list, new Comparator<SaveFormatComparator>() {
                @Override
                public int compare(SaveFormatComparator a, SaveFormatComparator b) {
                    return Long.compare(b.getLastTimePlayed(), a.getLastTimePlayed());
                }
            });
            saves = list;
        } catch (Throwable ignored) {
            saves = null;
        }
    }

    private SaveFormatComparator newestSave() {
        return saves == null || saves.isEmpty() ? null : saves.get(0);
    }

    private static String relativeLabel(long lastPlayed) {
        long days = (System.currentTimeMillis() - lastPlayed) / 86400000L;
        if (days <= 0L) {
            return TranslateText.MENU_TODAY.getText();
        }
        return days + " " + TranslateText.MENU_DAYS_AGO.getText();
    }

    private static String formatClock(double seconds) {
        long total = Math.max(0L, (long) seconds);
        long minutes = total / 60L;
        long rest = total % 60L;
        return minutes + ":" + (rest < 10L ? "0" : "") + rest;
    }

    private static final class MusicView {
        private boolean system;
        private String title;
        private String artist;
        private File cover;
        private double position;
        private double duration;
        private boolean playing;
    }

    private static final class Layout {
        private boolean showContinue;
        private boolean showMusic;
        private MusicView music;
        private float clockTop;
        private float buttonsY;
        private float continueY;
        private float musicY;
    }
}
