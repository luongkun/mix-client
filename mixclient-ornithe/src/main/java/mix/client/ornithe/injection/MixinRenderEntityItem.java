package mix.client.ornithe.injection;

import java.util.HashMap;
import java.util.Map;

import mix.client.ornithe.MixLite;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderEntityItem;
import net.minecraft.entity.item.EntityItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from OneClient's {@code O-ItemPhysicLite} ({@code ItemEntityRendererMixin}):
 * removes item bobbing and idle Y-spin, laying dropped items flat on the ground
 * with deterministic motion-aligned yaw and natural air tumble.
 */
@Mixin(RenderEntityItem.class)
public abstract class MixinRenderEntityItem {

    @Unique
    private final Map<Integer, Float> mixclient$groundYaws = new HashMap<>();

    @Redirect(
            method = "m_34765557",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/MathHelper;sin(F)F")
    )
    private float mixclient$noBobbing(float angle) {
        if (MixLite.get().isEnabled(MixLite.Module.ITEM_PHYSICS)) {
            return 0.0F;
        }
        return net.minecraft.util.MathHelper.sin(angle);
    }

    @Redirect(
            method = "m_34765557",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;rotate(FFFF)V")
    )
    private void mixclient$noIdleSpin(float angle, float x, float y, float z) {
        if (!MixLite.get().isEnabled(MixLite.Module.ITEM_PHYSICS)) {
            GlStateManager.rotate(angle, x, y, z);
        }
    }

    @Inject(
            method = "doRender(Lnet/minecraft/entity/item/EntityItem;DDDFF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/RenderEntityItem;m_34765557(Lnet/minecraft/entity/item/EntityItem;DDDFLnet/minecraft/client/resources/model/IBakedModel;)I",
                    shift = At.Shift.AFTER
            )
    )
    private void mixclient$applyItemPhysics(EntityItem entity, double x, double y, double z,
                                            float entityYaw, float partialTicks, CallbackInfo ci) {
        if (entity == null) return;
        /* UHC Overlay: scale up critical UHC drops (Gold, Gapples, Diamonds, Heads) */
        if (MixLite.get().isEnabled(MixLite.Module.UHC_OVERLAY) && entity.getEntityItem() != null) {
            net.minecraft.item.Item item = entity.getEntityItem().getItem();
            if (item == net.minecraft.init.Items.golden_apple
                    || item == net.minecraft.init.Items.gold_ingot
                    || item == net.minecraft.init.Items.gold_nugget
                    || item == net.minecraft.init.Items.diamond
                    || item == net.minecraft.init.Items.skull
                    || item == net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.gold_ore)) {
                float u = MixLite.get().uhcOverlayScale();
                GlStateManager.scale(u, u, u);
            }
        }
        if (MixLite.get().isEnabled(MixLite.Module.DROPPED_ITEM_SCALE)) {
            float s = MixLite.get().droppedItemScale();
            GlStateManager.scale(s, s, s);
        }
        if (MixLite.get().isEnabled(MixLite.Module.ITEMS_2D) && !MixLite.get().isEnabled(MixLite.Module.ITEM_PHYSICS)) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            if (mc != null && mc.getRenderManager() != null) {
                GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0.0F, 1.0F, 0.0F);
                GlStateManager.scale(1.0F, 1.0F, 0.05F);
            }
            return;
        }
        if (!MixLite.get().isEnabled(MixLite.Module.ITEM_PHYSICS)) {
            return;
        }
        int id = entity.getEntityId();
        double mx = entity.motionX;
        double mz = entity.motionZ;
        float yaw;
        if (mx * mx + mz * mz > 1.0E-4D) {
            yaw = (float) Math.toDegrees(Math.atan2(-mx, mz)) + ((id % 30) - 15);
            if (mixclient$groundYaws.size() > 512) mixclient$groundYaws.clear();
            mixclient$groundYaws.put(id, yaw);
        } else {
            Float cached = mixclient$groundYaws.get(id);
            if (cached == null) {
                yaw = (id * 73) % 360;
                if (mixclient$groundYaws.size() > 512) mixclient$groundYaws.clear();
                mixclient$groundYaws.put(id, yaw);
            } else {
                yaw = cached;
            }
        }
        GlStateManager.translate(0.0F, -0.06F, 0.0F);
        GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(yaw, 0.0F, 0.0F, 1.0F);
        if (!entity.onGround) {
            float spin = (entity.getAge() + partialTicks) * 14.0F;
            GlStateManager.rotate(spin, 1.0F, 0.5F, 0.0F);
        }
    }
}
