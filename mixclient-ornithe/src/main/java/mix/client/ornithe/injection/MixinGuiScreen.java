package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.gui.GuiEditHudLite;
import mix.client.ornithe.gui.GuiMixMainMenuLite;
import mix.client.ornithe.gui.GuiModMenuLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from OneClient's {@code LegacyGuiBlur}:
 * renders real GPU 4-pass separable Gaussian blur behind vanilla in-game screens
 * (Inventory, Chests, Pause Menu, Options, Controls).
 */
@Mixin(GuiScreen.class)
public abstract class MixinGuiScreen {

    @Shadow
    public Minecraft mc;

    @Shadow
    public int width;

    @Shadow
    public int height;

    @Unique
    private static final GlCompatUiRenderer MIXCLIENT_BLUR_UI = new GlCompatUiRenderer();

    @Inject(method = "drawWorldBackground", at = @At("HEAD"), cancellable = true)
    private void mixclient$legacyGuiBlur(int tint, CallbackInfo ci) {
        if (this.mc == null || this.mc.theWorld == null) return;
        Object self = this;
        if (self instanceof GuiModMenuLite || self instanceof GuiMixMainMenuLite || self instanceof GuiEditHudLite) {
            return;
        }
        if (MixLite.get().isEnabled(MixLite.Module.INVENTORY_TWEAKS) && MixLite.get().inventoryCleanBg()
                && self instanceof net.minecraft.client.gui.inventory.GuiContainer) {
            MIXCLIENT_BLUR_UI.rect(0, 0, this.width, this.height, 0x380B0E17);
            ci.cancel();
            return;
        }
        if (!MixLite.get().isEnabled(MixLite.Module.GUI_BG_BLUR)) return;
        MIXCLIENT_BLUR_UI.setScissorTransform(0.0F, 0.0F, 1.0F);
        if (MIXCLIENT_BLUR_UI.captureBackdrop()
                && MIXCLIENT_BLUR_UI.frostedGlass(0, 0, this.width, this.height, 0.0F, 1.0F, 1.02F, 14.0F, MixLite.get().guiBlurTintArgb())) {
            ci.cancel();
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void mixclient$musicCardClick(int mouseX, int mouseY, int mouseButton, CallbackInfo ci) {
        if (mouseButton != 0 || this.mc == null || this.mc.theWorld == null) return;
        Object self = this;
        if (self instanceof GuiModMenuLite || self instanceof GuiMixMainMenuLite || self instanceof GuiEditHudLite) {
            return;
        }
        if (mix.client.ornithe.media.NeonLyricsOverlay.handleCardClick(mouseX, mouseY)) {
            ci.cancel();
        }
    }
}
