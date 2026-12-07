package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.gui.GuiMixMainMenuLite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * When vanilla finishes building its main menu, Mix Client opens the Ornithe
 * {@link GuiMixMainMenuLite}.
 */
@Mixin(GuiMainMenu.class)
public abstract class MixinGuiMainMenu {

    @Inject(method = "initGui", at = @At("TAIL"))
    private void mixclient$openMixMenu(CallbackInfo ci) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen != (GuiScreen) (Object) this) {
            return;
        }
        MixLite.get().init();
        mc.displayGuiScreen(new GuiMixMainMenuLite());
    }
}
