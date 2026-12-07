package mix.client.ornithe.visuals;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import mix.client.ornithe.MixLite;
import mix.client.ornithe.ui.UiRenderer;
import mix.client.ornithe.ui.UiTheme;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityEnderPearl;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityEgg;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.entity.projectile.EntitySnowball;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.MathHelper;
import org.lwjgl.opengl.GL11;

/**
 * Ported Forge Group 1 Visuals &amp; 3D PvP Effects suite for Mix Client (Ornithe Fabric):
 * Breadcrumbs, Jump Circle, Blood Particles, Projectile Trail, Reach Circles,
 * Target Indicator, Player Predicator, Chunk Borders, Color Saturation, Motion Blur,
 * and Overlay Editor. Uses pure GlStateManager + Tessellator (zero in-game GLSL switches).
 */
public final class Visuals3DSuite {

    private static final class TrailPoint {
        final double x, y, z;
        final long timeMs;
        TrailPoint(double x, double y, double z, long timeMs) {
            this.x = x; this.y = y; this.z = z; this.timeMs = timeMs;
        }
    }

    private static final class JumpRing {
        final double x, y, z;
        final long spawnMs;
        JumpRing(double x, double y, double z, long spawnMs) {
            this.x = x; this.y = y; this.z = z; this.spawnMs = spawnMs;
        }
    }

    private static final Deque<TrailPoint> BREADCRUMBS = new ArrayDeque<>();
    private static final List<JumpRing> JUMP_RINGS = new ArrayList<>();
    private static final Map<Integer, Deque<TrailPoint>> PROJ_TRAILS = new HashMap<>();

    private static boolean prevOnGround = true;
    private static float prevCamYaw;
    private static float prevCamPitch;
    private static float smoothedTurnSpeed;

    private Visuals3DSuite() {
    }

    public static void tick(Minecraft mc) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) {
            BREADCRUMBS.clear();
            JUMP_RINGS.clear();
            PROJ_TRAILS.clear();
            return;
        }
        MixLite mix = MixLite.get();
        long now = System.currentTimeMillis();
        EntityPlayer p = mc.thePlayer;

        /* 1. Breadcrumbs */
        if (mix.isEnabled(MixLite.Module.BREADCRUMBS)) {
            TrailPoint last = BREADCRUMBS.peekLast();
            if (last == null || p.getDistanceSq(last.x, last.y, last.z) > 0.04D) {
                BREADCRUMBS.addLast(new TrailPoint(p.posX, p.posY + 0.08D, p.posZ, now));
            }
            while (!BREADCRUMBS.isEmpty() && (now - BREADCRUMBS.peekFirst().timeMs > 2600L || BREADCRUMBS.size() > 140)) {
                BREADCRUMBS.removeFirst();
            }
        } else if (!BREADCRUMBS.isEmpty()) {
            BREADCRUMBS.clear();
        }

        /* 2. Jump Circle */
        if (mix.isEnabled(MixLite.Module.JUMP_CIRCLE)) {
            if (prevOnGround && !p.onGround && p.motionY > 0.15D) {
                JUMP_RINGS.add(new JumpRing(p.posX, p.posY + 0.03D, p.posZ, now));
                if (JUMP_RINGS.size() > 8) JUMP_RINGS.remove(0);
            }
            JUMP_RINGS.removeIf(r -> now - r.spawnMs > 900L);
        } else if (!JUMP_RINGS.isEmpty()) {
            JUMP_RINGS.clear();
        }
        prevOnGround = p.onGround;

        /* 3. Projectile Trail */
        if (mix.isEnabled(MixLite.Module.PROJECTILE_TRAIL)) {
            for (Entity e : mc.theWorld.loadedEntityList) {
                if (e instanceof EntityArrow || e instanceof EntitySnowball
                        || e instanceof EntityEgg || e instanceof EntityEnderPearl || e instanceof EntityFishHook) {
                    Deque<TrailPoint> q = PROJ_TRAILS.computeIfAbsent(e.getEntityId(), k -> new ArrayDeque<>());
                    q.addLast(new TrailPoint(e.posX, e.posY, e.posZ, now));
                    while (q.size() > 28) q.removeFirst();
                }
            }
            Iterator<Map.Entry<Integer, Deque<TrailPoint>>> it = PROJ_TRAILS.entrySet().iterator();
            while (it.hasNext()) {
                Deque<TrailPoint> q = it.next().getValue();
                while (!q.isEmpty() && now - q.peekFirst().timeMs > 1200L) q.removeFirst();
                if (q.isEmpty()) it.remove();
            }
        } else if (!PROJ_TRAILS.isEmpty()) {
            PROJ_TRAILS.clear();
        }

        /* 4. Motion Blur angular velocity tracker */
        float dyaw = Math.abs(MathHelper.wrapAngleTo180_float(p.rotationYaw - prevCamYaw));
        float dpitch = Math.abs(p.rotationPitch - prevCamPitch);
        prevCamYaw = p.rotationYaw;
        prevCamPitch = p.rotationPitch;
        float speed = Math.min(1.0f, (dyaw + dpitch) / 28.0f);
        smoothedTurnSpeed += (speed - smoothedTurnSpeed) * 0.35f;
    }

    public static void onAttack(Minecraft mc, Entity target) {
        if (mc == null || mc.theWorld == null || target == null) return;
        if (!MixLite.get().isEnabled(MixLite.Module.BLOOD_PARTICLES)) return;
        int stateId = Block.getStateId(Blocks.redstone_block.getDefaultState());
        double y = target.posY + target.height * 0.55D;
        for (int i = 0; i < 10; i++) {
            double vx = (Math.random() - 0.5D) * 0.25D;
            double vy = Math.random() * 0.22D;
            double vz = (Math.random() - 0.5D) * 0.25D;
            mc.theWorld.spawnParticle(EnumParticleTypes.BLOCK_CRACK,
                    target.posX, y, target.posZ, vx, vy, vz, stateId);
        }
    }

    public static void renderWorld3D(Minecraft mc, float partialTicks) {
        if (mc == null || mc.theWorld == null || mc.thePlayer == null) return;
        MixLite mix = MixLite.get();
        boolean any = mix.isEnabled(MixLite.Module.BREADCRUMBS)
                || mix.isEnabled(MixLite.Module.JUMP_CIRCLE)
                || mix.isEnabled(MixLite.Module.PROJECTILE_TRAIL)
                || mix.isEnabled(MixLite.Module.REACH_CIRCLES)
                || mix.isEnabled(MixLite.Module.TARGET_INDICATOR)
                || mix.isEnabled(MixLite.Module.PLAYER_PREDICATOR)
                || mix.isEnabled(MixLite.Module.CHUNK_BORDERS);
        if (!any) return;

        Entity view = mc.getRenderViewEntity();
        if (view == null) view = mc.thePlayer;
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks;

        GlStateManager.pushMatrix();
        GlStateManager.translate(-camX, -camY, -camZ);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.depthMask(false);

        int accent = UiTheme.accent();
        float ar = ((accent >>> 16) & 0xFF) / 255.0f;
        float ag = ((accent >>> 8) & 0xFF) / 255.0f;
        float ab = (accent & 0xFF) / 255.0f;
        long now = System.currentTimeMillis();

        /* 1. Breadcrumbs */
        if (mix.isEnabled(MixLite.Module.BREADCRUMBS) && BREADCRUMBS.size() >= 2) {
            GL11.glLineWidth(2.4F);
            Tessellator tess = Tessellator.getInstance();
            WorldRenderer wr = tess.getWorldRenderer();
            wr.begin(GL11.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
            for (TrailPoint pt : BREADCRUMBS) {
                float alpha = Math.max(0.05f, 1.0f - (now - pt.timeMs) / 2600.0f) * 0.85f;
                wr.pos(pt.x, pt.y, pt.z).color(ar, ag, ab, alpha).endVertex();
            }
            tess.draw();
        }

        /* 2. Jump Circle */
        if (mix.isEnabled(MixLite.Module.JUMP_CIRCLE) && !JUMP_RINGS.isEmpty()) {
            GL11.glLineWidth(2.2F);
            for (JumpRing ring : JUMP_RINGS) {
                float p = Math.min(1.0f, (now - ring.spawnMs) / 900.0f);
                float rad = 0.25f + p * 1.15f;
                float alpha = (1.0f - p) * 0.90f;
                drawCircle3D(ring.x, ring.y, ring.z, rad, 32, ar, ag, ab, alpha);
            }
        }

        /* 3. Projectile Trail */
        if (mix.isEnabled(MixLite.Module.PROJECTILE_TRAIL) && !PROJ_TRAILS.isEmpty()) {
            GL11.glLineWidth(2.0F);
            Tessellator tess = Tessellator.getInstance();
            WorldRenderer wr = tess.getWorldRenderer();
            for (Deque<TrailPoint> q : PROJ_TRAILS.values()) {
                if (q.size() < 2) continue;
                wr.begin(GL11.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
                for (TrailPoint pt : q) {
                    float alpha = Math.max(0.08f, 1.0f - (now - pt.timeMs) / 1200.0f) * 0.85f;
                    wr.pos(pt.x, pt.y, pt.z).color(ar, ag, ab, alpha).endVertex();
                }
                tess.draw();
            }
        }

        /* 4. Reach Circles (3.0b radius around nearby enemy players) */
        if (mix.isEnabled(MixLite.Module.REACH_CIRCLES)) {
            GL11.glLineWidth(1.8F);
            for (EntityPlayer ep : mc.theWorld.playerEntities) {
                if (ep == mc.thePlayer || ep.isInvisible()) continue;
                if (ep.getDistanceToEntity(mc.thePlayer) > 18.0F) continue;
                double ex = ep.lastTickPosX + (ep.posX - ep.lastTickPosX) * partialTicks;
                double ey = ep.lastTickPosY + (ep.posY - ep.lastTickPosY) * partialTicks + 0.04D;
                double ez = ep.lastTickPosZ + (ep.posZ - ep.lastTickPosZ) * partialTicks;
                drawCircle3D(ex, ey, ez, 3.0f, 40, ar, ag, ab, 0.70f);
            }
        }

        /* 5. Target Indicator (oscillating glowing halo around last hit target) */
        if (mix.isEnabled(MixLite.Module.TARGET_INDICATOR)) {
            EntityLivingBase tgt = mix.activeTarget();
            if (tgt != null && !tgt.isDead && tgt.getDistanceToEntity(mc.thePlayer) < 24.0F) {
                double tx = tgt.lastTickPosX + (tgt.posX - tgt.lastTickPosX) * partialTicks;
                double ty = tgt.lastTickPosY + (tgt.posY - tgt.lastTickPosY) * partialTicks;
                double tz = tgt.lastTickPosZ + (tgt.posZ - tgt.lastTickPosZ) * partialTicks;
                double osc = (Math.sin(now / 260.0D) * 0.5D + 0.5D) * tgt.height;
                GL11.glLineWidth(2.6F);
                drawCircle3D(tx, ty + osc, tz, tgt.width * 0.78f + 0.15f, 36, ar, ag, ab, 0.92f);
            }
        }

        /* 6. Player Predicator (extrapolated movement wireframe marker) */
        if (mix.isEnabled(MixLite.Module.PLAYER_PREDICATOR)) {
            GL11.glLineWidth(1.6F);
            for (EntityPlayer ep : mc.theWorld.playerEntities) {
                if (ep == mc.thePlayer || ep.isInvisible()) continue;
                if (ep.getDistanceToEntity(mc.thePlayer) > 28.0F) continue;
                double vx = ep.posX - ep.prevPosX;
                double vz = ep.posZ - ep.prevPosZ;
                if (vx * vx + vz * vz < 0.002D) continue;
                double px = ep.posX + vx * 5.0D;
                double py = ep.posY + 0.05D;
                double pz = ep.posZ + vz * 5.0D;
                drawCircle3D(px, py, pz, 0.42f, 20, 0.22f, 0.85f, 1.0f, 0.75f);
            }
        }

        /* 7. Chunk Borders (F3+G style yellow corners + cyan 16x16 grid) */
        if (mix.isEnabled(MixLite.Module.CHUNK_BORDERS)) {
            int cx = MathHelper.floor_double(mc.thePlayer.posX) >> 4;
            int cz = MathHelper.floor_double(mc.thePlayer.posZ) >> 4;
            double x0 = cx * 16.0D;
            double z0 = cz * 16.0D;
            double x1 = x0 + 16.0D;
            double z1 = z0 + 16.0D;
            int py = MathHelper.floor_double(mc.thePlayer.posY);
            double yMin = Math.max(0, py - 24);
            double yMax = Math.min(256, py + 24);

            Tessellator tess = Tessellator.getInstance();
            WorldRenderer wr = tess.getWorldRenderer();
            GL11.glLineWidth(2.0F);
            wr.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            // 4 yellow corner pillars
            addLine(wr, x0, yMin, z0, x0, yMax, z0, 1.0f, 0.88f, 0.2f, 0.85f);
            addLine(wr, x1, yMin, z0, x1, yMax, z0, 1.0f, 0.88f, 0.2f, 0.85f);
            addLine(wr, x0, yMin, z1, x0, yMax, z1, 1.0f, 0.88f, 0.2f, 0.85f);
            addLine(wr, x1, yMin, z1, x1, yMax, z1, 1.0f, 0.88f, 0.2f, 0.85f);
            // Horizontal sub-chunk rings every 4 blocks
            for (int y = ((int) yMin / 4) * 4; y <= yMax; y += 4) {
                float alpha = (y % 16 == 0) ? 0.80f : 0.35f;
                addLine(wr, x0, y, z0, x1, y, z0, 0.2f, 0.82f, 1.0f, alpha);
                addLine(wr, x1, y, z0, x1, y, z1, 0.2f, 0.82f, 1.0f, alpha);
                addLine(wr, x1, y, z1, x0, y, z1, 0.2f, 0.82f, 1.0f, alpha);
                addLine(wr, x0, y, z1, x0, y, z0, 0.2f, 0.82f, 1.0f, alpha);
            }
            tess.draw();
        }

        GL11.glLineWidth(1.0F);
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    public static void renderScreenOverlays(Minecraft mc, UiRenderer r) {
        if (mc == null || mc.thePlayer == null) return;
        MixLite mix = MixLite.get();
        int w = r.width();
        int h = r.height();

        /* Color Saturation (clean vibrancy screen tint, zero FBO flicker) */
        if (mix.isEnabled(MixLite.Module.COLOR_SATURATION)) {
            int alpha = Math.max(4, Math.min(48, Math.round((mix.colorSaturationStrength() - 1.0f) * 42.0f)));
            r.rect(0, 0, w, h, UiTheme.withAlpha(UiTheme.accent(), alpha));
        }

        /* Motion Blur (smooth angular-velocity directional edge streak, zero FBO flicker) */
        if (mix.isEnabled(MixLite.Module.MOTION_BLUR) && smoothedTurnSpeed > 0.04f) {
            int a = Math.min(95, Math.round(smoothedTurnSpeed * mix.motionBlurStrength() * 90.0f));
            if (a > 4) {
                int edge = (a << 24) | 0x00080C14;
                int band = Math.max(16, w / 8);
                r.hGradient(0, 0, band, h, edge, 0x00000000);
                r.hGradient(w - band, 0, band, h, 0x00000000, edge);
            }
        }

        /* Overlay Editor (custom subtle screen atmosphere tint) */
        if (mix.isEnabled(MixLite.Module.OVERLAY_EDITOR) && mix.overlayTintAlpha() > 0.01f) {
            int a = Math.round(mix.overlayTintAlpha() * 90.0f);
            r.rect(0, 0, w, h, UiTheme.withAlpha(UiTheme.accent(), a));
        }
    }

    private static void drawCircle3D(double cx, double cy, double cz, float radius, int segs,
                                     float r, float g, float b, float a) {
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_LINE_LOOP, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < segs; i++) {
            double ang = (Math.PI * 2.0D * i) / segs;
            wr.pos(cx + Math.cos(ang) * radius, cy, cz + Math.sin(ang) * radius).color(r, g, b, a).endVertex();
        }
        tess.draw();
    }

    private static void addLine(WorldRenderer wr, double x1, double y1, double z1,
                                double x2, double y2, double z2, float r, float g, float b, float a) {
        wr.pos(x1, y1, z1).color(r, g, b, a).endVertex();
        wr.pos(x2, y2, z2).color(r, g, b, a).endVertex();
    }
}
