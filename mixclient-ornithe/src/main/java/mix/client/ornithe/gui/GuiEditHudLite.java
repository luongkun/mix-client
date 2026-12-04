package mix.client.ornithe.gui;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.UiButton;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

/**
 * Interactive drag-and-drop HUD layout editor for Ornithe Fabric + Vulkan.
 * Supports magnetic center-axis snap guides in the synced Accent color and
 * per-profile layout persistence.
 */
public class GuiEditHudLite extends GuiScreen {

    private static final int SNAP_THRESHOLD = 5;

    private final UiRenderer renderer = new GlCompatUiRenderer();
    private UiButton resetButton;
    private UiButton menuButton;
    private UiButton doneButton;

    private MixLite.Module dragging;
    private int dragOffsetX;
    private int dragOffsetY;
    private boolean snappedX;
    private boolean snappedY;

    @Override
    public void initGui() {
        MixLite.get().init();
        int barW = 228;
        int barX = (width - barW) / 2;
        int barY = height - 30;
        resetButton = new UiButton("Reset Layout", UiButton.Style.PRIMARY, () -> MixLite.get().resetHudLayout())
                .bounds(barX, barY, 84, 18);
        menuButton = new UiButton("Mod Menu", UiButton.Style.PRIMARY, () -> mc.displayGuiScreen(new GuiModMenuLite()))
                .bounds(barX + 88, barY, 72, 18);
        doneButton = new UiButton("Done", UiButton.Style.PRIMARY, () -> mc.displayGuiScreen(null))
                .bounds(barX + 164, barY, 64, 18);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        renderer.rect(0, 0, width, height, 0x5506070B);

        /* Update dragged widget position with magnetic center snap */
        snappedX = false;
        snappedY = false;
        if (dragging != null) {
            int[] size = MixLite.get().measureWidget(mc, dragging);
            int w = size[0];
            int h = size[1];
            int nx = Math.max(2, Math.min(width - w - 2, mouseX - dragOffsetX));
            int ny = Math.max(2, Math.min(height - h - 2, mouseY - dragOffsetY));
            int centerX = width / 2;
            int centerY = height / 2;
            if (Math.abs((nx + w / 2) - centerX) <= SNAP_THRESHOLD) {
                nx = centerX - w / 2;
                snappedX = true;
            }
            if (Math.abs((ny + h / 2) - centerY) <= SNAP_THRESHOLD) {
                ny = centerY - h / 2;
                snappedY = true;
            }
            MixLite.get().setWidgetPos(dragging, nx, ny);
        }

        /* Draw center snap guides when active */
        if (snappedX) {
            renderer.rect(width / 2f, 0, 1, height, UiTheme.accent());
        }
        if (snappedY) {
            renderer.rect(0, height / 2f, width, 1, UiTheme.accent());
        }

        /* Draw enabled HUD widgets */
        MixLite.Module hovered = widgetAt(mouseX, mouseY);
        for (MixLite.Module module : MixLite.Module.values()) {
            if (!module.hudWidget || !MixLite.get().isEnabled(module)) continue;
            MixLite.get().drawWidget(mc, module, module == dragging, module == hovered);
        }

        /* Floating top inspector pill */
        String header = dragging != null
                ? dragging.label + "  (" + MixLite.get().widgetX(dragging) + ", " + MixLite.get().widgetY(dragging) + ")"
                : "Edit HUD  ·  Drag widgets to move  ·  Profile: " + MixLite.get().profileName();
        int pillW = renderer.textWidth(header) + 20;
        int pillX = (width - pillW) / 2;
        renderer.glassCard(pillX, 8, pillW, 18, 9f, false, dragging != null);
        renderer.textCentered(header, width / 2f, 13, UiTheme.TEXT, false);

        /* Floating bottom toolbar */
        int barW = 240;
        renderer.glassCard((width - barW) / 2f, height - 35, barW, 28, 7f, false, false);
        resetButton.render(renderer, mouseX, mouseY);
        menuButton.render(renderer, mouseX, mouseY);
        doneButton.render(renderer, mouseX, mouseY);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (resetButton.mouseClicked(mouseX, mouseY, mouseButton)) return;
        if (menuButton.mouseClicked(mouseX, mouseY, mouseButton)) return;
        if (doneButton.mouseClicked(mouseX, mouseY, mouseButton)) return;
        if (mouseButton != 0) return;

        MixLite.Module hit = widgetAt(mouseX, mouseY);
        if (hit != null) {
            dragging = hit;
            dragOffsetX = mouseX - MixLite.get().widgetX(hit);
            dragOffsetY = mouseY - MixLite.get().widgetY(hit);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (dragging != null) {
            dragging = null;
            MixLite.get().saveConfig();
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            MixLite.get().saveConfig();
            mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private MixLite.Module widgetAt(int mouseX, int mouseY) {
        MixLite.Module[] values = MixLite.Module.values();
        for (int i = values.length - 1; i >= 0; i--) {
            MixLite.Module module = values[i];
            if (!module.hudWidget || !MixLite.get().isEnabled(module)) continue;
            int[] size = MixLite.get().measureWidget(mc, module);
            int x = MixLite.get().widgetX(module);
            int y = MixLite.get().widgetY(module);
            if (mouseX >= x && mouseX <= x + size[0] && mouseY >= y && mouseY <= y + size[1]) {
                return module;
            }
        }
        return null;
    }
}
