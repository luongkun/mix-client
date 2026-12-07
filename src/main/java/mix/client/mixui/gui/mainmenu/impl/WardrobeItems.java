package mix.client.mixui.gui.mainmenu.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import mix.client.mixui.visuals.furiah.core.FuriahRuntime;
import mix.client.mixui.visuals.furiah.core.FuriahsVisuals;
import mix.client.mixui.visuals.furiah.module.Module;
import mix.client.mixui.visuals.furiah.module.ambience.AmbienceModule;
import mix.client.mixui.visuals.furiah.module.ambience.AmbientStyle;
import mix.client.mixui.visuals.furiah.module.glow.GlowModule;
import mix.client.mixui.visuals.furiah.module.hit.HitEffectModule;
import mix.client.mixui.visuals.furiah.module.hit.HitStyle;
import mix.client.mixui.visuals.furiah.module.kill.KillEffectsModule;
import mix.client.mixui.visuals.furiah.module.kill.KillStyle;
import mix.client.mixui.visuals.furiah.module.landing.LandingImpactModule;
import mix.client.mixui.visuals.furiah.module.landing.LandingStyle;
import mix.client.mixui.visuals.furiah.module.particles.ParticlesModule;
import mix.client.mixui.visuals.furiah.module.sky.SkyModule;
import mix.client.mixui.visuals.furiah.module.sky.SkyStyle;
import mix.client.mixui.visuals.furiah.module.targetaura.EffectType;
import mix.client.mixui.visuals.furiah.module.targetaura.TargetAuraModule;
import mix.client.mixui.visuals.furiah.module.trails.TrailStyle;
import mix.client.mixui.visuals.furiah.module.trails.TrailsModule;
import mix.client.mixui.visuals.furiah.module.weapons.WeaponDef;
import mix.client.mixui.visuals.furiah.module.weapons.WeaponsModule;
import mix.client.mixui.visuals.furiah.setting.PresetSetting;

/**
 * Every effect the client can wear, as one flat list for the wardrobe.
 *
 * <p>The list is built once (modules never change at runtime); "is it worn"
 * is read live through a supplier, and "wear it" goes through the same
 * select calls the Cosmetics category uses, so the two screens can never
 * disagree about which style is active. Wearing also switches the module
 * on, taking it off switches the module off but keeps the style.</p>
 */
public final class WardrobeItems {

    static final String TRAIL = "Trail";
    static final String LANDING = "Landing";
    static final String AMBIENCE = "Ambience";
    static final String KILL = "Kill effect";
    static final String HIT = "Hit effect";
    static final String PARTICLES = "Particles";
    static final String AURA = "Target aura";
    static final String GLOW = "Glow";
    static final String WEAPONS = "Weapons";
    static final String SKIES = "Skies";

    static final int FALLBACK_COLOR = 0x8A93A6;

    private static List<Item> effects;

    private WardrobeItems() {
    }

    public static List<Item> effects() {
        List<Item> list = effects;
        if (list == null) {
            list = build();
            effects = list;
        }
        return list;
    }

    /** Families in list order, without duplicates. */
    public static List<String> families() {
        List<String> out = new ArrayList<String>();
        for (Item item : effects()) {
            if (!out.contains(item.family)) {
                out.add(item.family);
            }
        }
        return out;
    }

    public static int wornCount() {
        int count = 0;
        for (Item item : effects()) {
            if (item.isWorn()) {
                count++;
            }
        }
        return count;
    }

    private static List<Item> build() {
        List<Item> list = new ArrayList<Item>();
        try {
            TrailsModule module = FuriahRuntime.trails();
            for (final TrailStyle style : TrailStyle.values()) {
                list.add(new Item(TRAIL, style.displayName(), style.description(),
                        color(module.getStyle(style).color.getDisplayColor()), module,
                        () -> module.style.get() == style,
                        () -> {
                            module.style.set(style);
                            if (!module.combine.get()) {
                                for (TrailStyle other : TrailStyle.values()) {
                                    module.getStyle(other).on.set(other == style);
                                }
                            }
                            module.getStyle(style).on.set(true);
                        }));
            }
        } catch (Throwable ignored) {
        }
        try {
            final LandingImpactModule module = FuriahRuntime.landing();
            for (final LandingStyle style : LandingStyle.values()) {
                list.add(new Item(LANDING, style.displayName(), style.description(),
                        color(module.getStyle(style).color.getDisplayColor()), module,
                        () -> module.style.get() == style, () -> module.style.set(style)));
            }
        } catch (Throwable ignored) {
        }
        try {
            final AmbienceModule module = FuriahRuntime.ambience();
            for (final AmbientStyle style : AmbientStyle.values()) {
                list.add(new Item(AMBIENCE, style.displayName(), style.description(),
                        color(module.style(style).color.getDisplayColor()), module,
                        () -> module.editing.get() == style, () -> {
                            module.editing.set(style);
                            for (AmbientStyle other : AmbientStyle.values()) {
                                module.style(other).setEnabled(other == style);
                            }
                        }));
            }
        } catch (Throwable ignored) {
        }
        try {
            final KillEffectsModule module = FuriahRuntime.kill();
            for (final KillStyle style : KillStyle.values()) {
                list.add(new Item(KILL, style.displayName(), style.description(),
                        color(module.getStyle(style).color.getDisplayColor()), module,
                        () -> module.style.get() == style, () -> module.style.set(style)));
            }
        } catch (Throwable ignored) {
        }
        try {
            final HitEffectModule module = FuriahRuntime.hit();
            for (final HitStyle style : HitStyle.values()) {
                list.add(new Item(HIT, style.displayName(), style.description(),
                        color(module.getStyle(style).color.getDisplayColor()), module,
                        () -> module.style.get() == style, () -> module.style.set(style)));
            }
        } catch (Throwable ignored) {
        }
        try {
            final ParticlesModule module = FuriahRuntime.particles();
            for (final ParticlesModule.Replacement replacement : ParticlesModule.Replacement.values()) {
                list.add(new Item(PARTICLES, replacement.displayName(), replacement.description(),
                        FALLBACK_COLOR, module,
                        () -> module.replacement.get() == replacement,
                        () -> module.replacement.set(replacement)));
            }
        } catch (Throwable ignored) {
        }
        try {
            final TargetAuraModule module = FuriahRuntime.targetAura();
            for (final EffectType type : EffectType.values()) {
                list.add(new Item(AURA, type.displayName(), type.description(),
                        color(module.getEffect(type).color.getDisplayColor()), module,
                        () -> module.effect.get() == type, () -> module.effect.set(type)));
            }
        } catch (Throwable ignored) {
        }
        try {
            final GlowModule module = FuriahRuntime.glow();
            for (final PresetSetting.Chip preset : module.glowPresets()) {
                list.add(new Item(GLOW, preset.name, preset.description,
                        color(preset.colorA), module,
                        () -> preset.id.equals(module.currentGlowPreset()),
                        () -> module.applyGlowPreset(preset.id)));
            }
        } catch (Throwable ignored) {
        }
        try {
            final WeaponsModule module = FuriahRuntime.weapons();
            for (final WeaponDef weapon : module.weapons()) {
                list.add(new Item(WEAPONS, weapon.name, weapon.description,
                        color(weapon.accentColor), module,
                        () -> weapon.id.equals(module.selectedWeaponId()),
                        () -> module.equipWeapon(weapon.id)));
            }
        } catch (Throwable ignored) {
        }
        try {
            final SkyModule module = FuriahRuntime.sky();
            for (final SkyStyle style : SkyStyle.values()) {
                list.add(new Item(SKIES, style.displayName(), style.description(),
                        color(style.colorA), module,
                        () -> module.style.get() == style, () -> module.style.set(style)));
            }
        } catch (Throwable ignored) {
        }
        return list;
    }

    private static int color(int argb) {
        return argb & 0xFFFFFF;
    }

    /** One wearable effect. */
    public static final class Item {
        public final String family;
        public final String name;
        public final String description;
        public final int color;
        private final Module module;
        private final Supplier<Boolean> selected;
        private final Runnable select;

        private Item(String family, String name, String description, int color, Module module,
                     Supplier<Boolean> selected, Runnable select) {
            this.family = family;
            this.name = name == null ? "?" : name;
            this.description = description == null ? "" : description;
            this.color = color == 0 ? FALLBACK_COLOR : color;
            this.module = module;
            this.selected = selected;
            this.select = select;
        }

        public boolean isWorn() {
            try {
                return module.isEnabled() && selected.get();
            } catch (Throwable ignored) {
                return false;
            }
        }

        /** Whether the family's module is switched on, whatever style it shows. */
        boolean moduleEnabled() {
            return module.isEnabled();
        }

        /** Wear it: pick the style and switch its module on. */
        public void wear() {
            select.run();
            module.setEnabled(true);
            save();
        }

        /** Take it off: the module goes off, the style stays for next time. */
        public void takeOff() {
            module.setEnabled(false);
            save();
        }

        private static void save() {
            if (FuriahsVisuals.instance != null && FuriahsVisuals.instance.getConfig() != null) {
                FuriahsVisuals.instance.getConfig().saveIfDirty();
            }
        }
    }
}
