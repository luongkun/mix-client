package mix.client.mixui.injection.mixin.mixins.gui;

import java.awt.Color;
import java.util.Locale;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mix.client.mixui.Mix;
import mix.client.mixui.gui.modmenu.ModMenuTheme;
import mix.client.mixui.management.nanovg.NanoVGManager;
import mix.client.mixui.management.nanovg.font.Fonts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiOptionButton;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumChatFormatting;

/**
 * Silent-Client-style modern rounded buttons across Multiplayer, Singleplayer,
 * Options, and Pause menus, rendered with Forge's smooth client font (NanoVG).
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
        Mix mix = Mix.getInstance();
        NanoVGManager nvg = mix != null ? mix.getNanoVGManager() : null;
        if (nvg == null) {
            return;
        }

        this.hovered = mouseX >= this.xPosition && mouseY >= this.yPosition
                && mouseX < this.xPosition + this.width && mouseY < this.yPosition + this.height;

        final boolean light = ModMenuTheme.isSilentLight();
        final boolean isDanger = this.id == 1 && mc != null && mc.currentScreen instanceof GuiIngameMenu;

        final Color bg;
        final Color border;
        final Color textCol;
        if (!this.enabled) {
            bg = light ? new Color(230, 230, 234, 218) : new Color(19, 22, 31, 196);
            border = light ? new Color(212, 212, 220, 255) : new Color(32, 37, 51, 255);
            textCol = light ? new Color(140, 143, 155, 255) : new Color(109, 115, 133, 255);
        } else if (isDanger) {
            if (this.hovered) {
                bg = light ? new Color(242, 182, 188, 255) : new Color(117, 39, 51, 245);
                border = light ? new Color(217, 142, 150, 255) : new Color(156, 56, 71, 255);
            } else {
                bg = light ? new Color(232, 168, 174, 242) : new Color(94, 31, 41, 235);
                border = light ? new Color(217, 149, 156, 255) : new Color(125, 43, 56, 255);
            }
            textCol = light ? new Color(107, 21, 32, 255) : new Color(255, 214, 219, 255);
        } else if (this.hovered) {
            bg = light ? new Color(255, 255, 255, 255) : new Color(36, 42, 58, 245);
            border = light ? new Color(184, 184, 196, 255) : new Color(66, 75, 102, 255);
            textCol = light ? new Color(13, 14, 18, 255) : Color.WHITE;
        } else {
            bg = light ? new Color(242, 242, 245, 242) : new Color(25, 29, 40, 235);
            border = light ? new Color(220, 220, 226, 255) : new Color(43, 49, 66, 255);
            textCol = light ? new Color(24, 25, 31, 255) : new Color(234, 236, 239, 255);
        }

        String raw = this.displayString == null ? "" : this.displayString;
        if (raw.indexOf('\u00A7') >= 0) {
            raw = EnumChatFormatting.getTextWithoutFormattingCodes(raw);
        }
        final String label = raw == null ? "" : raw.toUpperCase(Locale.ROOT);
        final float bx = this.xPosition;
        final float by = this.yPosition;
        final float bw = this.width;
        final float bh = this.height;

        nvg.setupAndDraw(() -> {
            nvg.drawRoundedRect(bx, by, bw, bh, 5.0F, bg);
            nvg.drawOutlineRoundedRect(bx, by, bw, bh, 5.0F, 1.0F, border);
            if (!label.isEmpty()) {
                nvg.drawCenteredTextMid(label, bx + bw * 0.5F, by + bh * 0.5F, textCol, 8.5F, Fonts.DEMIBOLD);
            }
        });

        this.mouseDragged(mc, mouseX, mouseY);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        ci.cancel();
    }
}
