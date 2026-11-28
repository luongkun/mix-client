package mix.client.mixui.injection.mixin.mixins.entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import mix.client.mixui.injection.interfaces.IMixinEntityPlayer;
import mix.client.mixui.management.event.impl.EventAttackEntity;
import mix.client.mixui.management.event.impl.EventJump;
import mix.client.mixui.management.mods.impl.skin3d.render.CustomizableModelPart;
import mix.client.mixui.management.mods.impl.waveycapes.sim.StickSimulation;
import mix.client.mixui.visuals.furiah.core.FuriahRuntime;
import net.minecraft.util.DamageSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;

@Mixin(EntityPlayer.class)
public class MixinEntityPlayer implements IMixinEntityPlayer {

    private CustomizableModelPart headLayer;
	private CustomizableModelPart[] skinLayer;
	
    private StickSimulation stickSimulation = new StickSimulation();
    
	@Inject(method = "attackTargetEntityWithCurrentItem", at = @At("HEAD"))
	public void attackEntity(Entity entity, CallbackInfo ci) {
		if(entity.canAttackWithItem()) {
			new EventAttackEntity(entity).call();
		}
	}
	
	@Inject(method = "jump", at = @At("HEAD"))
    public void preJump(CallbackInfo ci) {
		new EventJump().call();
	}

	@Inject(method = "onDeath", at = @At("HEAD"))
	public void preDeath(DamageSource source, CallbackInfo ci) {
		FuriahRuntime.get().death((EntityPlayer) (Object) this);
	}
	
    @Inject(method = "onUpdate", at = @At("HEAD"))
    private void moveCloakUpdate(CallbackInfo info) {
        if((Object)this instanceof EntityPlayer) {
            simulate((EntityPlayer)(Object)this);
        }
    }
    
    @Override
    public StickSimulation getSimulation() {
        return stickSimulation;
    }
    
	@Override
	public CustomizableModelPart[] getSkinLayers() {
		return skinLayer;
	}
	
	@Override
	public void setupSkinLayers(CustomizableModelPart[] box) {
		this.skinLayer = box;
	}
	
	@Override
	public CustomizableModelPart getHeadLayers() {
		return headLayer;
	}
	
	@Override
	public void setupHeadLayers(CustomizableModelPart box) {
		this.headLayer = box;
	}
}
