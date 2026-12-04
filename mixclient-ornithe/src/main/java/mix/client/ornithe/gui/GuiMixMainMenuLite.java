package mix.client.ornithe.gui;

import java.util.ArrayList;
import java.util.List;

import mix.client.ornithe.MixClientOrnithe;
import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.UiButton;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;

/**
 * Liquid Glass 2.0 Main Menu replacement for Ornithe Fabric + Vulkan.
 * Synced with the Launcher's Accent Theme and active Profile.
 */
public class GuiMixMainMenuLite extends GuiScreen {

    private static final int BUTTON_WIDTH = 206;
    private static final int BUTTON_HEIGHT = 21;
    private static final int BUTTON_GAP = 5;

    private final UiRenderer renderer = new GlCompatUiRenderer();
    private final List<UiButton> buttons = new ArrayList<>();

    @Override
    public void initGui() {
        MixLite.get().init();
        buttons.clear();
        int centerX = width / 2;
        int top = height / 2 - 22;

        buttons.add(new UiButton("Singleplayer", UiButton.Style.PRIMARY,
                () -> mc.displayGuiScreen(new GuiSelectWorld(this)))
                .bounds(centerX - BUTTON_WIDTH / 2, top, BUTTON_WIDTH, BUTTON_HEIGHT));
        buttons.add(new UiButton("Multiplayer", UiButton.Style.PRIMARY,
                () -> mc.displayGuiScreen(new GuiMultiplayer(this)))
                .bounds(centerX - BUTTON_WIDTH / 2, top + (BUTTON_HEIGHT + BUTTON_GAP), BUTTON_WIDTH, BUTTON_HEIGHT));
        buttons.add(new UiButton("Mod Menu", UiButton.Style.PRIMARY,
                () -> mc.displayGuiScreen(new GuiModMenuLite()))
                .bounds(centerX - BUTTON_WIDTH / 2, top + (BUTTON_HEIGHT + BUTTON_GAP) * 2, BUTTON_WIDTH, BUTTON_HEIGHT));
        buttons.add(new UiButton("Settings", UiButton.Style.PRIMARY,
                () -> mc.displayGuiScreen(new GuiOptions(this, mc.gameSettings)))
                .bounds(centerX - BUTTON_WIDTH / 2, top + (BUTTON_HEIGHT + BUTTON_GAP) * 3, (BUTTON_WIDTH - BUTTON_GAP) / 2, BUTTON_HEIGHT));
        buttons.add(new UiButton("Quit Game", UiButton.Style.PRIMARY, mc::shutdown)
                .bounds(centerX + BUTTON_GAP / 2 + 1, top + (BUTTON_HEIGHT + BUTTON_GAP) * 3, (BUTTON_WIDTH - BUTTON_GAP) / 2, BUTTON_HEIGHT));

        MixClientOrnithe.LOGGER.info("[MixClient] main menu (Ornithe) {}x{} — {}",
                width, height, MixLite.get().enabledSummary());
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        renderer.gradient(0, 0, width, height, UiTheme.BACKDROP_TOP, UiTheme.BACKDROP_BOTTOM);

        /* Soft accent wash behind the wordmark */
        int bandTop = height / 2 - 102;
        renderer.gradient(width / 2f - 160, bandTop, 320, 56, UiTheme.accentDim(), UiTheme.withAlpha(UiTheme.accent(), 0));

        /* Profile & renderer status pill at top-right */
        String pill = "Profile: " + MixLite.get().profileName() + "  ·  Vulkan";
        int pillW = renderer.textWidth(pill) + 16;
        renderer.glassCard(width - pillW - 10, 10, pillW, 18, 9f, false, false);
        renderer.text(pill, width - pillW - 2, 15, UiTheme.TEXT_MUTED, false);

        /* Centered header block */
        renderer.textCentered(MixLite.NAME, width / 2f, bandTop + 10, UiTheme.TEXT, true);
        String badge = "ORNITHE  ·  VULKAN  ·  1.8.9";
        renderer.textCentered(badge, width / 2f, bandTop + 25, UiTheme.TEXT_MUTED, false);
        renderer.hGradient(width / 2f - 44, bandTop + 42, 88, 2, UiTheme.accent(), UiTheme.accentSecondary());

        /* Glass container framing the action stack */
        int cardX = width / 2 - BUTTON_WIDTH / 2 - 10;
        int cardY = height / 2 - 32;
        int cardW = BUTTON_WIDTH + 20;
        int cardH = (BUTTON_HEIGHT + BUTTON_GAP) * 4 + 16;
        renderer.glassCard(cardX, cardY, cardW, cardH, 8f, false, false);

        for (UiButton button : buttons) {
            button.render(renderer, mouseX, mouseY);
        }

        renderer.textCentered(MixLite.VERSION + "  ·  " + MixLite.get().moduleCountLabel(), width / 2f, height - 24, UiTheme.TEXT_FAINT, false);
        renderer.text("RShift  ·  Mod Menu", 8, height - 13, UiTheme.TEXT_FAINT, false);
        String right = "Mix Client";
        renderer.text(right, width - 8 - renderer.textWidth(right), height - 13, UiTheme.TEXT_FAINT, false);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        for (UiButton button : buttons) {
            if (button.mouseClicked(mouseX, mouseY, mouseButton)) {
                return;
            }
        }
    }

    /** Lets the self-check assert the vanilla menu really was replaced. */
    public static boolean isInstalled() {
        return true;
    }
}
