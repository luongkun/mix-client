package mix.client.mixui.visuals.furiah.hook;

import mix.client.mixui.visuals.furiah.core.FuriahsVisuals;

final class Sections {
   private static boolean failed;

   private Sections() {
   }

   static void start(String name, String parent, String grand) {
      try {
         if ("level".equals(parent)) {
            if ("camera".equals(name)) {
               WorldHooks.fogColors();
               CameraHooks.hurtApply();
            } else if ("sky".equals(name)) {
               WorldHooks.skyStart();
            } else if ("clouds".equals(name)) {
               WorldHooks.cloudsStart();
            } else if ("weather".equals(name)) {
               WorldHooks.applyTemperature();
            } else if ("hand".equals(name)) {
               Bridge.hand();
            } else if ("center".equals(name)) {
               Bridge.lightmapDone();
            }
         } else if ("gameRenderer".equals(parent)) {
            if ("level".equals(name)) {
               Bridge.frameStart();
               Bridge.levelStart();
            } else if ("gui".equals(name) && "root".equals(grand)) {
               Bridge.beforeHud();
            }
         } else if ("gameRenderer".equals(name)) {
            if ("tick".equals(parent)) {
               WorldHooks.applyWeather();
               WorldHooks.applyTemperature();
            }
         }
      } catch (Throwable var4) {
         fail(var4);
      }
   }

   static void end(String name, String parent, String grand) {
      try {
         if ("level".equals(parent)) {
            if ("camera".equals(name) || "hand".equals(name)) {
               CameraHooks.hurtRestore();
            } else if ("sky".equals(name)) {
               WorldHooks.skyEnd();
            } else if ("clouds".equals(name)) {
               WorldHooks.cloudsEnd();
            } else if ("weather".equals(name)) {
               WorldHooks.restoreTemperature();
            }
         } else if ("gameRenderer".equals(parent)) {
            if ("level".equals(name)) {
               Bridge.levelEnd();
            } else if ("gui".equals(name) && "root".equals(grand)) {
               Bridge.afterHud();
            }
         } else if ("gameRenderer".equals(name)) {
            if ("tick".equals(parent)) {
               WorldHooks.restoreWeather();
               WorldHooks.restoreTemperature();
            }
         }
      } catch (Throwable var4) {
         fail(var4);
      }
   }

   private static void fail(Throwable t) {
      if (!failed) {
         failed = true;
         FuriahsVisuals.LOG.error("Hooks: a frame hook threw; it is logged once and the frame goes on", t);
      }
   }
}
