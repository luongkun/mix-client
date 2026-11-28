package mix.client.mixui.visuals.furiah.module.sky;

import mix.client.mixui.visuals.furiah.setting.ModeSetting;

public final class SkyStyleSetting extends ModeSetting<SkyStyle> {
   private final SkyModule module;

   SkyStyleSetting(SkyModule module) {
      super("style", "Sky", "The sky you see: click a card (it crossfades in).", SkyStyle.class, SkyStyle.MOLTEN_MARBLE);
      this.module = module;
      this.style(ModeSetting.Style.CARDS);
   }

   
}
