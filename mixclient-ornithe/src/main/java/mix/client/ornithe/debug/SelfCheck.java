package mix.client.ornithe.debug;

import java.io.File;

import mix.client.ornithe.MixClientOrnithe;
import mix.client.ornithe.MixLite;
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
 * each step so the Vulkan run leaves visual evidence instead of just a green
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
    private static final int FINISH_STEP = 300;

    private static int step;
    private static boolean started;
    private static boolean hudLogged;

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
            if (!(mc.currentScreen instanceof GuiMixMainMenuLite)) {
                mc.displayGuiScreen(new GuiMixMainMenuLite());
            }
            shot(mc, "ornithe-2.2-mainmenu");
        } else if (step == MODMENU_STEP) {
            mc.displayGuiScreen(new GuiModMenuLite());
            shot(mc, "ornithe-2.2-modmenu");
        } else if (step == TOGGLE_STEP) {
            MixLite.get().toggle(MixLite.Module.CLOCK);
            shot(mc, "ornithe-2.2-modmenu-toggled");
        } else if (step == WORLD_STEP) {
            launchFlatWorld(mc);
        } else if (step == HUD_STEP) {
            /* A spawned window has no focus, so setIngameFocus() fails and vanilla
               re-opens GuiIngameMenu. Clear the screen field directly for one clean
               HUD frame instead of fighting the focus handshake. */
            mc.currentScreen = null;
            shot(mc, "ornithe-2.2-hud");
        } else if (step == FINISH_STEP) {
            boolean ok = hudLogged;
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
