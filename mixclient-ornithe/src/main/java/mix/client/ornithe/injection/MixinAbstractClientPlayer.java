package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Equips the active Mix Client Wardrobe cape (e.g. Ultra-HD Mix Founder Gold Slash)
 * directly on the local player, fully compatible with Vanilla and LegacyWaveyCapes.
 */
@Mixin(AbstractClientPlayer.class)
public abstract class MixinAbstractClientPlayer {

    @Inject(method = "getLocationCape", at = @At("HEAD"), cancellable = true)
    private void mixclient$wardrobeCape(CallbackInfoReturnable<ResourceLocation> cir) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || (Object) this != mc.thePlayer) return;
        ResourceLocation cape = MixLite.get().equippedCapeLocation();
        if (cape != null) {
            cir.setReturnValue(cape);
        }
    }

    @Inject(method = "getLocationSkin()Lnet/minecraft/util/ResourceLocation;", at = @At("HEAD"), cancellable = true)
    private void mixclient$skinProtect(CallbackInfoReturnable<ResourceLocation> cir) {
        if (!MixLite.get().isEnabled(MixLite.Module.SKIN_PROTECT)) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) return;
        if (MixLite.get().skinProtectAll() || (Object) this == mc.thePlayer) {
            cir.setReturnValue(MixLite.get().skinProtectSteve()
                    ? new ResourceLocation("textures/entity/steve.png")
                    : new ResourceLocation("textures/entity/alex.png"));
        }
    }
}
