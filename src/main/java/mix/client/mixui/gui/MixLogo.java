package mix.client.mixui.gui;

import mix.client.mixui.management.nanovg.NanoVGManager;
import net.minecraft.util.ResourceLocation;

public final class MixLogo {
    private static final ResourceLocation LOGO = new ResourceLocation("mixclient/logo.png");

    private MixLogo() {
    }

    public static void draw(NanoVGManager nvg, float centerX, float centerY, float size, float alpha) {
        nvg.save();
        nvg.setAlpha(Math.max(0.0F, Math.min(1.0F, alpha)));
        nvg.drawImage(LOGO, centerX - size / 2.0F, centerY - size / 2.0F, size, size);
        nvg.restore();
    }
}
