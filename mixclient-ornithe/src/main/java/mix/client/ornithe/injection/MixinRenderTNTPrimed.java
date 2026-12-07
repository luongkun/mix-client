package mix.client.ornithe.injection;

import java.util.Locale;

import mix.client.ornithe.MixLite;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderTNTPrimed;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.item.EntityTNTPrimed;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ported from OneClient's {@code Countdown} ({@code TntRendererMixin}):
 * renders a live color-coded fuse countdown timer above primed TNT.
 */
@Mixin(RenderTNTPrimed.class)
public abstract class MixinRenderTNTPrimed {

    @Inject(method = "doRender(Lnet/minecraft/entity/item/EntityTNTPrimed;DDDFF)V", at = @At("TAIL"))
    private void mixclient$tntCountdown(EntityTNTPrimed entity, double x, double y, double z,
                                        float entityYaw, float partialTicks, CallbackInfo ci) {
        if (!MixLite.get().isEnabled(MixLite.Module.TNT_COUNTDOWN) || entity == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.fontRendererObj == null || mc.getRenderManager() == null) return;

        float secs = Math.max(0.0F, (entity.fuse - partialTicks) / 20.0F);
        String text = String.format(Locale.ROOT, "%.2fs", secs);
        int color = secs > 2.0F ? 0xFF4BE2A1 : (secs > 1.0F ? 0xFFFFC15E : 0xFFFF5A6E);

        FontRenderer fr = mc.fontRendererObj;
        float scale = 0.02666667F;
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) y + entity.height + 0.55F, (float) z);
        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(-mc.getRenderManager().playerViewY, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(mc.getRenderManager().playerViewX, 1.0F, 0.0F, 0.0F);
        GlStateManager.scale(-scale, -scale, scale);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);

        int hw = fr.getStringWidth(text) / 2;
        GlStateManager.disableTexture2D();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        wr.pos(-hw - 2, -1, 0.0D).color(0.0F, 0.0F, 0.0F, 0.45F).endVertex();
        wr.pos(-hw - 2, 9, 0.0D).color(0.0F, 0.0F, 0.0F, 0.45F).endVertex();
        wr.pos(hw + 2, 9, 0.0D).color(0.0F, 0.0F, 0.0F, 0.45F).endVertex();
        wr.pos(hw + 2, -1, 0.0D).color(0.0F, 0.0F, 0.0F, 0.45F).endVertex();
        tess.draw();
        GlStateManager.enableTexture2D();

        fr.drawString(text, -hw, 0, color);
        GlStateManager.depthMask(true);
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }
}
