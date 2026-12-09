package mix.client.mixui.management.wardrobe.models;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/**
 * Ported from Canelex/DragonWingsMod (1.8.9 open-source) with authentic UV-mapped
 * 300x300 dragon wing texture and articulated wing + wingTip flapping animation.
 * Renders cleanly in ModelPlayer.bipedBody local space (+Y down, +Z back).
 */
public final class CanelexDragonWingsModel extends ModelBase {

    private static final ResourceLocation WINGS_TEXTURE =
            new ResourceLocation("mixclient/cosmetics/wardrobe/textures/dragon_wings.png");

    private final ModelRenderer wing;
    private final ModelRenderer wingTip;

    public CanelexDragonWingsModel() {
        setTextureOffset("wing.bone", 0, 0);
        setTextureOffset("wing.skin", -10, 8);
        setTextureOffset("wingtip.bone", 0, 5);
        setTextureOffset("wingtip.skin", -10, 18);

        this.wing = new ModelRenderer(this, "wing");
        this.wing.setTextureSize(30, 30);
        this.wing.setRotationPoint(-2.0F, 0.0F, 0.0F);
        this.wing.addBox("bone", -10.0F, -1.0F, -1.0F, 10, 2, 2);
        this.wing.addBox("skin", -10.0F, 0.0F, 0.5F, 10, 0, 10);

        this.wingTip = new ModelRenderer(this, "wingtip");
        this.wingTip.setTextureSize(30, 30);
        this.wingTip.setRotationPoint(-10.0F, 0.0F, 0.0F);
        this.wingTip.addBox("bone", -10.0F, -0.5F, -0.5F, 10, 1, 1);
        this.wingTip.addBox("skin", -10.0F, 0.0F, 0.5F, 10, 0, 10);
        this.wing.addChild(this.wingTip);
    }

    public void render(float timeSec, boolean sprinting, int rgbTint, float scale) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) {
            return;
        }

        float r = ((rgbTint >> 16) & 0xFF) / 255.0F;
        float g = ((rgbTint >> 8) & 0xFF) / 255.0F;
        float b = (rgbTint & 0xFF) / 255.0F;

        // Smooth flapping cycle (slightly faster when sprinting/in-air)
        float freq = sprinting ? 1.55F : 0.85F;
        float phase = (timeSec * freq) * (float) (Math.PI * 2.0D);

        GlStateManager.pushMatrix();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.disableCull();
        GlStateManager.color(r, g, b, 1.0F);

        // Attach to the back surface of the torso (bipedBody space: +Y down,
        // +Z back). This translate runs OUTSIDE ModelRenderer's 0.0625 scale,
        // so the units are BLOCKS, not model pixels: 0.20 = 3.2 px, clear of
        // the body's back face at z=2 px. 2.16 put the wings two blocks behind
        // the player, floating on the ground.
        GlStateManager.translate(0.0F, 0.14F, 0.20F);
        GlStateManager.scale(scale, scale, scale);

        mc.getTextureManager().bindTexture(WINGS_TEXTURE);

        this.wing.rotateAngleX = (float) Math.toRadians(-80.0F) - (float) Math.cos(phase) * 0.20F;
        this.wing.rotateAngleY = (float) Math.toRadians(20.0F) + (float) Math.sin(phase) * 0.40F;
        this.wing.rotateAngleZ = (float) Math.toRadians(20.0F);
        this.wingTip.rotateAngleZ = -((float) (Math.sin(phase + 2.0F) + 0.5D)) * 0.75F;

        for (int side = 0; side < 2; side++) {
            this.wing.render(0.0625F);
            GlStateManager.scale(-1.0F, 1.0F, 1.0F);
        }

        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }
}
