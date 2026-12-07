package mix.client.ornithe.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/**
 * 1:1 pure-Java OpenGL-compatible port of OpenAdapt 3.1's {@code menu_nebula.fsh}
 * (smooth-min organic matte pearl liquid metaballs on deep violet) plus a real-time
 * Gaussian-blurred backdrop texture for genuine frosted glass panels with
 * {@code lensZoom = 1.12x} magnification — runs natively via {@link DynamicTexture}
 * on Argentum OpenGL 1.8.9 with zero custom GLSL shaders.
 */
final class GlNebulaBackdrop {

    private static final int W = 320;
    private static final int H = 180;
    private static final int BW = 160;
    private static final int BH = 90;
    private static final long UPDATE_INTERVAL_NS = 33_000_000L; // ~30 Hz silky liquid motion

    private static final long START_NANOS = System.nanoTime();
    private static long lastUpdateNanos = 0L;

    private static DynamicTexture mainDyn;
    private static ResourceLocation mainTex;
    private static DynamicTexture blurDyn;
    private static ResourceLocation blurTex;

    private static final int[] mainPixels = new int[W * H];
    private static final float[] blurR = new float[BW * BH];
    private static final float[] blurG = new float[BW * BH];
    private static final float[] blurB = new float[BW * BH];
    private static final float[] tmpR = new float[BW * BH];
    private static final float[] tmpG = new float[BW * BH];
    private static final float[] tmpB = new float[BW * BH];

    /* Precomputed per-frame metaball parameters (13 blobs matching menu_nebula.fsh) */
    private static final int BLOB_COUNT = 13;
    private static final float[] bx = new float[BLOB_COUNT];
    private static final float[] by = new float[BLOB_COUNT];
    private static final float[] brx = new float[BLOB_COUNT];
    private static final float[] bry = new float[BLOB_COUNT];
    private static final float[] bMinR = new float[BLOB_COUNT];
    private static final float[] bSeed = new float[BLOB_COUNT];
    private static final float[] bK = new float[BLOB_COUNT];

    private GlNebulaBackdrop() {
    }

    private static void ensureInit() {
        if (mainTex != null) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) return;

        mainDyn = new DynamicTexture(W, H);
        mainTex = mc.getTextureManager().getDynamicTextureLocation("mixclient_nebula_live", mainDyn);
        GlStateManager.bindTexture(mainDyn.getGlTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);

        blurDyn = new DynamicTexture(BW, BH);
        blurTex = mc.getTextureManager().getDynamicTextureLocation("mixclient_nebula_blur", blurDyn);
        GlStateManager.bindTexture(blurDyn.getGlTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
    }

    private static void updateIfNeeded() {
        ensureInit();
        if (mainTex == null) return;
        long now = System.nanoTime();
        if (lastUpdateNanos != 0L && now - lastUpdateNanos < UPDATE_INTERVAL_NS) return;
        lastUpdateNanos = now;

        float t = (float) ((now - START_NANOS) / 1.0E9D);
        float halfX = (W * 0.5f) / H;
        float halfY = 0.5f;

        /* 1. Update 13 metaball positions (exact menu_nebula.fsh formulas) */
        setDrift(0, -0.78f, 0.46f, 0.05f, 0.42f, 0.24f, t, 0.0f, 0.12f);
        setDrift(1, -0.92f, -0.32f, 0.05f, 0.24f, 0.36f, t, 1.1f, 0.12f);
        setDrift(2, 0.92f, 0.40f, 0.05f, 0.30f, 0.26f, t, 2.2f, 0.12f);
        setDrift(3, 1.00f, -0.12f, 0.06f, 0.18f, 0.30f, t, 3.3f, 0.12f);
        setDrift(4, 0.25f, -0.60f, 0.05f, 0.62f, 0.15f, t, 4.4f, 0.12f);
        setDrift(5, 0.22f, -0.14f, 0.12f, 0.17f, 0.13f, t, 9.9f, 0.12f);
        setDrift(6, -0.20f, 0.12f, 0.11f, 0.12f, 0.10f, t, 11.0f, 0.12f);

        setBouncer(7, 0.05f, 0.75f, 0.040f, -0.028f, 0.070f, t, 5.5f, halfX, halfY);
        setBouncer(8, -0.60f, 0.10f, -0.034f, 0.036f, 0.052f, t, 6.6f, halfX, halfY);
        setBouncer(9, 0.70f, -0.45f, 0.030f, 0.042f, 0.052f, t, 7.7f, halfX, halfY);
        setBouncer(10, -0.30f, -0.70f, -0.046f, -0.030f, 0.040f, t, 8.8f, halfX, halfY);
        setBouncer(11, 0.62f, 0.25f, -0.038f, -0.034f, 0.058f, t, 12.1f, halfX, halfY);
        setBouncer(12, -0.55f, -0.40f, 0.036f, -0.040f, 0.062f, t, 13.2f, halfX, halfY);

        /* Subtle theme tint blended gently with OpenAdapt's signature matte pearl-on-violet */
        int acc = UiTheme.accent();
        float ar = ((acc >>> 16) & 0xFF) / 255.0f;
        float ag = ((acc >>> 8) & 0xFF) / 255.0f;
        float ab = (acc & 0xFF) / 255.0f;

        float lightR = 0.76f + 0.14f * ar;
        float lightG = 0.73f + 0.14f * ag;
        float lightB = 0.82f + 0.12f * ab;

        float darkR = 0.28f + 0.10f * ar;
        float darkG = 0.24f + 0.10f * ag;
        float darkB = 0.38f + 0.10f * ab;

        float lx = -0.6f / 0.9604686f * 0.07f;
        float ly = 0.75f / 0.9604686f * 0.07f;
        float invH = 1.0f / H;

        int[] dst = mainDyn.getTextureData();
        for (int py = 0; py < H; py++) {
            float y = (py + 0.5f - H * 0.5f) * invH;
            int row = py * W;
            for (int px = 0; px < W; px++) {
                float x = (px + 0.5f - W * 0.5f) * invH;
                float lenP = (float) Math.sqrt(x * x + y * y);
                float bgMix = smoothstep(0.0f, 0.9f, lenP);
                float colR = lerp(0.150f, 0.075f, bgMix);
                float colG = lerp(0.133f, 0.067f, bgMix);
                float colB = lerp(0.180f, 0.098f, bgMix);

                float d = field(x, y, t);
                float a = smoothstep(0.012f, -0.012f, d);
                if (a > 0.002f) {
                    float dPlus = field(x + lx, y + ly, t);
                    float dMinus = field(x - lx, y - ly, t);
                    float slope = (dPlus - dMinus) * (1.0f / 0.14f);
                    float diff = clamp01(0.5f + 0.55f * slope);
                    float sm = smoothstep(0.05f, 0.95f, diff);
                    float diag = lerp(1.0f, 0.82f, smoothstep(-0.8f, 0.8f, x - y));
                    float fillR = lerp(darkR, lightR, sm) * diag;
                    float fillG = lerp(darkG, lightG, sm) * diag;
                    float fillB = lerp(darkB, lightB, sm) * diag;
                    colR = lerp(colR, fillR, a);
                    colG = lerp(colG, fillG, a);
                    colB = lerp(colB, fillB, a);
                }

                int ir = Math.min(255, Math.max(0, (int) (colR * 255.0f)));
                int ig = Math.min(255, Math.max(0, (int) (colG * 255.0f)));
                int ib = Math.min(255, Math.max(0, (int) (colB * 255.0f)));
                int argb = 0xFF000000 | (ir << 16) | (ig << 8) | ib;
                mainPixels[row + px] = argb;
                dst[row + px] = argb;
            }
        }
        mainDyn.updateDynamicTexture();
        GlStateManager.bindTexture(mainDyn.getGlTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);

        /* 2. Downsample 2x2 into BW x BH and apply 2-pass separable Gaussian blur for Frosted Glass */
        for (int y = 0; y < BH; y++) {
            int sy = y * 2;
            int outRow = y * BW;
            for (int x = 0; x < BW; x++) {
                int sx = x * 2;
                int c0 = mainPixels[sy * W + sx];
                int c1 = mainPixels[sy * W + sx + 1];
                int c2 = mainPixels[(sy + 1) * W + sx];
                int c3 = mainPixels[(sy + 1) * W + sx + 1];
                blurR[outRow + x] = (((c0 >> 16) & 0xFF) + ((c1 >> 16) & 0xFF) + ((c2 >> 16) & 0xFF) + ((c3 >> 16) & 0xFF)) * 0.25f;
                blurG[outRow + x] = (((c0 >> 8) & 0xFF) + ((c1 >> 8) & 0xFF) + ((c2 >> 8) & 0xFF) + ((c3 >> 8) & 0xFF)) * 0.25f;
                blurB[outRow + x] = ((c0 & 0xFF) + (c1 & 0xFF) + (c2 & 0xFF) + (c3 & 0xFF)) * 0.25f;
            }
        }

        /* Separable 9-tap Gaussian blur (H then V) */
        final float[] wgt = { 0.048f, 0.088f, 0.132f, 0.165f, 0.178f, 0.165f, 0.132f, 0.088f, 0.048f };
        final float wSum = 1.044f;
        for (int y = 0; y < BH; y++) {
            int row = y * BW;
            for (int x = 0; x < BW; x++) {
                float r = 0f, g = 0f, b = 0f;
                for (int k = -4; k <= 4; k++) {
                    int nx = Math.max(0, Math.min(BW - 1, x + k));
                    float w = wgt[k + 4];
                    r += blurR[row + nx] * w;
                    g += blurG[row + nx] * w;
                    b += blurB[row + nx] * w;
                }
                tmpR[row + x] = r / wSum;
                tmpG[row + x] = g / wSum;
                tmpB[row + x] = b / wSum;
            }
        }
        int[] bDst = blurDyn.getTextureData();
        for (int y = 0; y < BH; y++) {
            int row = y * BW;
            for (int x = 0; x < BW; x++) {
                float r = 0f, g = 0f, b = 0f;
                for (int k = -4; k <= 4; k++) {
                    int ny = Math.max(0, Math.min(BH - 1, y + k));
                    float w = wgt[k + 4];
                    int idx = ny * BW + x;
                    r += tmpR[idx] * w;
                    g += tmpG[idx] * w;
                    b += tmpB[idx] * w;
                }
                int ir = Math.min(255, Math.max(0, (int) (r / wSum)));
                int ig = Math.min(255, Math.max(0, (int) (g / wSum)));
                int ib = Math.min(255, Math.max(0, (int) (b / wSum)));
                bDst[row + x] = 0xFF000000 | (ir << 16) | (ig << 8) | ib;
            }
        }
        blurDyn.updateDynamicTexture();
        GlStateManager.bindTexture(blurDyn.getGlTextureId());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }

    static void drawNebula(float x, float y, float w, float h, float parallaxX, float parallaxY) {
        updateIfNeeded();
        if (mainTex == null) return;
        float padX = Math.max(12f, Math.abs(parallaxX) + 8f);
        float padY = Math.max(8f, Math.abs(parallaxY) + 6f);
        drawTexQuad(mainTex, x - padX + parallaxX * 0.5f, y - padY + parallaxY * 0.5f,
                w + padX * 2f, h + padY * 2f, 0f, 0f, 1f, 1f, 255);
    }

    /**
     * Draws real frosted-glass blurred backdrop inside the given panel rectangle
     * with OpenAdapt's signature {@code lensZoom = 1.12x} optical magnification.
     */
    static void drawFrostedGlass(float px, float py, float pw, float ph,
                                 float screenW, float screenH, float alpha, float lensZoom) {
        updateIfNeeded();
        if (blurTex == null || alpha <= 0.01f) return;
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0f)));
        float u0 = px / Math.max(1f, screenW);
        float v0 = py / Math.max(1f, screenH);
        float u1 = (px + pw) / Math.max(1f, screenW);
        float v1 = (py + ph) / Math.max(1f, screenH);

        /* Apply optical lensZoom around panel center (1.12x default) */
        float z = Math.max(1.0f, lensZoom);
        float cu = (u0 + u1) * 0.5f;
        float cv = (v0 + v1) * 0.5f;
        float hu = (u1 - u0) * 0.5f / z;
        float hv = (v1 - v0) * 0.5f / z;
        u0 = Math.max(0f, Math.min(1f, cu - hu));
        u1 = Math.max(0f, Math.min(1f, cu + hu));
        v0 = Math.max(0f, Math.min(1f, cv - hv));
        v1 = Math.max(0f, Math.min(1f, cv + hv));

        drawTexQuad(blurTex, px, py, pw, ph, u0, v0, u1, v1, a);
    }

    private static void drawTexQuad(ResourceLocation tex, float x, float y, float w, float h,
                                    float u0, float v0, float u1, float v1, int alpha) {
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableAlpha();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        Minecraft.getMinecraft().getTextureManager().bindTexture(tex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        wr.pos(x, y + h, 0.0D).tex(u0, v1).color(255, 255, 255, alpha).endVertex();
        wr.pos(x + w, y + h, 0.0D).tex(u1, v1).color(255, 255, 255, alpha).endVertex();
        wr.pos(x + w, y, 0.0D).tex(u1, v0).color(255, 255, 255, alpha).endVertex();
        wr.pos(x, y, 0.0D).tex(u0, v0).color(255, 255, 255, alpha).endVertex();
        tess.draw();

        GlStateManager.enableAlpha();
    }

    private static void setDrift(int i, float hx, float hy, float amp, float rx, float ry, float t, float seed, float k) {
        bx[i] = hx + amp * (float) Math.sin(t * 0.13f + seed);
        by[i] = hy + amp * (float) Math.cos(t * 0.11f + seed * 1.7f);
        brx[i] = rx;
        bry[i] = ry;
        bMinR[i] = Math.min(rx, ry);
        bSeed[i] = seed;
        bK[i] = k;
    }

    private static void setBouncer(int i, float sx, float sy, float vx, float vy, float r, float t, float seed, float halfX, float halfY) {
        float boundX = Math.max(0.05f, halfX - r * 0.8f);
        float boundY = Math.max(0.05f, halfY - r * 0.8f);
        float ux = sx + vx * t / boundX + 0.12f * (float) Math.sin(t * 0.30f + seed);
        float uy = sy + vy * t / boundY + 0.12f * (float) Math.cos(t * 0.27f + seed);
        float cx = tri(ux) * boundX;
        float cy = tri(uy) * boundY;
        float gapX = halfX - Math.abs(cx) - r;
        float gapY = halfY - Math.abs(cy) - r;
        float conX = 1.0f - smoothstep(-0.2f * r, 0.15f * r, gapX);
        float conY = 1.0f - smoothstep(-0.2f * r, 0.15f * r, gapY);
        float rx = r * (1.0f - 0.22f * conX + 0.16f * conY);
        float ry = r * (1.0f - 0.22f * conY + 0.16f * conX);
        bx[i] = cx;
        by[i] = cy;
        brx[i] = rx;
        bry[i] = ry;
        bMinR[i] = Math.min(rx, ry);
        bSeed[i] = seed;
        bK[i] = 0.11f;
    }

    private static float field(float px, float py, float t) {
        float d = blob(px, py, 0, t);
        for (int i = 1; i < BLOB_COUNT; i++) {
            d = smin(d, blob(px, py, i, t), bK[i]);
        }
        return d;
    }

    private static float blob(float px, float py, int i, float t) {
        float qx = (px - bx[i]) / brx[i];
        float qy = (py - by[i]) / bry[i];
        float len = (float) Math.sqrt(qx * qx + qy * qy);
        return (len - 1.0f) * bMinR[i];
    }

    private static float smin(float a, float b, float k) {
        float h = clamp01(0.5f + 0.5f * (b - a) / k);
        return lerp(b, a, h) - k * h * (1.0f - h);
    }

    private static float tri(float u) {
        float m = ((u + 1.0f) % 4.0f + 4.0f) % 4.0f;
        return Math.abs(m - 2.0f) - 1.0f;
    }

    private static float clamp01(float v) {
        return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = clamp01((x - e0) / (e1 - e0));
        return t * t * (3.0f - 2.0f * t);
    }
}
