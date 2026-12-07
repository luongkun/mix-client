package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Real 1.8.9 FPS Boost: distance-culls far dropped items, armor stands, and non-player entities
 * beyond the configured radius (massive FPS gain in crowded lobbies, BedWars, and SkyBlock).
 */
@Mixin(RenderManager.class)
public abstract class MixinRenderManager {

    @Inject(method = "doRenderEntity", at = @At("HEAD"), cancellable = true)
    private void mixclient$entityDistanceCull(Entity entity, double x, double y, double z,
                                              float entityYaw, float partialTicks, boolean hideDebugBox,
                                              CallbackInfoReturnable<Boolean> cir) {
        MixLite mix = MixLite.get();
        if (!mix.entityCulling() || entity == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || entity == mc.thePlayer) return;

        double distSq = x * x + y * y + z * z;
        float maxDist = mix.entityCullDist();
        /* Aggressive tighter cull for dropped items & armor stands (half distance), generous for players */
        if (entity instanceof EntityItem || entity instanceof EntityArmorStand) {
            float itemDist = Math.max(12.0f, maxDist * 0.55f);
            if (distSq > (double) (itemDist * itemDist)) {
                cir.setReturnValue(false);
            }
            return;
        }
        if (entity instanceof EntityPlayer) {
            float playerDist = Math.max(48.0f, maxDist * 1.35f);
            if (distSq > (double) (playerDist * playerDist)) {
                cir.setReturnValue(false);
            }
            return;
        }
        if (distSq > (double) (maxDist * maxDist)) {
            cir.setReturnValue(false);
        }
    }
}
