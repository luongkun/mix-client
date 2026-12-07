package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.renderer.tileentity.TileEntityBeaconRenderer;
import net.minecraft.tileentity.TileEntityBeacon;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from OneClient's {@code RenderTweaks}: disables laggy/distracting beacon beams.
 */
@Mixin(TileEntityBeaconRenderer.class)
public abstract class MixinTileEntityBeaconRenderer {

    @Inject(
            method = "renderTileEntityAt(Lnet/minecraft/tileentity/TileEntityBeacon;DDDFI)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void mixclient$hideBeaconBeam(TileEntityBeacon te, double x, double y, double z,
                                          float partialTicks, int destroyStage, CallbackInfo ci) {
        if (MixLite.get().isEnabled(MixLite.Module.NO_BEACON_BEAM)) {
            ci.cancel();
        }
    }
}
