package mix.client.mixui.utils.render;

import org.lwjgl.opengl.GL11;

import mix.client.mixui.management.event.impl.EventRender2D;
import mix.client.mixui.management.mods.impl.GlobalSettingsMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.shader.Framebuffer;

/**
 * Caches 2D HUD module rendering ({@link EventRender2D}) into an offscreen RGBA Framebuffer
 * refreshed at 30 Hz (~33 ms) so high-FPS gameplay skips repeated NanoVG/2D HUD passes.
 */
public final class HudCacheRenderer {

    private static final long REFRESH_INTERVAL_NANOS = 33_333_333L; // ~30 Hz

    private static Framebuffer hudFbo;
    private static int fboW;
    private static int fboH;
    private static long lastRefreshNanos;

    private HudCacheRenderer() {
    }

    public static void renderHud2D(float partialTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        GlobalSettingsMod settings = GlobalSettingsMod.getInstance();
        boolean enabled = settings != null && settings.isHudCaching()
                && OpenGlHelper.isFramebufferEnabled()
                && mc.currentScreen == null
                && mc.displayWidth > 0 && mc.displayHeight > 0;

        if (!enabled) {
            release();
            new EventRender2D(partialTicks).call();
            return;
        }

        boolean resized = hudFbo == null || fboW != mc.displayWidth || fboH != mc.displayHeight;
        if (resized) {
            release();
            try {
                hudFbo = new Framebuffer(mc.displayWidth, mc.displayHeight, true);
                if (!hudFbo.isStencilEnabled()) {
                    hudFbo.enableStencil();
                }
                hudFbo.setFramebufferColor(0.0F, 0.0F, 0.0F, 0.0F);
                hudFbo.setFramebufferFilter(GL11.GL_NEAREST);
                fboW = mc.displayWidth;
                fboH = mc.displayHeight;
                lastRefreshNanos = 0L;
            } catch (Throwable t) {
                release();
                new EventRender2D(partialTicks).call();
                return;
            }
        }

        long now = System.nanoTime();
        if (lastRefreshNanos == 0L || (now - lastRefreshNanos) >= REFRESH_INTERVAL_NANOS) {
            lastRefreshNanos = now;
            hudFbo.bindFramebuffer(true);
            GlStateManager.clearColor(0.0F, 0.0F, 0.0F, 0.0F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_STENCIL_BUFFER_BIT);
            try {
                new EventRender2D(partialTicks).call();
            } finally {
                mc.getFramebuffer().bindFramebuffer(true);
            }
        }

        blitHudFbo(mc);
    }

    private static void blitHudFbo(Minecraft mc) {
        if (hudFbo == null) {
            return;
        }
        ScaledResolution sr = new ScaledResolution(mc);
        double w = sr.getScaledWidth_double();
        double h = sr.getScaledHeight_double();

        GlStateManager.pushMatrix();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        hudFbo.bindFramebufferTexture();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(0.0D, h, 0.0D).tex(0.0D, 0.0D).endVertex();
        wr.pos(w, h, 0.0D).tex(1.0D, 0.0D).endVertex();
        wr.pos(w, 0.0D, 0.0D).tex(1.0D, 1.0D).endVertex();
        wr.pos(0.0D, 0.0D, 0.0D).tex(0.0D, 1.0D).endVertex();
        tess.draw();
        hudFbo.unbindFramebufferTexture();

        GlStateManager.enableAlpha();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.popMatrix();
    }

    public static void release() {
        if (hudFbo != null) {
            try {
                hudFbo.deleteFramebuffer();
            } catch (Throwable ignored) {
            }
            hudFbo = null;
            fboW = 0;
            fboH = 0;
            lastRefreshNanos = 0L;
        }
    }
}
