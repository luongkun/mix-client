package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.Spring;
import net.minecraft.client.gui.GuiSlot;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from OneClient's {@code SmoothScrollingRefurbished} + {@code ScrollTweaks}:
 * replaces stepped vanilla {@link GuiSlot} scrolling (Server List, Resource Packs,
 * Controls, Languages, World Select) with frame-rate-independent Spring physics.
 */
@Mixin(GuiSlot.class)
public abstract class MixinGuiSlot {

    @Shadow
    protected float amountScrolled;

    @Shadow
    public abstract int m_40548658(); // getMaxScroll

    @Unique
    private final Spring mixclient$scrollSpring = new Spring(0.0F, 180.0F, 26.8F);
    @Unique
    private float mixclient$scrollTarget = 0.0F;
    @Unique
    private boolean mixclient$scrollInit = false;

    @Redirect(
            method = "handleMouseInput",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getEventDWheel()I", remap = false)
    )
    private int mixclient$captureSmoothWheel() {
        int wheel = Mouse.getEventDWheel();
        if (!MixLite.get().isEnabled(MixLite.Module.SMOOTH_VANILLA_SCROLL) || wheel == 0) {
            return wheel;
        }
        int max = Math.max(0, this.m_40548658());
        if (!this.mixclient$scrollInit) {
            this.mixclient$scrollTarget = this.amountScrolled;
            this.mixclient$scrollSpring.snap(this.amountScrolled);
            this.mixclient$scrollInit = true;
        }
        float speed = MixLite.get().vanillaScrollSpeed();
        float delta = -(wheel / 120.0F) * 44.0F * speed;
        float prev = this.mixclient$scrollTarget;
        this.mixclient$scrollTarget = Math.max(0.0F, Math.min((float) max, this.mixclient$scrollTarget + delta));
        float applied = this.mixclient$scrollTarget - prev;
        if (Math.abs(applied) > 0.01F) {
            this.mixclient$scrollSpring.impulse(applied * 4.0F);
        }
        return 0;
    }

    @Inject(method = "drawScreen", at = @At("HEAD"))
    private void mixclient$tickSmoothScroll(int mouseXIn, int mouseYIn, float p_148128_3_, CallbackInfo ci) {
        if (!MixLite.get().isEnabled(MixLite.Module.SMOOTH_VANILLA_SCROLL)) {
            this.mixclient$scrollInit = false;
            return;
        }
        int max = Math.max(0, this.m_40548658());
        if (!this.mixclient$scrollInit) {
            this.mixclient$scrollTarget = this.amountScrolled;
            this.mixclient$scrollSpring.snap(this.amountScrolled);
            this.mixclient$scrollInit = true;
            return;
        }
        // If user dragged the vanilla scrollbar directly, sync target to the dragged value.
        if (Mouse.isButtonDown(0) && Math.abs(this.amountScrolled - this.mixclient$scrollSpring.get()) > 2.5F) {
            this.mixclient$scrollTarget = Math.max(0.0F, Math.min((float) max, this.amountScrolled));
            this.mixclient$scrollSpring.snap(this.mixclient$scrollTarget);
            return;
        }
        this.mixclient$scrollTarget = Math.max(0.0F, Math.min((float) max, this.mixclient$scrollTarget));
        float smooth = this.mixclient$scrollSpring.target(this.mixclient$scrollTarget).update();
        this.amountScrolled = Math.max(0.0F, Math.min((float) max, smooth));
    }
}
