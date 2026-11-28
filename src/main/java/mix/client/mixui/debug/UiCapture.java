package mix.client.mixui.debug;

import com.google.gson.JsonObject;
import mix.client.mixui.Mix;
import mix.client.mixui.gui.GuiEditHUD;
import mix.client.mixui.gui.modmenu.GuiModMenu;
import mix.client.mixui.gui.mainmenu.GuiMixMainMenu;
import mix.client.mixui.gui.mainmenu.impl.MainScene;
import mix.client.mixui.gui.mainmenu.impl.WardrobeScene;
import mix.client.mixui.gui.modmenu.category.Category;
import mix.client.mixui.gui.modmenu.category.CosmeticsTab;
import mix.client.mixui.gui.modmenu.category.impl.CosmeticsCategory;
import mix.client.mixui.gui.modmenu.category.impl.ModuleCategory;
import mix.client.mixui.gui.modmenu.category.impl.MusicCategory;
import mix.client.mixui.gui.modmenu.category.impl.SettingCategory;
import mix.client.mixui.logger.MixLogger;
import mix.client.mixui.management.event.impl.EventAttackEntity;
import mix.client.mixui.management.event.impl.EventRender2D;
import mix.client.mixui.management.event.impl.EventRender3D;
import mix.client.mixui.management.event.impl.EventUpdate;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.HUDMod;
import mix.client.mixui.management.mods.Mod;
import mix.client.mixui.management.mods.impl.SpotifyMod;
import mix.client.mixui.management.mods.impl.SpotifyRenderer;
import mix.client.mixui.management.music.systemmedia.SystemMediaBridge;
import mix.client.mixui.visuals.furiah.core.FuriahRuntime;
import mix.client.mixui.visuals.furiah.module.ambience.AmbientStyle;
import mix.client.mixui.visuals.furiah.module.landing.LandingStyle;
import mix.client.mixui.visuals.furiah.module.trails.TrailStyle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;

/**
 * 自动化视觉验收用的调试钩子。
 *
 * <p>这台机器上抓不到 LWJGL 窗口的 GL 内容：GDI 拿到的永远是「白底 + 黑框」的
 * 未绘制 backing，桌面上换四个不同构建抓出来逐字节相同；而 keybd_event 抢焦点
 * 又会被终端反复抢回去。唯一可靠的取证方式是让客户端自己走流程并自己落盘截图。</p>
 *
 * <p>仅在 JVM 参数 -Dmixclient.uicapture=true 时启用，正常启动完全不做任何事。</p>
 */
public class UiCapture {

    private static final boolean ENABLED = Boolean.getBoolean("mixclient.uicapture");

    /**
     * 先建一个超平坦创造世界再开菜单。
     *
     * <p>坐在主菜单上截图时，菜单背后只有一张很暗的全景图 —— 顶部磨砂即便真的在
     * 跑，背后也没有任何可辨认的纹理，读起来依旧是一块白板。只有在世界里，磨砂
     * 才有「草地/天空被糊开」的样子可以判读。</p>
     */
    private static final boolean WITH_WORLD = Boolean.getBoolean("mixclient.uicapture.world");
    private static final boolean FULLSCREEN = Boolean.getBoolean("mixclient.uicapture.fullscreen");
    private static final boolean FRAME_PROBE = Boolean.getBoolean("mixclient.uicapture.frames");
    private static final boolean VISUALS = Boolean.getBoolean("mixclient.uicapture.visuals");
    private static final boolean SPOTIFY = Boolean.getBoolean("mixclient.uicapture.spotify");
    private static final boolean MAINMENU_ONLY = Boolean.getBoolean("mixclient.uicapture.mainmenu");
    private static final boolean ACCOUNT_ONLY = Boolean.getBoolean("mixclient.uicapture.account");
    private static final boolean VANILLA_GUI = Boolean.getBoolean("mixclient.uicapture.vanillagui");

    private static int tick;
    private static boolean fullscreenToggled;
    private static boolean fullscreenRestored;
    private static double smokeStartX, smokeStartY, smokeStartZ;
    private static int particleRenderPeak;
    private static int hitRenderPeak;
    private static int killRenderPeak;

    /** 已经触发过建世界。 */
    private static boolean worldRequested;

    /** 世界已经进得去、可以开始截图序列。 */
    private static boolean worldReady;

    /** 世界模式下的截图序列计数（与 tick 分开，避免等世界加载时把 40/80 这些点错过）。 */
    private static int seq;

    /** 调试开关：把遮罩纵向翻转，用来验证 shader 里的 texCoord 朝向。 */
    private static boolean frostInverted;

    /** 调试开关：把模糊半径压到 0，用来证明「顶部那块确实是模糊」而不是纯色渐变。 */
    private static boolean blurProbeOff;

    public static boolean isFrostInverted() {
        return frostInverted;
    }

    public static boolean isBlurProbeOff() {
        return blurProbeOff;
    }

    public static void setFrostInverted(boolean inverted) {
        frostInverted = inverted;
    }

    public static void setBlurProbeOff(boolean off) {
        blurProbeOff = off;
    }

    public static boolean isEnabled() {
        return ENABLED;
    }

    /** 由 MixHandler.onTick 每 tick 调用一次。 */
    public static void tick() {

        if (!ENABLED) {
            return;
        }

        tick++;

        Minecraft mc = Minecraft.getMinecraft();

        if (VANILLA_GUI) {
            if (tick == 50) {
                net.minecraft.util.ResourceLocation fontLocation = new net.minecraft.util.ResourceLocation("textures/font/ascii.png");
                int expectedTexture = mc.getTextureManager().getTexture(fontLocation).getGlTextureId();
                MixLogger.info("[uicapture] vanilla pre texture=" + GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D)
                        + " expected=" + expectedTexture + " enabled=" + GL11.glIsEnabled(GL11.GL_TEXTURE_2D)
                        + " program=" + GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_CURRENT_PROGRAM)
                        + " charA=" + mc.fontRendererObj.getCharWidth('A'));
                mc.displayGuiScreen(new GuiOptions(null, mc.gameSettings));
            } else if (tick == 60) {
                shot("ui-vanilla-options");
                MixLogger.info("[uicapture] vanilla post texture=" + GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D)
                        + " enabled=" + GL11.glIsEnabled(GL11.GL_TEXTURE_2D)
                        + " program=" + GL11.glGetInteger(org.lwjgl.opengl.GL20.GL_CURRENT_PROGRAM));
                System.out.println("[MixClient] MIXCLIENT_SMOKE_OK");
                mc.shutdown();
            }
            return;
        }

        // Main menu còn trên màn hình trước khi vào thế giới: chụp lại bố cục mới.
        // Splash logo tàn quanh tick 40 (2x1000ms), nên chụp ở 46; vào world ở 60.
        if (tick == 46) {
            shot("ui-mainmenu");
        }

        if (MAINMENU_ONLY) {
            ScaledResolution mainSr = new ScaledResolution(mc);
            if (ACCOUNT_ONLY && tick >= 48) {
                // Login panel by itself (it is otherwise only reachable when no
                // account is stored), so the themed panel can be inspected.
                if (tick == 48) {
                    GuiMixMainMenu menu = (GuiMixMainMenu) mc.currentScreen;
                    menu.setCurrentScene(menu.getSceneByClass(
                            mix.client.mixui.gui.mainmenu.impl.AccountScene.class));
                } else if (tick == 62) {
                    shot("ui-mainmenu-login");
                } else if (tick == 64) {
                    System.out.println("[MixClient] MIXCLIENT_SMOKE_OK");
                    mc.shutdown();
                }
            } else if (tick == 48) {
                clickAccountPill(mc, mainSr);
            } else if (tick == 80) {
                shot("ui-mainmenu-account");
                try {
                    java.lang.reflect.Field open = GuiMixMainMenu.class.getDeclaredField("openAccount");
                    java.lang.reflect.Field height = GuiMixMainMenu.class.getDeclaredField("accountHeight");
                    java.lang.reflect.Field animation = GuiMixMainMenu.class.getDeclaredField("accountAnimation");
                    open.setAccessible(true);
                    height.setAccessible(true);
                    animation.setAccessible(true);
                    MixLogger.info("[uicapture] mainmenu accountOpen=" + open.getBoolean(mc.currentScreen)
                            + " height=" + height.getFloat(mc.currentScreen)
                            + " progress=" + ((mix.client.mixui.utils.animation.simple.SimpleAnimation) animation.get(mc.currentScreen)).getValue());
                } catch (ReflectiveOperationException ignored) {
                }
            } else if (tick == 84) {
                // close the dropdown (pill toggles), then open the wardrobe from the middle dock button
                clickAccountPill(mc, mainSr);
            } else if (tick == 86) {
                // Dock is settings / edit HUD / wardrobe / quit, so the middle of
                // the pill lands in the gap between two icons: aim at the wardrobe
                // cell itself (13 px icons, 9 px gap, 9 px padding, 22 px pill).
                float dockWidth = 4 * 13F + 3 * 9F + 18F;
                float dockX = mainSr.getScaledWidth() / 2F - dockWidth / 2F;
                float dockY = mainSr.getScaledHeight() - 22F - 14F;
                float wardrobeX = dockX + 9F + 2 * (13F + 9F) + 6.5F;
                ((GuiMixMainMenu) mc.currentScreen).mouseClicked(Math.round(wardrobeX),
                        Math.round(dockY + 11F), 0);
            } else if (tick == 90) {
                boolean wardrobe = ((GuiMixMainMenu) mc.currentScreen).getCurrentScene() instanceof WardrobeScene;
                MixLogger.info("[uicapture] mainmenu wardrobe=" + wardrobe);
                if (!wardrobe) {
                    fail("Main menu dock button did not open the wardrobe");
                    return;
                }
                shot("ui-mainmenu-wardrobe");
            } else if (tick == 92) {
                // Capes tab: panel 352x218, tabs sit at the bottom of the preview column
                float panelX = (mainSr.getScaledWidth() - 352F) / 2F;
                float panelY = Math.max(14F, (mainSr.getScaledHeight() - 218F) / 2F - 6F);
                float tabW = (88F - 6F) / 2F;
                ((GuiMixMainMenu) mc.currentScreen).mouseClicked(
                        Math.round(panelX + 12F + tabW + 6F + tabW / 2F), Math.round(panelY + 198F), 0);
            } else if (tick == 94) {
                shot("ui-mainmenu-wardrobe-capes");
                ((GuiMixMainMenu) mc.currentScreen).keyTyped(' ', org.lwjgl.input.Keyboard.KEY_ESCAPE);
            } else if (tick == 96) {
                boolean back = ((GuiMixMainMenu) mc.currentScreen).getCurrentScene() instanceof MainScene;
                MixLogger.info("[uicapture] mainmenu wardrobe-back=" + back);
                if (!back) {
                    fail("Wardrobe did not return to the main scene on Esc");
                    return;
                }
            } else if (tick == 98) {
                clickSingleplayer(mc, mainSr);
            } else if (tick == 102) {
                boolean opened = mc.currentScreen instanceof GuiSelectWorld;
                MixLogger.info("[uicapture] mainmenu singleplayer=" + opened);
                if (!opened) {
                    fail("Main menu Singleplayer button did not open world selection");
                    return;
                }
            } else if (tick == 106) {
                System.out.println("[MixClient] MIXCLIENT_SMOKE_OK");
                mc.shutdown();
            }
            return;
        }

        if (FULLSCREEN && tick == 10) {
            for (int i = 0; i < 32 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {
            }
            mc.toggleFullscreen();
            fullscreenToggled = true;
            MixLogger.info("[uicapture] fullscreen=" + Display.isFullscreen()
                    + " display=" + mc.displayWidth + "x" + mc.displayHeight
                    + " fbo=" + OpenGlHelper.isFramebufferEnabled());
        }
        if (FULLSCREEN && tick == 40 && !Display.isFullscreen()) {
            fail("fullscreen toggle did not take effect");
            return;
        }

        if (WITH_WORLD) {

            if (!worldRequested) {
                if (tick >= 60) {
                    worldRequested = launchWorld(mc);
                }
                return;
            }

            if (!worldReady) {
                if (mc.theWorld != null && mc.currentScreen == null) {
                    worldReady = true;
                    seq = 0;
                    MixLogger.info("[uicapture] world ready");
                } else if (tick > 2400) {
                    worldReady = true;
                    seq = 0;
                    MixLogger.info("[uicapture] world wait timeout, continue anyway");
                }
                return;
            }

            seq++;
            if (SPOTIFY) {
                runSpotifySequence(mc, seq);
            } else if (VISUALS) {
                runVisualSequence(mc, seq);
            } else {
                runSequence(mc, seq);
            }
            return;
        }

        runSequence(mc, tick);
    }

    private static void runSpotifySequence(Minecraft mc, int step) {
        switch (step) {
            case 2:
                Mod spotifyMod = Mix.getInstance().getModManager()
                        .getModByTranslateKey(TranslateText.MEDIA_SONG_CARD.getKey());
                if (!(spotifyMod instanceof SpotifyMod)) {
                    fail("Spotify module is not registered");
                    return;
                }
                for (Mod mod : Mix.getInstance().getModManager().getMods()) {
                    if (mod instanceof HUDMod) {
                        mod.setToggled(false);
                    }
                }
                SpotifyMod spotify = (SpotifyMod) spotifyMod;
                spotify.setToggled(true);
                spotify.getDesignSetting().setOption(spotify.getDesignSetting()
                        .getOptionByNameKey(TranslateText.MEDIA_CARD_MODE.getKey()));
                spotify.setScale(1.0F);
                spotify.setX(40);
                spotify.setY(40);
                if (!installSpotifySmokeMedia()) {
                    fail("Spotify smoke media could not be installed");
                    return;
                }
                mc.displayGuiScreen(null);
                break;
            case 40:
                Mod cardSmoke = Mix.getInstance().getModManager()
                        .getModByTranslateKey(TranslateText.MEDIA_SONG_CARD.getKey());
                if (cardSmoke instanceof SpotifyMod) {
                    SpotifyMod card = (SpotifyMod) cardSmoke;
                    MixLogger.info("[uicapture] Spotify card geometry="
                            + card.getWidth() + "x" + card.getHeight()
                            + " at=" + card.getX() + "," + card.getY()
                            + " scale=" + card.getScale()
                            + " open=" + card.getRenderer().open()
                            + " bounds=" + java.util.Arrays.toString(card.getRenderer().bounds()));
                    int[] cardBounds = card.getRenderer().bounds();
                    if (card.isIslandMode() || card.getWidth() != 240 || card.getHeight() != 73
                            || card.getRenderer().open() < 0.75F
                            || cardBounds[2] != 240 || cardBounds[3] != 73) {
                        fail("Spotify Card mode did not reach full geometry");
                        return;
                    }
                }
                shot("ui-spotify-card");
                break;
            case 41:
                Mod islandMod = Mix.getInstance().getModManager()
                        .getModByTranslateKey(TranslateText.MEDIA_SONG_CARD.getKey());
                if (islandMod instanceof SpotifyMod) {
                    ((SpotifyMod) islandMod).getDesignSetting().setOption(
                            ((SpotifyMod) islandMod).getDesignSetting().getOptionByNameKey(
                                    TranslateText.MEDIA_ISLAND_MODE.getKey()));
                    holdSpotifyIslandOpen((SpotifyMod) islandMod);
                }
                break;
            case 70:
                Mod expandedIsland = Mix.getInstance().getModManager()
                        .getModByTranslateKey(TranslateText.MEDIA_SONG_CARD.getKey());
                if (expandedIsland instanceof SpotifyMod) {
                    SpotifyMod expanded = (SpotifyMod) expandedIsland;
                    MixLogger.info("[uicapture] Spotify expanded geometry="
                            + expanded.getWidth() + "x" + expanded.getHeight()
                            + " open=" + expanded.getRenderer().open());
                    if (!expanded.isIslandMode() || expanded.getWidth() != 240
                            || expanded.getHeight() != 73 || expanded.getRenderer().open() < 0.75F) {
                        fail("Spotify Island mode did not expand");
                        return;
                    }
                }
                shot("ui-spotify-island-expanded");
                break;
            case 71:
                Mod compactMod = Mix.getInstance().getModManager()
                        .getModByTranslateKey(TranslateText.MEDIA_SONG_CARD.getKey());
                if (compactMod instanceof SpotifyMod) {
                    forceSpotifyIslandClosed((SpotifyMod) compactMod);
                }
                mc.displayGuiScreen(null);
                break;
            case 80:
                Mod rendered = Mix.getInstance().getModManager()
                        .getModByTranslateKey(TranslateText.MEDIA_SONG_CARD.getKey());
                if (!(rendered instanceof SpotifyMod)) {
                    fail("Spotify module disappeared during smoke");
                    return;
                }
                SpotifyMod verifiedSpotify = (SpotifyMod) rendered;
                int expectedWidth = Math.round(SpotifyRenderer.ISLAND_W * verifiedSpotify.getScale());
                int expectedHeight = (int) Math.ceil(SpotifyRenderer.ISLAND_H * verifiedSpotify.getScale());
                int error = GL11.glGetError();
                int[] compactBounds = verifiedSpotify.getRenderer().bounds();
                MixLogger.info("[uicapture] Spotify compact geometry="
                        + verifiedSpotify.getWidth() + "x" + verifiedSpotify.getHeight()
                        + " expected=" + expectedWidth + "x" + expectedHeight
                        + " bounds=" + java.util.Arrays.toString(compactBounds)
                        + " art=" + verifiedSpotify.getMediaSession().artHandle()
                        + " visible=" + verifiedSpotify.getRenderer().isVisible()
                        + " GL error=" + error);
                if (!verifiedSpotify.isIslandMode()
                        || !verifiedSpotify.getMediaSession().hasTrack()
                        || verifiedSpotify.getMediaSession().artHandle() <= 0
                        || compactBounds[2] != expectedWidth
                        || compactBounds[3] != expectedHeight
                        || verifiedSpotify.getWidth() != expectedWidth
                        || verifiedSpotify.getHeight() != expectedHeight
                        || error != GL11.GL_NO_ERROR) {
                    fail("Spotify Card/Island runtime verification failed");
                    return;
                }
                shot("ui-spotify-island");
                System.out.println("[MixClient] MIXCLIENT_SMOKE_OK");
                mc.shutdown();
                break;
            default:
                break;
        }
    }

    private static void runVisualSequence(Minecraft mc, int step) {
        switch (step) {
            case 20:
                for (int i = 0; i < 32 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {
                }
                openMenu(mc);
                gotoCategory(mc, CosmeticsCategory.class);
                selectCosmeticsTab(mc, CosmeticsTab.CAPE);
                break;
            case 40:
                shot("ui-cosmetics-cape");
                break;
            case 44:
                selectCosmeticsTab(mc, CosmeticsTab.KILL_EFFECT);
                break;
            case 52:
                shot("ui-cosmetics-kill");
                break;
            case 56:
                selectCosmeticsTab(mc, CosmeticsTab.HIT_EFFECT);
                break;
            case 64:
                shot("ui-cosmetics-hit");
                break;
            case 68:
                selectCosmeticsTab(mc, CosmeticsTab.TRAIL);
                break;
            case 72:
                CosmeticsCategory gridCategory = getCosmeticsCategory(mc);
                mix.client.mixui.visuals.furiah.module.trails.TrailsModule trailModule =
                        FuriahRuntime.trails();
                if (gridCategory == null || trailModule == null) {
                    fail("Cosmetics grid verification missing category/module");
                    return;
                }
                try {
                    java.lang.reflect.Method columns = gridCategory.getClass()
                            .getDeclaredMethod("getModuleColumns", int.class);
                    columns.setAccessible(true);
                    if (!Integer.valueOf(3).equals(columns.invoke(gridCategory, 1))) {
                        fail("Cosmetics grid is not three columns");
                        return;
                    }
                } catch (ReflectiveOperationException error) {
                    fail("Cosmetics grid verification reflection failed");
                    return;
                }
                int cardMouseY = (int) (mix.client.mixui.gui.modmenu.CategoryIslandRenderer
                        .contentTop(gridCategory.getY() + 10F, 26F) + 82F + 16F + 20F);
                int toggleMouseX = (int) (gridCategory.getX() + gridCategory.getWidth() - 68F);
                int toggleMouseY = (int) (mix.client.mixui.gui.modmenu.CategoryIslandRenderer
                        .contentTop(gridCategory.getY() + 10F, 26F) + 82F - 34F + 10F);
                boolean beforeToggle = trailModule.isEnabled();
                gridCategory.mouseClicked(toggleMouseX, toggleMouseY, 0);
                if (trailModule.isEnabled() == beforeToggle) {
                    fail("Cosmetics header toggle did not toggle module");
                    return;
                }
                gridCategory.mouseClicked(toggleMouseX, toggleMouseY, 0);
                if (trailModule.isEnabled() != beforeToggle) {
                    fail("Cosmetics header toggle restore failed");
                    return;
                }
                TrailStyle beforeStyle = FuriahRuntime.trails().style.get();
                TrailStyle targetStyle = beforeStyle == TrailStyle.RIBBON
                        ? TrailStyle.COMET : TrailStyle.RIBBON;
                float cardWidth = (gridCategory.getWidth() - 48F - 28F) / 3F;
                int cardMouseX = (int) (gridCategory.getX() + 32F
                        + (targetStyle == TrailStyle.COMET ? cardWidth + 14F : 0F));
                gridCategory.mouseClicked(cardMouseX, cardMouseY, 0);
                if (FuriahRuntime.trails().style.get() != targetStyle) {
                    fail("Cosmetics effect card did not select style");
                    return;
                }
                if (trailModule.isEnabled() != beforeToggle) {
                    fail("Cosmetics effect selection unexpectedly toggled module");
                    return;
                }
                gridCategory.mouseClicked(cardMouseX, cardMouseY, 1);
                if (!gridCategory.isSubPageOpen()) {
                    fail("Cosmetics right-click did not open settings");
                    return;
                }
                if (!gridCategory.isEscapeConsumed() || gridCategory.isSubPageOpen()) {
                    fail("Cosmetics settings did not close with Escape");
                    return;
                }
                MixLogger.info("[uicapture] Cosmetics grid=3 headerToggle=true effectSelect=true rightSettings=true"
                        + " killStyles=" + mix.client.mixui.visuals.furiah.module.kill.KillStyle.values().length
                        + " hitStyles=" + mix.client.mixui.visuals.furiah.module.hit.HitStyle.values().length);
                break;
            case 76:
                shot("ui-cosmetics-trail");
                break;
            case 78:
                shot("ui-cosmetics-trail-motion");
                break;
            case 80:
                selectCosmeticsTab(mc, CosmeticsTab.LANDING);
                break;
            case 88:
                shot("ui-cosmetics-landing");
                break;
            case 90:
                CosmeticsCategory scrollCategory = getCosmeticsCategory(mc);
                if (scrollCategory != null) {
                    scrollCategory.scroll.setScrollPosition(-220F);
                }
                break;
            case 91:
                shot("ui-cosmetics-scroll-clipped");
                break;
            case 92:
                selectCosmeticsTab(mc, CosmeticsTab.AMBIENCE);
                break;
            case 100:
                shot("ui-cosmetics-ambience");
                break;
            case 104:
                selectCosmeticsTab(mc, CosmeticsTab.PARTICLES);
                break;
            case 112:
                shot("ui-cosmetics-particles");
                break;
            case 116:
                CosmeticsCategory settingsCategory = getCosmeticsCategory(mc);
                if (settingsCategory != null) {
                    settingsCategory.showSettings(FuriahRuntime.trails());
                }
                break;
            case 124:
                shot("ui-cosmetics-settings");
                break;
            case 126:
                Mod spotifyMod = Mix.getInstance().getModManager()
                        .getModByTranslateKey(TranslateText.MEDIA_SONG_CARD.getKey());
                if (!(spotifyMod instanceof SpotifyMod)) {
                    fail("Spotify module is not registered");
                    return;
                }
                for (Mod mod : Mix.getInstance().getModManager().getMods()) {
                    if (mod instanceof HUDMod) {
                        mod.setToggled(false);
                    }
                }
                SpotifyMod spotify = (SpotifyMod) spotifyMod;
                spotify.setToggled(true);
                spotify.getDesignSetting().setOption(spotify.getDesignSetting()
                        .getOptionByNameKey(TranslateText.MEDIA_CARD_MODE.getKey()));
                spotify.setScale(1.0F);
                if (!installSpotifySmokeMedia()) {
                    fail("Spotify smoke media could not be installed");
                    return;
                }
                mc.displayGuiScreen(new GuiEditHUD(true));
                break;
            case 132:
                shot("ui-spotify-card");
                break;
            case 133:
                Mod cardMod = Mix.getInstance().getModManager()
                        .getModByTranslateKey(TranslateText.MEDIA_SONG_CARD.getKey());
                if (cardMod instanceof SpotifyMod) {
                    ((SpotifyMod) cardMod).getDesignSetting().setOption(
                            ((SpotifyMod) cardMod).getDesignSetting().getOptionByNameKey(
                                    TranslateText.MEDIA_ISLAND_MODE.getKey()));
                }
                break;
            case 134:
                Mod islandMod = Mix.getInstance().getModManager()
                        .getModByTranslateKey(TranslateText.MEDIA_SONG_CARD.getKey());
                if (!(islandMod instanceof SpotifyMod)
                        || !((SpotifyMod) islandMod).isIslandMode()
                        || !((SpotifyMod) islandMod).getMediaSession().hasTrack()
                        || ((HUDMod) islandMod).getWidth() <= 0
                        || ((HUDMod) islandMod).getHeight() <= 0) {
                    fail("Spotify Island mode verification failed");
                    return;
                }
                MixLogger.info("[uicapture] Spotify island geometry="
                        + ((HUDMod) islandMod).getWidth() + "x"
                        + ((HUDMod) islandMod).getHeight());
                break;
            case 136:
                shot("ui-spotify-island-expanded");
                break;
            case 140:
                Mod compactMod = Mix.getInstance().getModManager()
                        .getModByTranslateKey(TranslateText.MEDIA_SONG_CARD.getKey());
                if (compactMod instanceof SpotifyMod) {
                    forceSpotifyIslandClosed((SpotifyMod) compactMod);
                }
                mc.displayGuiScreen(null);
                break;
            case 141:
                Mod renderedIslandMode = Mix.getInstance().getModManager()
                        .getModByTranslateKey(TranslateText.MEDIA_SONG_CARD.getKey());
                MixLogger.info("[uicapture] Spotify rendered geometry="
                        + ((HUDMod) renderedIslandMode).getWidth() + "x"
                        + ((HUDMod) renderedIslandMode).getHeight());
                if (!(renderedIslandMode instanceof SpotifyMod)
                        || ((HUDMod) renderedIslandMode).getHeight()
                        > Math.ceil(SpotifyRenderer.ISLAND_H * ((SpotifyMod) renderedIslandMode).getScale()) + 1) {
                    fail("Spotify did not render in compact Island geometry");
                    return;
                }
                shot("ui-spotify-island");
                MixLogger.info("[uicapture] Spotify card=true island=true");
                FuriahRuntime.trails().setEnabled(true);
                FuriahRuntime.landing().setEnabled(true);
                FuriahRuntime.ambience().setEnabled(true);
                FuriahRuntime.particles().setEnabled(true);
                FuriahRuntime.hit().setEnabled(true);
                FuriahRuntime.kill().setEnabled(true);
                FuriahRuntime.hit().alsoOnMobs.set(true);
                FuriahRuntime.hit().trigger.set(
                        mix.client.mixui.visuals.furiah.module.hit.HitEffectModule.Trigger.EVERY_ATTACK);
                for (int i = 0; i < 32 && GL11.glGetError() != GL11.GL_NO_ERROR; i++) {
                }
                MixLogger.info("[uicapture] visual modules enabled");
                break;
            case 142:
                for (Mod mod : Mix.getInstance().getModManager().getMods()) {
                    if (mod instanceof HUDMod) {
                        mod.setToggled(false);
                    }
                }
                enableVisual(TranslateText.COMBO_COUNTER.getKey());
                enableVisual(TranslateText.CPS_DISPLAY.getKey());
                enableVisual(TranslateText.PING_DISPLAY.getKey());
                String[] iconlessHuds = {
                        TranslateText.COMBO_COUNTER.getKey(),
                        TranslateText.CPS_DISPLAY.getKey(),
                        TranslateText.PING_DISPLAY.getKey()
                };
                for (int i = 0; i < iconlessHuds.length; i++) {
                    HUDMod hud = (HUDMod) Mix.getInstance().getModManager()
                            .getModByTranslateKey(iconlessHuds[i]);
                    hud.setX(8);
                    hud.setY(8 + i * 24);
                }
                break;
            case 144:
                shot("ui-hud-no-icons");
                break;
            case 147:
                for (String key : new String[] {
                        TranslateText.COMBO_COUNTER.getKey(),
                        TranslateText.CPS_DISPLAY.getKey(),
                        TranslateText.PING_DISPLAY.getKey()
                }) {
                    Mod mod = Mix.getInstance().getModManager().getModByTranslateKey(key);
                    if (mod != null) {
                        mod.setToggled(false);
                    }
                }
                break;
            case 148:
                smokeStartX = mc.thePlayer.posX;
                smokeStartY = mc.thePlayer.posY;
                smokeStartZ = mc.thePlayer.posZ;
                mc.thePlayer.onGround = false;
                mc.thePlayer.fallDistance = 1.0F;
                setSmokePosition(smokeStartX, smokeStartY + 0.05D, smokeStartZ);
                new EventUpdate().call();
                break;
            case 150:
            case 152:
            case 154:
            case 156:
            case 158:
            case 160:
            case 162:
            case 164:
            case 166:
            case 168:
                double travel = (step - 148) / 20.0D;
                setSmokePosition(smokeStartX + travel * 3.0D,
                        smokeStartY + Math.sin(travel * Math.PI) * 1.1D, smokeStartZ);
                mc.thePlayer.onGround = false;
                if (step == 168) {
                    mc.thePlayer.onGround = true;
                    mc.thePlayer.fallDistance = 1.0F;
                }
                new EventUpdate().call();
                break;
            case 172:
                shot("ui-visuals-trail");
                MixLogger.info("[uicapture] trailStyle=" + FuriahRuntime.trails().getSelectedStyle().getType()
                        + " landingPending=" + visualListSize(TranslateText.LANDING_IMPACT.getKey(), "pending")
                        + " ambience=" + FuriahRuntime.ambience().countsForTest());
                break;
            case 176:
                mc.thePlayer.motionX = 0.0D;
                mc.thePlayer.motionZ = 0.0D;
                mc.thePlayer.rotationPitch = 25.0F;
                shot("ui-visuals-landing");
                break;
            case 180:
                shot("ui-visuals-landing-close");
                break;
            case 184:
                FuriahRuntime.glow().setEnabled(true);
                FuriahRuntime.sky().setEnabled(true);
                FuriahRuntime.targetAura().setEnabled(true);
                FuriahRuntime.weapons().setEnabled(true);
                MixLogger.info("[uicapture] Glow, Dynamic Skies, Target Aura and Weapons enabled");
                break;
            case 192:
                Vec3 look = mc.thePlayer.getLookVec();
                EntityCow cow = new EntityCow(mc.theWorld);
                cow.setPosition(mc.thePlayer.posX + look.xCoord * 2.2D,
                        mc.thePlayer.posY, mc.thePlayer.posZ + look.zCoord * 2.2D);
                new EventAttackEntity(cow).call();
                FuriahRuntime.kill().copyKillForTest(cow.posX, cow.posY, cow.posZ,
                        cow.rotationYaw, -2, true);
                mc.gameSettings.particleSetting = 2;
                FuriahRuntime.particles().burst();
                for (int i = 0; i < 16; i++) {
                    mc.effectRenderer.spawnEffectParticle(net.minecraft.util.EnumParticleTypes.CRIT.getParticleID(),
                            cow.posX + (i % 4) * 0.12D, cow.posY + 0.8D + (i / 4) * 0.10D,
                            cow.posZ + (i % 3) * 0.10D, 0.0D, 0.02D, 0.0D, new int[0]);
                }
                mc.theWorld.spawnParticle(net.minecraft.util.EnumParticleTypes.CRIT, true,
                        cow.posX, cow.posY + 1.0D, cow.posZ, 0.0D, 0.0D, 0.0D, new int[0]);
                break;
            case 196:
                shot("ui-visuals-particles");
                particleRenderPeak = Math.max(particleRenderPeak, FuriahRuntime.particles().renderedParticles());
                hitRenderPeak = Math.max(hitRenderPeak, FuriahRuntime.hit().runningForTest());
                killRenderPeak = Math.max(killRenderPeak, FuriahRuntime.kill().getActiveEffectCount());
                MixLogger.info("[uicapture] particle renderer=" + mc.effectRenderer.getClass().getName()
                        + " paused=" + mc.isGamePaused()
                        + " worldSynced=" + FuriahRuntime.get().isParticleWorldSynced()
                        + " bursts=" + mix.client.mixui.visuals.furiah.module.particles.ParticleHooks.emittedBursts()
                        + " spawns=" + mix.client.mixui.visuals.furiah.module.particles.ParticleHooks.spawnedCount()
                        + " rendered=" + particleRenderPeak
                        + " hitEffects=" + hitRenderPeak + " killEffects=" + killRenderPeak);
                break;
            case 216:
                FuriahRuntime.trails().style.set(TrailStyle.COMET);
                shot("ui-visuals-world");
                openMenu(mc);
                gotoCategory(mc, CosmeticsCategory.class);
                selectCosmeticsTab(mc, CosmeticsTab.GLOW);
                break;
            case 224:
                shot("ui-cosmetics-glow");
                selectCosmeticsTab(mc, CosmeticsTab.WEAPONS);
                break;
            case 228:
                shot("ui-cosmetics-weapons");
                selectCosmeticsTab(mc, CosmeticsTab.DYNAMIC_SKIES);
                break;
            case 232:
                shot("ui-cosmetics-dynamic-skies");
                selectCosmeticsTab(mc, CosmeticsTab.TARGET_AURA);
                break;
            case 236:
                shot("ui-cosmetics-target-aura");
                mc.displayGuiScreen(null);
                int error = GL11.glGetError();
                int handlers = Mix.getInstance().getEventManager().get(EventRender3D.class) == null
                        ? 0 : Mix.getInstance().getEventManager().get(EventRender3D.class).size();
                boolean particleHooks = FuriahRuntime.get().isParticleHooksInstalled();
                int trailStyles = TrailStyle.values().length;
                int landingStyles = LandingStyle.values().length;
                int ambienceStyles = AmbientStyle.values().length;
                java.util.List<mix.client.mixui.visuals.furiah.module.Module> furiahModules =
                        mix.client.mixui.visuals.furiah.core.FuriahsVisuals.instance
                                .getModules().getModules();
                int enabled = 0;
                for (mix.client.mixui.visuals.furiah.module.Module module : furiahModules) {
                    if (module.isEnabled()) {
                        enabled++;
                    }
                }
                int mainWrappers = 0;
                for (Mod mod : Mix.getInstance().getModManager().getMods()) {
                    if (mod.getClass().getName().startsWith("mix.client.mixui.visuals.")) {
                        mainWrappers++;
                    }
                }
                boolean guiPresent;
                try {
                    Class.forName("mix.client.mixui.visuals.furiah.gui.FuriahScreen");
                    guiPresent = true;
                } catch (ClassNotFoundException absent) {
                    guiPresent = false;
                }
                MixLogger.info("[uicapture] visuals enabled=" + enabled
                        + " render3DHandlers=" + handlers + " particleHooks=" + particleHooks
                        + " styles=" + trailStyles + "/" + landingStyles + "/" + ambienceStyles
                        + " furiahModules=" + furiahModules.size() + " mainWrappers=" + mainWrappers
                        + " cosmeticsTabs=" + CosmeticsTab.values().length
                        + " furiahGui=" + guiPresent + " GL error=" + error);
                if (enabled != 10 || handlers == 0 || !particleHooks || particleRenderPeak == 0
                        || hitRenderPeak == 0 || killRenderPeak == 0
                        || trailStyles != 24 || landingStyles != 24 || ambienceStyles != 12
                        || furiahModules.size() != 10 || mainWrappers != 0
                        || CosmeticsTab.values().length != 11 || guiPresent
                        || error != GL11.GL_NO_ERROR) {
                    fail("Cosmetics Furiah runtime verification failed");
                    return;
                }
                System.out.println("[MixClient] MIXCLIENT_SMOKE_OK");
                mc.shutdown();
                break;
            default:
                break;
        }
    }

    private static CosmeticsCategory getCosmeticsCategory(Minecraft mc) {
        if (!(mc.currentScreen instanceof GuiModMenu)) {
            return null;
        }
        Category category = ((GuiModMenu) mc.currentScreen).getCategoryByClass(CosmeticsCategory.class);
        return category instanceof CosmeticsCategory ? (CosmeticsCategory) category : null;
    }

    private static void selectCosmeticsTab(Minecraft mc, CosmeticsTab tab) {
        CosmeticsCategory cosmetics = getCosmeticsCategory(mc);
        if (cosmetics != null) {
            cosmetics.selectTab(tab);
        }
    }

    private static boolean installSpotifySmokeMedia() {
        try {
            SystemMediaBridge bridge = Mix.getInstance().getSystemMediaBridge();
            if (bridge == null) {
                return false;
            }
            bridge.stop();

            java.io.File cover = bridge.getCoverFile();
            if (cover.getParentFile() != null) {
                cover.getParentFile().mkdirs();
            }
            java.awt.image.BufferedImage image =
                    new java.awt.image.BufferedImage(128, 128, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D graphics = image.createGraphics();
            try {
                graphics.setPaint(new java.awt.GradientPaint(0, 0, new java.awt.Color(124, 199, 255),
                        128, 128, new java.awt.Color(182, 156, 255)));
                graphics.fillRect(0, 0, 128, 128);
                graphics.setColor(new java.awt.Color(255, 255, 255, 210));
                graphics.fillOval(34, 34, 60, 60);
                graphics.setColor(new java.awt.Color(20, 24, 32));
                graphics.fillOval(49, 49, 30, 30);
            } finally {
                graphics.dispose();
            }
            javax.imageio.ImageIO.write(image, "png", cover);

            JsonObject json = new JsonObject();
            json.addProperty("app", "Spotify.exe");
            json.addProperty("title", "Mix Client Smoke");
            json.addProperty("artist", "Spotify Port");
            json.addProperty("album", "Visual Test");
            json.addProperty("status", "playing");
            json.addProperty("play", true);
            json.addProperty("pause", true);
            json.addProperty("next", true);
            json.addProperty("prev", true);
            json.addProperty("duration", 215.0D);
            json.addProperty("position", 42.0D);

            Class<?> snapshotClass = SystemMediaBridge.Snapshot.class;
            java.lang.reflect.Constructor<?> constructor =
                    snapshotClass.getDeclaredConstructor(JsonObject.class, long.class);
            constructor.setAccessible(true);
            Object snapshot = constructor.newInstance(json, System.currentTimeMillis());
            java.lang.reflect.Field field = SystemMediaBridge.class.getDeclaredField("snapshot");
            field.setAccessible(true);
            field.set(bridge, snapshot);
            return true;
        } catch (Throwable throwable) {
            throwable.printStackTrace();
            return false;
        }
    }

    private static void holdSpotifyIslandOpen(SpotifyMod mod) {
        try {
            java.lang.reflect.Field rendererField = SpotifyMod.class.getDeclaredField("renderer");
            rendererField.setAccessible(true);
            Object renderer = rendererField.get(mod);
            java.lang.reflect.Field changeField = renderer.getClass().getDeclaredField("lastChangeAt");
            changeField.setAccessible(true);
            changeField.setLong(renderer, System.currentTimeMillis());
        } catch (Throwable throwable) {
            throwable.printStackTrace();
        }
    }

    private static void forceSpotifyIslandClosed(SpotifyMod mod) {
        mod.getRenderer().forceCompactForTest();
        mod.setWidth(Math.round(SpotifyRenderer.ISLAND_W));
        mod.setHeight(Math.round(SpotifyRenderer.ISLAND_H));
    }

    private static void enableVisual(String key) {
        Mod mod = Mix.getInstance().getModManager().getModByTranslateKey(key);
        if (mod != null && !mod.isToggled()) {
            mod.setToggled(true);
        }
    }

    private static void setSmokePosition(double x, double y, double z) {
        net.minecraft.client.entity.EntityPlayerSP player = Minecraft.getMinecraft().thePlayer;
        player.setPosition(x, y, z);
        player.prevPosX = x;
        player.prevPosY = y;
        player.prevPosZ = z;
        player.lastTickPosX = x;
        player.lastTickPosY = y;
        player.lastTickPosZ = z;
    }

    private static int visualListSize(String key, String fieldName) {
        Object target = key.equals(TranslateText.LANDING_IMPACT.getKey())
                ? FuriahRuntime.landing() : null;
        if (target == null) {
            return -1;
        }
        try {
            java.lang.reflect.Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            Object value = field.get(target);
            return value instanceof java.util.Collection ? ((java.util.Collection<?>) value).size() : -1;
        } catch (ReflectiveOperationException ignored) {
            return -1;
        }
    }

    private static boolean launchWorld(Minecraft mc) {
        try {
            if (mc.theWorld != null) {
                return true;
            }

            // GameType 用静态工厂取：这份 mcp jar 里 WorldSettings$GameType 的
            // InnerClasses 名字被重映射成了 a，javac 不认 WorldSettings.GameType 这写法。
            WorldSettings settings = new WorldSettings(4321L, WorldSettings.getGameTypeById(1),
                    true, false, WorldType.FLAT);
            settings.setWorldName("uicapture");
            settings.enableCommands();

            mc.launchIntegratedServer("uicapture", "uicapture", settings);
            MixLogger.info("[uicapture] launching flat capture world");
            return true;
        } catch (Throwable t) {
            t.printStackTrace();
            MixLogger.info("[uicapture] world launch failed");
            return false;
        }
    }

    private static void runSequence(Minecraft mc, int step) {

        switch (step) {
            case 40:
                openMenu(mc);
                dumpTheme();
                break;
            case 60:
            case 61:
            case 62:
            case 63:
            case 64:
            case 65:
            case 66:
            case 67:
                if (FULLSCREEN && FRAME_PROBE) {
                    shot("flicker-" + step);
                }
                break;
            case 70:
                if (FULLSCREEN && mc.currentScreen instanceof GuiModMenu) {
                    long started = System.nanoTime();
                    ((GuiModMenu) mc.currentScreen).keyTyped((char) 0, Keyboard.KEY_ESCAPE);
                    long elapsedMs = (System.nanoTime() - started) / 1_000_000L;
                    boolean closed = mc.currentScreen == null;
                    MixLogger.info("[uicapture] Esc closed=" + closed + " elapsedMs=" + elapsedMs);
                    if (!closed || elapsedMs > 500L) {
                        fail("Esc close delayed or failed");
                        return;
                    }
                    openMenu(mc);
                }
                break;
            case 80:
                shot("ui-home");
                break;
            case 84:
                gotoCategory(mc, ModuleCategory.class);
                break;
            case 120:
                shot("ui-module");
                break;
            case 124:
                gotoCategory(mc, SettingCategory.class);
                break;
            case 160:
                shot("ui-setting");
                break;
            case 164:
                gotoCategory(mc, MusicCategory.class);
                break;
            case 200:
                shot("ui-music");
                break;
            case 204:
                gotoCategory(mc, ModuleCategory.class);
                break;
            case 240:
                shot("ui-module2");
                break;
            case 244:
                shot("ui-frost-on");
                break;
            case 248:
                // 对照：同样一帧、同样分类，只把模糊半径压到 0。
                // 两张图在顶部那一带的差异就是「模糊本身」贡献的像素。
                blurProbeOff = true;
                MixLogger.info("[uicapture] blur probe off");
                break;
            case 284:
                shot("ui-frost-off");
                break;
            case 288:
                blurProbeOff = false;
                MixLogger.info("[uicapture] sequence finished");
                break;
            case 350:
                if (FULLSCREEN) {
                    mc.displayGuiScreen(new GuiEditHUD(true));
                }
                break;
            case 370:
                shot("ui-hud-editor");
                break;
            case 375:
                if (mc.currentScreen instanceof GuiEditHUD) {
                    mc.displayGuiScreen(null);
                }
                break;
            case 380:
                shot("ui-hud-fullscreen");
                break;
            case 390:
                if (FULLSCREEN && fullscreenToggled && !fullscreenRestored) {
                    int error = GL11.glGetError();
                    MixLogger.info("[uicapture] fullscreen GL error=" + error);
                    if (error != GL11.GL_NO_ERROR) {
                        fail("GL error " + error + " after fullscreen menu render");
                        return;
                    }
                    mc.toggleFullscreen();
                    fullscreenRestored = true;
                }
                break;
            case 400:
                int enabledHud = 0;
                for (Mod mod : Mix.getInstance().getModManager().getMods()) {
                    if (mod instanceof HUDMod && mod.isToggled()) {
                        enabledHud++;
                    }
                }
                int renderHandlers = Mix.getInstance().getEventManager().get(EventRender2D.class) == null
                        ? 0 : Mix.getInstance().getEventManager().get(EventRender2D.class).size();
                MixLogger.info("[uicapture] HUD enabled=" + enabledHud
                        + " renderHandlers=" + renderHandlers + " renderEvents=" + EventRender2D.getCount());
                // 关掉所有 GUI 后再截：MediaCard 是挂在
                // EventRender2D 上的 HUD，之前每张图都带着整屏菜单，必然被盖掉。
                // 这里留 60 tick（约 3 秒）让弹簧把 w/h 从 0 长到目标尺寸。
                shot("ui-hud");
                System.out.println("[MixClient] MIXCLIENT_SMOKE_OK");
                mc.shutdown();
                break;
            default:
                break;
        }
    }

    /** Center of the 28px account pill; toggles the account dropdown. */
    private static void clickAccountPill(Minecraft mc, ScaledResolution mainSr) {
        try {
            java.lang.reflect.Field x = GuiMixMainMenu.class.getDeclaredField("accountX");
            java.lang.reflect.Field y = GuiMixMainMenu.class.getDeclaredField("accountY");
            java.lang.reflect.Field width = GuiMixMainMenu.class.getDeclaredField("accountWidth");
            x.setAccessible(true);
            y.setAccessible(true);
            width.setAccessible(true);
            ((GuiMixMainMenu) mc.currentScreen).mouseClicked(
                    Math.round(x.getFloat(mc.currentScreen) + width.getFloat(mc.currentScreen) / 2F),
                    Math.round(y.getFloat(mc.currentScreen) + 14F), 0);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    /** Reads MainScene.layout(ScaledResolution) so the click follows the real layout, not stale constants. */
    private static void clickSingleplayer(Minecraft mc, ScaledResolution mainSr) {
        try {
            Object scene = ((GuiMixMainMenu) mc.currentScreen).getCurrentScene();
            java.lang.reflect.Method layout = MainScene.class.getDeclaredMethod("layout", ScaledResolution.class);
            layout.setAccessible(true);
            Object result = layout.invoke(scene, mainSr);
            java.lang.reflect.Field buttonsY = result.getClass().getDeclaredField("buttonsY");
            buttonsY.setAccessible(true);
            ((GuiMixMainMenu) mc.currentScreen).mouseClicked(
                    Math.round(mainSr.getScaledWidth() / 2F - 46F), Math.round(buttonsY.getFloat(result) + 11F), 0);
        } catch (ReflectiveOperationException e) {
            fail("MainScene layout not reachable: " + e);
        }
    }

    private static void fail(String reason) {
        System.out.println("[MixClient] MIXCLIENT_SMOKE_FAIL: " + reason);
        Minecraft.getMinecraft().shutdown();
    }

    private static void dumpTheme() {
        try {
            MixLogger.info("[uicapture] surface=" + mix.client.mixui.gui.modmenu.ModMenuTheme.surface()
                + " container=" + mix.client.mixui.gui.modmenu.ModMenuTheme.surfaceContainer()
                + " containerLow=" + mix.client.mixui.gui.modmenu.ModMenuTheme.surfaceContainerLow()
                + " onSurface=" + mix.client.mixui.gui.modmenu.ModMenuTheme.onSurface()
                + " onSurfaceVariant=" + mix.client.mixui.gui.modmenu.ModMenuTheme.onSurfaceVariant()
                + " primary=" + mix.client.mixui.gui.modmenu.ModMenuTheme.primary()
                + " isDark=" + mix.client.mixui.gui.modmenu.ModMenuTheme.isDark());
            Minecraft mc = Minecraft.getMinecraft();
            net.minecraft.client.gui.ScaledResolution sr = new net.minecraft.client.gui.ScaledResolution(mc);
            MixLogger.info("[uicapture] guiScale=" + sr.getScaleFactor() + " scaled=" + sr.getScaledWidth() + "x" + sr.getScaledHeight()
                + " display=" + mc.displayWidth + "x" + mc.displayHeight
                + " world=" + (mc.theWorld != null));
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    private static void openMenu(Minecraft mc) {

        if (!(mc.currentScreen instanceof GuiModMenu)) {
            mc.displayGuiScreen(Mix.getInstance().getApi().getModMenu());
            MixLogger.info("[uicapture] opened mod menu");
        }
    }

    private static void gotoCategory(Minecraft mc, Class<?> clazz) {

        if (!(mc.currentScreen instanceof GuiModMenu)) {
            MixLogger.info("[uicapture] not in menu, skip " + clazz.getSimpleName());
            return;
        }

        GuiModMenu menu = (GuiModMenu) mc.currentScreen;
        Category category = menu.getCategoryByClass(clazz);

        if (category != null) {
            menu.setCurrentCategory(category);
            MixLogger.info("[uicapture] category -> " + clazz.getSimpleName());
        }
    }

    private static void shot(String name) {

        Minecraft mc = Minecraft.getMinecraft();

        try {
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            MixLogger.info("[uicapture] saved " + name);
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }
}
