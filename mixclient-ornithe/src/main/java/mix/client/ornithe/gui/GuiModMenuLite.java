package mix.client.ornithe.gui;

import java.util.ArrayList;
import java.util.List;

import mix.client.ornithe.MixClientOrnithe;
import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.UiButton;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/**
 * Liquid Glass 2.0 Mod Menu for Ornithe Fabric + Vulkan.
 * Supports category tabs (All / HUD / PvP), 2-column card grid with scissor-clipped
 * mouse-wheel scrolling, live profile/accent indicators, and quick access to Edit HUD.
 */
public class GuiModMenuLite extends GuiScreen {

    private static final int MAX_PANEL_WIDTH = 412;
    private static final int MAX_PANEL_HEIGHT = 276;
    private static final int HEADER_HEIGHT = 48;
    private static final int TABS_HEIGHT = 24;
    private static final int FOOTER_HEIGHT = 32;
    private static final int CARD_HEIGHT = 30;
    private static final int CARD_GAP = 6;

    private final UiRenderer renderer = new GlCompatUiRenderer();
    private final List<UiButton> tabButtons = new ArrayList<>();
    private final List<ModuleCard> cards = new ArrayList<>();

    private MixLite.Category selectedCategory = MixLite.Category.ALL;
    private UiButton editHudButton;
    private UiButton closeButton;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private int listTop;
    private int listHeight;
    private int scrollY;
    private int maxScroll;

    private static final class ModuleCard {
        final MixLite.Module module;
        final UiButton button;
        final int col;
        final int row;

        ModuleCard(MixLite.Module module, UiButton button, int col, int row) {
            this.module = module;
            this.button = button;
            this.col = col;
            this.row = row;
        }
    }

    @Override
    public void initGui() {
        MixLite.get().init();
        panelWidth = Math.min(MAX_PANEL_WIDTH, Math.max(280, width - 32));
        panelHeight = Math.min(MAX_PANEL_HEIGHT, Math.max(190, height - 28));
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;
        listTop = panelY + HEADER_HEIGHT + TABS_HEIGHT + 4;
        listHeight = Math.max(60, panelHeight - HEADER_HEIGHT - TABS_HEIGHT - FOOTER_HEIGHT - 8);

        buildTabs();
        rebuildCards();

        int footerBtnY = panelY + panelHeight - 25;
        boolean inWorld = mc.theWorld != null;
        editHudButton = new UiButton("Edit HUD", UiButton.Style.PRIMARY, () -> mc.displayGuiScreen(new GuiEditHudLite()))
                .bounds(panelX + panelWidth - 158, footerBtnY, 74, 18)
                .enabled(inWorld);
        closeButton = new UiButton("Close", UiButton.Style.PRIMARY, () -> mc.displayGuiScreen(null))
                .bounds(panelX + panelWidth - 78, footerBtnY, 66, 18);

        MixClientOrnithe.LOGGER.info("[MixClient] mod menu opened ({}x{})", width, height);
    }

    private void buildTabs() {
        tabButtons.clear();
        int tx = panelX + 12;
        int ty = panelY + HEADER_HEIGHT + 2;
        for (MixLite.Category cat : MixLite.Category.values()) {
            int tw = Math.max(46, renderer.textWidth(cat.label) + 18);
            tabButtons.add(new UiButton(cat.label, UiButton.Style.CHIP, () -> {
                selectedCategory = cat;
                scrollY = 0;
                rebuildCards();
            }).bounds(tx, ty, tw, 18).toggled(cat == selectedCategory));
            tx += tw + 6;
        }
    }

    private void rebuildCards() {
        cards.clear();
        int idx = 0;
        for (MixLite.Module module : MixLite.Module.values()) {
            if (selectedCategory != MixLite.Category.ALL && module.category != selectedCategory) {
                continue;
            }
            int col = idx % 2;
            int row = idx / 2;
            UiButton button = new UiButton(module.label, module.description, UiButton.Style.TOGGLE,
                    () -> MixLite.get().toggle(module))
                    .toggled(MixLite.get().isEnabled(module));
            cards.add(new ModuleCard(module, button, col, row));
            idx++;
        }
        int totalRows = (cards.size() + 1) / 2;
        int contentHeight = totalRows == 0 ? 0 : totalRows * (CARD_HEIGHT + CARD_GAP) - CARD_GAP;
        maxScroll = Math.max(0, contentHeight - listHeight);
        scrollY = Math.max(0, Math.min(maxScroll, scrollY));
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && maxScroll > 0) {
            scrollY += wheel > 0 ? -18 : 18;
            scrollY = Math.max(0, Math.min(maxScroll, scrollY));
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        renderer.rect(0, 0, width, height, UiTheme.DIM);
        renderer.roundedRect(panelX, panelY, panelWidth, panelHeight, 8f, UiTheme.SURFACE_OPAQUE);
        renderer.roundedOutline(panelX, panelY, panelWidth, panelHeight, 8f, UiTheme.GLASS_BORDER);
        renderer.hGradient(panelX + 8, panelY + 1, panelWidth - 16, 2, UiTheme.accent(), UiTheme.accentSecondary());

        /* Header */
        renderer.text(MixLite.NAME, panelX + 14, panelY + 12, UiTheme.TEXT, true);
        String meta = "Profile: " + MixLite.get().profileName() + "  ·  " + UiTheme.accentId().toUpperCase();
        renderer.text(meta, panelX + 14, panelY + 26, UiTheme.TEXT_FAINT, false);
        String count = MixLite.get().moduleCountLabel();
        int countW = renderer.textWidth(count) + 12;
        renderer.roundedRect(panelX + panelWidth - 14 - countW, panelY + 12, countW, 15, 7f, UiTheme.accentSoft());
        renderer.textCentered(count, panelX + panelWidth - 14 - countW / 2f, panelY + 16, UiTheme.accent(), false);

        /* Divider */
        renderer.rect(panelX + 12, panelY + HEADER_HEIGHT - 3, panelWidth - 24, 1, 0x1AFFFFFF);

        /* Category chips */
        MixLite.Category[] cats = MixLite.Category.values();
        for (int i = 0; i < tabButtons.size(); i++) {
            tabButtons.get(i).toggled(cats[i] == selectedCategory).render(renderer, mouseX, mouseY);
        }

        /* Clipped 2-column module grid */
        int cardW = (panelWidth - 24 - CARD_GAP) / 2;
        boolean mouseInList = mouseX >= panelX + 10 && mouseX <= panelX + panelWidth - 10
                && mouseY >= listTop && mouseY <= listTop + listHeight;
        int hoverX = mouseInList ? mouseX : -10000;
        int hoverY = mouseInList ? mouseY : -10000;

        renderer.pushScissor(panelX + 10, listTop, panelWidth - 20, listHeight);
        for (ModuleCard card : cards) {
            int cx = panelX + 12 + card.col * (cardW + CARD_GAP);
            int cy = listTop + card.row * (CARD_HEIGHT + CARD_GAP) - scrollY;
            if (cy + CARD_HEIGHT < listTop || cy > listTop + listHeight) continue;
            card.button.bounds(cx, cy, cardW, CARD_HEIGHT)
                    .toggled(MixLite.get().isEnabled(card.module))
                    .render(renderer, hoverX, hoverY);
        }
        renderer.popScissor();

        /* Scrollbar indicator */
        if (maxScroll > 0) {
            int trackX = panelX + panelWidth - 6;
            int thumbH = Math.max(18, (int) (listHeight * (listHeight / (float) (listHeight + maxScroll))));
            int thumbY = listTop + (int) ((listHeight - thumbH) * (scrollY / (float) maxScroll));
            renderer.roundedRect(trackX, listTop, 2, listHeight, 1f, 0x1AFFFFFF);
            renderer.roundedRect(trackX, thumbY, 2, thumbH, 1f, UiTheme.accentDim());
        }

        /* Footer */
        renderer.rect(panelX + 12, panelY + panelHeight - FOOTER_HEIGHT, panelWidth - 24, 1, 0x1AFFFFFF);
        renderer.text("RShift / Esc to close  ·  Scroll for more", panelX + 14, panelY + panelHeight - 20, UiTheme.TEXT_FAINT, false);
        editHudButton.render(renderer, mouseX, mouseY);
        closeButton.render(renderer, mouseX, mouseY);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (editHudButton.mouseClicked(mouseX, mouseY, mouseButton)) return;
        if (closeButton.mouseClicked(mouseX, mouseY, mouseButton)) return;
        for (UiButton tab : tabButtons) {
            if (tab.mouseClicked(mouseX, mouseY, mouseButton)) return;
        }
        if (mouseY < listTop || mouseY > listTop + listHeight) return;
        for (ModuleCard card : cards) {
            if (card.button.mouseClicked(mouseX, mouseY, mouseButton)) return;
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == Keyboard.KEY_RSHIFT) {
            mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
