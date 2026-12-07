package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.GlCompatUiRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * OneClient-style inline monochrome client badge + Tab Editor (numeric ms ping & clean header/footer).
 */
@Mixin(GuiPlayerTabOverlay.class)
public abstract class MixinGuiPlayerTabOverlay {

    @Shadow
    private IChatComponent header;

    @Shadow
    private IChatComponent footer;

    @Unique
    private static final GlCompatUiRenderer MIXCLIENT_TAB_UI = new GlCompatUiRenderer();

    @Inject(method = "drawPing", at = @At("HEAD"), cancellable = true)
    private void mixclient$tabNumericPing(int width, int x, int y, NetworkPlayerInfo info, CallbackInfo ci) {
        if (!MixLite.get().isEnabled(MixLite.Module.TAB_EDITOR) || !MixLite.get().tabNumericPing() || info == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.fontRendererObj == null) return;
        int ping = Math.max(0, info.getResponseTime());
        int col = ping < 80 ? 0xFF4ADE80 : (ping < 160 ? 0xFFFACC15 : 0xFFF87171);
        String txt = ping + "ms";
        GlStateManager.pushMatrix();
        float scale = 0.72f;
        GlStateManager.scale(scale, scale, 1.0f);
        float drawX = (x + width - 2) / scale - mc.fontRendererObj.getStringWidth(txt);
        float drawY = (y + 1.5f) / scale;
        mc.fontRendererObj.drawStringWithShadow(txt, drawX, drawY, col);
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        ci.cancel();
    }

    @Inject(method = "renderPlayerlist", at = @At("HEAD"))
    private void mixclient$tabHideHeaderFooter(int width, net.minecraft.scoreboard.Scoreboard scoreboardIn,
                                               net.minecraft.scoreboard.ScoreObjective scoreObjectiveIn, CallbackInfo ci) {
        if (MixLite.get().isEnabled(MixLite.Module.TAB_EDITOR) && MixLite.get().tabHideHeaderFooter()) {
            this.header = null;
            this.footer = null;
        }
    }

    @Redirect(
            method = "renderPlayerlist",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/FontRenderer;drawStringWithShadow(Ljava/lang/String;FFI)I")
    )
    private int mixclient$tabListBrandBadge(FontRenderer fr, String text, float x, float y, int color) {
        if (MixLite.get().isEnabled(MixLite.Module.CLIENT_BADGE) && text != null) {
            Minecraft mc = Minecraft.getMinecraft();
            String selfName = (mc != null && mc.thePlayer != null) ? mc.thePlayer.getName() : null;
            if (selfName != null && !selfName.isEmpty()) {
                String plain = EnumChatFormatting.getTextWithoutFormattingCodes(text);
                if (plain != null && (plain.equalsIgnoreCase(selfName) || plain.contains(selfName))) {
                    int rgb = MixLite.get().clientBadgeRgb();
                    MIXCLIENT_TAB_UI.brandMark(x, y + 0.5F, 7.5F, 0xFF000000 | (rgb & 0x00FFFFFF));
                    GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
                    return fr.drawStringWithShadow(text, x + 9.5F, y, color);
                }
            }
        }
        return fr.drawStringWithShadow(text, x, y, color);
    }
}
