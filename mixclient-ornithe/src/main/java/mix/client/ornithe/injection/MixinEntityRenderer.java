package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Camera hooks for NoHurtCam and smooth optical Zoom (hold C).
 */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer {

    @Inject(method = "hurtCameraEffect", at = @At("HEAD"), cancellable = true)
    private void mixclient$noHurtCam(float partialTicks, CallbackInfo ci) {
        if (MixLite.get().isEnabled(MixLite.Module.NO_HURT_CAM)) {
            ci.cancel();
        }
    }

    @Inject(method = "getFOVModifier", at = @At("RETURN"), cancellable = true)
    private void mixclient$zoomFov(float partialTicks, boolean useFOVSetting, CallbackInfoReturnable<Float> cir) {
        float multiplier = MixLite.get().zoomFovMultiplier();
        if (multiplier < 0.999f) {
            cir.setReturnValue(cir.getReturnValue() * multiplier);
        }
    }
}
