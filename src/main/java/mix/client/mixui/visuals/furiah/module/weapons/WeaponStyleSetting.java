package mix.client.mixui.visuals.furiah.module.weapons;

import mix.client.mixui.visuals.furiah.setting.ModeSetting;

public final class WeaponStyleSetting extends ModeSetting<WeaponOptions.WeaponStyle> {
   private final WeaponsModule module;

   WeaponStyleSetting(WeaponsModule module, String id, String name, String description) {
      super(id, name, description, WeaponOptions.WeaponStyle.class, WeaponOptions.WeaponStyle.HD);
      this.module = module;
   }

   
}
