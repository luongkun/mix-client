package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.gui.GuiEditHudLite;
import mix.client.ornithe.gui.GuiModMenuLite;
import mix.client.ornithe.gui.OrnitheClientBridge;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.ToastManager;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.client.multiplayer.ServerData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Silent-Client-style ESC Pause Menu:
 * Brand logo + MIX CLIENT header, tightly stacked 6-row center buttons
 * (including Multiplayer, Mod Options, pastel-red Disconnect), bottom-left
 * Reload Resources, and bottom-center 5-icon Quick Dock.
 */
@Mixin(GuiIngameMenu.class)
public abstract class MixinGuiIngameMenu extends GuiScreen {

    @Unique
    private static final GlCompatUiRenderer MIXCLIENT_PAUSE_UI = new GlCompatUiRenderer();
    @Unique
    private static final String[] DOCK_ICONS = { "modules", "hud", "cosmetics", "profile", "sliders" };
    @Unique
    private boolean mixclient$confirmArmed;
    @Unique
    private int mixclient$stackTopY;

    @Inject(method = "initGui", at = @At("TAIL"))
    private void mixclient$layoutSilentPause(CallbackInfo ci) {
        mixclient$confirmArmed = false;
        int cx = this.width / 2;
        int rowStep = 24;
        int totalH = 6 * 20 + 5 * 4;
        int topY = (this.height - totalH) / 2 + 12;
        mixclient$stackTopY = topY;

        for (GuiButton b : this.buttonList) {
            if (b.id == 4) { // Back to Game
                b.xPosition = cx - 100; b.yPosition = topY;
            } else if (b.id == 5) { // Achievements
                b.xPosition = cx - 100; b.yPosition = topY + rowStep;
            } else if (b.id == 6) { // Statistics
                b.xPosition = cx + 2; b.yPosition = topY + rowStep;
            } else if (b.id == 0) { // Options...
                b.xPosition = cx - 100; b.yPosition = topY + rowStep * 3;
            } else if (b.id == 7) { // Open to LAN
                b.xPosition = cx + 2; b.yPosition = topY + rowStep * 3;
            } else if (b.id == 1) { // Disconnect / Save and Quit
                b.xPosition = cx - 100; b.yPosition = topY + rowStep * 5;
            }
        }

        // Row 3: Multiplayer (full width)
        this.buttonList.add(new GuiButton(905, cx - 100, topY + rowStep * 2, 200, 20, "Multiplayer"));
        // Row 5: Mod Options... (full width)
        this.buttonList.add(new GuiButton(901, cx - 100, topY + rowStep * 4, 200, 20, "Mod Options..."));
        // Bottom-left: Reload Resources
        this.buttonList.add(new GuiButton(906, 10, this.height - 28, 108, 20, "Reload Resources"));

        // Bottom-center 5-icon Quick Dock
        int dockSize = 22;
        int dockGap = 6;
        int dockW = DOCK_ICONS.length * dockSize + (DOCK_ICONS.length - 1) * dockGap;
        int dockX = cx - dockW / 2;
        int dockY = this.height - 30;
        for (int i = 0; i < DOCK_ICONS.length; i++) {
            this.buttonList.add(new GuiButton(910 + i, dockX + i * (dockSize + dockGap), dockY, dockSize, dockSize, ""));
        }
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void mixclient$drawSilentPause(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        this.drawDefaultBackground();

        // Brand Logo + MIX CLIENT title centered above stack
        String title = "MIX CLIENT";
        float logoSz = 18.0F;
        int titleW = MIXCLIENT_PAUSE_UI.titleWidth(title);
        float totalW = logoSz + 7.0F + titleW;
        float bx = (this.width - totalW) * 0.5F;
        float by = mixclient$stackTopY - 28.0F;
        MIXCLIENT_PAUSE_UI.brandAppIcon(bx, by, logoSz, 1.0F);
        MIXCLIENT_PAUSE_UI.titleText(title, bx + logoSz + 7.0F, by + 3.0F, 0xFFFFFFFF, false);

        super.drawScreen(mouseX, mouseY, partialTicks);

        // Draw crisp icons inside the 5 bottom-center dock buttons
        boolean light = GuiModMenuLite.isLightMode();
        int iconCol = light ? 0xFF18191F : 0xFFEAECEF;
        for (GuiButton b : this.buttonList) {
            if (b.id >= 910 && b.id < 910 + DOCK_ICONS.length) {
                int idx = b.id - 910;
                MIXCLIENT_PAUSE_UI.icon(DOCK_ICONS[idx], b.xPosition + 4.5F, b.yPosition + 4.5F, 13.0F, iconCol);
            }
        }
        ci.cancel();
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
    private void mixclient$handlePauseActions(GuiButton button, CallbackInfo ci) {
        if (button == null) return;
        if (button.id == 901 || button.id == 910) {
            this.mc.displayGuiScreen(new GuiModMenuLite(OrnitheClientBridge.get(), GuiModMenuLite.Tab.MODULES));
            ci.cancel();
            return;
        }
        if (button.id == 911) {
            this.mc.displayGuiScreen(new GuiEditHudLite(this));
            ci.cancel();
            return;
        }
        if (button.id == 912) {
            this.mc.displayGuiScreen(new GuiModMenuLite(OrnitheClientBridge.get(), GuiModMenuLite.Tab.WARDROBE));
            ci.cancel();
            return;
        }
        if (button.id == 913) {
            this.mc.displayGuiScreen(new GuiModMenuLite(OrnitheClientBridge.get(), GuiModMenuLite.Tab.PROFILES));
            ci.cancel();
            return;
        }
        if (button.id == 914) {
            this.mc.displayGuiScreen(new GuiModMenuLite(OrnitheClientBridge.get(), GuiModMenuLite.Tab.SETTINGS));
            ci.cancel();
            return;
        }
        if (button.id == 905) {
            this.mc.displayGuiScreen(new GuiMultiplayer(this));
            ci.cancel();
            return;
        }
        if (button.id == 906) {
            this.mc.refreshResources();
            ToastManager.push(ToastManager.Type.INFO, "Resources", "Reloaded resource packs", 1800L);
            ci.cancel();
            return;
        }
        if (button.id == 1
                && MixLite.get().isEnabled(MixLite.Module.CONFIRM_DISCONNECT)
                && this.mc != null && !this.mc.isIntegratedServerRunning()
                && !mixclient$confirmArmed) {
            mixclient$confirmArmed = true;
            button.displayString = "Confirm Disconnect?";
            ci.cancel();
        }
    }
}
