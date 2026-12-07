package mix.client.ornithe.injection;

import java.util.List;

import mix.client.ornithe.MixLite;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Real 1.8.9 FPS Boost: caps total active particles across EffectRenderer layers
 * so explosions, rain splashes, and heavy PvP bursts never drop 1% Low FPS.
 */
@Mixin(EffectRenderer.class)
public abstract class MixinEffectRenderer {

    @Shadow
    private List<EntityFX>[][] fxLayers;

    @Inject(method = "addEffect", at = @At("HEAD"), cancellable = true)
    private void mixclient$limitParticles(EntityFX effect, CallbackInfo ci) {
        MixLite mix = MixLite.get();
        if (!mix.particleLimiter() || fxLayers == null) return;
        int total = 0;
        int cap = mix.maxParticles();
        for (int i = 0; i < fxLayers.length; i++) {
            List<EntityFX>[] layer = fxLayers[i];
            if (layer == null) continue;
            for (int j = 0; j < layer.length; j++) {
                if (layer[j] != null) total += layer[j].size();
            }
            if (total >= cap) {
                ci.cancel();
                return;
            }
        }
    }
}
