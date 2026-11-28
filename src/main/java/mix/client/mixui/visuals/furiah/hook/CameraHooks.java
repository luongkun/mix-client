package mix.client.mixui.visuals.furiah.hook;

import mix.client.mixui.visuals.furiah.core.FuriahsVisuals;
import mix.client.mixui.visuals.furiah.module.weapons.WeaponHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MouseHelper;

public final class CameraHooks {
   private static boolean mouseInstalled;
   private static EntityLivingBase hurtEntity;
   private static int savedHurt;
   private static int savedMaxHurt;
   private static boolean handPaused;
   private static boolean failed;

   private CameraHooks() {
   }

   static void install() {
      Minecraft mc = Minecraft.getMinecraft();
      CameraHooks.FvMouseHelper f = Swap.upgrade(mc.mouseHelper, MouseHelper.class, CameraHooks.FvMouseHelper.class);
      if (f != null) {
         mc.mouseHelper = f;
         mouseInstalled = true;
         Hooks.on("turn");
      }

      Hooks.on("hurtShake");
   }

   static void uninstall() {
      Minecraft mc = Minecraft.getMinecraft();
      hurtRestore();
      if (Swap.ours(mc.mouseHelper, CameraHooks.FvMouseHelper.class)) {
         mc.mouseHelper = Swap.downgrade(mc.mouseHelper, MouseHelper.class);
      }

      mouseInstalled = false;
      Hooks.off("turn", "hurtShake");
   }

   static void hurtApply() {
   }

   static void hurtRestore() {
      EntityLivingBase e = hurtEntity;
      if (e != null) {
         hurtEntity = null;
         e.hurtTime = savedHurt;
         e.maxHurtTime = savedMaxHurt;
      }
   }

   static void handItemStart() {
      if (hurtEntity != null) {
         handPaused = true;
         hurtRestore();
      }
   }

   static void handItemEnd() {
      if (handPaused) {
         handPaused = false;
         hurtApply();
      }
   }

   private static void fail(Throwable t) {
      if (!failed) {
         failed = true;
         FuriahsVisuals.LOG.error("Hooks: a camera hook threw; it is logged once", t);
      }
   }

   public static class FvMouseHelper extends MouseHelper {
      public void mouseXYChange() {
         super.mouseXYChange();
         Minecraft mc = Minecraft.getMinecraft();
         if (Bridge.active() && mc.thePlayer != null && (this.deltaX != 0 || this.deltaY != 0)) {
            try {
               float f = mc.gameSettings.mouseSensitivity * 0.6F + 0.2F;
               float f1 = f * f * f * 8.0F;
               float yaw = this.deltaX * f1;
               float pitch = this.deltaY * f1 * (mc.gameSettings.invertMouse ? -1 : 1);
               if (WeaponHooks.turn(mc.thePlayer, yaw, pitch)) {
                  this.deltaX = 0;
                  this.deltaY = 0;
               }
            } catch (Throwable var6) {
               CameraHooks.fail(var6);
            }
         }
      }
   }
}
