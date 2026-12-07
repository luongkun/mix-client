package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.InventoryEffectRenderer;
import net.minecraft.inventory.Container;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from OneClient's {@code BetterScreens} ({@code InventoryMenuScreenMixin}):
 * keeps the inventory GUI centered instead of shifting right when potions are active.
 */
@Mixin(InventoryEffectRenderer.class)
public abstract class MixinInventoryEffectRenderer extends GuiContainer {

    protected MixinInventoryEffectRenderer(Container inventorySlotsIn) {
        super(inventorySlotsIn);
    }

    @Inject(method = "updateActivePotionEffects", at = @At("TAIL"))
    private void mixclient$centerInventory(CallbackInfo ci) {
        boolean preventShift = MixLite.get().isEnabled(MixLite.Module.BETTER_SCREENS)
                || (MixLite.get().isEnabled(MixLite.Module.INVENTORY_TWEAKS)
                    && (mix.client.ornithe.mods.ForgeModules.invPreventPotionShift == null
                        || mix.client.ornithe.mods.ForgeModules.invPreventPotionShift.get()));
        if (preventShift) {
            this.guiLeft = (this.width - this.xSize) / 2;
        }
    }
}
