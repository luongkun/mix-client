package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.model.IBakedModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from OneClient's {@code GlintColorizer} ({@code RenderItemMixin_GlintCustomizer}):
 * customizes or disables enchantment glint color on rendered items.
 */
@Mixin(RenderItem.class)
public abstract class MixinRenderItem {

    @Inject(method = "renderEffect", at = @At("HEAD"), cancellable = true)
    private void mixclient$hideGlint(IBakedModel model, CallbackInfo ci) {
        if (MixLite.get().isEnabled(MixLite.Module.GLINT_COLORIZER) && MixLite.get().isGlintHidden()) {
            ci.cancel();
        }
    }

    @ModifyArg(
            method = "renderEffect",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/RenderItem;renderModel(Lnet/minecraft/client/resources/model/IBakedModel;I)V"
            ),
            index = 1
    )
    private int mixclient$glintColor(int originalColor) {
        if (MixLite.get().isEnabled(MixLite.Module.GLINT_COLORIZER)) {
            return MixLite.get().glintColorRgb();
        }
        if (MixLite.get().isEnabled(MixLite.Module.SHINY_POTS)) {
            return 0xFF000000 | (mix.client.ornithe.ui.UiTheme.accent() & 0x00FFFFFF);
        }
        return originalColor;
    }
}
