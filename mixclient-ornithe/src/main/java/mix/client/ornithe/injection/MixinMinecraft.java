package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.debug.SelfCheck;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported {@code MixinMinecraft}: boots MixLite, ticks modules/keybinds,
 * feeds live LMB/RMB CPS timestamps, and drives the bounded self-check.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Inject(method = "startGame", at = @At("TAIL"))
    private void mixclient$start(CallbackInfo ci) {
        MixLite.get().init();
        SelfCheck.onStart(Minecraft.getMinecraft());
    }

    @Inject(method = "runTick", at = @At("TAIL"))
    private void mixclient$tick(CallbackInfo ci) {
        MixLite.get().tick();
        SelfCheck.tick(Minecraft.getMinecraft());
    }

    @Inject(method = "clickMouse", at = @At("HEAD"))
    private void mixclient$leftClick(CallbackInfo ci) {
        MixLite.get().recordLeftClick();
    }

    @Inject(method = "rightClickMouse", at = @At("HEAD"))
    private void mixclient$rightClick(CallbackInfo ci) {
        MixLite.get().recordRightClick();
    }
}
