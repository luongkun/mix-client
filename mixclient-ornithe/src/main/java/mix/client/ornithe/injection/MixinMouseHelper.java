package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.util.MouseHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observes the camera's mouse sample without draining LWJGL input a second time. */
@Mixin(MouseHelper.class)
public abstract class MixinMouseHelper {

    @Shadow
    public int deltaX;

    @Shadow
    public int deltaY;

    @Inject(method = "mouseXYChange", at = @At("TAIL"))
    private void mixclient$observeMouseMovement(CallbackInfo ci) {
        MixLite.get().recordMouseMovement(this.deltaX, this.deltaY);
    }
}
