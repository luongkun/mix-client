package mix.client.mixui.visuals.furiah.module.targetaura;

import mix.client.mixui.visuals.furiah.setting.ModeSetting;

final class AuraEffectSetting extends ModeSetting<EffectType> {
   private final TargetAuraModule module;

   AuraEffectSetting(TargetAuraModule module) {
      super("effect", "Effect", "The look of the aura.", EffectType.class, EffectType.ORBIT_RINGS);
      this.module = module;
      this.style(ModeSetting.Style.CARDS);
   }

   
}
