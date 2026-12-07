package mix.client.ornithe.mods;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

import mix.client.ornithe.MixClientOrnithe;
import mix.client.ornithe.MixLite;
import mix.client.ornithe.gui.LiteBackend;
import org.lwjgl.input.Keyboard;

/**
 * Lightweight, zero-overhead Forge-parity Setting runtime for Ornithe Fabric.
 * Mirrors Forge's {@code BooleanSetting}, {@code NumberSetting}, {@code ComboSetting},
 * {@code ColorSetting}, and {@code KeybindSetting} 1:1 while exposing each setting
 * directly as a {@link LiteBackend.SettingEntry} with automatic persistence.
 */
public final class ForgeSettingStore {

    public static abstract class BaseSetting implements LiteBackend.SettingEntry {
        protected final MixLite.Module owner;
        protected final String id;
        protected final String name;
        protected final String desc;
        protected final String section;

        protected BaseSetting(MixLite.Module owner, String id, String name, String desc, String section) {
            this.owner = owner;
            this.id = id;
            this.name = name;
            this.desc = desc;
            this.section = section;
        }

        @Override public String id() { return id; }
        @Override public String name() { return name; }
        @Override public String description() { return desc; }
        @Override public String tab() { return "General"; }
        @Override public String section() { return section; }

        String propKey() {
            return "forge." + owner.name() + "." + id;
        }

        abstract void load(String raw);
        abstract String saveValue();
    }

    public static final class BoolSetting extends BaseSetting {
        private boolean value;

        public BoolSetting(MixLite.Module owner, String id, String name, String desc, String section, boolean def) {
            super(owner, id, name, desc, section);
            this.value = def;
        }

        public boolean get() { return value; }
        @Override public LiteBackend.SettingKind kind() { return LiteBackend.SettingKind.TOGGLE; }
        @Override public boolean boolValue() { return value; }
        @Override public void setBool(boolean v) { value = v; save(); }
        @Override void load(String raw) { if (raw != null) value = Boolean.parseBoolean(raw.trim()); }
        @Override String saveValue() { return Boolean.toString(value); }
    }

    public static final class NumSetting extends BaseSetting {
        private float value;
        private final float min;
        private final float max;
        private final boolean integer;
        private final String suffix;

        public NumSetting(MixLite.Module owner, String id, String name, String desc, String section,
                          float def, float min, float max, boolean integer, String suffix) {
            super(owner, id, name, desc, section);
            this.value = clamp(def, min, max);
            this.min = min;
            this.max = max;
            this.integer = integer;
            this.suffix = suffix == null ? "" : suffix;
        }

        public float get() { return value; }
        public int getInt() { return Math.round(value); }
        @Override public LiteBackend.SettingKind kind() { return LiteBackend.SettingKind.SLIDER; }
        @Override public float sliderValue() { return value; }
        @Override public float sliderMin() { return min; }
        @Override public float sliderMax() { return max; }
        @Override public void setSlider(float v) {
            value = integer ? Math.round(clamp(v, min, max)) : clamp(v, min, max);
            save();
        }
        @Override public String sliderText() {
            if (integer) return Math.round(value) + suffix;
            return String.format(Locale.ROOT, "%.2f%s", value, suffix);
        }
        @Override void load(String raw) {
            if (raw == null) return;
            try {
                float parsed = Float.parseFloat(raw.trim());
                value = integer ? Math.round(clamp(parsed, min, max)) : clamp(parsed, min, max);
            } catch (NumberFormatException ignored) {
            }
        }
        @Override String saveValue() {
            return integer ? Integer.toString(Math.round(value)) : String.format(Locale.ROOT, "%.3f", value);
        }
    }

    public static final class ComboSetting extends BaseSetting {
        private int index;
        private final String[] options;

        public ComboSetting(MixLite.Module owner, String id, String name, String desc, String section,
                            int defIndex, String... options) {
            super(owner, id, name, desc, section);
            this.options = (options == null || options.length == 0) ? new String[] { "Default" } : options;
            this.index = Math.max(0, Math.min(this.options.length - 1, defIndex));
        }

        public int index() { return index; }
        public String label() { return options[index]; }
        public boolean is(String opt) { return options[index].equalsIgnoreCase(opt); }
        @Override public LiteBackend.SettingKind kind() { return LiteBackend.SettingKind.CHOICE; }
        @Override public String choiceLabel() { return options[index]; }
        @Override public void cycleChoice() { index = (index + 1) % options.length; save(); }
        @Override void load(String raw) {
            if (raw == null) return;
            try {
                int idx = Integer.parseInt(raw.trim());
                index = Math.max(0, Math.min(options.length - 1, idx));
            } catch (NumberFormatException ignored) {
                for (int i = 0; i < options.length; i++) {
                    if (options[i].equalsIgnoreCase(raw.trim())) {
                        index = i;
                        return;
                    }
                }
            }
        }
        @Override String saveValue() { return Integer.toString(index); }
    }

    public static final class ColorSetting extends BaseSetting {
        private int argb;

        public ColorSetting(MixLite.Module owner, String id, String name, String desc, String section, int defArgb) {
            super(owner, id, name, desc, section);
            this.argb = defArgb;
        }

        public int argb() { return argb; }
        public int rgb() { return argb & 0x00FFFFFF; }
        @Override public LiteBackend.SettingKind kind() { return LiteBackend.SettingKind.COLOR; }
        @Override public int colorRgb() { return argb; }
        @Override public void setColorRgb(int c) { argb = 0xFF000000 | (c & 0x00FFFFFF); save(); }
        @Override void load(String raw) {
            if (raw == null) return;
            try {
                argb = 0xFF000000 | (Integer.parseUnsignedInt(raw.trim(), 16) & 0x00FFFFFF);
            } catch (NumberFormatException ignored) {
            }
        }
        @Override String saveValue() { return String.format(Locale.ROOT, "%06X", argb & 0x00FFFFFF); }
    }

    public static final class KeySetting extends BaseSetting {
        private int keyCode;

        public KeySetting(MixLite.Module owner, String id, String name, String desc, String section, int defKey) {
            super(owner, id, name, desc, section);
            this.keyCode = defKey;
        }

        public boolean isDown() {
            return keyCode > 0 && keyCode < Keyboard.KEYBOARD_SIZE && Keyboard.isKeyDown(keyCode);
        }
        @Override public LiteBackend.SettingKind kind() { return LiteBackend.SettingKind.KEYBIND; }
        @Override public int keyCode() { return keyCode; }
        @Override public void setKeyCode(int kc) { keyCode = Math.max(0, kc); save(); }
        @Override public String keyName() {
            if (keyCode <= 0) return "NONE";
            String n = Keyboard.getKeyName(keyCode);
            return n != null ? n : ("KEY_" + keyCode);
        }
        @Override void load(String raw) {
            if (raw == null) return;
            try {
                keyCode = Math.max(0, Integer.parseInt(raw.trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        @Override String saveValue() { return Integer.toString(keyCode); }
    }

    private static final Map<MixLite.Module, List<BaseSetting>> BY_MOD = new EnumMap<>(MixLite.Module.class);
    private static final Map<String, BaseSetting> BY_KEY = new LinkedHashMap<>();
    private static File configFile;
    private static boolean loaded = false;

    private ForgeSettingStore() {
    }

    public static BoolSetting bool(MixLite.Module m, String id, String name, String desc, String section, boolean def) {
        return register(new BoolSetting(m, id, name, desc, section, def));
    }

    public static NumSetting num(MixLite.Module m, String id, String name, String desc, String section,
                                 float def, float min, float max, boolean integer, String suffix) {
        return register(new NumSetting(m, id, name, desc, section, def, min, max, integer, suffix));
    }

    public static ComboSetting combo(MixLite.Module m, String id, String name, String desc, String section,
                                     int defIndex, String... options) {
        return register(new ComboSetting(m, id, name, desc, section, defIndex, options));
    }

    public static ColorSetting color(MixLite.Module m, String id, String name, String desc, String section, int defArgb) {
        return register(new ColorSetting(m, id, name, desc, section, defArgb));
    }

    public static KeySetting key(MixLite.Module m, String id, String name, String desc, String section, int defKey) {
        return register(new KeySetting(m, id, name, desc, section, defKey));
    }

    private static <T extends BaseSetting> T register(T setting) {
        BY_MOD.computeIfAbsent(setting.owner, k -> new ArrayList<>()).add(setting);
        BY_KEY.put(setting.propKey(), setting);
        return setting;
    }

    public static boolean hasSettings(MixLite.Module m) {
        List<BaseSetting> list = BY_MOD.get(m);
        return list != null && !list.isEmpty();
    }

    public static List<LiteBackend.SettingEntry> entriesFor(MixLite.Module m) {
        List<BaseSetting> list = BY_MOD.get(m);
        if (list == null || list.isEmpty()) return Collections.emptyList();
        return new ArrayList<>(list);
    }

    public static synchronized void init(File mcDataDir) {
        if (loaded) return;
        loaded = true;
        ForgeModules.initAll();
        configFile = new File(new File(mcDataDir, "mixclient"), "mixclient-forge-mods.properties");
        if (configFile.isFile()) {
            Properties props = new Properties();
            try (FileInputStream in = new FileInputStream(configFile)) {
                props.load(in);
                for (Map.Entry<String, BaseSetting> e : BY_KEY.entrySet()) {
                    String raw = props.getProperty(e.getKey());
                    if (raw != null) e.getValue().load(raw);
                }
            } catch (Exception err) {
                MixClientOrnithe.LOGGER.warn("[MixClient] could not load {}", configFile, err);
            }
        }
    }

    public static synchronized void save() {
        if (configFile == null) return;
        Properties props = new Properties();
        for (Map.Entry<String, BaseSetting> e : BY_KEY.entrySet()) {
            props.setProperty(e.getKey(), e.getValue().saveValue());
        }
        try {
            File parent = configFile.getParentFile();
            if (parent != null) parent.mkdirs();
            try (FileOutputStream out = new FileOutputStream(configFile)) {
                props.store(out, "Mix Client (Ornithe) — Forge-Parity Module Settings");
            }
        } catch (Exception err) {
            MixClientOrnithe.LOGGER.warn("[MixClient] could not write {}", configFile, err);
        }
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
