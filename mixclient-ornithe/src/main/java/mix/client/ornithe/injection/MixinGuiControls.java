package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiControls;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from OneClient's {@code ConfirmResetKeys} ({@code KeybindsScreenMixin}):
 * requires a second click before resetting all keybindings.
 */
@Mixin(GuiControls.class)
public abstract class MixinGuiControls {

    @Unique
    private boolean mixclient$resetArmed;

    @Inject(method = "initGui", at = @At("TAIL"))
    private void mixclient$resetGuard(CallbackInfo ci) {
        mixclient$resetArmed = false;
    }

    @Inject(method = "actionPerformed", at = @At("HEAD"), cancellable = true)
    private void mixclient$confirmResetKeys(GuiButton button, CallbackInfo ci) {
        if (button == null || button.id != 201) return;
        if (!MixLite.get().isEnabled(MixLite.Module.CONFIRM_RESET_KEYS)) return;
        if (!mixclient$resetArmed) {
            mixclient$resetArmed = true;
            button.displayString = "\u00A7cClick again to Reset";
            ci.cancel();
        } else {
            mixclient$resetArmed = false;
        }
    }
}
