package mix.client.mixui.management.mods.impl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;
import org.lwjgl.opengl.GLContext;

import mix.client.mixui.injection.interfaces.IMixinRenderManager;
import mix.client.mixui.management.event.EventTarget;
import mix.client.mixui.management.event.impl.EventRenderTick;
import mix.client.mixui.management.event.impl.EventRendererLivingEntity;
import mix.client.mixui.management.event.impl.EventTick;
import mix.client.mixui.management.language.TranslateText;
import mix.client.mixui.management.mods.Mod;
import mix.client.mixui.management.mods.ModCategory;
import mix.client.mixui.management.mods.settings.impl.BooleanSetting;
import mix.client.mixui.management.mods.settings.impl.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.scoreboard.Team;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBeacon;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.BlockPos;

public class EntityCullingMod extends Mod {

    public static boolean shouldPerformCulling = false;
    private static EntityCullingMod instance;

    private final RenderManager renderManager = mc.getRenderManager();
    private final ConcurrentHashMap<UUID, OcclusionQuery> queries = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, TileOcclusionQuery> tileQueries = new ConcurrentHashMap<>();
    private final boolean SUPPORT_NEW_GL = GLContext.getCapabilities().OpenGL33;
    private int destroyTimer;

    private NumberSetting delaySetting = new NumberSetting(TranslateText.DELAY, this, 2, 1, 3, true);
    private NumberSetting distanceSetting = new NumberSetting(TranslateText.DISTANCE, this, 45, 10, 150, true);
    private BooleanSetting blockEntityCullingSetting = new BooleanSetting(TranslateText.BLOCK_ENTITY_CULLING, this, true);
    private BooleanSetting cullArmorStandsSetting = new BooleanSetting(TranslateText.CULL_ARMOR_STANDS, this, false);

    public EntityCullingMod() {
        super(TranslateText.ENTITY_CULLING, TranslateText.ENTITY_CULLING_DESCRIPTIONN, ModCategory.OTHER);
        instance = this;
    }

    public static EntityCullingMod getInstance() {
        return instance;
    }

    @EventTarget
    public void onRendererLivingEntity(EventRendererLivingEntity event) {
        if (!shouldPerformCulling || mc.thePlayer == null) {
            return;
        }

        EntityLivingBase entity = (EntityLivingBase) event.getEntity();
        boolean armorstand = entity instanceof EntityArmorStand;

        if (entity == mc.thePlayer || entity.worldObj != mc.thePlayer.worldObj
                || (armorstand && ((EntityArmorStand) entity).hasMarker())
                || entity.isInvisibleToPlayer(mc.thePlayer)) {
            return;
        }

        if (armorstand && !cullArmorStandsSetting.isToggled()) {
            return;
        }

        final float entityDistance = entity.getDistanceToEntity(mc.thePlayer);
        if (entityDistance > distanceSetting.getValueFloat()) {
            event.setCancelled(true);
            return;
        }

        if (checkEntity(entity)) {
            event.setCancelled(true);
            if (!canRenderName(entity)) {
                return;
            }

            double x = event.getX();
            double y = event.getY();
            double z = event.getZ();
            RendererLivingEntity<EntityLivingBase> renderer = (RendererLivingEntity<EntityLivingBase>) event.getRenderer();
            renderer.renderName(entity, x, y, z);
        }
    }

    /**
     * Culls occluded or distant Block Entities (chests, signs, skulls, banners, etc.)
     * using hardware occlusion queries while preserving Beacon beams.
     */
    public boolean shouldCullTileEntity(TileEntity tile) {
        if (!this.isToggled() || !shouldPerformCulling || !blockEntityCullingSetting.isToggled()) {
            return false;
        }
        if (tile == null || tile instanceof TileEntityBeacon || mc.thePlayer == null) {
            return false;
        }
        BlockPos pos = tile.getPos();
        if (pos == null) {
            return false;
        }
        double dx = (pos.getX() + 0.5D) - mc.thePlayer.posX;
        double dy = (pos.getY() + 0.5D) - mc.thePlayer.posY;
        double dz = (pos.getZ() + 0.5D) - mc.thePlayer.posZ;
        double distSq = dx * dx + dy * dy + dz * dz;
        double maxDist = distanceSetting.getValueFloat();
        if (distSq > maxDist * maxDist) {
            return true;
        }
        // Never occlusion-cull blocks right next to the player
        if (distSq < 25.0D) {
            return false;
        }
        long key = pos.toLong();
        TileOcclusionQuery query = tileQueries.computeIfAbsent(key, TileOcclusionQuery::new);
        if (query.refresh) {
            query.nextQuery = getQuery();
            query.refresh = false;
            if (query.nextQuery != 0) {
                int mode = SUPPORT_NEW_GL ? GL33.GL_ANY_SAMPLES_PASSED : GL15.GL_SAMPLES_PASSED;
                GL15.glBeginQuery(mode, query.nextQuery);
                double rx = ((IMixinRenderManager) renderManager).getRenderPosX();
                double ry = ((IMixinRenderManager) renderManager).getRenderPosY();
                double rz = ((IMixinRenderManager) renderManager).getRenderPosZ();
                drawSelectionBoundingBox(new AxisAlignedBB(
                        pos.getX() - 0.15D - rx, pos.getY() - 0.15D - ry, pos.getZ() - 0.15D - rz,
                        pos.getX() + 1.15D - rx, pos.getY() + 1.15D - ry, pos.getZ() + 1.15D - rz));
                GL15.glEndQuery(mode);
            }
        }
        return query.occluded;
    }

    @EventTarget
    public void onRenderTick(EventRenderTick event) {
        check();
    }

    @EventTarget
    public void onTick(EventTick event) {
        if (this.destroyTimer++ < 120) {
            return;
        }

        this.destroyTimer = 0;
        WorldClient theWorld = mc.theWorld;
        if (theWorld == null) {
            clearAllQueries();
            return;
        }

        List<UUID> remove = new ArrayList<>();
        Set<UUID> loaded = new HashSet<>();
        for (Entity entity : theWorld.loadedEntityList) {
            loaded.add(entity.getUniqueID());
        }

        for (OcclusionQuery value : queries.values()) {
            if (loaded.contains(value.uuid)) {
                continue;
            }
            remove.add(value.uuid);
            if (value.nextQuery != 0) {
                GL15.glDeleteQueries(value.nextQuery);
            }
        }
        for (UUID uuid : remove) {
            queries.remove(uuid);
        }

        // Cleanup stale tile entity queries
        if (!tileQueries.isEmpty()) {
            long now = TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
            List<Long> staleTiles = new ArrayList<>();
            for (TileOcclusionQuery q : tileQueries.values()) {
                if (now - q.executionTime > 10000L) {
                    staleTiles.add(q.posKey);
                    if (q.nextQuery != 0) {
                        GL15.glDeleteQueries(q.nextQuery);
                    }
                }
            }
            for (Long key : staleTiles) {
                tileQueries.remove(key);
            }
        }
    }

    private void clearAllQueries() {
        for (OcclusionQuery q : queries.values()) {
            if (q.nextQuery != 0) {
                GL15.glDeleteQueries(q.nextQuery);
            }
        }
        queries.clear();
        for (TileOcclusionQuery q : tileQueries.values()) {
            if (q.nextQuery != 0) {
                GL15.glDeleteQueries(q.nextQuery);
            }
        }
        tileQueries.clear();
    }

    public boolean canRenderName(EntityLivingBase entity) {
        final EntityPlayerSP player = mc.thePlayer;
        if (entity instanceof EntityPlayer && entity != player) {
            final Team otherEntityTeam = entity.getTeam();
            final Team playerTeam = player.getTeam();

            if (otherEntityTeam != null) {
                final Team.EnumVisible teamVisibilityRule = otherEntityTeam.getNameTagVisibility();

                switch (teamVisibilityRule) {
                    case NEVER:
                        return false;
                    case HIDE_FOR_OTHER_TEAMS:
                        return playerTeam == null || otherEntityTeam.isSameTeam(playerTeam);
                    case HIDE_FOR_OWN_TEAM:
                        return playerTeam == null || !otherEntityTeam.isSameTeam(playerTeam);
                    case ALWAYS:
                    default:
                        return true;
                }
            }
        }

        return Minecraft.isGuiEnabled() && entity != mc.getRenderManager().livingPlayer
                && ((entity instanceof EntityArmorStand) || !entity.isInvisibleToPlayer(player))
                && entity.riddenByEntity == null;
    }

    public boolean renderItem(Entity stack) {
        return shouldPerformCulling && mc.thePlayer != null
                && stack.worldObj == mc.thePlayer.worldObj && checkEntity(stack);
    }

    private void check() {
        long delay;
        switch (delaySetting.getValueInt() - 1) {
            case 0:
                delay = 10L;
                break;
            case 1:
                delay = 25L;
                break;
            case 2:
                delay = 50L;
                break;
            default:
                delay = 25L;
                break;
        }
        long nowMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
        for (OcclusionQuery query : queries.values()) {
            if (query.nextQuery != 0) {
                int avail = GL15.glGetQueryObjecti(query.nextQuery, GL15.GL_QUERY_RESULT_AVAILABLE);
                if (avail != 0) {
                    query.occluded = GL15.glGetQueryObjecti(query.nextQuery, GL15.GL_QUERY_RESULT) == 0;
                    GL15.glDeleteQueries(query.nextQuery);
                    query.nextQuery = 0;
                }
            }
            if (query.nextQuery == 0 && nowMs - query.executionTime > delay) {
                query.executionTime = nowMs;
                query.refresh = true;
            }
        }
        for (TileOcclusionQuery query : tileQueries.values()) {
            if (query.nextQuery != 0) {
                int avail = GL15.glGetQueryObjecti(query.nextQuery, GL15.GL_QUERY_RESULT_AVAILABLE);
                if (avail != 0) {
                    query.occluded = GL15.glGetQueryObjecti(query.nextQuery, GL15.GL_QUERY_RESULT) == 0;
                    GL15.glDeleteQueries(query.nextQuery);
                    query.nextQuery = 0;
                }
            }
            if (query.nextQuery == 0 && nowMs - query.executionTime > delay * 2L) {
                query.executionTime = nowMs;
                query.refresh = true;
            }
        }
    }

    private boolean checkEntity(Entity entity) {
        OcclusionQuery query = queries.computeIfAbsent(entity.getUniqueID(), OcclusionQuery::new);

        if (query.refresh) {
            query.nextQuery = getQuery();
            query.refresh = false;
            if (query.nextQuery != 0) {
                int mode = SUPPORT_NEW_GL ? GL33.GL_ANY_SAMPLES_PASSED : GL15.GL_SAMPLES_PASSED;
                GL15.glBeginQuery(mode, query.nextQuery);
                drawSelectionBoundingBox(entity.getEntityBoundingBox()
                        .expand(.2, .2, .2)
                        .offset(-((IMixinRenderManager) renderManager).getRenderPosX(),
                                -((IMixinRenderManager) renderManager).getRenderPosY(),
                                -((IMixinRenderManager) renderManager).getRenderPosZ()));
                GL15.glEndQuery(mode);
            }
        }

        return query.occluded;
    }

    public static void drawSelectionBoundingBox(AxisAlignedBB b) {
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.depthMask(false);
        GlStateManager.colorMask(false, false, false, false);
        final Tessellator tessellator = Tessellator.getInstance();
        final WorldRenderer worldrenderer = tessellator.getWorldRenderer();
        worldrenderer.begin(GL11.GL_QUAD_STRIP, DefaultVertexFormats.POSITION);
        worldrenderer.pos(b.maxX, b.maxY, b.maxZ).endVertex();
        worldrenderer.pos(b.maxX, b.maxY, b.minZ).endVertex();
        worldrenderer.pos(b.minX, b.maxY, b.maxZ).endVertex();
        worldrenderer.pos(b.minX, b.maxY, b.minZ).endVertex();
        worldrenderer.pos(b.minX, b.minY, b.maxZ).endVertex();
        worldrenderer.pos(b.minX, b.minY, b.minZ).endVertex();
        worldrenderer.pos(b.minX, b.maxY, b.minZ).endVertex();
        worldrenderer.pos(b.minX, b.minY, b.minZ).endVertex();
        worldrenderer.pos(b.maxX, b.maxY, b.minZ).endVertex();
        worldrenderer.pos(b.maxX, b.minY, b.minZ).endVertex();
        worldrenderer.pos(b.maxX, b.maxY, b.maxZ).endVertex();
        worldrenderer.pos(b.maxX, b.minY, b.maxZ).endVertex();
        worldrenderer.pos(b.minX, b.maxY, b.maxZ).endVertex();
        worldrenderer.pos(b.minX, b.minY, b.maxZ).endVertex();
        worldrenderer.pos(b.minX, b.minY, b.maxZ).endVertex();
        worldrenderer.pos(b.maxX, b.minY, b.maxZ).endVertex();
        worldrenderer.pos(b.minX, b.minY, b.minZ).endVertex();
        worldrenderer.pos(b.maxX, b.minY, b.minZ).endVertex();
        tessellator.draw();
        GlStateManager.depthMask(true);
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.enableCull();
        GlStateManager.enableAlpha();
    }

    private static int getQuery() {
        try {
            return GL15.glGenQueries();
        } catch (Throwable throwable) {
            return 0;
        }
    }

    private static class OcclusionQuery {
        public final UUID uuid;
        public int nextQuery;
        public boolean refresh = true;
        public boolean occluded;
        public long executionTime = 0;

        private OcclusionQuery(UUID uuid) {
            this.uuid = uuid;
        }
    }

    private static class TileOcclusionQuery {
        public final long posKey;
        public int nextQuery;
        public boolean refresh = true;
        public boolean occluded;
        public long executionTime = 0;

        private TileOcclusionQuery(long posKey) {
            this.posKey = posKey;
        }
    }
}
