package mix.client.mixui.injection.mixin.mixins.gui;

import java.awt.Color;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.GuiEditHUD;
import mix.client.mixui.gui.GuiWardrobe;
import mix.client.mixui.gui.MixLogo;
import mix.client.mixui.gui.modmenu.GuiModMenu;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiScreen;

/**
 * Silent-Client-style ESC Pause Menu for Forge:
 * Clean 6-row center stack (no Forge duplicate Mod Options overlap or wide Open-to-LAN),
 * Mix Client vector logo + smooth client font header, bottom-left Reload Resources,
 * and bottom-center Quick Dock.
 */
@Mixin(GuiIngameMenu.class)
public abstract class MixinGuiIngameMenu extends GuiScreen {

    @Unique
    private int mixclient$stackTopY;

    @Inject(method = "initGui", at = @At("TAIL"))
    private void mixclient$layoutSilentPause(CallbackInfo ci) {
        int cx = this.width / 2;
        int rowStep = 24;
        int totalH = 5 * 20 + 4 * 4;
        int topY = (this.height - totalH) / 2 + 12;
        mixclient$stackTopY = topY;

        boolean lanEnabled = this.mc != null && this.mc.isSingleplayer() && !this.mc.getIntegratedServer().getPublic();
        String disconnectLabel = (this.mc != null && this.mc.isIntegratedServerRunning())
                ? "Save and Quit to Title"
                : "Disconnect";

        // Rebuild button list cleanly so Forge's injected id=12 / oversized id=7 never overlap
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(4, cx - 100, topY, 200, 20, "Back to Game"));
        this.buttonList.add(new GuiButton(5, cx - 100, topY + rowStep, 98, 20, "Achievements"));
        this.buttonList.add(new GuiButton(6, cx + 2, topY + rowStep, 98, 20, "Statistics"));
        this.buttonList.add(new GuiButton(905, cx - 100, topY + rowStep * 2, 200, 20, "Multiplayer"));
        this.buttonList.add(new GuiButton(0, cx - 100, topY + rowStep * 3, 98, 20, "Options..."));
        GuiButton lanBtn = new GuiButton(7, cx + 2, topY + rowStep * 3, 98, 20, "Open to LAN");
        lanBtn.enabled = lanEnabled;
        this.buttonList.add(lanBtn);
        this.buttonList.add(new GuiButton(1, cx - 100, topY + rowStep * 4, 200, 20, disconnectLabel));

        // Bottom-left: Reload Resources
        this.buttonList.add(new GuiButton(906, 10, this.height - 28, 108, 20, "Reload Resources"));

        // Bottom-center quick dock: Modules | Edit HUD | Wardrobe
        int dockW = 76;
        int gap = 6;
        int startX = cx - (dockW * 3 + gap * 2) / 2;
        int dockY = this.height - 28;
        this.buttonList.add(new GuiButton(910, startX, dockY, dockW, 20, "Modules"));
        this.buttonList.add(new GuiButton(911, startX + dockW + gap, dockY, dockW, 20, "Edit HUD"));
        this.buttonList.add(new GuiButton(912, startX + (dockW + gap) * 2, dockY, dockW, 20, "Wardrobe"));
    }

    @Inject(method = "drawScreen", at = @At("HEAD"), cancellable = true)
    private void mixclient$drawSilentPause(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        this.drawDefaultBackground();

        Mix mix = Mix.getInstance();
        NanoVGManager nvg = mix != null ? mix.getNanoVGManager() : null;
        if (nvg != null) {
            final float cx = this.width * 0.5F;
            final float headerY = mixclient$stackTopY - 18.0F;
            nvg.setupAndDraw(() -> {
                String title = "MIX CLIENT";
                float titleW = nvg.getTextWidth(title, 15.0F, Fonts.DEMIBOLD);
                float logoSz = 18.0F;
                float totalW = logoSz + 7.0F + titleW;
                float startX = cx - totalW * 0.5F;
                MixLogo.draw(nvg, startX + logoSz * 0.5F, headerY, logoSz, 1.0F);
                nvg.drawTextMid(title, startX + logoSz + 7.0F, headerY, Color.WHITE, 15.0F, Fonts.DEMIBOLD);
            });
        } else {
            this.drawCenteredString(this.fontRendererObj, "MIX CLIENT", this.width / 2, mixclient$stackTopY - 22, 0xFFFFFF);
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
        ci.cancel();
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
    private void mixclient$handlePauseActions(GuiButton button, CallbackInfo ci) {
        if (button == null) return;
        if (button.id == 901 || button.id == 910) {
            this.mc.displayGuiScreen(new GuiModMenu());
            ci.cancel();
            return;
        }
        if (button.id == 911) {
            this.mc.displayGuiScreen(new GuiEditHUD(false));
            ci.cancel();
            return;
        }
        if (button.id == 912) {
            this.mc.displayGuiScreen(new GuiWardrobe(this));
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
            ci.cancel();
        }
    }
}
