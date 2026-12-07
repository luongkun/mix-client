package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.ClientBrandRetriever;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ported Client Spoofer: overrides the MC|Brand string sent to servers on login.
 */
@Mixin(ClientBrandRetriever.class)
public abstract class MixinClientBrandRetriever {

    @Inject(method = "getClientModName", at = @At("HEAD"), cancellable = true, remap = false)
    private static void mixclient$spoofBrand(CallbackInfoReturnable<String> cir) {
        if (MixLite.get().isEnabled(MixLite.Module.CLIENT_SPOOFER)) {
            if (mix.client.ornithe.mods.ForgeModules.clientSpooferType != null) {
                switch (mix.client.ornithe.mods.ForgeModules.clientSpooferType.index()) {
                    case 0: cir.setReturnValue("vanilla"); return;
                    case 1: cir.setReturnValue("fml,forge"); return;
                    case 2: cir.setReturnValue("lunarclient:v2.15"); return;
                    case 3: cir.setReturnValue("badlion"); return;
                    default: cir.setReturnValue("mixclient"); return;
                }
            }
            cir.setReturnValue(MixLite.get().spoofedBrandString());
        }
    }
}
