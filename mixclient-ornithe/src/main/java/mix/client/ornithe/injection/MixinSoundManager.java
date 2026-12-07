package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.util.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from OneClient's {@code SoundTweaks}:
 * selectively mutes intrusive vanilla sound groups (Portal, Weather/Rain, Explosion/TNT).
 */
@Mixin(SoundManager.class)
public abstract class MixinSoundManager {

    @Inject(method = "playSound", at = @At("HEAD"), cancellable = true)
    private void mixclient$soundTweaks(ISound sound, CallbackInfo ci) {
        if (sound == null) return;
        mix.client.ornithe.hud.HudUtilitySuite.onSoundPlayed(sound);
        if (!MixLite.get().isEnabled(MixLite.Module.SOUND_TWEAKS)) return;
        ResourceLocation loc = sound.getSoundLocation();
        if (loc == null) return;
        String path = loc.getResourcePath();
        if (path == null) return;
        if (mix.client.ornithe.mods.ForgeModules.sndPortal != null) {
            if (path.contains("portal") && mix.client.ornithe.mods.ForgeModules.sndPortal.getInt() <= 0) { ci.cancel(); return; }
            if ((path.contains("explode") || path.contains("explosion") || path.contains("tnt")) && mix.client.ornithe.mods.ForgeModules.sndTnt.getInt() <= 0) { ci.cancel(); return; }
            if (path.contains("note.") && mix.client.ornithe.mods.ForgeModules.sndNote.getInt() <= 0) { ci.cancel(); return; }
            if (path.contains("step.") && mix.client.ornithe.mods.ForgeModules.sndStep.getInt() <= 0) { ci.cancel(); return; }
            if (path.contains("mob.") && mix.client.ornithe.mods.ForgeModules.sndMobs.getInt() <= 0) { ci.cancel(); return; }
            if (path.contains("records.") && mix.client.ornithe.mods.ForgeModules.sndRecords.getInt() <= 0) { ci.cancel(); return; }
            if (path.contains("fireworks.") && mix.client.ornithe.mods.ForgeModules.sndFireworks.getInt() <= 0) { ci.cancel(); return; }
        }
        if (MixLite.get().mutePortalSound() && path.contains("portal")) {
            ci.cancel();
            return;
        }
        if (MixLite.get().muteWeatherSound() && (path.contains("weather") || path.contains("rain") || path.contains("thunder"))) {
            ci.cancel();
            return;
        }
        if (MixLite.get().muteExplosionSound() && (path.contains("explode") || path.contains("explosion"))) {
            ci.cancel();
        }
    }
}
