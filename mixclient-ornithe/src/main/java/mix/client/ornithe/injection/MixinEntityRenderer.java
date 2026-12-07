package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.ActiveRenderInfo;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.Potion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Camera hooks for NoHurtCam, smooth optical Zoom (hold C), and 360-degree Freelook (hold Alt).
 */
@Mixin(EntityRenderer.class)
public abstract class MixinEntityRenderer {

    @Shadow
    private float thirdPersonDistance;

    @org.spongepowered.asm.mixin.Unique
    private boolean mixclient$savedCamera;
    @org.spongepowered.asm.mixin.Unique
    private float mixclient$origYaw;
    @org.spongepowered.asm.mixin.Unique
    private float mixclient$origPrevYaw;
    @org.spongepowered.asm.mixin.Unique
    private float mixclient$origPitch;
    @org.spongepowered.asm.mixin.Unique
    private float mixclient$origPrevPitch;

    @Inject(method = "orientCamera", at = @At("HEAD"))
    private void mixclient$farCamera(float partialTicks, CallbackInfo ci) {
        this.thirdPersonDistance = MixLite.get().isEnabled(MixLite.Module.FAR_CAMERA)
                ? MixLite.get().farCameraDistance()
                : 4.0F;
        this.mixclient$savedCamera = false;
        if (MixLite.get().isFreelookActive()) {
            Minecraft mc = Minecraft.getMinecraft();
            Entity view = mc != null ? mc.getRenderViewEntity() : null;
            if (view != null) {
                MixLite.get().updateFreelookSmoothing();
                this.mixclient$origYaw = view.rotationYaw;
                this.mixclient$origPrevYaw = view.prevRotationYaw;
                this.mixclient$origPitch = view.rotationPitch;
                this.mixclient$origPrevPitch = view.prevRotationPitch;
                this.mixclient$savedCamera = true;
                float fy = MixLite.get().freelookYaw();
                float fp = MixLite.get().freelookPitch();
                view.rotationYaw = fy;
                view.prevRotationYaw = fy;
                view.rotationPitch = fp;
                view.prevRotationPitch = fp;
            }
        }
    }

    @Inject(method = "orientCamera", at = @At("RETURN"))
    private void mixclient$restoreFreelookCamera(float partialTicks, CallbackInfo ci) {
        if (this.mixclient$savedCamera) {
            this.mixclient$savedCamera = false;
            Minecraft mc = Minecraft.getMinecraft();
            Entity view = mc != null ? mc.getRenderViewEntity() : null;
            if (view != null) {
                view.rotationYaw = this.mixclient$origYaw;
                view.prevRotationYaw = this.mixclient$origPrevYaw;
                view.rotationPitch = this.mixclient$origPitch;
                view.prevRotationPitch = this.mixclient$origPrevPitch;
            }
        }
    }

    @Inject(method = "hurtCameraEffect", at = @At("HEAD"), cancellable = true)
    private void mixclient$noHurtCam(float partialTicks, CallbackInfo ci) {
        if (MixLite.get().isEnabled(MixLite.Module.NO_HURT_CAM)) {
            ci.cancel();
            return;
        }
        if (MixLite.get().isEnabled(MixLite.Module.SHAKE_TWEAKS) && MixLite.get().hurtCamScale() <= 0.02F) {
            ci.cancel();
            return;
        }
        if (MixLite.get().isEnabled(MixLite.Module.DAMAGE_TILT)) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc != null && mc.getRenderViewEntity() instanceof EntityLivingBase) {
                EntityLivingBase entity = (EntityLivingBase) mc.getRenderViewEntity();
                float f = (float) entity.hurtTime - partialTicks;
                if (f >= 0.0F && entity.maxHurtTime > 0) {
                    f /= (float) entity.maxHurtTime;
                    f = net.minecraft.util.MathHelper.sin(f * f * f * f * (float) Math.PI);
                    float yaw = entity.attackedAtYaw;
                    GlStateManager.rotate(-yaw, 0.0F, 1.0F, 0.0F);
                    GlStateManager.rotate(-f * 14.0F, 0.0F, 0.0F, 1.0F);
                    GlStateManager.rotate(yaw, 0.0F, 1.0F, 0.0F);
                    ci.cancel();
                }
            }
        }
    }

    @Inject(
            method = "renderWorldPass",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;renderHand(FI)V")
    )
    private void mixclient$render3DVisuals(int pass, float partialTicks, long finishTimeNano, CallbackInfo ci) {
        mix.client.ornithe.visuals.Visuals3DSuite.renderWorld3D(Minecraft.getMinecraft(), partialTicks);
    }

    @Inject(method = "getNightVisionBrightness", at = @At("HEAD"), cancellable = true)
    private void mixclient$betterNightVision(EntityLivingBase entity, float partialTicks, CallbackInfoReturnable<Float> cir) {
        if (!MixLite.get().isEnabled(MixLite.Module.BETTER_NIGHT_VISION) || entity == null) return;
        if (!entity.isPotionActive(Potion.nightVision)) return;
        int dur = entity.getActivePotionEffect(Potion.nightVision).getDuration();
        // Smooth linear fade in last 10 seconds instead of vanilla's harsh 200-tick blinking strobe.
        cir.setReturnValue(dur >= 200 ? 1.0F : Math.max(0.0F, Math.min(1.0F, (dur - partialTicks) / 200.0F)));
    }

    @Redirect(
            method = "setupCameraTransform",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/entity/EntityPlayerSP;prevTimeInPortal:F")
    )
    private float mixclient$noNauseaPrev(EntityPlayerSP player) {
        if (MixLite.get().isEnabled(MixLite.Module.SHAKE_TWEAKS) && MixLite.get().noNauseaShake()) {
            return 0.0F;
        }
        return player.prevTimeInPortal;
    }

    @Redirect(
            method = "setupCameraTransform",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/entity/EntityPlayerSP;timeInPortal:F")
    )
    private float mixclient$noNauseaCur(EntityPlayerSP player) {
        if (MixLite.get().isEnabled(MixLite.Module.SHAKE_TWEAKS) && MixLite.get().noNauseaShake()) {
            return 0.0F;
        }
        return player.timeInPortal;
    }

    @Inject(method = "setupViewBobbing", at = @At("HEAD"), cancellable = true)
    private void mixclient$minimalViewBobbing(float partialTicks, CallbackInfo ci) {
        if (MixLite.get().isEnabled(MixLite.Module.MINIMAL_VIEW_BOBBING)) {
            ci.cancel();
        }
    }

    @Inject(method = "getFOVModifier", at = @At("RETURN"), cancellable = true)
    private void mixclient$zoomFov(float partialTicks, boolean useFOVSetting, CallbackInfoReturnable<Float> cir) {
        float fov = cir.getReturnValue();
        if (useFOVSetting) {
            Minecraft mc = Minecraft.getMinecraft();
            if (!MixLite.get().dynamicFov() && mc != null && mc.gameSettings != null) {
                fov = mc.gameSettings.fovSetting;
            }
            fov = MixLite.get().applyFovModifier(fov);
        }
        float multiplier = MixLite.get().zoomFovMultiplier();
        if (multiplier < 0.999f) {
            fov *= multiplier;
        }
        cir.setReturnValue(fov);
    }

    @Inject(method = "setupFog", at = @At("TAIL"))
    private void mixclient$clearWaterFog(int startCoords, float partialTicks, CallbackInfo ci) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.getRenderViewEntity() == null) return;
        if (MixLite.get().isEnabled(MixLite.Module.NO_BLINDNESS) && mc.thePlayer != null
                && mc.thePlayer.isPotionActive(net.minecraft.potion.Potion.blindness)) {
            GlStateManager.setFogStart(10000.0F);
            GlStateManager.setFogEnd(20000.0F);
            return;
        }
        if (!MixLite.get().isEnabled(MixLite.Module.CLEAR_WATER)) return;
        if (ActiveRenderInfo.getBlockAtEntityViewpoint(mc.theWorld, mc.getRenderViewEntity(), partialTicks).getMaterial() == Material.water) {
            GlStateManager.setFogDensity(0.008f);
        }
    }

    @Redirect(
            method = "updateCameraAndRender",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/EntityPlayerSP;setAngles(FF)V")
    )
    private void mixclient$freelookTurn(EntityPlayerSP player, float yaw, float pitch) {
        MixLite mix = MixLite.get();
        if (mix.isEnabled(MixLite.Module.RAW_INPUT)) {
            // Scale floating-point camera angles, not integer device counts:
            // rounding +/-1-count samples makes slow aim uneven and sign-biased.
            float scale = mix.rawInputScale();
            yaw *= scale;
            pitch *= scale;
        }
        if (mix.isFreelookActive()) {
            mix.turnFreelook(yaw, pitch);
            return;
        }
        player.setAngles(yaw, pitch);
    }
}
