package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * NoJumpDelay: removes the 10-tick vanilla jump cooldown for the local player.
 */
@Mixin(EntityLivingBase.class)
public abstract class MixinEntityLivingBase {

    @Shadow
    private int jumpTicks;

    @Inject(method = "onLivingUpdate", at = @At("HEAD"))
    private void mixclient$noJumpDelay(CallbackInfo ci) {
        if ((Object) this == Minecraft.getMinecraft().thePlayer
                && MixLite.get().isEnabled(MixLite.Module.NO_JUMP_DELAY)) {
            boolean onlyGround = mix.client.ornithe.mods.ForgeModules.noJumpDelayOnGround != null
                    && mix.client.ornithe.mods.ForgeModules.noJumpDelayOnGround.get();
            if (!onlyGround || Minecraft.getMinecraft().thePlayer.onGround) {
                this.jumpTicks = 0;
            }
        }
    }

    @Inject(method = "getArmSwingAnimationEnd", at = @At("RETURN"), cancellable = true)
    private void mixclient$slowSwing(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this == Minecraft.getMinecraft().thePlayer
                && MixLite.get().isEnabled(MixLite.Module.SLOW_SWING)) {
            int delay = mix.client.ornithe.mods.ForgeModules.slowSwingDelay != null
                    ? mix.client.ornithe.mods.ForgeModules.slowSwingDelay.getInt()
                    : Math.max(10, cir.getReturnValue() * 2);
            cir.setReturnValue(Math.max(2, delay));
        }
    }
}
