package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-side TimeChanger hook (locks visual world time & celestial angle without S03PacketTimeUpdate flicker).
 */
@Mixin(World.class)
public abstract class MixinWorld {

    @Final
    @Shadow
    public boolean isRemote;

    @Final
    @Shadow
    public WorldProvider provider;

    @Inject(method = "getWorldTime", at = @At("RETURN"), cancellable = true)
    private void mixclient$timeChanger(CallbackInfoReturnable<Long> cir) {
        if (isRemote && MixLite.get().isEnabled(MixLite.Module.TIME_CHANGER)) {
            cir.setReturnValue(MixLite.get().worldTimeTicks());
        }
    }

    @Inject(method = "getCelestialAngle", at = @At("HEAD"), cancellable = true)
    private void mixclient$timeChangerCelestial(float partialTicks, CallbackInfoReturnable<Float> cir) {
        if (isRemote && provider != null && MixLite.get().isEnabled(MixLite.Module.TIME_CHANGER)) {
            cir.setReturnValue(provider.calculateCelestialAngle(MixLite.get().worldTimeTicks(), 0.0F));
        }
    }

    @Inject(method = "getRainStrength", at = @At("RETURN"), cancellable = true)
    private void mixclient$weatherRain(float delta, CallbackInfoReturnable<Float> cir) {
        if (isRemote && MixLite.get().isEnabled(MixLite.Module.WEATHER_CHANGER)) {
            cir.setReturnValue(MixLite.get().weatherRainStrength());
        }
    }

    @Inject(method = "getThunderStrength", at = @At("RETURN"), cancellable = true)
    private void mixclient$weatherThunder(float delta, CallbackInfoReturnable<Float> cir) {
        if (isRemote && MixLite.get().isEnabled(MixLite.Module.WEATHER_CHANGER)) {
            cir.setReturnValue(MixLite.get().weatherThunderStrength());
        }
    }

    @Inject(method = "getHorizon", at = @At("HEAD"), cancellable = true)
    private void mixclient$smoothSkies(CallbackInfoReturnable<Double> cir) {
        if (MixLite.get().isEnabled(MixLite.Module.SMOOTH_SKIES)) {
            cir.setReturnValue(0.0D);
        }
    }
}
