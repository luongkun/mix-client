package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.gui.FontRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Ported from OneClient's {@code Sciophobia} ({@code TextRendererMixin}):
 * cleanly strips vanilla Minecraft text drop-shadow for crisp flat typography.
 */
@Mixin(FontRenderer.class)
public abstract class MixinFontRenderer {

    @ModifyVariable(
            method = "drawString(Ljava/lang/String;FFIZ)I",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private boolean mixclient$cleanTextShadow(boolean dropShadow) {
        if (MixLite.get().isEnabled(MixLite.Module.TEXT_SHADOW_CLEAN)) {
            return false;
        }
        return dropShadow;
    }
}
