package mix.client.ornithe.injection;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ServerListEntryNormal;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.renderer.GlStateManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Multiplayer Server List enhancement: renders crisp color-coded numeric ping (ms)
 * beside the signal bars on every reachable server entry.
 */
@Mixin(ServerListEntryNormal.class)
public abstract class MixinServerListEntryNormal {

    @Final
    @Shadow
    private Minecraft mc;

    @Final
    @Shadow
    private ServerData server;

    @Inject(method = "drawEntry", at = @At("TAIL"))
    private void mixclient$drawNumericServerPing(int slotIndex, int x, int y, int listWidth, int slotHeight,
                                                 int mouseX, int mouseY, boolean isSelected, CallbackInfo ci) {
        if (this.mc == null || this.mc.fontRendererObj == null || this.server == null) return;
        long ping = this.server.pingToServer;
        if (ping < 0L || ping > 9999L) return;

        int col = ping < 80L ? 0xFF4ADE80 : (ping < 160L ? 0xFFFACC15 : 0xFFF87171);
        String txt = ping + "ms";
        GlStateManager.pushMatrix();
        float sc = 0.78F;
        GlStateManager.scale(sc, sc, 1.0F);
        float px = (x + listWidth - 18) / sc - this.mc.fontRendererObj.getStringWidth(txt);
        float py = (y + 12.0F) / sc;
        this.mc.fontRendererObj.drawStringWithShadow(txt, px, py, col);
        GlStateManager.popMatrix();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
