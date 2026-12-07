package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.util.StatCollector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Ported from OneClient's {@code NumericalEnchantments} ({@code EnchantmentMixin}):
 * replaces Roman numeral enchantment levels with clean Arabic numerals (e.g. Sharpness 5).
 */
@Mixin(Enchantment.class)
public abstract class MixinEnchantment {

    @Shadow
    public abstract String getName();

    @Inject(method = "getTranslatedName", at = @At("HEAD"), cancellable = true)
    private void mixclient$arabicNumerals(int level, CallbackInfoReturnable<String> cir) {
        if (MixLite.get().isEnabled(MixLite.Module.NUMERICAL_ENCHANTMENTS)) {
            String base = StatCollector.translateToLocal(this.getName());
            cir.setReturnValue(base + " " + level);
        }
    }
}
