package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.debug.SelfCheck;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.settings.GameSettings;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ported {@code MixinMinecraft}: boots MixLite, ticks modules/keybinds,
 * feeds live LMB/RMB CPS timestamps, unlocks 120+/uncapped menu FPS,
 * and drives the bounded self-check.
 */
@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    @Shadow
    private int leftClickCounter;

    @Shadow
    public WorldClient theWorld;

    @Shadow
    public GuiScreen currentScreen;

    @Shadow
    public GameSettings gameSettings;

    @Inject(method = "startGame", at = @At("TAIL"))
    private void mixclient$start(CallbackInfo ci) {
        MixLite.get().init();
        SelfCheck.onStart(Minecraft.getMinecraft());
    }

    @Inject(method = "runTick", at = @At("TAIL"))
    private void mixclient$tick(CallbackInfo ci) {
        MixLite.get().tick();
        SelfCheck.tick(Minecraft.getMinecraft());
    }

    @Inject(method = "clickMouse", at = @At("HEAD"))
    private void mixclient$leftClick(CallbackInfo ci) {
        if (MixLite.get().isEnabled(MixLite.Module.HIT_DELAY_FIX)) {
            this.leftClickCounter = 0;
        }
        MixLite.get().recordLeftClick();
    }

    @Inject(method = "rightClickMouse", at = @At("HEAD"))
    private void mixclient$rightClick(CallbackInfo ci) {
        MixLite.get().recordRightClick();
    }

    @Inject(method = "getLimitFramerate", at = @At("RETURN"), cancellable = true)
    private void mixclient$fpsLimiter(CallbackInfoReturnable<Integer> cir) {
        if (MixLite.get().isEnabled(MixLite.Module.FPS_LIMITER)) {
            if (!Display.isActive()) {
                cir.setReturnValue(Math.min(cir.getReturnValue(), 30));
                return;
            }
            if (this.currentScreen != null
                    && mix.client.ornithe.mods.ForgeModules.fpsLimitGui != null
                    && mix.client.ornithe.mods.ForgeModules.fpsLimitGui.get()) {
                cir.setReturnValue(Math.max(15, mix.client.ornithe.mods.ForgeModules.fpsGuiValue.getInt()));
                return;
            }
            if (mix.client.ornithe.mods.ForgeModules.fpsLimitMax != null
                    && mix.client.ornithe.mods.ForgeModules.fpsLimitMax.get()) {
                cir.setReturnValue(Math.max(30, mix.client.ornithe.mods.ForgeModules.fpsMaxValue.getInt()));
                return;
            }
        }
        // Vanilla MC 1.8.9 hard-caps menus at 30 FPS when theWorld == null.
        // Unlock to at least 120 FPS (or user's gameSettings.limitFramerate / 260 uncapped)
        // so UI springs, smooth scroll, and GLSL shaders run at full refresh rate.
        if (this.theWorld == null && this.currentScreen != null) {
            int limit = this.gameSettings != null ? this.gameSettings.limitFramerate : 260;
            cir.setReturnValue(Math.max(120, limit));
        }
    }
}
