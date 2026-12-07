package mix.client.ornithe.injection;

import mix.client.ornithe.gui.GuiModMenuLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiOptionButton;
import net.minecraft.client.renderer.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Silent-Client-style modern rounded buttons across Multiplayer, Singleplayer,
 * Options, and Pause menus, synced automatically to Light/Dark mode.
 */
@Mixin(GuiButton.class)
public abstract class MixinGuiButton {

    @Shadow public int id;
    @Shadow public int xPosition;
    @Shadow public int yPosition;
    @Shadow public int width;
    @Shadow public int height;
    @Shadow public String displayString;
    @Shadow public boolean enabled;
    @Shadow public boolean visible;
    @Shadow protected boolean hovered;

    @Shadow protected abstract void mouseDragged(Minecraft mc, int mouseX, int mouseY);

    @Unique
    private static final GlCompatUiRenderer MIXCLIENT_BTN_UI = new GlCompatUiRenderer();

    @Inject(method = "drawButton", at = @At("HEAD"), cancellable = true)
    private void mixclient$silentButton(Minecraft mc, int mouseX, int mouseY, CallbackInfo ci) {
        Class<?> cls = ((Object) this).getClass();
        if (cls != GuiButton.class && cls != GuiOptionButton.class) {
            return;
        }
        if (!this.visible) {
            ci.cancel();
            return;
        }
        this.hovered = mouseX >= this.xPosition && mouseY >= this.yPosition
                && mouseX < this.xPosition + this.width && mouseY < this.yPosition + this.height;

        boolean light = GuiModMenuLite.isLightMode();
        boolean isDanger = this.id == 1 && mc != null && mc.currentScreen instanceof net.minecraft.client.gui.GuiIngameMenu;
        int bg;
        int border;
        int textCol;
        if (!this.enabled) {
            bg = light ? 0xDAE6E6EA : 0xC413161F;
            border = light ? 0xFFD4D4DC : 0xFF202533;
            textCol = light ? 0xFF8C8F9B : 0xFF6D7385;
        } else if (isDanger) {
            if (this.hovered) {
                bg = light ? 0xFFF2B6BC : 0xF5752733;
                border = light ? 0xFFD98E96 : 0xFF9C3847;
            } else {
                bg = light ? 0xF2E8A8AE : 0xEB5E1F29;
                border = light ? 0xFFD9959C : 0xFF7D2B38;
            }
            textCol = light ? 0xFF6B1520 : 0xFFFFD6DB;
        } else if (this.hovered) {
            bg = light ? 0xFFFFFFFF : 0xF5242A3A;
            border = light ? 0xFFB8B8C4 : 0xFF424B66;
            textCol = light ? 0xFF0D0E12 : 0xFFFFFFFF;
        } else {
            bg = light ? 0xF2F2F2F5 : 0xEB191D28;
            border = light ? 0xFFDCDCE2 : 0xFF2B3142;
            textCol = light ? 0xFF18191F : 0xFFEAECEF;
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        MIXCLIENT_BTN_UI.roundedRect(this.xPosition, this.yPosition, this.width, this.height, 5.0F, bg);
        MIXCLIENT_BTN_UI.roundedOutline(this.xPosition, this.yPosition, this.width, this.height, 5.0F, border);

        this.mouseDragged(mc, mouseX, mouseY);

        String label = this.displayString == null ? "" : this.displayString;
        if (label.indexOf('\u00A7') >= 0) {
            label = net.minecraft.util.EnumChatFormatting.getTextWithoutFormattingCodes(label);
        }
        if (label != null && !label.isEmpty()) {
            label = label.toUpperCase(java.util.Locale.ROOT);
            float cy = this.yPosition + (this.height - MIXCLIENT_BTN_UI.smallHeight()) * 0.5F + 0.5F;
            MIXCLIENT_BTN_UI.smallCentered(label, this.xPosition + this.width * 0.5F, cy, textCol, false);
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        ci.cancel();
    }
}
