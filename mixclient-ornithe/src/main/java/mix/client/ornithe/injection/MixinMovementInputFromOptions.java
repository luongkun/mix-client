package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.util.MovementInput;
import net.minecraft.util.MovementInputFromOptions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SnapTap (Null Movement): when opposing movement keys (A+D or W+S) are held
 * simultaneously, prioritizes the most recently pressed direction instead of
 * stalling at zero velocity.
 */
@Mixin(MovementInputFromOptions.class)
public abstract class MixinMovementInputFromOptions extends MovementInput {

    @Final
    @Shadow
    private GameSettings gameSettings;

    @Unique private boolean mixclient$prevLeft;
    @Unique private boolean mixclient$prevRight;
    @Unique private boolean mixclient$prevForward;
    @Unique private boolean mixclient$prevBack;
    @Unique private long mixclient$leftTime;
    @Unique private long mixclient$rightTime;
    @Unique private long mixclient$forwardTime;
    @Unique private long mixclient$backTime;
    @Unique private boolean mixclient$prevSneak;
    @Unique private boolean mixclient$sneakToggled;

    @Inject(method = "updatePlayerMoveState", at = @At("TAIL"))
    private void mixclient$snapTap(CallbackInfo ci) {
        if (gameSettings == null) return;

        /* ToggleSneak */
        if (MixLite.get().isEnabled(MixLite.Module.TOGGLE_SNEAK)) {
            Minecraft mc = Minecraft.getMinecraft();
            boolean sneakKey = gameSettings.keyBindSneak.isKeyDown();
            if (mc.currentScreen != null) {
                mixclient$sneakToggled = false;
            } else if (sneakKey && !mixclient$prevSneak) {
                mixclient$sneakToggled = !mixclient$sneakToggled;
            }
            mixclient$prevSneak = sneakKey;
            if (mixclient$sneakToggled && !this.sneak) {
                this.sneak = true;
                this.moveStrafe = (float) ((double) this.moveStrafe * 0.3D);
                this.moveForward = (float) ((double) this.moveForward * 0.3D);
            }
            MixLite.get().setSneakToggled(mixclient$sneakToggled);
        } else if (mixclient$sneakToggled) {
            mixclient$sneakToggled = false;
            mixclient$prevSneak = false;
            MixLite.get().setSneakToggled(false);
        }

        long now = System.nanoTime();
        boolean left = gameSettings.keyBindLeft.isKeyDown();
        boolean right = gameSettings.keyBindRight.isKeyDown();
        boolean forward = gameSettings.keyBindForward.isKeyDown();
        boolean back = gameSettings.keyBindBack.isKeyDown();

        if (left && !mixclient$prevLeft) mixclient$leftTime = now;
        if (right && !mixclient$prevRight) mixclient$rightTime = now;
        if (forward && !mixclient$prevForward) mixclient$forwardTime = now;
        if (back && !mixclient$prevBack) mixclient$backTime = now;

        mixclient$prevLeft = left;
        mixclient$prevRight = right;
        mixclient$prevForward = forward;
        mixclient$prevBack = back;

        if (!MixLite.get().isEnabled(MixLite.Module.SNAP_TAP)) return;

        float scale = this.sneak ? 0.3F : 1.0F;
        if (left && right) {
            this.moveStrafe = (mixclient$leftTime >= mixclient$rightTime ? 1.0F : -1.0F) * scale;
        }
        if (forward && back) {
            this.moveForward = (mixclient$forwardTime >= mixclient$backTime ? 1.0F : -1.0F) * scale;
        }
    }
}
