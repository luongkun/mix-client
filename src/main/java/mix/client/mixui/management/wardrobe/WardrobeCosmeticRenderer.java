package mix.client.mixui.management.wardrobe;

import java.awt.image.BufferedImage;

import org.lwjgl.opengl.GL11;

import mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.Cosmetic;
import mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.CustomWeapon;
import mix.client.mixui.management.wardrobe.WardrobeCosmeticManager.Slot;
import mix.client.mixui.management.wardrobe.models.BlockbenchJsonModel;
import mix.client.mixui.management.wardrobe.models.CanelexDragonWingsModel;
import mix.client.mixui.management.wardrobe.models.HyperiumCosmeticModels;
import mix.client.mixui.management.wardrobe.models.MiniGolemPetModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;

/**
 * Renders equipped Wardrobe 3D cosmetics using real UV-textured open-source models:
 * - Canelex/DragonWingsMod articulated 3D wings (wings.png)
 * - SimpleHats Blockbench JSON 3D hats, face gear, halos, bandanas, head pets
 * - HyperiumClient Fez, Lego Hat & Hamster Shoulder Buddy
 * - OpenCosmetics Mini Golem Shoulder Pet
 * - Multi-voxel Back gear (Katanas, Jetpack, Backpacks, Scythe)
 */
public final class WardrobeCosmeticRenderer {

    private static final float UNIT = 0.0625F;
    private static final CanelexDragonWingsModel DRAGON_WINGS = new CanelexDragonWingsModel();
    private static final MiniGolemPetModel MINI_GOLEM = new MiniGolemPetModel();

    private static ResourceLocation pixelTexture;

    private WardrobeCosmeticRenderer() {
    }

    private static ResourceLocation getPixelTexture() {
        if (pixelTexture != null) {
            return pixelTexture;
        }
        try {
            BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int hash = ((x * 73856093) ^ (y * 19349663)) & 0xFF;
                    float grain = ((hash / 255.0F) - 0.5F) * 0.11F;
                    float shade = 0.94F + grain;
                    if (y == 0 || x == 0) {
                        shade += 0.09F;
                    } else if (y == 15 || x == 15) {
                        shade -= 0.12F;
                    } else if (y == 1 || x == 1) {
                        shade += 0.03F;
                    }
                    int v = Math.max(165, Math.min(255, Math.round(shade * 255.0F)));
                    img.setRGB(x, y, (0xFF << 24) | (v << 16) | (v << 8) | v);
                }
            }
            DynamicTexture dyn = new DynamicTexture(img);
            pixelTexture = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("mix_wardrobe_px", dyn);
        } catch (Throwable ignored) {
            pixelTexture = null;
        }
        return pixelTexture;
    }

    public static void renderHeadCosmetics(float timeSec) {
        WardrobeCosmeticManager mgr = WardrobeCosmeticManager.getInstance();
        Cosmetic hat = mgr.getEquipped(Slot.HAT);
        Cosmetic face = mgr.getEquipped(Slot.FACE);
        Cosmetic halo = mgr.getEquipped(Slot.HALO);
        Cosmetic bandana = mgr.getEquipped(Slot.BANDANA);
        Cosmetic pet = mgr.getEquipped(Slot.PET);

        if (hat != null) {
            renderHeadItem(hat, -0.06F);
        }
        if (face != null) {
            renderHeadItem(face, 0.0F);
        }
        if (halo != null) {
            float bob = (float) Math.sin(timeSec * 3.0F) * 0.035F;
            renderHeadItem(halo, bob);
        }
        if (bandana != null) {
            renderHeadItem(bandana, 0.0F);
        }
        if (pet != null && pet.getJsonModel() != null) {
            float bob = (float) Math.sin(timeSec * 3.4F) * 0.02F;
            renderHeadItem(pet, -0.05F + bob);
        }
    }

    private static void renderHeadItem(Cosmetic cosmetic, float extraYOffset) {
        if (cosmetic == Cosmetic.FEZ_HAT) {
            HyperiumCosmeticModels.renderFez();
            return;
        }
        if (cosmetic == Cosmetic.LEGO_HAT) {
            HyperiumCosmeticModels.renderLego();
            return;
        }
        String json = cosmetic.getJsonModel();
        if (json == null) {
            return;
        }
        BlockbenchJsonModel model = BlockbenchJsonModel.get(json);
        if (model == null) {
            return;
        }
        // Always pass primaryColor: BlockbenchJsonModel only applies it to faces with tintindex >= 0
        // (dyeable hats/bandanas) or when tintAll is true (colored halo variants), leaving non-dyeable textures untouched.
        model.renderOnHead(cosmetic.getPrimaryColor(), cosmetic.isTintAll(), extraYOffset);
    }

    public static void renderBodyCosmetics(float timeSec, boolean sprinting) {
        WardrobeCosmeticManager mgr = WardrobeCosmeticManager.getInstance();
        Cosmetic wings = mgr.getEquipped(Slot.WINGS);
        Cosmetic pet = mgr.getEquipped(Slot.PET);
        Cosmetic back = mgr.getEquipped(Slot.BACK);

        if (wings != null) {
            if (wings.getJsonModel() != null && wings.getJsonModel().startsWith("tex:")) {
                renderTexturedFlappingWings(wings.getJsonModel().substring(4), timeSec, sprinting, false);
            } else if (wings.getJsonModel() != null) {
                renderJsonWings(wings, timeSec, sprinting);
            } else {
                DRAGON_WINGS.render(timeSec, sprinting, wings.getPrimaryColor(), 0.88F);
            }
        }
        if (pet == Cosmetic.MINI_GOLEM) {
            MINI_GOLEM.render(timeSec);
        } else if (pet == Cosmetic.HAMSTER_PET) {
            HyperiumCosmeticModels.renderHamster(timeSec);
        }
        if (back != null) {
            if (back == Cosmetic.TECHNO_CAPE) {
                renderTechnoCape(timeSec, sprinting);
            } else {
                beginVoxelState();
                try {
                    renderBack(back, timeSec, sprinting);
                } finally {
                    endVoxelState();
                }
            }
        }
    }

    public static void renderOnMannequin(float timeSec, boolean walking) {
        WardrobeCosmeticManager mgr = WardrobeCosmeticManager.getInstance();
        if (mgr.getEquippedCount() == 0) {
            return;
        }
        GlStateManager.pushMatrix();
        // Ensure real OpenGL depth test + depth write are active and lighting is off
        // (RenderState.end() may leave raw GL state out of sync with GlStateManager cache)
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
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        // Match RenderPlayer.preRenderCallback 0.9375F scale so hats & cosmetics sit flush on BodyProxy mannequin
        GlStateManager.translate(0.0F, 1.40625F, 0.0F);
        GlStateManager.scale(0.9375F, 0.9375F, 0.9375F);
        GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
        renderHeadCosmetics(timeSec);
        renderBodyCosmetics(timeSec, walking);
        GlStateManager.popMatrix();
    }

    private static void renderTexturedFlappingWings(String texName, float timeSec, boolean sprinting, boolean forCard) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) {
            return;
        }
        ResourceLocation loc = new ResourceLocation("mixclient/cosmetics/wardrobe/textures/" + texName + ".png");
        float flap = forCard ? 12.0F : ((float) Math.sin(timeSec * (sprinting ? 8.5F : 3.4F)) * (sprinting ? 18.0F : 9.0F));

        GlStateManager.pushMatrix();
        GlStateManager.enableTexture2D();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.08F);
        GlStateManager.disableCull();
        GL11.glDisable(GL11.GL_CULL_FACE);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(loc);

        if (!forCard) {
            // Attach to back of torso in bipedBody space (+Y down, +Z back)
            GlStateManager.translate(0.0F, 0.24F, 0.145F);
        } else {
            GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.translate(0.0F, -0.08F, 0.0F);
            GlStateManager.scale(0.88F, 0.88F, 0.88F);
        }

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        float w = 0.92F;
        float h = 0.92F;

        for (int side = -1; side <= 1; side += 2) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(side * 0.06F, 0.0F, 0.0F);
            // Sweep outward wings backward toward +Z
            GlStateManager.rotate(-side * (26.0F + flap), 0.0F, 1.0F, 0.0F);
            wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            float x0 = 0.0F;
            float x1 = side * w;
            wr.pos(x0, -h * 0.45F, 0.0F).tex(0.0D, 0.0D).endVertex();
            wr.pos(x1, -h * 0.45F, 0.0F).tex(1.0D, 0.0D).endVertex();
            wr.pos(x1, h * 0.55F, 0.0F).tex(1.0D, 1.0D).endVertex();
            wr.pos(x0, h * 0.55F, 0.0F).tex(0.0D, 1.0D).endVertex();
            tess.draw();
            GlStateManager.popMatrix();
        }

        GlStateManager.enableCull();
        GL11.glEnable(GL11.GL_CULL_FACE);
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    private static void renderJsonWings(Cosmetic wings, float timeSec, boolean sprinting) {
        BlockbenchJsonModel m = BlockbenchJsonModel.get(wings.getJsonModel());
        if (m == null) {
            return;
        }
        boolean isButterfly = wings.getJsonModel().startsWith("butterfly_wings_");
        float sway = (float) Math.sin(timeSec * (sprinting ? 7.0F : 3.0F)) * (sprinting ? 6.0F : 3.0F);
        GlStateManager.pushMatrix();
        if (isButterfly) {
            // Butterfly wings inner root sits at Z~10.4 (+0.15); 0.02 + 0.15*0.68 = 0.122 (flush with torso back 0.125)
            GlStateManager.translate(0.0F, 0.36F, 0.02F);
            GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(-sway, 1.0F, 0.0F, 0.0F);
            GlStateManager.scale(0.68F, 0.68F, 0.68F);
        } else {
            GlStateManager.translate(0.0F, 0.34F, 0.20F);
            GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.rotate(sway, 1.0F, 0.0F, 0.0F);
            GlStateManager.scale(0.86F, 0.86F, 0.86F);
        }
        m.renderRaw(-1, false);
        GlStateManager.popMatrix();
    }

    private static void renderTechnoCape(float timeSec, boolean sprinting) {
        BlockbenchJsonModel m = BlockbenchJsonModel.get("techno_cape");
        if (m == null) {
            return;
        }
        // Negative X rotation in (+Y UP, +Z BACK) sweeps the bottom of the cloak cleanly BACKWARD away from legs
        float wave = (sprinting ? 18.0F : 7.0F) + (float) Math.sin(timeSec * (sprinting ? 8.0F : 2.5F)) * 3.0F;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.02F, 0.03F);
        GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
        GlStateManager.rotate(-wave, 1.0F, 0.0F, 0.0F);
        GlStateManager.scale(1.10F, 1.10F, 1.10F);
        GlStateManager.translate(0.0F, -0.38F, 0.0F);
        m.renderRaw(-1, false);
        GlStateManager.popMatrix();
    }

    /**
     * Renders any custom 3D Blockbench Sword in-hand (first-person / third-person) or in 256x256 card preview.
     */
    public static void renderCustomWeapon(CustomWeapon weapon, boolean firstPerson, boolean forCard) {
        if (weapon == null) {
            return;
        }
        BlockbenchJsonModel m = BlockbenchJsonModel.get(weapon.getJsonModel());
        if (m == null) {
            return;
        }
        GlStateManager.pushMatrix();
        if (forCard) {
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
            GlStateManager.rotate(-35.0F, 0.0F, 0.0F, 1.0F);
            GlStateManager.rotate(24.0F + (weapon.getRotateY() == 0.0F ? 0.0F : 90.0F), 0.0F, 1.0F, 0.0F);
            float sc = weapon.getScale();
            GlStateManager.scale(sc, sc, sc);
            GlStateManager.translate(0.0F, weapon.getCardYOffset(), 0.0F);
            if (weapon.getRotateX() != 0.0F) {
                GlStateManager.rotate(weapon.getRotateX(), 1.0F, 0.0F, 0.0F);
            }
            m.renderRaw(-1, false);
        } else if (firstPerson) {
            // First-person held sword: upright & slightly angled forward, hilt in grip
            GlStateManager.translate(0.0F, 0.24F, 0.02F);
            if (weapon.getRotateY() != 0.0F) {
                GlStateManager.rotate(weapon.getRotateY(), 0.0F, 1.0F, 0.0F);
            }
            if (weapon.getRotateX() != 0.0F) {
                GlStateManager.rotate(weapon.getRotateX(), 1.0F, 0.0F, 0.0F);
            }
            float sc = weapon.getScale();
            GlStateManager.scale(sc, sc, sc);
            m.renderRaw(-1, false);
        } else {
            // Third-person (LayerHeldItem is in bipedRightArm +Y DOWN, -Z FORWARD space):
            // Flip upright then rotate +75 deg around X so blade points FORWARD & UPWARD out of the front of the hand
            GlStateManager.translate(0.0F, 0.08F, -0.06F);
            GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.rotate(75.0F, 1.0F, 0.0F, 0.0F);
            if (weapon.getRotateY() != 0.0F) {
                GlStateManager.rotate(weapon.getRotateY(), 0.0F, 1.0F, 0.0F);
            }
            float sc = weapon.getScale() * 0.92F;
            GlStateManager.scale(sc, sc, sc);
            GlStateManager.translate(0.0F, 0.36F, 0.0F);
            if (weapon.getRotateX() != 0.0F) {
                GlStateManager.rotate(weapon.getRotateX(), 1.0F, 0.0F, 0.0F);
            }
            m.renderRaw(-1, false);
        }
        GlStateManager.popMatrix();
    }

    /**
     * Renders the equipped custom 3D Sword cleanly inside a 16x16 Inventory / Hotbar slot.
     */
    public static void renderCustomWeaponGuiIcon(CustomWeapon weapon, int x, int y) {
        if (weapon == null) {
            return;
        }
        BlockbenchJsonModel m = BlockbenchJsonModel.get(weapon.getJsonModel());
        if (m == null) {
            return;
        }
        GlStateManager.pushMatrix();
        GlStateManager.enableDepth();
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GlStateManager.depthMask(true);
        GlStateManager.disableLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GlStateManager.disableFog();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

        GlStateManager.translate(x + 8.0F, y + 8.0F, 150.0F);
        // GUI ortho has +Y DOWN, so negate Y to stand upright, then tilt diagonally 45 deg like vanilla sword icons
        float sc = 11.5F * weapon.getScale();
        GlStateManager.scale(sc, -sc, sc);
        GlStateManager.rotate(-42.0F, 0.0F, 0.0F, 1.0F);
        GlStateManager.rotate(18.0F + (weapon.getRotateY() == 0.0F ? 0.0F : 90.0F), 0.0F, 1.0F, 0.0F);
        GlStateManager.translate(0.0F, weapon.getCardYOffset(), 0.0F);
        if (weapon.getRotateX() != 0.0F) {
            GlStateManager.rotate(weapon.getRotateX(), 1.0F, 0.0F, 0.0F);
        }
        m.renderRaw(-1, false);

        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }

    /**
     * Renders a single cosmetic centered at origin in +Y UP camera space for 3D card thumbnails.
     */
    public static void renderSinglePreview(Cosmetic cosmetic, float timeSec) {
        if (cosmetic == null) {
            return;
        }
        if (cosmetic.getSlot() == Slot.MORPH) {
            WardrobeMorphRenderer.renderMorphModel(cosmetic, timeSec, false, true);
            return;
        }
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
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        Slot slot = cosmetic.getSlot();
        if (slot == Slot.WINGS && cosmetic.getJsonModel() != null && cosmetic.getJsonModel().startsWith("tex:")) {
            renderTexturedFlappingWings(cosmetic.getJsonModel().substring(4), timeSec, false, true);
        } else if (slot == Slot.WINGS && cosmetic.getJsonModel() != null) {
            BlockbenchJsonModel m = BlockbenchJsonModel.get(cosmetic.getJsonModel());
            if (m != null) {
                boolean isButterfly = cosmetic.getJsonModel().startsWith("butterfly_wings_");
                float sc = isButterfly ? 0.52F : 0.60F;
                GlStateManager.scale(sc, sc, sc);
                GlStateManager.translate(0.0F, -0.08F, isButterfly ? -0.47F : 0.0F);
                m.renderRaw(-1, false);
            }
        } else if (cosmetic == Cosmetic.TECHNO_CAPE) {
            BlockbenchJsonModel m = BlockbenchJsonModel.get("techno_cape");
            if (m != null) {
                GlStateManager.scale(1.15F, 1.15F, 1.15F);
                GlStateManager.translate(0.0F, 0.05F, 0.0F);
                m.renderRaw(-1, false);
            }
        } else if (slot == Slot.WINGS) {
            GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.translate(0.0F, -0.35F, -0.20F);
            DRAGON_WINGS.render(timeSec, false, cosmetic.getPrimaryColor(), 0.78F);
        } else if (slot == Slot.BACK) {
            GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.scale(1.15F, 1.15F, 1.15F);
            GlStateManager.translate(0.0F, -0.36F, -0.22F);
            beginVoxelState();
            try {
                renderBack(cosmetic, timeSec, false);
            } finally {
                endVoxelState();
            }
        } else if (cosmetic == Cosmetic.MINI_GOLEM) {
            GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.scale(2.15F, 2.15F, 2.15F);
            GlStateManager.translate(0.36F, 0.16F, 0.0F);
            MINI_GOLEM.render(timeSec);
        } else if (cosmetic == Cosmetic.HAMSTER_PET) {
            GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.scale(2.15F, 2.15F, 2.15F);
            GlStateManager.translate(-0.36F, 0.12F, 0.0F);
            HyperiumCosmeticModels.renderHamster(timeSec);
        } else {
            // Head-mounted cosmetics (Hats, Face, Halos, Bandanas, Head Pets)
            float scale = (slot == Slot.FACE || slot == Slot.BANDANA) ? 1.42F
                    : (slot == Slot.HALO ? 1.25F : 1.18F);
            float yCenter = (slot == Slot.FACE || slot == Slot.BANDANA) ? 0.30F
                    : (slot == Slot.HALO ? 0.68F : 0.68F);
            GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.scale(scale, scale, scale);
            GlStateManager.translate(0.0F, yCenter, 0.0F);
            renderHeadItem(cosmetic, 0.0F);
        }

        GlStateManager.popMatrix();
    }


    // =========================================================================
    // BACK ACCESSORIES (Katanas, Jetpack, Backpacks, Reaper Scythe)
    // =========================================================================
    private static void renderBack(Cosmetic back, float timeSec, boolean sprinting) {
        int c1 = back.getPrimaryColor();
        int c2 = back.getSecondaryColor();
        int dark1 = shadeRgb(c1, 0.72F);

        switch (back) {
            case TWIN_KATANAS:
                drawBox(-3.6F, 1.6F, 2.05F, 7.2F, 1.1F, 0.5F, 0x27272A);
                drawKatanaOnBack(36.0F, c1, c2, 0xFACC15);
                drawKatanaOnBack(-36.0F, c1, c2, 0xFACC15);
                break;

            case SAMURAI_KATANA:
                drawKatanaOnBack(34.0F, c1, c2, 0xE2E8F0);
                break;

            case JETPACK:
                drawBox(-3.6F, 0.2F, -2.15F, 1.3F, 8.5F, 0.4F, 0x1E293B);
                drawBox(2.3F, 0.2F, -2.15F, 1.3F, 8.5F, 0.4F, 0x1E293B);
                drawBox(-3.6F, 1.2F, 2.0F, 7.2F, 7.8F, 1.4F, 0x334155);
                drawBox(-1.2F, 3.2F, 3.3F, 2.4F, 3.4F, 1.2F, 0x1E293B);
                drawGlowBox(-0.6F, 4.0F, 4.35F, 1.2F, 1.6F, 0.35F, c2, 0.9F);
                for (int s = -1; s <= 1; s += 2) {
                    float tx = s < 0 ? -4.4F : 1.4F;
                    drawBox(tx, 1.0F, 2.8F, 3.0F, 8.6F, 3.0F, c1);
                    drawBox(tx + 0.35F, 0.1F, 3.15F, 2.3F, 1.0F, 2.3F, dark1);
                    drawBox(tx - 0.15F, 3.6F, 2.65F, 3.3F, 1.0F, 3.3F, c2);
                    drawBox(tx + 0.25F, 9.6F, 3.05F, 2.5F, 1.1F, 2.5F, 0x1E293B);
                    float flameH = (sprinting ? 4.8F : 2.5F) + (float) Math.sin(timeSec * 24.0F + s) * 0.9F;
                    drawGlowBox(tx + 0.65F, 10.6F, 3.45F, 1.7F, flameH, 1.7F, c2, 0.72F);
                    drawGlowBox(tx + 1.0F, 10.6F, 3.8F, 1.0F, flameH * 0.65F, 1.0F, 0xFFFFFF, 0.92F);
                }
                break;

            case ADVENTURE_BACKPACK:
                drawBox(-3.5F, 0.2F, -2.15F, 1.2F, 9.0F, 0.35F, 0x78350F);
                drawBox(2.3F, 0.2F, -2.15F, 1.2F, 9.0F, 0.35F, 0x78350F);
                drawBox(-4.2F, 1.2F, 2.1F, 8.4F, 9.2F, 4.2F, c1);
                drawBox(-3.6F, 5.6F, 6.2F, 7.2F, 4.2F, 1.2F, dark1);
                drawBox(-4.45F, 1.0F, 2.1F, 8.9F, 3.0F, 4.6F, dark1);
                drawBox(-2.8F, 3.4F, 6.5F, 1.2F, 2.0F, 0.45F, c2);
                drawBox(1.6F, 3.4F, 6.5F, 1.2F, 2.0F, 0.45F, c2);
                drawBox(-5.3F, 4.8F, 2.6F, 1.2F, 4.8F, 3.0F, dark1);
                drawBox(4.1F, 4.8F, 2.6F, 1.2F, 4.8F, 3.0F, dark1);
                drawBox(-4.5F, -0.9F, 2.6F, 9.0F, 2.1F, 2.4F, c2);
                drawBox(-2.8F, -1.0F, 2.5F, 0.9F, 2.3F, 2.6F, 0x78350F);
                drawBox(1.9F, -1.0F, 2.5F, 0.9F, 2.3F, 2.6F, 0x78350F);
                break;

            case CYBER_BACKPACK:
                drawBox(-4.1F, 1.2F, 2.1F, 8.2F, 9.2F, 3.6F, c1);
                drawBox(-3.4F, 0.4F, 2.4F, 6.8F, 1.0F, 2.8F, 0x1E293B);
                drawGlowBox(-3.75F, 1.7F, 5.6F, 0.9F, 8.0F, 0.45F, c2, 0.92F);
                drawGlowBox(2.85F, 1.7F, 5.6F, 0.9F, 8.0F, 0.45F, c2, 0.92F);
                drawBox(-1.9F, 3.6F, 5.4F, 3.8F, 3.8F, 0.65F, 0x1E293B);
                float pulse = 0.72F + (float) Math.sin(timeSec * 5.0F) * 0.22F;
                drawGlowBox(-1.2F, 4.3F, 5.9F, 2.4F, 2.4F, 0.45F, c2, pulse);
                drawGlowBox(-0.6F, 4.9F, 6.2F, 1.2F, 1.2F, 0.35F, 0xFFFFFF, 0.95F);
                break;

            case REAPER_SCYTHE:
                GlStateManager.pushMatrix();
                GlStateManager.translate(0.0F, 5.4F * UNIT, 2.95F * UNIT);
                GlStateManager.rotate(32.0F, 0.0F, 0.0F, 1.0F);
                drawBox(-0.6F, -11.8F, -0.6F, 1.2F, 22.4F, 1.2F, c1);
                drawBox(-0.8F, -2.0F, -0.8F, 1.6F, 3.6F, 1.6F, 0x1E293B);
                drawBox(-1.0F, -12.4F, -0.9F, 2.0F, 2.6F, 1.8F, 0x475569);
                drawRotatedBox(0.2F, -12.4F, -0.45F, 5.2F, 2.2F, 0.9F, 0.0F, 0.0F, 6.0F, 0x334155);
                drawRotatedBox(4.8F, -11.6F, -0.4F, 4.4F, 1.9F, 0.8F, 0.0F, 0.0F, 24.0F, 0x334155);
                drawRotatedBox(8.2F, -9.5F, -0.35F, 3.4F, 1.5F, 0.7F, 0.0F, 0.0F, 46.0F, c2);
                drawGlowBox(0.6F, -10.5F, -0.3F, 5.0F, 0.85F, 0.6F, c2, 0.9F);
                drawGlowBox(5.2F, -9.8F, -0.3F, 4.2F, 0.85F, 0.6F, 0xF5D0FE, 0.92F);
                GlStateManager.popMatrix();
                break;

            default:
                break;
        }
    }

    private static void drawKatanaOnBack(float angleDeg, int scabbardColor, int hiltColor, int guardColor) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 5.5F * UNIT, 2.9F * UNIT);
        GlStateManager.rotate(angleDeg, 0.0F, 0.0F, 1.0F);
        drawBox(-0.75F, -5.6F, -0.65F, 1.5F, 9.0F, 1.3F, scabbardColor);
        drawRotatedBox(-0.75F, 3.2F, -0.65F, 1.5F, 6.8F, 1.3F, 0.0F, 0.0F, -4.5F, scabbardColor);
        drawBox(-0.9F, -2.0F, -0.8F, 1.8F, 2.0F, 1.6F, hiltColor);
        drawBox(-0.85F, 9.6F, -0.75F, 1.7F, 1.1F, 1.5F, guardColor);
        drawBox(-2.0F, -6.3F, -1.5F, 4.0F, 0.85F, 3.0F, guardColor);
        drawBox(-0.7F, -11.8F, -0.65F, 1.4F, 5.5F, 1.3F, hiltColor);
        drawBox(-0.8F, -10.8F, -0.75F, 1.6F, 0.7F, 1.5F, scabbardColor);
        drawBox(-0.8F, -9.2F, -0.75F, 1.6F, 0.7F, 1.5F, scabbardColor);
        drawBox(-0.8F, -7.6F, -0.75F, 1.6F, 0.7F, 1.5F, scabbardColor);
        drawBox(-0.85F, -12.4F, -0.75F, 1.7F, 0.8F, 1.5F, guardColor);
        GlStateManager.popMatrix();
    }


    private static void drawRotatedBox(float x, float y, float z, float w, float h, float d,
                                       float rotX, float rotY, float rotZ, int rgb) {
        GlStateManager.pushMatrix();
        float cx = (x + w * 0.5F) * UNIT;
        float cy = (y + h * 0.5F) * UNIT;
        float cz = (z + d * 0.5F) * UNIT;
        GlStateManager.translate(cx, cy, cz);
        if (rotZ != 0.0F) {
            GlStateManager.rotate(rotZ, 0.0F, 0.0F, 1.0F);
        }
        if (rotY != 0.0F) {
            GlStateManager.rotate(rotY, 0.0F, 1.0F, 0.0F);
        }
        if (rotX != 0.0F) {
            GlStateManager.rotate(rotX, 1.0F, 0.0F, 0.0F);
        }
        drawBox(-w * 0.5F, -h * 0.5F, -d * 0.5F, w, h, d, rgb);
        GlStateManager.popMatrix();
    }


    private static void drawGlowBox(float x, float y, float z, float w, float h, float d, int rgb, float alpha) {
        GlStateManager.disableTexture2D();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GlStateManager.depthMask(false);
        drawRawBox(x, y, z, w, h, d, rgb, alpha, false);
        GlStateManager.depthMask(true);
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        if (getPixelTexture() != null) {
            GlStateManager.enableTexture2D();
            Minecraft.getMinecraft().getTextureManager().bindTexture(getPixelTexture());
        }
    }

    private static void beginVoxelState() {
        ResourceLocation tex = getPixelTexture();
        if (tex != null) {
            GlStateManager.enableTexture2D();
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            Minecraft.getMinecraft().getTextureManager().bindTexture(tex);
        } else {
            GlStateManager.disableTexture2D();
            GL11.glDisable(GL11.GL_TEXTURE_2D);
        }
        GlStateManager.disableLighting();
        GL11.glDisable(GL11.GL_LIGHTING);
        GlStateManager.disableCull();
        GL11.glDisable(GL11.GL_CULL_FACE);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.enableDepth();
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GlStateManager.depthMask(true);
        GL11.glDepthMask(true);
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void endVoxelState() {
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableCull();
        GL11.glEnable(GL11.GL_CULL_FACE);
        GlStateManager.enableTexture2D();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GlStateManager.disableBlend();
    }

    private static int shadeRgb(int rgb, float factor) {
        int r = Math.max(0, Math.min(255, Math.round(((rgb >> 16) & 0xFF) * factor)));
        int g = Math.max(0, Math.min(255, Math.round(((rgb >> 8) & 0xFF) * factor)));
        int b = Math.max(0, Math.min(255, Math.round((rgb & 0xFF) * factor)));
        return (r << 16) | (g << 8) | b;
    }

    private static void drawBox(float x, float y, float z, float w, float h, float d, int rgb) {
        drawRawBox(x, y, z, w, h, d, rgb, 1.0F, getPixelTexture() != null);
    }

    private static void drawRawBox(float x, float y, float z, float w, float h, float d,
                                   int rgb, float alpha, boolean textured) {
        float x1 = x * UNIT;
        float y1 = y * UNIT;
        float z1 = z * UNIT;
        float x2 = (x + w) * UNIT;
        float y2 = (y + h) * UNIT;
        float z2 = (z + d) * UNIT;

        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, textured ? DefaultVertexFormats.POSITION_TEX_COLOR : DefaultVertexFormats.POSITION_COLOR);

        emitQuad(wr, textured, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, r * 1.0F, g * 1.0F, b * 1.0F, alpha);
        emitQuad(wr, textured, x1, y2, z2, x2, y2, z2, x2, y2, z1, x1, y2, z1, r * 0.62F, g * 0.62F, b * 0.62F, alpha);
        emitQuad(wr, textured, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1, r * 0.92F, g * 0.92F, b * 0.92F, alpha);
        emitQuad(wr, textured, x2, y1, z2, x2, y2, z2, x1, y2, z2, x1, y1, z2, r * 0.84F, g * 0.84F, b * 0.84F, alpha);
        emitQuad(wr, textured, x1, y1, z2, x1, y2, z2, x1, y2, z1, x1, y1, z1, r * 0.76F, g * 0.76F, b * 0.76F, alpha);
        emitQuad(wr, textured, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2, r * 0.76F, g * 0.76F, b * 0.76F, alpha);

        tess.draw();
    }

    private static void emitQuad(WorldRenderer wr, boolean textured,
                                 float ax, float ay, float az,
                                 float bx, float by, float bz,
                                 float cx, float cy, float cz,
                                 float dx, float dy, float dz,
                                 float r, float g, float b, float a) {
        if (textured) {
            wr.pos(ax, ay, az).tex(0.0, 0.0).color(r, g, b, a).endVertex();
            wr.pos(bx, by, bz).tex(1.0, 0.0).color(r, g, b, a).endVertex();
            wr.pos(cx, cy, cz).tex(1.0, 1.0).color(r, g, b, a).endVertex();
            wr.pos(dx, dy, dz).tex(0.0, 1.0).color(r, g, b, a).endVertex();
        } else {
            wr.pos(ax, ay, az).color(r, g, b, a).endVertex();
            wr.pos(bx, by, bz).color(r, g, b, a).endVertex();
            wr.pos(cx, cy, cz).color(r, g, b, a).endVertex();
            wr.pos(dx, dy, dz).color(r, g, b, a).endVertex();
        }
    }
}
