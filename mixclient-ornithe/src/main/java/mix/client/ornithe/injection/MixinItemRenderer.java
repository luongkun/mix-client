package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.7 OldAnimations hooks (blockhit swing during blocking/eating/bow + 1.7 fishing rod posture).
 */
@Mixin(ItemRenderer.class)
public abstract class MixinItemRenderer {

    @Final
    @Shadow
    private Minecraft mc;

    @Inject(method = "renderItemInFirstPerson", at = @At("HEAD"), cancellable = true)
    private void mixclient$zoomHideHand(float partialTicks, CallbackInfo ci) {
        if (MixLite.get().isZoomActive() && MixLite.get().zoomHideHand()) {
            ci.cancel();
        }
    }

    @ModifyConstant(method = "renderItemInFirstPerson", constant = @Constant(floatValue = 0.0f))
    private float mixclient$oldBlockHit(float original, float partialTicks) {
        if (MixLite.get().isEnabled(MixLite.Module.OLD_ANIMATIONS) && MixLite.get().oldAnimBlockhit() && mc != null && mc.thePlayer != null) {
            AbstractClientPlayer player = mc.thePlayer;
            return player.getSwingProgress(partialTicks);
        }
        return original;
    }

    @Redirect(
            method = "renderItemInFirstPerson",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemRenderer;renderItem(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/renderer/block/model/ItemCameraTransforms$TransformType;)V"
            )
    )
    private void mixclient$oldRod(ItemRenderer instance, EntityLivingBase entityIn, ItemStack heldStack,
                                  ItemCameraTransforms.TransformType transform) {
        if (MixLite.get().isEnabled(MixLite.Module.CUSTOM_HELD_ITEMS)) {
            if (mix.client.ornithe.mods.ForgeModules.heldX != null) {
                GlStateManager.translate(
                        mix.client.ornithe.mods.ForgeModules.heldX.get(),
                        mix.client.ornithe.mods.ForgeModules.heldY.get(),
                        mix.client.ornithe.mods.ForgeModules.heldZ.get());
                GlStateManager.scale(
                        mix.client.ornithe.mods.ForgeModules.heldScaleX.get(),
                        mix.client.ornithe.mods.ForgeModules.heldScaleY.get(),
                        mix.client.ornithe.mods.ForgeModules.heldScaleZ.get());
            } else {
                float s = MixLite.get().heldItemScale();
                GlStateManager.scale(s, s, s);
            }
        }
        if (MixLite.get().isEnabled(MixLite.Module.OLD_ANIMATIONS) && MixLite.get().oldAnimRod()
                && heldStack != null
                && !mc.getRenderItem().shouldRenderItemIn3D(heldStack)) {
            if (heldStack.getItem().shouldRotateAroundWhenRendering()) {
                GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            }
            GlStateManager.translate(0.58800083F, 0.06999986F, -0.77000016F);
            GlStateManager.scale(1.5F, 1.5F, 1.5F);
            GlStateManager.rotate(50.0F, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(335.0F, 0.0F, 0.0F, 1.0F);
            GlStateManager.translate(-0.9375F, -0.0625F, 0.0F);
            GlStateManager.scale(-2.0F, 2.0F, -2.0F);
            GlStateManager.scale(0.5F, 0.5F, 0.5F);
            instance.renderItem(entityIn, heldStack, ItemCameraTransforms.TransformType.NONE);
        } else {
            instance.renderItem(entityIn, heldStack, ItemCameraTransforms.TransformType.FIRST_PERSON);
        }
    }

    @Inject(method = "renderFireInFirstPerson", at = @At("HEAD"))
    private void mixclient$lowFire(float partialTicks, CallbackInfo ci) {
        if (MixLite.get().isEnabled(MixLite.Module.LOW_FIRE)) {
            GlStateManager.translate(0.0F, MixLite.get().lowFireOffset(), 0.0F);
        }
    }
}
