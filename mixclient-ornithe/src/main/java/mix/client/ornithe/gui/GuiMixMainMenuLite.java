package mix.client.ornithe.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.ToastManager;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSelectWorld;
import net.minecraft.client.renderer.GlStateManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;

/**
 * Minimal, zero-effect flat dark Main Menu for Mix Client (Ornithe).
 * No nebula shaders, no parallax, no springs, no blur, no drop shadows.
 */
public class GuiMixMainMenuLite extends GuiScreen {

    private static final Logger LOGGER = LogManager.getLogger("MixClient");

    private static final float DESIGN_W = 960.0F;
    private static final float DESIGN_H = 540.0F;
    private static final float CARD_WIDTH = 224.0F;
    private static final float ROW_HEIGHT = 27.0F;
    private static final float CARD_PAD = 6.0F;
    private static final float QUIT_DIVIDER_GAP = 9.0F;

    private static final int BG_SOLID = 0xFF0E1016;
    private static final int CARD_BG = 0xFF141821;
    private static final int CARD_BORDER = 0xFF232938;
    private static final int ROW_HOVER = 0xFF1D2330;
    private static final int QUIT_RED = 0xFFF0526A;
    private static final int QUIT_HOVER = 0x26F0526A;

    private static final String[] ACCENT_ORDER = {
            "pearl", "adapt", "azure", "violet", "mint", "rose", "glacier", "ocean_breeze", "spectrum"
    };

    private static final class MenuItem {
        final String icon;
        final String label;
        final String hint;
        final Runnable action;

        MenuItem(String icon, String label, String hint, Runnable action) {
            this.icon = icon;
            this.label = label;
            this.hint = hint;
            this.action = action;
        }
    }

    private final LiteBackend bridge;
    private final UiRenderer ui = new GlCompatUiRenderer();
    private final List<MenuItem> items = new ArrayList<>();

    private float viewW = DESIGN_W;
    private float viewH = DESIGN_H;
    private float viewScale = 1.0F;

    private float accountPillX, accountPillW, themeBtnX;

    public GuiMixMainMenuLite() {
        this(OrnitheClientBridge.get());
    }

    public GuiMixMainMenuLite(LiteBackend bridge) {
        this.bridge = bridge;
    }

    @Override
    public void initGui() {
        MixLite.get().init();
        computeMetrics();
        buildMenuItems();
        LOGGER.info("[MixClient] main menu (Ornithe) {}x{} — profile={} modules={}/{}",
                width, height, bridge.profileName(), countEnabled(), bridge.modules().size());
    }

    private void buildMenuItems() {
        items.clear();
        items.add(new MenuItem("singleplayer", "Singleplayer", "Worlds",
                () -> mc.displayGuiScreen(new GuiSelectWorld(this))));
        items.add(new MenuItem("multiplayer", "Multiplayer", "Servers",
                () -> mc.displayGuiScreen(new GuiMultiplayer(this))));
        items.add(new MenuItem("modules", "Mod Menu", bridge.modules().size() + " mods",
                () -> mc.displayGuiScreen(new GuiModMenuLite(bridge, GuiModMenuLite.Tab.MODULES))));
        items.add(new MenuItem("profile", "Profiles", bridge.profileName(),
                () -> mc.displayGuiScreen(new GuiModMenuLite(bridge, GuiModMenuLite.Tab.PROFILES))));
        items.add(new MenuItem("sliders", "Options", "Video",
                () -> mc.displayGuiScreen(new GuiOptions(this, mc.gameSettings))));
        items.add(new MenuItem("camera", "Gallery", "Shots",
                () -> mc.displayGuiScreen(new GuiModMenuLite(bridge, GuiModMenuLite.Tab.SCREENSHOTS))));
        items.add(new MenuItem("power", "Quit", "", () -> mc.shutdown()));
    }

    private void computeMetrics() {
        viewScale = Math.min(width / DESIGN_W, height / DESIGN_H);
        if (viewScale <= 0.1F) viewScale = 1.0F;
        viewW = width / viewScale;
        viewH = height / viewScale;
    }

    private boolean isQuitRow(int idx) {
        return idx == items.size() - 1;
    }

    private float getCardHeight() {
        return CARD_PAD * 2.0F + items.size() * ROW_HEIGHT + QUIT_DIVIDER_GAP;
    }

    private float getWordmarkBlockHeight() {
        return 38.0F;
    }

    private float getContentTopY() {
        return viewH * 0.5F - (getWordmarkBlockHeight() + getCardHeight()) * 0.5F;
    }

    private float getCardX() {
        return Math.round(viewW * 0.5F - CARD_WIDTH * 0.5F);
    }

    private float getCardY() {
        return Math.round(getContentTopY() + getWordmarkBlockHeight());
    }

    private float getRowY(int index) {
        float y = getCardY() + CARD_PAD + index * ROW_HEIGHT;
        if (isQuitRow(index)) y += QUIT_DIVIDER_GAP;
        return y;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        computeMetrics();
        float mx = mouseX / viewScale;
        float my = mouseY / viewScale;

        GlStateManager.pushMatrix();
        GlStateManager.scale(viewScale, viewScale, 1.0F);
        ui.setScissorTransform(0.0F, 0.0F, viewScale);

        /* 1. Flat Dark Solid Background — 1 quad, zero shaders */
        ui.rect(0.0F, 0.0F, viewW, viewH, BG_SOLID);

        /* 2. Minimal Brand Header (Icon + Wordmark + SODIUM tag) */
        float brandY = getContentTopY();
        String brand = bridge.clientName();
        String badge = "SODIUM";
        float logoSz = 20.0F;
        int bw = ui.smallWidth(badge) + 10;
        int brandW = ui.displayWidth(brand);
        float totalBrandW = logoSz + 8.0F + brandW + 6.0F + bw;
        float bx = Math.round((viewW - totalBrandW) * 0.5F);
        float logoY = brandY + (ui.displayHeight() - logoSz) * 0.5F - 1.0F;

        ui.brandAppIcon(bx, logoY, logoSz, 1.0F);
        ui.displayText(brand, bx + logoSz + 8.0F, brandY, UiTheme.TEXT, false);

        float tagX = Math.round(bx + logoSz + 8.0F + brandW + 6.0F);
        float tagY = brandY + 2.0F;
        ui.rect(tagX, tagY, bw, 13.0F, CARD_BG);
        ui.outline(tagX, tagY, bw, 13.0F, CARD_BORDER);
        ui.smallCentered(badge, tagX + bw * 0.5F, tagY + 2.5F, UiTheme.TEXT_MUTED, false);

        /* 3. Flat Minimal Menu Card */
        float cardX = getCardX();
        float cardY = getCardY();
        float cardH = getCardHeight();

        ui.rect(cardX, cardY, CARD_WIDTH, cardH, CARD_BG);
        ui.outline(cardX, cardY, CARD_WIDTH, cardH, CARD_BORDER);

        for (int i = 0; i < items.size(); i++) {
            MenuItem item = items.get(i);
            float ry = getRowY(i);
            boolean isQuit = isQuitRow(i);
            boolean hovered = inRect(mx, my, cardX + CARD_PAD, ry, CARD_WIDTH - CARD_PAD * 2.0F, ROW_HEIGHT);

            if (isQuit) {
                ui.rect(cardX + CARD_PAD + 6.0F, ry - 5.0F, CARD_WIDTH - (CARD_PAD + 6.0F) * 2.0F, 1.0F, CARD_BORDER);
            }

            if (hovered) {
                ui.rect(cardX + CARD_PAD, ry, CARD_WIDTH - CARD_PAD * 2.0F, ROW_HEIGHT, isQuit ? QUIT_HOVER : ROW_HOVER);
            }

            int iconCol = isQuit
                    ? (hovered ? QUIT_RED : UiTheme.TEXT_MUTED)
                    : (hovered ? UiTheme.accent() : UiTheme.TEXT_MUTED);
            int labelCol = isQuit
                    ? (hovered ? QUIT_RED : UiTheme.TEXT_MUTED)
                    : (hovered ? UiTheme.TEXT : 0xFFD0D6E2);

            ui.icon(item.icon, cardX + CARD_PAD + 10.0F, ry + (ROW_HEIGHT - 13.0F) * 0.5F, 13.0F, iconCol);
            ui.text(item.label, cardX + CARD_PAD + 28.0F, ry + (ROW_HEIGHT - ui.fontHeight()) * 0.5F + 0.5F, labelCol, false);

            if (!item.hint.isEmpty()) {
                int hw = ui.smallWidth(item.hint);
                ui.smallText(item.hint, cardX + CARD_WIDTH - CARD_PAD - 10.0F - hw,
                        ry + (ROW_HEIGHT - ui.smallHeight()) * 0.5F + 0.5F,
                        hovered ? UiTheme.TEXT_MUTED : UiTheme.TEXT_FAINT, false);
            }
        }

        /* 4. Top-Right Flat Account Pill + Accent Swatch */
        renderTopRightControls(mx, my);

        /* 5. Minimal Footer */
        String leftF = keyName(bridge.modMenuKeyCode()) + " | Mod Menu";
        ui.smallText(leftF, 14.0F, viewH - 16.0F, UiTheme.TEXT_FAINT, false);
        String midF = bridge.clientVersion() + " | " + countEnabled() + "/" + bridge.modules().size() + " modules";
        ui.smallCentered(midF, viewW * 0.5F, viewH - 16.0F, UiTheme.TEXT_FAINT, false);
        String rightF = bridge.clientName() + " | " + bridge.loaderTag();
        ui.smallText(rightF, viewW - 14.0F - ui.smallWidth(rightF), viewH - 16.0F, UiTheme.TEXT_FAINT, false);

        ui.setScissorTransform(0.0F, 0.0F, 1.0F);
        GlStateManager.popMatrix();

        ToastManager.render(ui);
    }

    private void renderTopRightControls(float mx, float my) {
        String player = bridge.playerName();
        String sessionSub = bridge.isOnlineSession() ? "Online" : "Offline";
        int textW = Math.max(ui.smallWidth(player), ui.smallWidth(sessionSub));
        accountPillW = 34.0F + textW + 12.0F;
        accountPillX = Math.round(viewW - 14.0F - accountPillW);
        themeBtnX = accountPillX - 6.0F - 28.0F;

        boolean accHov = inRect(mx, my, accountPillX, 12.0F, accountPillW, 28.0F);
        ui.rect(accountPillX, 12.0F, accountPillW, 28.0F, accHov ? ROW_HOVER : CARD_BG);
        ui.outline(accountPillX, 12.0F, accountPillW, 28.0F, CARD_BORDER);
        ui.playerHead(player, accountPillX + 5.0F, 17.0F, 18.0F, 1.0F);
        ui.smallText(player, accountPillX + 29.0F, 15.0F, UiTheme.TEXT, false);
        ui.smallText(sessionSub, accountPillX + 29.0F, 26.0F, UiTheme.TEXT_FAINT, false);

        boolean themeHov = inRect(mx, my, themeBtnX, 12.0F, 28.0F, 28.0F);
        ui.rect(themeBtnX, 12.0F, 28.0F, 28.0F, themeHov ? ROW_HOVER : CARD_BG);
        ui.outline(themeBtnX, 12.0F, 28.0F, 28.0F, CARD_BORDER);
        ui.rect(themeBtnX + 9.0F, 21.0F, 10.0F, 10.0F, UiTheme.accent());
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0) return;
        float mx = mouseX / viewScale;
        float my = mouseY / viewScale;

        if (inRect(mx, my, accountPillX, 12.0F, accountPillW, 28.0F)) {
            mc.displayGuiScreen(new GuiModMenuLite(bridge, GuiModMenuLite.Tab.PROFILES));
            return;
        }
        if (inRect(mx, my, themeBtnX, 12.0F, 28.0F, 28.0F)) {
            cycleNextAccent();
            return;
        }

        float cardX = getCardX();
        for (int i = 0; i < items.size(); i++) {
            if (inRect(mx, my, cardX + CARD_PAD, getRowY(i), CARD_WIDTH - CARD_PAD * 2.0F, ROW_HEIGHT)) {
                items.get(i).action.run();
                return;
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == bridge.modMenuKeyCode()) {
            mc.displayGuiScreen(new GuiModMenuLite(bridge));
        }
    }

    private void cycleNextAccent() {
        String cur = bridge.activeAccentId();
        int idx = 0;
        for (int i = 0; i < ACCENT_ORDER.length; i++) {
            if (ACCENT_ORDER[i].equalsIgnoreCase(cur)) {
                idx = (i + 1) % ACCENT_ORDER.length;
                break;
            }
        }
        bridge.applyAccent(ACCENT_ORDER[idx]);
        ToastManager.push(ToastManager.Type.INFO, "Accent Theme",
                ACCENT_ORDER[idx].substring(0, 1).toUpperCase(Locale.ROOT) + ACCENT_ORDER[idx].substring(1), 1600L);
    }

    private int countEnabled() {
        int c = 0;
        for (LiteBackend.ModuleEntry m : bridge.modules()) {
            if (m.isEnabled()) c++;
        }
        return c;
    }

    private static String keyName(int keyCode) {
        String name = Keyboard.getKeyName(keyCode);
        return name != null ? name : ("KEY_" + keyCode);
    }

    private static boolean inRect(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    public static boolean isInstalled() {
        return true;
    }
}
