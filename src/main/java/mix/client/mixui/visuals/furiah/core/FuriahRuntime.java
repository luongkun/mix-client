package mix.client.mixui.visuals.furiah.core;

import java.io.File;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import mix.client.mixui.Mix;
import mix.client.mixui.management.event.EventTarget;
import mix.client.mixui.management.event.impl.EventAttackEntity;
import mix.client.mixui.management.event.impl.EventRender2D;
import mix.client.mixui.management.event.impl.EventRender3D;
import mix.client.mixui.management.event.impl.EventTick;
import mix.client.mixui.visuals.furiah.compat.EntityViewRenderEvent;
import mix.client.mixui.visuals.furiah.hook.Bridge;
import mix.client.mixui.visuals.furiah.hook.Install;
import mix.client.mixui.visuals.furiah.hook.ParticleSwaps;
import mix.client.mixui.visuals.furiah.module.Module;
import mix.client.mixui.visuals.furiah.module.ambience.AmbienceHooks;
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
import mix.client.mixui.visuals.furiah.setting.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.Vec3;

public final class FuriahRuntime {
    private static final FuriahRuntime INSTANCE = new FuriahRuntime();
    private final Minecraft mc = Minecraft.getMinecraft();
    private boolean initialized;
    private boolean frameStarted;

    private FuriahRuntime() {
    }

    public static FuriahRuntime get() {
        return INSTANCE;
    }

    private static <T extends Module> T module(String id, Class<T> type) {
        get().init();
        Module module = FuriahsVisuals.instance.getModules().get(id);
        return type.cast(module);
    }

    public static TrailsModule trails() {
        return module("trails", TrailsModule.class);
    }

    public static LandingImpactModule landing() {
        return module("landing_impact", LandingImpactModule.class);
    }

    public static AmbienceModule ambience() {
        return module("ambience", AmbienceModule.class);
    }

    public static ParticlesModule particles() {
        return module("particles", ParticlesModule.class);
    }

    public static HitEffectModule hit() {
        return module("hit_effect", HitEffectModule.class);
    }

    public static KillEffectsModule kill() {
        return module("kill_effects", KillEffectsModule.class);
    }

    public static GlowModule glow() {
        return module("glow", GlowModule.class);
    }

    public static SkyModule sky() {
        return module("dynamic_skies", SkyModule.class);
    }

    public static TargetAuraModule targetAura() {
        return module("target_aura", TargetAuraModule.class);
    }

    public static WeaponsModule weapons() {
        return module("weapons", WeaponsModule.class);
    }

    public void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        FuriahsVisuals.start(new File(mc.mcDataDir, "mixclient"));
        FuriahsVisuals.instance.resume();
        Mix.getInstance().getEventManager().register(this);
    }

    @EventTarget
    public void onTick(EventTick event) {
        Install.tickEnd();
        if (mc.theWorld != null) {
            ParticleSwaps.install();
        }
    }

    public void frameStart(float partialTicks) {
        // When FvProfiler is installed, Sections already calls Bridge.frameStart();
        // calling onRenderTickStart a second time in the same frame resets GameClock.dt() to 0!
        if (initialized && !frameStarted && Bridge.active() && !Install.profilerHooks()) {
            frameStarted = true;
            Bridge.events().onRenderTickStart(partialTicks);
        }
    }

    public void frameEnd() {
        if (initialized && frameStarted && Bridge.active() && !Install.profilerHooks()) {
            frameStarted = false;
            Bridge.frameEnd();
        }
    }

    @EventTarget
    public void onRender3D(EventRender3D event) {
        if (mc.theWorld == null) {
            return;
        }
        frameStart(event.getPartialTicks());
        Install.renderWorldLast(event.getPartialTicks());
    }

    @EventTarget
    public void onRender2D(EventRender2D event) {
        frameEnd();
    }

    @EventTarget
    public void onAttack(EventAttackEntity event) {
        if (mc.thePlayer != null && event.getEntity() != null) {
            Install.attack(mc.thePlayer, event.getEntity());
        }
    }

    public void death(EntityPlayer player) {
        Install.livingDeath(player);
    }

    public void fogColors(EntityViewRenderEvent.FogColors event) {
        if (initialized && Bridge.active() && !Install.profilerHooks()) {
            Bridge.events().onFogColors(event);
            Bridge.events().onFogColorsFinal(event);
        }
    }

    public void renderFog(EntityViewRenderEvent.RenderFogEvent event) {
        if (initialized && Bridge.active() && !Install.profilerHooks()) {
            Bridge.events().onRenderFog(event);
            Bridge.events().onRenderFogFinal(event);
        }
    }

    public Vec3 skyColor(Vec3 sky) {
        return AmbienceHooks.skyColor(sky);
    }

    public Vec3 cloudColor(Vec3 clouds) {
        return AmbienceHooks.cloudColor(clouds);
    }

    public void afterSky(float partialTicks) {
        AmbienceHooks.afterSky(partialTicks);
    }

    public void chat(String text) {
        Install.chat(new ChatComponentText(text), (byte) 0);
    }

    public boolean isParticleHooksInstalled() {
        return ParticleSwaps.isInstalled();
    }

    public boolean isParticleWorldSynced() {
        return ParticleSwaps.isWorldSynced();
    }

    public static JsonObject save(Module module) {
        JsonObject json = new JsonObject();
        for (Setting setting : module.getSettings()) {
            if (setting.isSaved() && !"enabled".equals(setting.getId())) {
                json.add(setting.getId(), setting.toJson());
            }
        }
        return json;
    }

    public static void load(Module module, String value) {
        if (value == null || value.isEmpty()) {
            return;
        }
        try {
            JsonElement parsed = new JsonParser().parse(value);
            if (!parsed.isJsonObject()) {
                return;
            }
            JsonObject json = parsed.getAsJsonObject();
            for (Setting setting : module.getSettings()) {
                if (setting.isSaved() && json.has(setting.getId())) {
                    setting.fromJson(json.get(setting.getId()));
                }
            }
        } catch (RuntimeException ignored) {
        }
    }
}
