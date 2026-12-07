package mix.client.mixui.management.wardrobe;

import java.util.EnumMap;

import org.lwjgl.opengl.GL11;

import mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.Cosmetic;
import mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.Slot;
import mix.client.mixui.management.wardrobe.models.ModelTungTungSahur;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBlaze;
import net.minecraft.client.model.ModelCreeper;
import net.minecraft.client.model.ModelEnderman;
import net.minecraft.client.model.ModelIronGolem;
import net.minecraft.client.model.ModelSkeleton;
import net.minecraft.client.model.ModelSnowMan;
import net.minecraft.client.model.ModelWitch;
import net.minecraft.client.model.ModelWolf;
import net.minecraft.client.model.ModelZombie;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.EntityBlaze;
import net.minecraft.entity.monster.EntityCreeper;
import net.minecraft.entity.monster.EntityEnderman;
import net.minecraft.entity.monster.EntityIronGolem;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.monster.EntitySkeleton;
import net.minecraft.entity.monster.EntitySnowman;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

/**
 * Client-side Full-Body Player Morph renderer.
 * Replaces the local player's rendered model in-game (F5 / inventory / paperdoll) and
 * in Wardrobe 3D Previews with authentic animated Minecraft mob models & textures.
 * 100% visual client-side only — never alters hitboxes, physics, or server packets.
 */
public final class WardrobeMorphRenderer {

    private static final ResourceLocation TEX_SKELETON = new ResourceLocation("textures/entity/skeleton/skeleton.png");
    private static final ResourceLocation TEX_WITHER = new ResourceLocation("textures/entity/skeleton/wither_skeleton.png");
    private static final ResourceLocation TEX_ZOMBIE = new ResourceLocation("textures/entity/zombie/zombie.png");
    private static final ResourceLocation TEX_PIGMAN = new ResourceLocation("textures/entity/zombie_pigman.png");
    private static final ResourceLocation TEX_ENDERMAN = new ResourceLocation("textures/entity/enderman/enderman.png");
    private static final ResourceLocation TEX_CREEPER = new ResourceLocation("textures/entity/creeper/creeper.png");
    private static final ResourceLocation TEX_GOLEM = new ResourceLocation("textures/entity/iron_golem.png");
    private static final ResourceLocation TEX_BLAZE = new ResourceLocation("textures/entity/blaze.png");
    private static final ResourceLocation TEX_SNOWMAN = new ResourceLocation("textures/entity/snowman.png");
    private static final ResourceLocation TEX_WITCH = new ResourceLocation("textures/entity/witch.png");
    private static final ResourceLocation TEX_WOLF = new ResourceLocation("textures/entity/wolf/wolf.png");

    private static final EnumMap<Cosmetic, EntityLivingBase> ENTITY_CACHE = new EnumMap<Cosmetic, EntityLivingBase>(Cosmetic.class);
    private static World cachedWorld;
    private static boolean renderingMorph;

    // Preview models (safe to render even when mc.theWorld == null)
    private static ModelSkeleton modelSkeleton;
    private static ModelZombie modelZombie;
    private static ModelEnderman modelEnderman;
    private static ModelCreeper modelCreeper;
    private static ModelIronGolem modelGolem;
    private static ModelBlaze modelBlaze;
    private static ModelSnowMan modelSnowman;
    private static ModelWitch modelWitch;
    private static ModelWolf modelWolf;
    private static ModelTungTungSahur modelTungTung;

    private WardrobeMorphRenderer() {
    }

    public static Cosmetic getEquippedMorph() {
        return WardrobeCosmeticManager.getInstance().getEquipped(Slot.MORPH);
    }

    /**
     * Renders the equipped Mob Morph in place of the local player in-game.
     *
     * @return true if a morph was rendered and the vanilla RenderPlayer pass should be cancelled.
     */
    public static boolean renderPlayerMorph(AbstractClientPlayer player, double x, double y, double z,
                                            float entityYaw, float partialTicks) {
        if (renderingMorph || player == null || player.isInvisible() || player.isSpectator()) {
            return false;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null || mc.theWorld == null) {
            return false;
        }
        if (player.getEntityId() != mc.thePlayer.getEntityId()) {
            return false;
        }
        Cosmetic morph = getEquippedMorph();
        if (morph == null) {
            return false;
        }

        if (morph == Cosmetic.MORPH_TUNG_TUNG_SAHUR) {
            renderTungTungInWorld(player, x, y, z, partialTicks);
            return true;
        }

        EntityLivingBase dummy = getOrCreateDummy(morph, mc.theWorld);
        if (dummy == null) {
            return false;
        }

        syncFromPlayer(dummy, player, morph);
        renderingMorph = true;
        try {
            mc.getRenderManager().doRenderEntity(dummy, x, y, z, entityYaw, partialTicks, false);
            return true;
        } catch (Throwable ignored) {
            return false;
        } finally {
            renderingMorph = false;
        }
    }

    private static EntityLivingBase getOrCreateDummy(Cosmetic morph, World world) {
        if (cachedWorld != world) {
            ENTITY_CACHE.clear();
            cachedWorld = world;
        }
        EntityLivingBase existing = ENTITY_CACHE.get(morph);
        if (existing != null) {
            return existing;
        }
        EntityLivingBase created = null;
        switch (morph) {
            case MORPH_SKELETON: {
                EntitySkeleton sk = new EntitySkeleton(world);
                sk.setSkeletonType(0);
                created = sk;
                break;
            }
            case MORPH_WITHER_SKELETON: {
                EntitySkeleton sk = new EntitySkeleton(world);
                sk.setSkeletonType(1);
                created = sk;
                break;
            }
            case MORPH_ZOMBIE:
                created = new EntityZombie(world);
                break;
            case MORPH_PIGMAN:
                created = new EntityPigZombie(world);
                break;
            case MORPH_ENDERMAN:
                created = new EntityEnderman(world);
                break;
            case MORPH_CREEPER:
                created = new EntityCreeper(world);
                break;
            case MORPH_IRON_GOLEM:
                created = new EntityIronGolem(world);
                break;
            case MORPH_BLAZE:
                created = new EntityBlaze(world);
                break;
            case MORPH_SNOW_GOLEM:
                created = new EntitySnowman(world);
                break;
            case MORPH_WITCH:
                created = new EntityWitch(world);
                break;
            case MORPH_WOLF:
                created = new EntityWolf(world);
                break;
            default:
                break;
        }
        if (created != null) {
            ENTITY_CACHE.put(morph, created);
        }
        return created;
    }

    private static void syncFromPlayer(EntityLivingBase mob, AbstractClientPlayer p, Cosmetic morph) {
        mob.posX = p.posX;
        mob.posY = p.posY;
        mob.posZ = p.posZ;
        mob.prevPosX = p.prevPosX;
        mob.prevPosY = p.prevPosY;
        mob.prevPosZ = p.prevPosZ;
        mob.lastTickPosX = p.lastTickPosX;
        mob.lastTickPosY = p.lastTickPosY;
        mob.lastTickPosZ = p.lastTickPosZ;

        mob.rotationYaw = p.rotationYaw;
        mob.prevRotationYaw = p.prevRotationYaw;
        mob.rotationPitch = p.rotationPitch;
        mob.prevRotationPitch = p.prevRotationPitch;
        mob.renderYawOffset = p.renderYawOffset;
        mob.prevRenderYawOffset = p.prevRenderYawOffset;
        mob.rotationYawHead = p.rotationYawHead;
        mob.prevRotationYawHead = p.prevRotationYawHead;

        mob.limbSwing = p.limbSwing;
        mob.limbSwingAmount = p.limbSwingAmount;
        mob.prevLimbSwingAmount = p.prevLimbSwingAmount;
        mob.swingProgress = p.swingProgress;
        mob.prevSwingProgress = p.prevSwingProgress;
        mob.isSwingInProgress = p.isSwingInProgress;
        mob.ticksExisted = p.ticksExisted;
        mob.hurtTime = p.hurtTime;
        mob.deathTime = p.deathTime;
        mob.onGround = p.onGround;
        mob.setSneaking(p.isSneaking());
        mob.setSprinting(p.isSprinting());

        // Mirror player's held weapon/tool on humanoid morphs
        if (morph == Cosmetic.MORPH_SKELETON
                || morph == Cosmetic.MORPH_WITHER_SKELETON
                || morph == Cosmetic.MORPH_ZOMBIE
                || morph == Cosmetic.MORPH_PIGMAN) {
            mob.setCurrentItemOrArmor(0, p.getHeldItem());
        }
    }

    /**
     * Renders the 3D Mob Morph model directly in +Y UP camera space for both the Wardrobe
     * 3D Skin Preview stage (feet at y = 0) and 256x256 3D Card Thumbnails (centered at y = 0).
     */
    public static void renderMorphModel(Cosmetic morph, float timeSec, boolean walking, boolean forCard) {
        if (morph == null || morph.getSlot() != Slot.MORPH) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) {
            return;
        }

        ensureModels();

        ModelBase model;
        ResourceLocation tex;
        float stageScale = 0.9375F;
        float cardScale = 0.72F;
        float cardYOffset = -0.10F;

        switch (morph) {
            case MORPH_SKELETON:
                model = modelSkeleton;
                tex = TEX_SKELETON;
                break;
            case MORPH_WITHER_SKELETON:
                model = modelSkeleton;
                tex = TEX_WITHER;
                stageScale = 1.05F;
                cardScale = 0.68F;
                break;
            case MORPH_ZOMBIE:
                model = modelZombie;
                tex = TEX_ZOMBIE;
                break;
            case MORPH_PIGMAN:
                model = modelZombie;
                tex = TEX_PIGMAN;
                break;
            case MORPH_ENDERMAN:
                model = modelEnderman;
                tex = TEX_ENDERMAN;
                stageScale = 0.72F;
                cardScale = 0.50F;
                cardYOffset = 0.05F;
                break;
            case MORPH_CREEPER:
                model = modelCreeper;
                tex = TEX_CREEPER;
                cardScale = 0.80F;
                break;
            case MORPH_IRON_GOLEM:
                model = modelGolem;
                tex = TEX_GOLEM;
                stageScale = 0.68F;
                cardScale = 0.52F;
                cardYOffset = 0.05F;
                break;
            case MORPH_BLAZE:
                model = modelBlaze;
                tex = TEX_BLAZE;
                cardScale = 0.78F;
                break;
            case MORPH_SNOW_GOLEM:
                model = modelSnowman;
                tex = TEX_SNOWMAN;
                cardScale = 0.74F;
                break;
            case MORPH_WITCH:
                model = modelWitch;
                tex = TEX_WITCH;
                stageScale = 0.88F;
                cardScale = 0.64F;
                break;
            case MORPH_WOLF:
                model = modelWolf;
                tex = TEX_WOLF;
                stageScale = 1.15F;
                cardScale = 1.10F;
                cardYOffset = -0.35F;
                break;
            case MORPH_TUNG_TUNG_SAHUR:
                model = modelTungTung;
                tex = ModelTungTungSahur.TEXTURE;
                stageScale = 0.96F;
                cardScale = 0.72F;
                cardYOffset = -0.05F;
                break;
            default:
                return;
        }

        float limbSwing = walking ? timeSec * 6.2F : 0.0F;
        float limbAmt = walking ? 0.62F : 0.0F;
        float ageTicks = timeSec * 20.0F;

        GlStateManager.pushMatrix();
        GlStateManager.enableDepth();
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GlStateManager.depthMask(true);
        GL11.glDepthMask(true);
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GlStateManager.disableLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GlStateManager.disableFog();
        GL11.glDisable(GL11.GL_FOG);
        GlStateManager.enableTexture2D();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.disableCull();
        GL11.glDisable(GL11.GL_CULL_FACE);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        float scale = forCard ? cardScale : stageScale;
        if (forCard) {
            GlStateManager.translate(0.0F, cardYOffset + (1.5F * scale * 0.45F), 0.0F);
        } else {
            // Stand on the Wardrobe stage platform (y = 0); ModelBase feet are at y = +24 * 0.0625 = +1.5
            GlStateManager.translate(0.0F, 1.5F * scale, 0.0F);
        }
        GlStateManager.scale(scale, scale, scale);
        // Convert +Y UP stage space to ModelBase +Y DOWN space (facing +Z toward viewer)
        GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);

        mc.getTextureManager().bindTexture(tex);
        try {
            if (morph == Cosmetic.MORPH_WOLF) {
                prepareWolfPose(limbSwing, limbAmt);
            }
            model.render(null, limbSwing, limbAmt, ageTicks, 0.0F, 0.0F, 0.0625F);
        } catch (Throwable ignored) {
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableCull();
        GL11.glEnable(GL11.GL_CULL_FACE);
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    private static void ensureModels() {
        if (modelSkeleton != null) {
            return;
        }
        modelSkeleton = new ModelSkeleton();
        modelZombie = new ModelZombie();
        modelEnderman = new ModelEnderman(0.0F);
        modelCreeper = new ModelCreeper();
        modelGolem = new ModelIronGolem();
        modelBlaze = new ModelBlaze();
        modelSnowman = new ModelSnowMan();
        modelWitch = new ModelWitch(0.0F);
        modelWolf = new ModelWolf();
        modelTungTung = new ModelTungTungSahur();
    }

    private static void renderTungTungInWorld(AbstractClientPlayer player, double x, double y, double z, float partialTicks) {
        ensureModels();
        float bodyYaw = lerpAngle(player.prevRenderYawOffset, player.renderYawOffset, partialTicks);
        float headYaw = lerpAngle(player.prevRotationYawHead, player.rotationYawHead, partialTicks);
        float netHeadYaw = headYaw - bodyYaw;
        float headPitch = player.prevRotationPitch + (player.rotationPitch - player.prevRotationPitch) * partialTicks;
        float limbAmt = Math.min(1.0F, player.prevLimbSwingAmount + (player.limbSwingAmount - player.prevLimbSwingAmount) * partialTicks);
        float limbSwing = player.limbSwing - player.limbSwingAmount * (1.0F - partialTicks);
        float swingProg = player.getSwingProgress(partialTicks);

        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) y, (float) z);
        GlStateManager.rotate(180.0F - bodyYaw, 0.0F, 1.0F, 0.0F);
        GlStateManager.scale(-0.9375F, -0.9375F, 0.9375F);
        GlStateManager.translate(0.0F, -1.5078125F + (player.isSneaking() ? 0.125F : 0.0F), 0.0F);
        GlStateManager.enableRescaleNormal();
        GlStateManager.disableCull();
        modelTungTung.renderTextured(limbSwing, limbAmt, player.ticksExisted + partialTicks, netHeadYaw, headPitch, swingProg);
        GlStateManager.enableCull();
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
    }

    private static float lerpAngle(float prev, float curr, float partialTicks) {
        float diff = curr - prev;
        while (diff < -180.0F) {
            diff += 360.0F;
        }
        while (diff >= 180.0F) {
            diff -= 360.0F;
        }
        return prev + partialTicks * diff;
    }

    private static void prepareWolfPose(float limbSwing, float limbAmt) {
        modelWolf.wolfBody.setRotationPoint(0.0F, 14.0F, 2.0F);
        modelWolf.wolfBody.rotateAngleX = (float) (Math.PI / 2.0D);
        modelWolf.wolfLeg1.setRotationPoint(-2.5F, 16.0F, 7.0F);
        modelWolf.wolfLeg2.setRotationPoint(0.5F, 16.0F, 7.0F);
        modelWolf.wolfLeg3.setRotationPoint(-2.5F, 16.0F, -4.0F);
        modelWolf.wolfLeg4.setRotationPoint(0.5F, 16.0F, -4.0F);
        float swing = (float) Math.cos(limbSwing * 0.6662F) * 1.4F * limbAmt;
        modelWolf.wolfLeg1.rotateAngleX = swing;
        modelWolf.wolfLeg2.rotateAngleX = -swing;
        modelWolf.wolfLeg3.rotateAngleX = -swing;
        modelWolf.wolfLeg4.rotateAngleX = swing;
    }
}
