package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-side TimeChanger hook (locks visual world time to noon when enabled).
 */
@Mixin(World.class)
public abstract class MixinWorld {

    @Final
    @Shadow
    public boolean isRemote;

    @Inject(method = "getWorldTime", at = @At("RETURN"), cancellable = true)
    private void mixclient$timeChanger(CallbackInfoReturnable<Long> cir) {
        if (isRemote && MixLite.get().isEnabled(MixLite.Module.TIME_CHANGER)) {
            cir.setReturnValue(6000L);
        }
    }
}
