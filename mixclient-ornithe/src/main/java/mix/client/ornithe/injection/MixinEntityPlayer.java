package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tracks live melee attacks for the Combo & Reach HUD widget.
 */
@Mixin(EntityPlayer.class)
public abstract class MixinEntityPlayer {

    @Inject(method = "attackTargetEntityWithCurrentItem", at = @At("HEAD"))
    private void mixclient$onAttack(Entity target, CallbackInfo ci) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc != null && (Object) this == mc.thePlayer && target != null && target.canAttackWithItem()) {
            MixLite.get().recordAttack(mc.thePlayer, target);
            if (MixLite.get().isEnabled(MixLite.Module.PARTICLE_MULTIPLIER) && mc.effectRenderer != null) {
                int extra = Math.max(0, MixLite.get().particleMultiplier() - 1);
                for (int i = 0; i < extra; i++) {
                    mc.effectRenderer.emitParticleAtEntity(target, net.minecraft.util.EnumParticleTypes.CRIT);
                }
            }
        }
    }
}
