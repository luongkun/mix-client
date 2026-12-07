package mix.client.ornithe.cosmetics;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.EntityLivingBase;
import org.lwjgl.opengl.GL11;

/**
 * High-craft articulated 3D Wardrobe Wings renderer for Mix Client (Ornithe Fabric).
 * Renders live on the player's back both in-game (F5/3rd-person) and inside the
 * 360-degree Wardrobe 3D character preview using pure GlStateManager + Tessellator.
 */
public final class WingsRenderer {

    public static final String NONE = "none";
    public static final String DRAGON_CRIMSON = "dragon_crimson";
    public static final String CRYSTAL_FROST = "crystal_frost";
    public static final String FOUNDER_GOLD = "founder_gold";
    public static final String ANGEL_SERAPH = "angel_seraph";
    public static final String NEON_CYBER = "neon_cyber";
    public static final String VOID_AMETHYST = "void_amethyst";

    /* Continuous phase & smoothed parameters so transitions never jerk or jump */
    private static long lastFrameNs;
    private static double wingPhase;
    private static float curFlapSpeed = 2.4F;
    private static float curFlapAmp = 8.5F;
    private static float curBaseFold = 28.0F;

    private WingsRenderer() {
    }

    public static void renderOnPlayer(EntityLivingBase entity, float scaleFactor) {
        if (entity == null || entity.isInvisible()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || entity != mc.thePlayer) return;

        String wingsId = MixLite.get().equippedWingsId();
        if (wingsId == null || wingsId.isEmpty() || NONE.equals(wingsId)) return;

        float scale = MixLite.get().wingsScale();
        long nowNs = System.nanoTime();
        float dt = (lastFrameNs == 0L) ? 0.016F : Math.min(0.05F, Math.max(0.0F, (nowNs - lastFrameNs) / 1.0E9F));
        lastFrameNs = nowNs;

        boolean airborne = !entity.onGround && Math.abs(entity.motionY) > 0.08D;
        boolean sprinting = entity.isSprinting();
        boolean sneaking = entity.isSneaking();

        float targetSpeed = airborne ? 7.2F : (sprinting ? 4.6F : 2.4F);
        float targetAmp = airborne ? 22.0F : (sprinting ? 13.5F : 8.0F);
        float targetFold = sneaking ? 42.0F : 28.0F;

        float smooth = Math.min(1.0F, dt * 6.5F);
        curFlapSpeed += (targetSpeed - curFlapSpeed) * smooth;
        curFlapAmp += (targetAmp - curFlapAmp) * smooth;
        curBaseFold += (targetFold - curBaseFold) * smooth;

        wingPhase = (wingPhase + dt * curFlapSpeed) % (Math.PI * 200.0D);

        float primaryFlap = curBaseFold + (float) Math.sin(wingPhase) * curFlapAmp;
        float tipWhip = (float) Math.sin(wingPhase - 0.65D) * (curFlapAmp * 0.50F);

        GlStateManager.pushMatrix();
        if (sneaking) {
            GlStateManager.translate(0.0F, 0.20F, 0.06F);
            GlStateManager.rotate(24.0F, 1.0F, 0.0F, 0.0F);
        }
        // Anchor cleanly behind upper shoulder blades (+Z is player's back, +Y is down)
        GlStateManager.translate(0.0F, 0.16F, 0.165F);
        GlStateManager.scale(scale, scale, scale);

        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);

        for (int side = -1; side <= 1; side += 2) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(side * 0.09F, 0.0F, 0.0F);
            if (side < 0) {
                GlStateManager.scale(-1.0F, 1.0F, 1.0F);
            }
            // Negative Y rotation sweeps +X backward into +Z (behind the player's back!)
            GlStateManager.rotate(-primaryFlap, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(-5.0F, 0.0F, 0.0F, 1.0F);

            if (DRAGON_CRIMSON.equals(wingsId)) {
                drawDragonWing(-tipWhip, 0xFF1A1419, 0xCCDC143C, 0xEEFF4D6D);
            } else if (CRYSTAL_FROST.equals(wingsId)) {
                drawCrystalWing(-tipWhip, 0xCC67E8F9, 0xDDF0FDFF, 0xEE22D3EE);
            } else if (FOUNDER_GOLD.equals(wingsId)) {
                drawFounderBladeWing(-tipWhip, 0xEE141720, 0xFFF5D061, 0xFFE5A93B);
            } else if (ANGEL_SERAPH.equals(wingsId)) {
                drawAngelWing(-tipWhip, 0xF0FFFFFF, 0xDDFCE7A2, 0xFFE2E8F0);
            } else if (NEON_CYBER.equals(wingsId)) {
                int acc = UiTheme.accent();
                int sec = UiTheme.accentSecondary();
                drawFounderBladeWing(-tipWhip, 0xDD111521, 0xEE000000 | (acc & 0x00FFFFFF), 0xCC000000 | (sec & 0x00FFFFFF));
            } else if (VOID_AMETHYST.equals(wingsId)) {
                drawButterflyWing(-tipWhip, 0xBB7C3AED, 0xCCE879F9, 0xEEDDD6FE);
            }

            GlStateManager.popMatrix();
        }

        GL11.glLineWidth(1.0F);
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /** Articulated Dragon Wing: bone spar + scalloped crimson membrane + outer whip segment. */
    private static void drawDragonWing(float tipWhip, int boneCol, int memInner, int memOuter) {
        // Inner membrane panel
        drawQuad(0.0F, -0.02F, 0.0F,  0.46F, -0.34F, 0.05F,  0.40F, 0.24F, 0.02F,  0.02F, 0.30F, 0.0F, memInner, memOuter);
        // Inner bone spar
        drawRib(0.0F, -0.02F, 0.01F, 0.46F, -0.34F, 0.06F, 2.8F, boneCol);
        drawRib(0.46F, -0.34F, 0.06F, 0.40F, 0.24F, 0.03F, 1.8F, boneCol);
        // Top claw spur
        drawRib(0.46F, -0.34F, 0.06F, 0.50F, -0.44F, 0.05F, 2.4F, 0xFFE2E8F0);

        // Outer articulated wingtip
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.46F, -0.34F, 0.05F);
        GlStateManager.rotate(tipWhip - 14.0F, 0.0F, 1.0F, 0.0F);

        // 3 webbed membrane fans
        drawTri(0.0F, 0.0F, 0.0F,  0.64F, -0.10F, 0.04F,  0.46F, 0.36F, 0.02F, memOuter, memInner);
        drawTri(0.0F, 0.0F, 0.0F,  0.46F, 0.36F, 0.02F,   0.18F, 0.58F, 0.01F, memOuter, memInner);
        drawTri(0.0F, 0.0F, 0.0F,  0.18F, 0.58F, 0.01F,  -0.06F, 0.58F, 0.0F,  memInner, memOuter);

        // Outer bone ribs
        drawRib(0.0F, 0.0F, 0.01F, 0.64F, -0.10F, 0.05F, 2.6F, boneCol);
        drawRib(0.0F, 0.0F, 0.01F, 0.46F, 0.36F, 0.03F, 2.0F, boneCol);
        drawRib(0.0F, 0.0F, 0.01F, 0.18F, 0.58F, 0.02F, 1.8F, boneCol);
        GlStateManager.popMatrix();
    }

    /** Layered Geometric Crystal Shard Fan Wing. */
    private static void drawCrystalWing(float tipWhip, int coreCol, int tipCol, int edgeCol) {
        float[][] shards = {
                { 0.04F, -0.08F, 0.96F, -0.42F, 0.14F },
                { 0.05F, -0.02F, 1.04F, -0.16F, 0.15F },
                { 0.05F,  0.05F, 0.92F,  0.08F, 0.14F },
                { 0.04F,  0.12F, 0.76F,  0.28F, 0.13F },
                { 0.03F,  0.18F, 0.58F,  0.44F, 0.11F },
                { 0.02F,  0.24F, 0.40F,  0.54F, 0.09F }
        };
        for (int i = 0; i < shards.length; i++) {
            float[] s = shards[i];
            GlStateManager.pushMatrix();
            GlStateManager.rotate(tipWhip * (0.35F + i * 0.08F), 0.0F, 1.0F, 0.0F);
            float midX = (s[0] + s[2]) * 0.52F;
            float midY = (s[1] + s[3]) * 0.52F;
            float w = s[4];
            float zOff = 0.02F * i;
            drawQuad(s[0], s[1], zOff,
                    midX, midY - w * 0.55F, zOff + 0.03F,
                    s[2], s[3], zOff + 0.02F,
                    midX, midY + w * 0.55F, zOff + 0.01F,
                    coreCol, tipCol);
            drawRib(s[0], s[1], zOff + 0.01F, s[2], s[3], zOff + 0.03F, 1.5F, edgeCol);
            GlStateManager.popMatrix();
        }
    }

    /** 45-degree Cut Mechanical / Founder Gold Blade Wings (also drives Cyber Accent). */
    private static void drawFounderBladeWing(float tipWhip, int bodyCol, int trimCol, int glowCol) {
        // Spine strut
        drawQuad(0.0F, -0.06F, 0.0F,  0.38F, -0.30F, 0.04F,  0.34F, -0.20F, 0.04F,  0.0F, 0.06F, 0.0F, bodyCol, trimCol);
        drawRib(0.0F, -0.06F, 0.01F, 0.38F, -0.30F, 0.05F, 2.4F, trimCol);

        // 5 sharp 45-degree angled mechanical blades
        for (int i = 0; i < 5; i++) {
            GlStateManager.pushMatrix();
            float sx = 0.14F + i * 0.06F;
            float sy = -0.14F + i * 0.11F;
            GlStateManager.translate(sx, sy, 0.02F + i * 0.01F);
            GlStateManager.rotate(tipWhip * (0.4F + i * 0.12F), 0.0F, 1.0F, 0.0F);
            float len = 0.86F - i * 0.12F;
            float lift = -0.26F + i * 0.12F;
            float thick = 0.095F - i * 0.008F;

            // Dark carbon blade
            drawQuad(0.0F, 0.0F, 0.0F,
                    len, lift, 0.03F,
                    len - 0.10F, lift + thick, 0.02F,
                    0.02F, thick, 0.0F,
                    bodyCol, bodyCol);
            // Luminous gold/accent leading edge
            drawRib(0.0F, 0.0F, 0.01F, len, lift, 0.04F, 2.3F, trimCol);
            // Inner energy core strip
            drawRib(0.06F, thick * 0.5F, 0.01F, len - 0.08F, lift + thick * 0.5F, 0.03F, 1.4F, glowCol);
            GlStateManager.popMatrix();
        }
    }

    /** Sweeping Multi-Tiered Seraph Angel Plumes. */
    private static void drawAngelWing(float tipWhip, int mainCol, int tipCol, int ribCol) {
        // Upper shoulder covert arc
        drawQuad(0.0F, -0.04F, 0.0F,  0.46F, -0.32F, 0.04F,  0.44F, 0.08F, 0.02F,  0.02F, 0.22F, 0.0F, mainCol, tipCol);

        // 7 layered sweeping feathers
        for (int i = 0; i < 7; i++) {
            GlStateManager.pushMatrix();
            float t = i / 6.0F;
            float ax = 0.10F + (1.0F - t) * 0.34F;
            float ay = -0.24F + t * 0.44F;
            GlStateManager.translate(ax, ay, 0.02F);
            GlStateManager.rotate(tipWhip * (0.45F + (1.0F - t) * 0.45F), 0.0F, 1.0F, 0.0F);

            float len = 0.72F - t * 0.30F;
            float drop = -0.10F + t * 0.36F;
            float w = 0.12F - t * 0.025F;
            drawQuad(0.0F, -w * 0.4F, 0.0F,
                    len, drop, 0.03F,
                    len - 0.08F, drop + w, 0.02F,
                    0.0F, w * 0.6F, 0.0F,
                    mainCol, tipCol);
            drawRib(0.0F, 0.0F, 0.01F, len, drop + w * 0.3F, 0.035F, 1.2F, ribCol);
            GlStateManager.popMatrix();
        }
    }

    /** Translucent Double-Lobe Butterfly / Fairy Wing. */
    private static void drawButterflyWing(float tipWhip, int deepCol, int glowCol, int veinCol) {
        GlStateManager.pushMatrix();
        GlStateManager.rotate(tipWhip * 0.5F, 0.0F, 1.0F, 0.0F);

        // Upper forewing lobe
        drawQuad(0.0F, 0.02F, 0.0F,  0.34F, -0.44F, 0.03F,  0.92F, -0.32F, 0.05F,  0.64F, 0.12F, 0.02F, deepCol, glowCol);
        // Lower hindwing lobe
        drawQuad(0.0F, 0.08F, 0.0F,  0.62F, 0.12F, 0.02F,   0.54F, 0.52F, 0.03F,   0.14F, 0.46F, 0.01F, deepCol, glowCol);

        // Luminous vein outlines
        drawRib(0.0F, 0.02F, 0.01F, 0.92F, -0.32F, 0.06F, 1.8F, veinCol);
        drawRib(0.0F, 0.02F, 0.01F, 0.64F, 0.12F, 0.03F, 1.6F, veinCol);
        drawRib(0.0F, 0.08F, 0.01F, 0.54F, 0.52F, 0.04F, 1.6F, veinCol);
        drawRib(0.34F, -0.44F, 0.04F, 0.92F, -0.32F, 0.06F, 1.5F, veinCol);
        GlStateManager.popMatrix();
    }

    private static void drawQuad(float x0, float y0, float z0, float x1, float y1, float z1,
                                 float x2, float y2, float z2, float x3, float y3, float z3,
                                 int cA, int cB) {
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        putVert(wr, x0, y0, z0, cA);
        putVert(wr, x1, y1, z1, cB);
        putVert(wr, x2, y2, z2, cB);
        putVert(wr, x3, y3, z3, cA);
        tess.draw();
    }

    private static void drawTri(float x0, float y0, float z0, float x1, float y1, float z1,
                                float x2, float y2, float z2, int cA, int cB) {
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        putVert(wr, x0, y0, z0, cA);
        putVert(wr, x1, y1, z1, cB);
        putVert(wr, x2, y2, z2, cB);
        tess.draw();
    }

    private static void drawRib(float x0, float y0, float z0, float x1, float y1, float z1, float width, int argb) {
        GL11.glLineWidth(width);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        putVert(wr, x0, y0, z0, argb);
        putVert(wr, x1, y1, z1, argb);
        tess.draw();
    }

    private static void putVert(WorldRenderer wr, float x, float y, float z, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        wr.pos(x, y, z).color(r, g, b, a).endVertex();
    }
}
