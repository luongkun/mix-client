package mix.client.mixui.management.wardrobe.models;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

/**
 * Custom 3D UV-textured Tung Tung Tung Sahur morph model for Mix Client 1.8.9.
 * Features a carved wooden log body with bevelled wood-ring caps, expressive face UV,
 * articulated slender wooden arms & legs, and a multi-part wooden baseball bat.
 */
public final class ModelTungTungSahur extends ModelBase {

    public static final ResourceLocation TEXTURE =
            new ResourceLocation("mixclient/cosmetics/wardrobe/textures/tung_tung_sahur.png");

    private final ModelRenderer body;
    private final ModelRenderer topCap;
    private final ModelRenderer bottomCap;
    private final ModelRenderer nose;
    private final ModelRenderer leftArm;
    private final ModelRenderer rightArm;
    private final ModelRenderer batHandle;
    private final ModelRenderer batMid;
    private final ModelRenderer batBarrel;
    private final ModelRenderer leftLeg;
    private final ModelRenderer rightLeg;

    public ModelTungTungSahur() {
        this.textureWidth = 64;
        this.textureHeight = 64;

        // Tall carved wooden log body (8x16x8, UV at 0,0 -> spans 32x24)
        this.body = new ModelRenderer(this, 0, 0);
        this.body.addBox(-4.0F, -16.0F, -4.0F, 8, 16, 8);
        this.body.setRotationPoint(0.0F, 14.0F, 0.0F);

        // Beveled wood-ring top cap (6x1x6, UV at 32,0)
        this.topCap = new ModelRenderer(this, 32, 0);
        this.topCap.addBox(-3.0F, -17.0F, -3.0F, 6, 1, 6);
        this.body.addChild(this.topCap);

        // Beveled bottom cap (6x1x6, UV at 32,8)
        this.bottomCap = new ModelRenderer(this, 32, 8);
        this.bottomCap.addBox(-3.0F, 0.0F, -3.0F, 6, 1, 6);
        this.body.addChild(this.bottomCap);

        // Iconic wooden nose protruding slightly from the face (-Z is forward)
        this.nose = new ModelRenderer(this, 32, 16);
        this.nose.addBox(-1.0F, -10.5F, -5.2F, 2, 3, 2);
        this.body.addChild(this.nose);

        // Slender wooden left arm (2x10x2, UV at 0,24)
        this.leftArm = new ModelRenderer(this, 0, 24);
        this.leftArm.addBox(0.0F, -1.0F, -1.0F, 2, 10, 2);
        this.leftArm.setRotationPoint(4.0F, 6.0F, 0.0F);

        // Slender wooden right arm (2x10x2, UV at 8,24) + Baseball Bat child
        this.rightArm = new ModelRenderer(this, 8, 24);
        this.rightArm.addBox(-2.0F, -1.0F, -1.0F, 2, 10, 2);
        this.rightArm.setRotationPoint(-4.0F, 6.0F, 0.0F);

        // Baseball bat gripped in right hand, angled forward (-Z)
        this.batHandle = new ModelRenderer(this, 16, 24);
        this.batHandle.addBox(-0.6F, -2.0F, -0.6F, 1, 4, 1);
        this.batHandle.setRotationPoint(-1.0F, 8.2F, -0.8F);
        this.batHandle.rotateAngleX = (float) Math.toRadians(-68.0F);
        this.rightArm.addChild(this.batHandle);

        this.batMid = new ModelRenderer(this, 20, 24);
        this.batMid.addBox(-1.0F, -7.0F, -1.0F, 2, 5, 2);
        this.batHandle.addChild(this.batMid);

        this.batBarrel = new ModelRenderer(this, 28, 24);
        this.batBarrel.addBox(-1.4F, -14.0F, -1.4F, 3, 7, 3);
        this.batHandle.addChild(this.batBarrel);

        // Slender wooden legs (2x10x2, UV at 0,36 & 8,36) with small feet
        this.leftLeg = new ModelRenderer(this, 0, 36);
        this.leftLeg.addBox(-1.0F, 0.0F, -1.0F, 2, 10, 2);
        this.leftLeg.setTextureOffset(0, 48).addBox(-1.2F, 8.5F, -2.5F, 2, 2, 3);
        this.leftLeg.setRotationPoint(2.0F, 14.0F, 0.0F);

        this.rightLeg = new ModelRenderer(this, 8, 36);
        this.rightLeg.addBox(-1.0F, 0.0F, -1.0F, 2, 10, 2);
        this.rightLeg.setTextureOffset(10, 48).addBox(-0.8F, 8.5F, -2.5F, 2, 2, 3);
        this.rightLeg.setRotationPoint(-2.0F, 14.0F, 0.0F);
    }

    @Override
    public void render(Entity entityIn, float limbSwing, float limbSwingAmount, float ageInTicks,
                       float netHeadYaw, float headPitch, float scale) {
        this.setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entityIn);
        this.body.render(scale);
        this.leftArm.render(scale);
        this.rightArm.render(scale);
        this.leftLeg.render(scale);
        this.rightLeg.render(scale);
    }

    @Override
    public void setRotationAngles(float limbSwing, float limbSwingAmount, float ageInTicks,
                                  float netHeadYaw, float headPitch, float scaleFactor, Entity entityIn) {
        // Subtle comical sway + look tilt on the log body
        this.body.rotateAngleY = (netHeadYaw * 0.35F) * ((float) Math.PI / 180.0F);
        this.body.rotateAngleX = (headPitch * 0.25F) * ((float) Math.PI / 180.0F);
        this.body.rotateAngleZ = MathHelper.sin(limbSwing * 0.6662F) * 0.08F * limbSwingAmount;

        // Walking legs
        this.rightLeg.rotateAngleX = MathHelper.cos(limbSwing * 0.6662F) * 1.15F * limbSwingAmount;
        this.leftLeg.rotateAngleX = MathHelper.cos(limbSwing * 0.6662F + (float) Math.PI) * 1.15F * limbSwingAmount;

        // Walking arms + idle breathing + punch swing for the bat
        float idleSway = MathHelper.sin(ageInTicks * 0.08F) * 0.05F;
        this.leftArm.rotateAngleX = MathHelper.cos(limbSwing * 0.6662F) * 0.9F * limbSwingAmount;
        this.leftArm.rotateAngleZ = -0.08F - idleSway;

        float batSwing = 0.0F;
        if (this.swingProgress > 0.0F) {
            batSwing = -MathHelper.sin(MathHelper.sqrt_float(this.swingProgress) * (float) Math.PI) * 1.35F;
        }
        this.rightArm.rotateAngleX = -0.35F + MathHelper.cos(limbSwing * 0.6662F + (float) Math.PI) * 0.7F * limbSwingAmount + batSwing;
        this.rightArm.rotateAngleZ = 0.08F + idleSway;
    }

    public void renderTextured(float limbSwing, float limbSwingAmount, float ageInTicks,
                               float netHeadYaw, float headPitch, float swingProg) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) {
            return;
        }
        this.swingProgress = swingProg;
        GlStateManager.enableTexture2D();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        mc.getTextureManager().bindTexture(TEXTURE);
        this.render(null, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, 0.0625F);
    }
}
