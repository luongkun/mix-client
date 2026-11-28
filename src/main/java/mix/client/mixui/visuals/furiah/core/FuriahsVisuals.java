package mix.client.mixui.visuals.furiah.core;

import java.io.File;
import java.util.Arrays;
import mix.client.mixui.visuals.furiah.core.Combat;
import mix.client.mixui.visuals.furiah.core.ConfigManager;
import mix.client.mixui.visuals.furiah.core.EventHandler;
import mix.client.mixui.visuals.furiah.core.HitConfirmer;
import mix.client.mixui.visuals.furiah.core.ModuleManager;
import mix.client.mixui.visuals.furiah.core.PresetManager;
import mix.client.mixui.visuals.furiah.fx.kit.Comic;
import mix.client.mixui.visuals.furiah.fx.kit.KitTextures;
import mix.client.mixui.visuals.furiah.hook.Bridge;
import mix.client.mixui.visuals.furiah.hook.Install;
import mix.client.mixui.visuals.furiah.module.Module;
import mix.client.mixui.visuals.furiah.module.ambience.AmbienceModule;
import mix.client.mixui.visuals.furiah.module.glow.GlowModule;
import mix.client.mixui.visuals.furiah.module.hit.HitEffectModule;
import mix.client.mixui.visuals.furiah.module.kill.KillEffectsModule;
import mix.client.mixui.visuals.furiah.module.landing.LandingImpactModule;
import mix.client.mixui.visuals.furiah.module.particles.ParticlesModule;
import mix.client.mixui.visuals.furiah.module.sky.SkyModule;
import mix.client.mixui.visuals.furiah.module.targetaura.TargetAuraModule;
import mix.client.mixui.visuals.furiah.module.trails.TrailsModule;
import mix.client.mixui.visuals.furiah.module.weapons.WeaponsModule;
import mix.client.mixui.visuals.furiah.render.material.Matcaps;
import mix.client.mixui.visuals.furiah.setting.BooleanSetting;
import mix.client.mixui.visuals.furiah.setting.ColorSetting;
import mix.client.mixui.visuals.furiah.setting.Setting;
import mix.client.mixui.visuals.furiah.setting.SettingDefaults;
import mix.client.mixui.visuals.furiah.setting.TextSetting;
import mix.client.mixui.visuals.furiah.sound.ModSounds;
import mix.client.mixui.visuals.furiah.sound.SoundSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class FuriahsVisuals {
    public static final String MODID = "furiahsvisuals";
    public static final String NAME = "Furiah's Visuals";
    public static final String VERSION = "1.3.5";
    public static final Logger LOG = LogManager.getLogger((String)"Furiah's Visuals");
    public static FuriahsVisuals instance;
    private final ModuleManager modules = new ModuleManager();
    private final HitConfirmer hitConfirmer = new HitConfirmer();
    private ConfigManager config;
    private final ColorSetting globalColor = ColorSetting.global("globalColor", "Global Color", "The color every effect set to Global uses.", ColorSetting.Mode.GRADIENT, -45096, -9806593, 1.0);
    private final BooleanSetting reduceFlashing = (BooleanSetting)new BooleanSetting("reduceFlashing", "Reduce Flashing", "No effect flashes the screen (Kill Effects' screen pulse stays off).", false).personal();
    private final SoundSettings sounds = new SoundSettings();
    private final TextSetting activePreset = new TextSetting("activePreset", "Active preset", "", "", 32);
    private PresetManager presets;
    private AmbienceModule ambience;
    private SkyModule sky;
    private KillEffectsModule killEffects;
    private File configDir;
    private boolean running;

    public static FuriahsVisuals start(File configDir) {
        FuriahsVisuals mod;
        instance = mod = new FuriahsVisuals();
        mod.preInit(configDir);
        mod.init();
        return mod;
    }

    private void preInit(File configDir) {
        this.configDir = configDir;
        this.config = new ConfigManager(new File(this.configDir, "furiahsvisuals.json"), this.modules);
    }

    private void init() {
        ColorSetting.setGlobal(this.globalColor);
        this.registerModules();
        this.config.addGeneral(this.globalColor);
        this.config.addGeneral(this.reduceFlashing);
        for (Setting s : this.sounds.all()) {
            if (!s.isSaved()) continue;
            this.config.addGeneral(s);
        }
        ModSounds.init(this.sounds);
        this.config.addGeneralNotInPresets(this.activePreset);
        this.presets = new PresetManager(new File(this.configDir, "furiahsvisuals/presets"), this.config, this.modules, this.activePreset);
        for (Module m : this.modules.getModules()) {
            SettingDefaults.capture(m.getSettings());
        }
        SettingDefaults.capture(Arrays.asList(this.globalColor, this.reduceFlashing));
        SettingDefaults.capture(Arrays.asList(this.sounds.all()));
        this.config.onFirstStart(new Runnable(){

            @Override
            public void run() {
                for (Module m : FuriahsVisuals.this.modules.getModules()) {
                    m.setEnabled(false);
                }
                LOG.info("First start: every Furiah section is off until enabled in Mix Client");
            }
        });
        this.config.load();
        this.config.attachListeners();
        Bridge.attach(new EventHandler());
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable(){

            @Override
            public void run() {
                FuriahsVisuals.this.config.saveIfDirty();
            }
        }, "Furiah's Visuals config save"));
        Matcaps.prefetch();
        Comic.warmUp();
        KitTextures.warmUp();
    }

    public void resume() {
        this.running = true;
        Install.install();
    }

    public void pause() {
        this.running = false;
        Install.uninstall();
        try {
            this.config.saveIfDirty();
        }
        catch (RuntimeException e) {
            LOG.error("Could not save the settings", (Throwable)e);
        }
    }

    public boolean isRunning() {
        return this.running;
    }

    private void registerModules() {
        this.modules.register(new TargetAuraModule());
        this.modules.register(new HitEffectModule());
        this.killEffects = new KillEffectsModule();
        this.modules.register(this.killEffects);
        this.modules.register(new LandingImpactModule());
        this.modules.register(new TrailsModule());
        this.modules.register(new WeaponsModule());
        this.modules.register(new GlowModule());
        this.modules.register(new ParticlesModule());
        this.ambience = new AmbienceModule();
        this.modules.register(this.ambience);
        this.sky = new SkyModule();
        this.modules.register(this.sky);
    }

    public AmbienceModule getAmbience() {
        return this.ambience;
    }

    public SkyModule getSky() {
        return this.sky;
    }

    public KillEffectsModule getKillEffects() {
        return this.killEffects;
    }

    public BooleanSetting getReduceFlashing() {
        return this.reduceFlashing;
    }

    public boolean isReduceFlashing() {
        return this.reduceFlashing.get();
    }

    public SoundSettings getSounds() {
        return this.sounds;
    }

    public void toggleSoundMute() {
        this.sounds.mute.set(!this.sounds.mute.get());
    }

    public ModuleManager getModules() {
        return this.modules;
    }

    public HitConfirmer getHitConfirmer() {
        return this.hitConfirmer;
    }

    void onLocalAttack(EntityPlayer attacker, Entity target) {
        this.hitConfirmer.attack(target);
        Combat.attacked();
        this.modules.attack(attacker, target);
    }

    public ConfigManager getConfig() {
        return this.config;
    }

    public PresetManager getPresets() {
        return this.presets;
    }

    public File getDataDir() {
        return new File(this.configDir, MODID);
    }

    public ColorSetting getGlobalColor() {
        return this.globalColor;
    }

    public int setAllEffectsToGlobal() {
        int changed = 0;
        for (Module m : this.modules.getModules()) {
            for (Setting s : m.getSettings()) {
                ColorSetting c;
                if (!(s instanceof ColorSetting) || !(c = (ColorSetting)s).followsSetAll() || c.getMode() == ColorSetting.Mode.GLOBAL) continue;
                c.setMode(ColorSetting.Mode.GLOBAL);
                ++changed;
            }
        }
        return changed;
    }

    public static void chat(String message) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer != null) {
            mc.thePlayer.addChatMessage((IChatComponent)new ChatComponentText("\u00a7d[Furiah's Visuals] \u00a77" + message));
        }
    }

}
