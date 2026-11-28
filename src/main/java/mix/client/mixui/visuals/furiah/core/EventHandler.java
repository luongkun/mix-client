package mix.client.mixui.visuals.furiah.core;

import mix.client.mixui.visuals.furiah.compat.EntityViewRenderEvent;
import mix.client.mixui.visuals.furiah.compat.RenderGameOverlayEvent;
import mix.client.mixui.visuals.furiah.fx.FxFrame;
import mix.client.mixui.visuals.furiah.fx.kit.KitTextures;
import mix.client.mixui.visuals.furiah.module.ambience.AmbienceModule;
import mix.client.mixui.visuals.furiah.module.ambience.FogCapture;
import mix.client.mixui.visuals.furiah.module.weapons.WeaponHooks;
import mix.client.mixui.visuals.furiah.render.post.PostChain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.IChatComponent;

public final class EventHandler {
   private final Minecraft mc = Minecraft.getMinecraft();
   private WorldClient lastWorld;

   EventHandler() {
   }

   public void onClientTick() {
      FuriahsVisuals mod = FuriahsVisuals.instance;
      GameClock.tick(this.mc);
      ClientClock.tick();
      PostChain.tick();
      if (this.mc.theWorld != this.lastWorld) {
         this.lastWorld = this.mc.theWorld;
         TestDummy.onWorldChange();
         mod.getHitConfirmer().clear();
         mod.getModules().worldChanged();
      }

      Combat.tick(this.mc);
      mod.getModules().clientTick();
      if (this.mc.theWorld != null && this.mc.thePlayer != null) {
         TestDummy.tick(this.mc);
         mod.getHitConfirmer().tick(this.mc);
         mod.getModules().tick();
      }

      mod.getConfig().tick();
   }

   public void onAttack(EntityPlayer entityPlayer, Entity target) {
      if (this.mc.thePlayer != null && entityPlayer == this.mc.thePlayer) {
         FuriahsVisuals.instance.onLocalAttack(entityPlayer, target);
      }
   }

   public void onLivingDeath(EntityPlayer victim) {
      if (victim != null && victim != this.mc.thePlayer && this.mc.theWorld != null && victim.worldObj == this.mc.theWorld) {
         FuriahsVisuals.instance.getKillEffects().onDeath(victim);
      }
   }

   public void onRenderTickStart(float renderTickTime) {
      GameClock.frame(this.mc, renderTickTime);
      ClientClock.frame(this.mc, renderTickTime);
      KitTextures.uploadReady();
   }

   public void onChat(IChatComponent message, byte type) {
      if (type != 2 && message != null && this.mc.theWorld != null) {
         FuriahsVisuals.instance.getModules().chat(message.getFormattedText());
      }
   }

   public boolean onRenderPlayer(EntityPlayer entityPlayer) {
      return entityPlayer != null && FuriahsVisuals.instance.getModules().hidesPlayer(entityPlayer);
   }

   public void onFogColors(EntityViewRenderEvent.FogColors event) {
      if (this.mc.theWorld != null) {
         FuriahsVisuals.instance.getModules().fogColors(event);
      }
   }

   public void onFogColorsFinal(EntityViewRenderEvent.FogColors event) {
      if (this.mc.theWorld != null) {
         FogCapture.colors(event);
      }
   }

   public void onRenderFog(EntityViewRenderEvent.RenderFogEvent event) {
      if (this.mc.theWorld != null) {
         FuriahsVisuals.instance.getModules().renderFog(event);
      }
   }

   public void onRenderFogFinal(EntityViewRenderEvent.RenderFogEvent event) {
      if (this.mc.theWorld != null) {
         AmbienceModule ambience = FuriahsVisuals.instance.getAmbience();
         FogCapture.fog(event, ambience == null ? 1.0F : ambience.fogFactor());
      }
   }

   public void onRenderWorldLast(float partialTicks) {
      if (this.mc.theWorld != null) {
         FxFrame.nextFrame();
         FuriahsVisuals.instance.getModules().renderWorld(partialTicks, this.mc.gameSettings.hideGUI);
      }
   }

   public void onRenderWorldLastFinal() {
      if (this.mc.theWorld != null) {
         PostChain.beforeHandEvent();
      }
   }

   public void onRenderHand(float partialTicks, int renderPass) {
      if (this.mc.theWorld != null) {
         FuriahsVisuals.instance.getModules().renderHand(partialTicks, renderPass);
      }
   }

   public void onRenderOverlay(float partialTicks) {
      if (this.mc.theWorld != null) {
         PostChain.beforeHudEvent(partialTicks);
         FuriahsVisuals.instance.getModules().renderOverlay(partialTicks);
      }
   }

   public boolean onRenderOverlayElement(RenderGameOverlayEvent.ElementType type, float partialTicks) {
      return type != RenderGameOverlayEvent.ElementType.ALL
         && this.mc.theWorld != null
         && FuriahsVisuals.instance.getModules().overlayElement(type, partialTicks);
   }

   public void onRenderOverlayPost(RenderGameOverlayEvent.ElementType type, float partialTicks) {
      if (this.mc.theWorld != null) {
         if (type == RenderGameOverlayEvent.ElementType.ALL) {
            FuriahsVisuals.instance.getModules().renderHud(partialTicks);
            PostChain.afterHudEvent();
         } else {
            FuriahsVisuals.instance.getModules().overlayElementPost(type, partialTicks);
         }
      }
   }

   public void onDrawScreen(GuiScreen gui) {
      FuriahsVisuals.instance.getModules().screenDrawn(gui);
   }

   public boolean onScreenMouse(GuiScreen gui) {
      return FuriahsVisuals.instance.getModules().screenMouse(gui);
   }

   public boolean onScreenKey(GuiScreen gui) {
      return FuriahsVisuals.instance.getModules().screenKey(gui);
   }
}
