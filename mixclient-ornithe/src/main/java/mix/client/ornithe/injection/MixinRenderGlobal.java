package mix.client.ornithe.injection;

import mix.client.ornithe.MixLite;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.AxisAlignedBB;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Ported from OneClient's {@code BlockHighlight}:
 * customizable outline color (Accent Sync / Rainbow Chroma / presets), line width,
 * outline opacity, and optional translucent filled block overlay.
 */
@Mixin(RenderGlobal.class)
public abstract class MixinRenderGlobal {

    @Redirect(
            method = "drawSelectionBox",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;color(FFFF)V")
    )
    private void mixclient$blockOverlayColor(float r, float g, float b, float a) {
        if (MixLite.get().isEnabled(MixLite.Module.BLOCK_OVERLAY)) {
            int rgb = MixLite.get().blockOverlayRgb();
            float ar = ((rgb >>> 16) & 0xFF) / 255.0f;
            float ag = ((rgb >>> 8) & 0xFF) / 255.0f;
            float ab = (rgb & 0xFF) / 255.0f;
            GlStateManager.color(ar, ag, ab, MixLite.get().blockOverlayAlpha());
            return;
        }
        GlStateManager.color(r, g, b, a);
    }

    @Redirect(
            method = "drawSelectionBox",
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11;glLineWidth(F)V", remap = false)
    )
    private void mixclient$blockOverlayLineWidth(float width) {
        if (MixLite.get().isEnabled(MixLite.Module.BLOCK_OVERLAY)) {
            GL11.glLineWidth(MixLite.get().blockOverlayLineWidth());
            return;
        }
        GL11.glLineWidth(width);
    }

    @Redirect(
            method = "drawSelectionBox",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderGlobal;drawSelectionBoundingBox(Lnet/minecraft/util/AxisAlignedBB;)V")
    )
    private void mixclient$blockOverlayFillAndOutline(AxisAlignedBB bb) {
        boolean enabled = MixLite.get().isEnabled(MixLite.Module.BLOCK_OVERLAY);
        boolean alwaysPass = enabled && MixLite.get().blockOverlayAlwaysPass();
        if (alwaysPass) {
            GlStateManager.disableDepth();
        }
        if (enabled && MixLite.get().blockOverlayFill()) {
            int rgb = MixLite.get().blockOverlayRgb();
            float ar = ((rgb >>> 16) & 0xFF) / 255.0f;
            float ag = ((rgb >>> 8) & 0xFF) / 255.0f;
            float ab = (rgb & 0xFF) / 255.0f;
            GlStateManager.color(ar, ag, ab, MixLite.get().blockOverlayFillAlpha());
            mixclient$drawFilledBox(bb);
            GlStateManager.color(ar, ag, ab, MixLite.get().blockOverlayAlpha());
        }
        RenderGlobal.drawSelectionBoundingBox(bb);
        if (alwaysPass) {
            GlStateManager.enableDepth();
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Unique
    private static void mixclient$drawFilledBox(AxisAlignedBB b) {
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        // Bottom
        wr.pos(b.minX, b.minY, b.minZ).endVertex();
        wr.pos(b.maxX, b.minY, b.minZ).endVertex();
        wr.pos(b.maxX, b.minY, b.maxZ).endVertex();
        wr.pos(b.minX, b.minY, b.maxZ).endVertex();
        // Top
        wr.pos(b.minX, b.maxY, b.maxZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.maxZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.minZ).endVertex();
        wr.pos(b.minX, b.maxY, b.minZ).endVertex();
        // North
        wr.pos(b.minX, b.minY, b.minZ).endVertex();
        wr.pos(b.minX, b.maxY, b.minZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.minZ).endVertex();
        wr.pos(b.maxX, b.minY, b.minZ).endVertex();
        // South
        wr.pos(b.maxX, b.minY, b.maxZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.maxZ).endVertex();
        wr.pos(b.minX, b.maxY, b.maxZ).endVertex();
        wr.pos(b.minX, b.minY, b.maxZ).endVertex();
        // West
        wr.pos(b.minX, b.minY, b.maxZ).endVertex();
        wr.pos(b.minX, b.maxY, b.maxZ).endVertex();
        wr.pos(b.minX, b.maxY, b.minZ).endVertex();
        wr.pos(b.minX, b.minY, b.minZ).endVertex();
        // East
        wr.pos(b.maxX, b.minY, b.minZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.minZ).endVertex();
        wr.pos(b.maxX, b.maxY, b.maxZ).endVertex();
        wr.pos(b.maxX, b.minY, b.maxZ).endVertex();
        tess.draw();
    }
}
