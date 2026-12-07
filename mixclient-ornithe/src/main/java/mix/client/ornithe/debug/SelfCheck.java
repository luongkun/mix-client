package mix.client.ornithe.debug;

import java.io.File;

import org.lwjgl.input.Keyboard;

import mix.client.ornithe.MixClientOrnithe;
import mix.client.ornithe.MixLite;
import mix.client.ornithe.gui.GuiEditHudLite;
import mix.client.ornithe.gui.GuiMixMainMenuLite;
import mix.client.ornithe.gui.GuiModMenuLite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

/**
 * Runs only with {@code -Dmixclient.ornithe.selfcheck=true}.
 *
 * <p>Drives the ported group the way a player would — main menu, RShift panel,
 * toggling a module, then a flat world for the HUD — and saves a screenshot at
 * each step so the Argentum/OpenGL run leaves visual evidence instead of just a green
 * build. Ends with {@code MIXCLIENT_ORNITHE_SELFCHECK_OK} and shuts the client
 * down, so a harness can wait on the marker.</p>
 */
public final class SelfCheck {

    private static final boolean ENABLED = Boolean.getBoolean("mixclient.ornithe.selfcheck");
    private static final int MENU_STEP = 40;
    private static final int MODMENU_STEP = 60;
    private static final int TOGGLE_STEP = 80;
    private static final int WORLD_STEP = 100;
    private static final int HUD_STEP = 260;
    private static final int EDITOR_STEP = 280;
    private static final int DRAG_STEP = 290;
    private static final int FINISH_STEP = 320;

    private static int step;
    private static boolean started;
    private static boolean hudLogged;
    private static boolean inspectorVerified;
    private static boolean editorVerified;
    private static EditorProbe editor;

    private static final class MenuProbe extends GuiModMenuLite {
        private int screenX(float designX) {
            float s = Math.max(0.28f, Math.min(0.95f, Math.min((width * 0.78f) / 760f, (height * 0.78f) / 468f)));
            float ox = (width - 760f * s) * 0.5f;
            return Math.round(ox + designX * s);
        }

        private int screenY(float designY) {
            float s = Math.max(0.28f, Math.min(0.95f, Math.min((width * 0.78f) / 760f, (height * 0.78f) / 468f)));
            float oy = (height - 468f * s) * 0.5f;
            return Math.round(oy + designY * s);
        }

        void searchClock() {
            mouseClicked(screenX(414f), screenY(25f), 0);
            for (char ch : "clock".toCharArray()) keyTyped(ch, 0);
        }

        void selectClock() {
            /* Left-click first Silent 4-col card's bottom Enabled/Disabled pill toggles Clock on */
            mouseClicked(screenX(161f), screenY(182f), 0);
        }

        void toggleClock() {
            /* Right-click first compact 4-col matte card opens Clock Settings inspector */
            mouseClicked(screenX(161f), screenY(146f), 1);
        }
    }

    private static final class EditorProbe extends GuiEditHudLite {
        EditorProbe(GuiScreen returnScreen) {
            super(returnScreen);
        }

        boolean dragClock(Minecraft mc) {
            MixLite mix = MixLite.get();
            int[] size = mix.measureWidget(mc, MixLite.Module.CLOCK);
            int x = mix.widgetX(MixLite.Module.CLOCK);
            int y = mix.widgetY(MixLite.Module.CLOCK);
            int targetX = (width - size[0]) / 2;
            mouseClicked(x + 3, y + 3, 0);
            mouseClickMove(targetX + 5, y + 5, 0, 16);
            boolean snapped = mix.widgetX(MixLite.Module.CLOCK) == targetX;
            mouseReleased(targetX + 5, y + 5, 0);
            keyTyped('\0', Keyboard.KEY_RIGHT);
            return snapped && mix.widgetX(MixLite.Module.CLOCK) == targetX + 1;
        }

        void finish() {
            mouseClicked(doneButtonCenterX(), doneButtonCenterY(), 0);
        }
    }

    private SelfCheck() {
    }

    public static boolean enabled() {
        return ENABLED;
    }

    public static void onStart(Minecraft mc) {
        if (!ENABLED) return;
        started = true;
        MixClientOrnithe.LOGGER.info("[selfcheck] armed (menu={}, modmenu={}, toggle={}, world={}, hud={}, finish={})",
                MENU_STEP, MODMENU_STEP, TOGGLE_STEP, WORLD_STEP, HUD_STEP, FINISH_STEP);
    }

    public static void tick(Minecraft mc) {
        if (!ENABLED || !started) return;
        step++;

        if (step == MENU_STEP) {
            if (!(mc.currentScreen instanceof GuiMixMainMenuLite)) return;
            shot(mc, "fabric-main-menu");
        } else if (step == MODMENU_STEP) {
            mc.displayGuiScreen(new MenuProbe());
        } else if (step == MODMENU_STEP + 5 && mc.currentScreen instanceof MenuProbe) {
            shot(mc, "fabric-module-list");
            ((MenuProbe) mc.currentScreen).searchClock();
        } else if (step == MODMENU_STEP + 10 && mc.currentScreen instanceof MenuProbe) {
            ((MenuProbe) mc.currentScreen).selectClock();
        } else if (step == TOGGLE_STEP && mc.currentScreen instanceof MenuProbe) {
            ((MenuProbe) mc.currentScreen).toggleClock();
            inspectorVerified = MixLite.get().isEnabled(MixLite.Module.CLOCK);
            MixClientOrnithe.LOGGER.info("[selfcheck] search and inspector toggle={}", inspectorVerified);
        } else if (step == TOGGLE_STEP + 5) {
            shot(mc, "fabric-module-inspector");
        } else if (step == WORLD_STEP) {
            launchFlatWorld(mc);
        } else if (step == HUD_STEP) {
            /* A spawned window has no focus, so setIngameFocus() fails and vanilla
               re-opens GuiIngameMenu. Clear the screen field directly for one clean
               HUD frame instead of fighting the focus handshake. */
            mc.currentScreen = null;
            shot(mc, "fabric-hud");
        } else if (step == EDITOR_STEP && mc.theWorld != null) {
            editor = new EditorProbe(new GuiModMenuLite());
            mc.displayGuiScreen(editor);
        } else if (step == DRAG_STEP && mc.currentScreen == editor && editor != null) {
            editorVerified = editor.dragClock(mc);
        } else if (step == DRAG_STEP + 5 && mc.currentScreen == editor && editor != null) {
            shot(mc, "fabric-hud-editor");
        } else if (step == DRAG_STEP + 10 && mc.currentScreen == editor && editor != null) {
            editor.finish();
            editorVerified &= mc.currentScreen instanceof GuiModMenuLite;
            MixClientOrnithe.LOGGER.info("[selfcheck] HUD editor snap, nudge and return={}", editorVerified);
        } else if (step == FINISH_STEP) {
            boolean ok = hudLogged && inspectorVerified && editorVerified;
            MixClientOrnithe.LOGGER.info("[selfcheck] modules={} hudDrawn={} world={}",
                    MixLite.get().enabledSummary(), hudLogged, mc.theWorld != null);
            if (ok) {
                MixClientOrnithe.LOGGER.info("[MixClient] MIXCLIENT_ORNITHE_SELFCHECK_OK");
            } else {
                MixClientOrnithe.LOGGER.info("[MixClient] MIXCLIENT_ORNITHE_SELFCHECK_INCOMPLETE");
            }
            shutdown(mc);
        }
    }

    public static void noteHudDrawn() {
        if (!ENABLED || hudLogged) return;
        hudLogged = true;
        MixClientOrnithe.LOGGER.info("[selfcheck] HUD drawn in world (GuiIngame.renderGameOverlay)");
    }

    private static void launchFlatWorld(Minecraft mc) {
        if (mc.theWorld != null) return;
        try {
            WorldSettings settings = new WorldSettings(4321L, WorldSettings.getGameTypeById(1), true, false, WorldType.FLAT);
            settings.setWorldName("ornithe-selfcheck");
            settings.enableCommands();
            mc.launchIntegratedServer("ornithe-selfcheck", "ornithe-selfcheck", settings);
            MixClientOrnithe.LOGGER.info("[selfcheck] launching flat world");
        } catch (Throwable error) {
            MixClientOrnithe.LOGGER.warn("[selfcheck] world launch failed", error);
        }
    }

    private static void shot(Minecraft mc, String name) {
        try {
            File dir = mc.mcDataDir;
            ScreenShotHelper.saveScreenshot(dir, name + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            MixClientOrnithe.LOGGER.info("[selfcheck] saved screenshots/{}.png", name);
        } catch (Throwable error) {
            MixClientOrnithe.LOGGER.warn("[selfcheck] screenshot {} failed", name, error);
        }
    }

    private static void shutdown(Minecraft mc) {
        try {
            new Thread(() -> {
                try {
                    Thread.sleep(600L);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                mc.shutdown();
            }, "MixClient-SelfCheck-Shutdown").start();
        } catch (Throwable error) {
            MixClientOrnithe.LOGGER.warn("[selfcheck] shutdown failed", error);
        }
    }
}
