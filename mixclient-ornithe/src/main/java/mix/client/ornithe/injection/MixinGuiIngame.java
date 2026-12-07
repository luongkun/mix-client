package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.util.EnumChatFormatting;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * HUD and scoreboard hooks for Mix Client (Ornithe).
 */
@Mixin(GuiIngame.class)
public abstract class MixinGuiIngame {

    @Final
    @Shadow
    private Minecraft mc;

    @Inject(method = "renderGameOverlay", at = @At("TAIL"))
    private void mixclient$renderHud(float partialTicks, CallbackInfo ci) {
        if (mc == null || mc.thePlayer == null) return;
        MixLite.get().drawHud(mc);
    }

    @Inject(method = "renderScoreboard", at = @At("HEAD"), cancellable = true)
    private void mixclient$hideScoreboard(ScoreObjective objective, ScaledResolution scaledRes, CallbackInfo ci) {
        MixLite mix = MixLite.get();
        if (mix.isEnabled(MixLite.Module.HIDE_SCOREBOARD)) {
            ci.cancel();
            return;
        }
        if (mix.isEnabled(MixLite.Module.GRIM_SCOREBOARD) && objective != null) {
            mix.drawGrimScoreboard(mc, objective, scaledRes);
            ci.cancel();
        }
    }

    @Redirect(
            method = "renderScoreboard",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/FontRenderer;drawString(Ljava/lang/String;III)I")
    )
    private int mixclient$cleanScoreboardNums(FontRenderer fr, String text, int x, int y, int color) {
        boolean hideNums = MixLite.get().isEnabled(MixLite.Module.HIDE_SCOREBOARD_NUMS)
                || (mix.client.ornithe.mods.ForgeModules.scoreboardNums != null && !mix.client.ornithe.mods.ForgeModules.scoreboardNums.get());
        if (hideNums
                && text != null && text.startsWith(EnumChatFormatting.RED.toString())) {
            String stripped = text.substring(2);
            boolean numeric = !stripped.isEmpty();
            for (int i = 0; i < stripped.length(); i++) {
                char c = stripped.charAt(i);
                if (!Character.isDigit(c) && c != '-') {
                    numeric = false;
                    break;
                }
            }
            if (numeric) return 0;
        }
        return fr.drawString(text, x, y, color);
    }

    @Inject(method = "showCrosshair", at = @At("HEAD"), cancellable = true)
    private void mixclient$customCrosshair(CallbackInfoReturnable<Boolean> cir) {
        if (MixLite.get().isEnabled(MixLite.Module.CROSSHAIR)) {
            if (mix.client.ornithe.mods.ForgeModules.crosshairHideThirdPerson != null
                    && mix.client.ornithe.mods.ForgeModules.crosshairHideThirdPerson.get()
                    && mc != null && mc.gameSettings != null && mc.gameSettings.thirdPersonView != 0) {
                cir.setReturnValue(false);
                return;
            }
            if (mix.client.ornithe.mods.ForgeModules.crosshairCustom == null
                    || mix.client.ornithe.mods.ForgeModules.crosshairCustom.get()) {
                cir.setReturnValue(false);
            }
        }
    }

    @Inject(method = "renderPumpkinOverlay", at = @At("HEAD"), cancellable = true)
    private void mixclient$noPumpkinBlur(ScaledResolution scaledRes, CallbackInfo ci) {
        if (MixLite.get().isEnabled(MixLite.Module.NO_PUMPKIN_BLUR)
                && (mix.client.ornithe.mods.ForgeModules.overlayHidePumpkin == null
                    || mix.client.ornithe.mods.ForgeModules.overlayHidePumpkin.get())) {
            ci.cancel();
        }
    }

    @Inject(method = "renderBossHealth", at = @At("HEAD"), cancellable = true)
    private void mixclient$customBossHealth(CallbackInfo ci) {
        if (MixLite.get().isEnabled(MixLite.Module.BOSS_HEALTH_HUD)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
    private void mixclient$vignetteTweaks(float lightLevel, ScaledResolution scaledRes, CallbackInfo ci) {
        if (MixLite.get().isEnabled(MixLite.Module.VIGNETTE_TWEAKS)) {
            ci.cancel();
        }
    }
}
