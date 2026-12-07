package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * OneClient-style inline monochrome client badge inside the player's 3D nametag:
 * expands the single vanilla nametag background box to enclose both the crisp
 * white 45-degree M glyph and the player name seamlessly with matching two-pass depth.
 */
@Mixin(Render.class)
public abstract class MixinRender<T extends Entity> {

    @Unique
    private static final int BADGE_ADVANCE = 10;
    @Unique
    private static final GlCompatUiRenderer MIXCLIENT_BADGE_UI = new GlCompatUiRenderer();
    @Unique
    private boolean mixclient$activeBadge;

    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private void mixclient$fastEntityShadows(Entity entityIn, double x, double y, double z,
                                             float shadowAlpha, float partialTicks, CallbackInfo ci) {
        if (MixLite.get().fastEntityShadows()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderLivingLabel", at = @At("HEAD"))
    private void mixclient$beginLabel(T entityIn, String str, double x, double y, double z,
                                      int maxDistance, CallbackInfo ci) {
        Minecraft mc = Minecraft.getMinecraft();
        this.mixclient$activeBadge = MixLite.get().isEnabled(MixLite.Module.CLIENT_BADGE)
                && mc != null && entityIn == mc.thePlayer && str != null && !str.isEmpty();
    }

    @Inject(method = "renderLivingLabel", at = @At("RETURN"))
    private void mixclient$endLabel(T entityIn, String str, double x, double y, double z,
                                    int maxDistance, CallbackInfo ci) {
        this.mixclient$activeBadge = false;
    }

    @Redirect(
            method = "renderLivingLabel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/FontRenderer;getStringWidth(Ljava/lang/String;)I")
    )
    private int mixclient$expandLabelWidth(FontRenderer fr, String text) {
        int base = fr.getStringWidth(text);
        return this.mixclient$activeBadge ? (base + BADGE_ADVANCE) : base;
    }

    @Redirect(
            method = "renderLivingLabel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/WorldRenderer;color(FFFF)Lnet/minecraft/client/renderer/WorldRenderer;")
    )
    private net.minecraft.client.renderer.WorldRenderer mixclient$nametagBg(net.minecraft.client.renderer.WorldRenderer wr,
                                                                            float r, float g, float b, float a) {
        if (MixLite.get().isEnabled(MixLite.Module.NAMETAGS)) {
            int mode = MixLite.get().nametagBgMode();
            if (mode == 1) return wr.color(r, g, b, 0.0F);
            if (mode == 2) return wr.color(0.05F, 0.06F, 0.09F, 0.62F);
        }
        return wr.color(r, g, b, a);
    }

    @Redirect(
            method = "renderLivingLabel",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/FontRenderer;drawString(Ljava/lang/String;III)I")
    )
    private int mixclient$drawInlineBadgeAndName(FontRenderer fr, String text, int x, int y, int color) {
        boolean shadow = MixLite.get().isEnabled(MixLite.Module.NAMETAGS) && MixLite.get().nametagShadow() && color != 553648127;
        if (!this.mixclient$activeBadge) {
            return shadow ? fr.drawStringWithShadow(text, x, y, color) : fr.drawString(text, x, y, color);
        }
        // Match vanilla two-pass nametag alpha (translucent depth-off pass vs crisp depth-on pass)
        int passAlpha = (color == 553648127) ? 0x26 : 0xFF;
        int rgb = MixLite.get().clientBadgeRgb();
        int badgeColor = (passAlpha << 24) | (rgb & 0x00FFFFFF);

        MIXCLIENT_BADGE_UI.brandMark(x, y + 0.5F, 7.5F, badgeColor);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableTexture2D();
        return shadow ? fr.drawStringWithShadow(text, x + BADGE_ADVANCE, y, color) : fr.drawString(text, x + BADGE_ADVANCE, y, color);
    }
}
