package mix.client.mixui.injection.mixin.mixins.render;

import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mix.client.mixui.management.event.impl.EventFireOverlay;
import mix.client.mixui.management.event.impl.EventRenderItemInFirstPerson;
import mix.client.mixui.management.event.impl.EventWaterOverlay;
import mix.client.mixui.management.mods.impl.GlobalSettingsMod;
import mix.client.mixui.management.mods.impl.OldAnimationsMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemMap;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;

@Mixin(ItemRenderer.class)
public class MixinItemRenderer {
	
    @Shadow
    @Final
    private Minecraft mc;
    
    @Shadow
    private ItemStack itemToRender;
    
    @Shadow
    private float prevEquippedProgress;
    
    @Shadow
    private float equippedProgress;
    
    @Shadow
    private int equippedItemSlot;
    
    private boolean mixLeftHandActive;

	@Inject(method = "renderItemInFirstPerson", at = @At("HEAD"))
	public void renderItemInFirstPerson(CallbackInfo ci) {
		new EventRenderItemInFirstPerson().call();
		GlobalSettingsMod gs = GlobalSettingsMod.getInstance();
		if (gs != null && gs.isLeftHandMode() && !(itemToRender != null && itemToRender.getItem() instanceof ItemMap)) {
			mixLeftHandActive = true;
			GlStateManager.pushMatrix();
			GlStateManager.scale(-1.0F, 1.0F, 1.0F);
			GL11.glFrontFace(GL11.GL_CW);
		} else {
			mixLeftHandActive = false;
		}
	}

	@Inject(method = "renderItemInFirstPerson", at = @At("RETURN"))
	public void postRenderItemInFirstPerson(CallbackInfo ci) {
		if (mixLeftHandActive) {
			mixLeftHandActive = false;
			GL11.glFrontFace(GL11.GL_CCW);
			GlStateManager.popMatrix();
		}
	}
    
    @Inject(method = "renderWaterOverlayTexture", at = @At("HEAD"), cancellable = true)
    private void preRenderWaterOverlayTexture(CallbackInfo ci) {
    	
    	EventWaterOverlay event = new EventWaterOverlay();
    	event.call();
    	
    	if(event.isCancelled()) {
    		ci.cancel();
    	}
    }
    
    @Inject(at = @At("HEAD"), method = "renderFireInFirstPerson", cancellable = true)
    private void renderFireInFirstPerson(CallbackInfo ci) {
    	
    	EventFireOverlay event = new EventFireOverlay();
    	event.call();
    	
    	if(event.isCancelled()) {
    		ci.cancel();
    	}
    }
    
    @ModifyConstant(method = "renderItemInFirstPerson", constant = @Constant(floatValue = 0.0f))
    public float modifyTransformItem(float original, float partialTicks) {
    	
        AbstractClientPlayer abstractClientPlayer = mc.thePlayer;
        OldAnimationsMod mod = OldAnimationsMod.getInstance();
        
        return mod.isToggled() && mod.getBlockHitSetting().isToggled() ? abstractClientPlayer.getSwingProgress(partialTicks) : original;
    }
    
    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
    private void preRenderItemAsuraSword(EntityLivingBase entityIn, ItemStack heldStack,
                                         ItemCameraTransforms.TransformType transform, CallbackInfo ci) {
        if (transform == ItemCameraTransforms.TransformType.THIRD_PERSON
                && entityIn == mc.thePlayer
                && heldStack != null && heldStack.getItem() instanceof ItemSword) {
            mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.CustomWeapon cw =
                    mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.getInstance().getEquippedWeapon();
            if (cw != null) {
                mix.client.mixui.management.wardrobe.WardrobeCosmeticRenderer.renderCustomWeapon(cw, false, false);
                ci.cancel();
            }
        }
    }

    @Redirect(method = "renderItemInFirstPerson", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemRenderer;renderItem(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/renderer/block/model/ItemCameraTransforms$TransformType;)V"))
    public void oldRod(ItemRenderer instance, EntityLivingBase entityIn, ItemStack heldStack, ItemCameraTransforms.TransformType transform) {
    	
    	if (heldStack != null && heldStack.getItem() instanceof ItemSword) {
    		mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.CustomWeapon cw =
    				mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.getInstance().getEquippedWeapon();
    		if (cw != null) {
    			mix.client.mixui.management.wardrobe.WardrobeCosmeticRenderer.renderCustomWeapon(cw, true, false);
    			return;
    		}
    	}

    	OldAnimationsMod mod = OldAnimationsMod.getInstance();
    	
        if (mod.isToggled() && mod.getRodSetting().isToggled() && !mc.getRenderItem().shouldRenderItemIn3D(heldStack)) {
        	
            if (heldStack.getItem().shouldRotateAroundWhenRendering()) {
                GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            }
            
            GlStateManager.translate(0.58800083f, 0.06999986f, -0.77000016f);
            GlStateManager.scale(1.5f, 1.5f, 1.5f);
            GlStateManager.rotate(50.0F, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(335.0F, 0.0F, 0.0F, 1.0F);
            GlStateManager.translate(-0.9375F, -0.0625F, 0.0F);
            GlStateManager.scale(-2, 2, -2);
            GlStateManager.scale(0.5f, 0.5f, 0.5f);
            
            instance.renderItem(entityIn, heldStack, ItemCameraTransforms.TransformType.NONE);
        } else {
            instance.renderItem(entityIn, heldStack, ItemCameraTransforms.TransformType.FIRST_PERSON);
        }
    }
    
    @Inject(method = "updateEquippedItem", at = @At("HEAD"), cancellable = true)
    private void preUpdateEquippedItem(CallbackInfo ci) {
    	
    	OldAnimationsMod mod = OldAnimationsMod.getInstance();
    	
        if (mod.isToggled() && mod.getItemSwitchSetting().isToggled()) {
            ci.cancel();
            prevEquippedProgress = equippedProgress;
            EntityPlayerSP player = mc.thePlayer;
            ItemStack itemstack = player.inventory.getCurrentItem();
            boolean flag = equippedItemSlot == player.inventory.currentItem && itemstack == itemToRender;
            
            if (itemToRender == null && itemstack == null) {
                flag = true;
            }
            
            if (itemstack != null && itemToRender != null && itemstack != itemToRender && itemstack.getItem() == itemToRender.getItem() && itemstack.getItemDamage() == itemToRender.getItemDamage()) {
                itemToRender = itemstack;
                flag = true;
            }
            
            float f = 0.4F;
            float f1 = flag ? 1.0F : 0.0F;
            float f2 = f1 - equippedProgress;
            
            if (f2 < -f) {
                f2 = -f;
            }
            
            if (f2 > f) {
                f2 = f;
            }
            
            equippedProgress += f2;
            
            if (equippedProgress < 0.1F) {
                itemToRender = itemstack;
                equippedItemSlot = player.inventory.currentItem;
            }
        }
    }
}
