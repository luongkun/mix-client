package mix.client.ornithe.gui;

import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.ToastManager;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * Ported Hypixel Quick Play launcher for Mix Client (Ornithe Fabric).
 */
public class GuiQuickPlayLite extends GuiScreen {

    private static final String[][] GAMES = {
            { "BedWars Solo", "/play bedwars_eight_one", "8 Teams · 1v1" },
            { "BedWars 4v4v4v4", "/play bedwars_four_four", "4 Teams · Squad" },
            { "SkyWars Solo", "/play skywars_solo_insane", "Insane Mode" },
            { "Classic Duels", "/play duels_classic_duel", "1v1 Rod & Sword" },
            { "Bridge Duels", "/play duels_bridge_duel", "1v1 Bridge" },
            { "Sumo Duels", "/play duels_sumo_duel", "1v1 Knockback" },
            { "The Pit", "/play pit", "FFA Arena" },
            { "SkyBlock", "/play skyblock", "RPG Hub" },
            { "Requeue / Lobby", "/l", "Return to Lobby" }
    };

    private final UiRenderer ui = new GlCompatUiRenderer();
    private float px, py, pw, ph;

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        ui.setScissorTransform(0, 0, 1);
        ui.rect(0, 0, width, height, 0x55080B12);

        pw = Math.min(360, width - 24);
        ph = 210;
        px = (width - pw) * 0.5f;
        py = (height - ph) * 0.5f;

        ui.dropShadow(px, py, pw, ph, 10, 12, 4, 0x77000000);
        ui.glassCard(px, py, pw, ph, 10, false, false, 0.96f);
        ui.titleText("Quick Play", px + 14, py + 12, UiTheme.TEXT, false);
        ui.smallText("Click any mode to join instantly  ·  ESC to close", px + 14, py + 29, UiTheme.TEXT_MUTED, false);

        int cols = 3;
        float gap = 8f;
        float cardW = (pw - 28f - gap * (cols - 1)) / cols;
        float cardH = 44f;
        float startY = py + 48f;

        for (int i = 0; i < GAMES.length; i++) {
            int col = i % cols;
            int row = i / cols;
            float cx = px + 14f + col * (cardW + gap);
            float cy = startY + row * (cardH + gap);
            boolean hov = mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH;
            ui.glassCard(cx, cy, cardW, cardH, 6f, hov, false, 0.92f);
            if (hov) ui.roundedOutline(cx, cy, cardW, cardH, 6f, UiTheme.accent());
            ui.text(GAMES[i][0], cx + 8f, cy + 10f, hov ? UiTheme.accent() : UiTheme.TEXT, false);
            ui.smallText(GAMES[i][2], cx + 8f, cy + 25f, UiTheme.TEXT_MUTED, false);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0) return;
        int cols = 3;
        float gap = 8f;
        float cardW = (pw - 28f - gap * (cols - 1)) / cols;
        float cardH = 44f;
        float startY = py + 48f;

        for (int i = 0; i < GAMES.length; i++) {
            int col = i % cols;
            int row = i / cols;
            float cx = px + 14f + col * (cardW + gap);
            float cy = startY + row * (cardH + gap);
            if (mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH) {
                if (mc != null && mc.thePlayer != null) {
                    mc.thePlayer.sendChatMessage(GAMES[i][1]);
                    ToastManager.push(ToastManager.Type.SUCCESS, "Quick Play", GAMES[i][0] + " (" + GAMES[i][1] + ")");
                }
                mc.displayGuiScreen(null);
                return;
            }
        }
        if (mouseX < px || mouseX > px + pw || mouseY < py || mouseY > py + ph) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(null);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
