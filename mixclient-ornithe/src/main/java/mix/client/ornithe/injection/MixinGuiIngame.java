package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.scoreboard.ScoreObjective;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
        if (MixLite.get().isEnabled(MixLite.Module.HIDE_SCOREBOARD)) {
            ci.cancel();
        }
    }
}
