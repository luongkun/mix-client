package mix.client.mixui.injection.mixin.mixins.tileentity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mix.client.mixui.management.mods.impl.EntityCullingMod;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.tileentity.TileEntity;

@Mixin(TileEntityRendererDispatcher.class)
public class MixinTileEntityRendererDispatcher {

    @Inject(method = "renderTileEntity", at = @At("HEAD"), cancellable = true)
    private void cullHiddenTileEntity(TileEntity tileentityIn, float partialTicks, int destroyStage, CallbackInfo ci) {
        EntityCullingMod mod = EntityCullingMod.getInstance();
        if (mod != null && mod.shouldCullTileEntity(tileentityIn)) {
            ci.cancel();
        }
    }

    @Inject(method = "renderTileEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getCombinedLight(Lnet/minecraft/util/BlockPos;I)I"))
    private void enableLighting(CallbackInfo ci) {
        RenderHelper.enableStandardItemLighting();
    }
}
