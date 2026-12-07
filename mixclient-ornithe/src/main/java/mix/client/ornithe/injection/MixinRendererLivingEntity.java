package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Configurable HitColor overlay tint on damaged living entities.
 */
@Mixin(RendererLivingEntity.class)
public abstract class MixinRendererLivingEntity<T extends EntityLivingBase> {

    @ModifyConstant(method = "setBrightness", constant = @Constant(floatValue = 1.0F, ordinal = 0))
    private float mixclient$hitRed(float original) {
        if (!MixLite.get().isEnabled(MixLite.Module.HIT_COLOR)) return original;
        return ((MixLite.get().hitColorRgb() >>> 16) & 0xFF) / 255.0F;
    }

    @ModifyConstant(method = "setBrightness", constant = @Constant(floatValue = 0.0F, ordinal = 0))
    private float mixclient$hitGreen(float original) {
        if (!MixLite.get().isEnabled(MixLite.Module.HIT_COLOR)) return original;
        return ((MixLite.get().hitColorRgb() >>> 8) & 0xFF) / 255.0F;
    }

    @ModifyConstant(method = "setBrightness", constant = @Constant(floatValue = 0.0F, ordinal = 1))
    private float mixclient$hitBlue(float original) {
        if (!MixLite.get().isEnabled(MixLite.Module.HIT_COLOR)) return original;
        return (MixLite.get().hitColorRgb() & 0xFF) / 255.0F;
    }

    @ModifyConstant(method = "setBrightness", constant = @Constant(floatValue = 0.3F, ordinal = 0))
    private float mixclient$hitAlpha(float original) {
        return MixLite.get().isEnabled(MixLite.Module.HIT_COLOR) ? MixLite.get().hitColorAlpha() : original;
    }

    @Inject(method = "canRenderName(Lnet/minecraft/entity/EntityLivingBase;)Z", at = @At("HEAD"), cancellable = true)
    private void mixclient$selfNametag(T entity, CallbackInfoReturnable<Boolean> cir) {
        if (MixLite.get().isEnabled(MixLite.Module.NAMETAG_SELF)
                && entity == Minecraft.getMinecraft().thePlayer
                && Minecraft.isGuiEnabled()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "renderModel", at = @At("HEAD"))
    private void mixclient$mountOpacityStart(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                             float netHeadYaw, float headPitch, float scaleFactor, CallbackInfo ci) {
        Minecraft mc = Minecraft.getMinecraft();
        if (MixLite.get().isEnabled(MixLite.Module.MOUNT_OPACITY)
                && mc != null && mc.thePlayer != null && mc.thePlayer.ridingEntity == entity) {
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            GlStateManager.color(1.0F, 1.0F, 1.0F, MixLite.get().mountOpacity());
        }
    }

    @Inject(method = "renderModel", at = @At("TAIL"))
    private void mixclient$mountOpacityEnd(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                                           float netHeadYaw, float headPitch, float scaleFactor, CallbackInfo ci) {
        Minecraft mc = Minecraft.getMinecraft();
        if (MixLite.get().isEnabled(MixLite.Module.MOUNT_OPACITY)
                && mc != null && mc.thePlayer != null && mc.thePlayer.ridingEntity == entity) {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        }
        mix.client.ornithe.cosmetics.WingsRenderer.renderOnPlayer(entity, scaleFactor);
    }
}
