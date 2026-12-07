package mix.client.mixui.management.wardrobe.models;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/**
 * Ported 1.8.9 cosmetic models from HyperiumClient/Hyperium (LGPL-3.0 open-source):
 * - Fez Hat (ModelHatFez + fez.png)
 * - Lego Brick Hat (ModelHatLego + lego.png)
 * - Hamster Shoulder Buddy (HamsterModel + hamster_brown.png)
 */
public final class HyperiumCosmeticModels {

    private static final FezModel FEZ = new FezModel();
    private static final LegoModel LEGO = new LegoModel();
    private static final HamsterShoulderModel HAMSTER = new HamsterShoulderModel();

    private HyperiumCosmeticModels() {
    }

    public static void renderFez() {
        FEZ.render();
    }

    public static void renderLego() {
        LEGO.render();
    }

    public static void renderHamster(float timeSec) {
        HAMSTER.render(timeSec);
    }

    private static final class FezModel extends ModelBase {
        private static final ResourceLocation TEX =
                new ResourceLocation("mixclient/cosmetics/wardrobe/textures/fez.png");
        private final ModelRenderer baseLayer;
        private final ModelRenderer topLayer;
        private final ModelRenderer stringLayer;
        private final ModelRenderer danglingStringLayer;
        private final ModelRenderer otherDanglingStringLayer;

        FezModel() {
            this.textureWidth = 64;
            this.textureHeight = 32;

            baseLayer = new ModelRenderer(this, 1, 1);
            baseLayer.addBox(-3F, 0F, -3F, 6, 4, 6);
            baseLayer.setRotationPoint(0F, -4F, 0F);
            baseLayer.setTextureSize(textureWidth, textureHeight);
            baseLayer.mirror = true;
            baseLayer.rotateAngleY = 0.12217305F;

            topLayer = new ModelRenderer(this, 1, 1);
            topLayer.addBox(0F, 0F, 0F, 1, 1, 1);
            topLayer.setRotationPoint(-0.5F, -4.75F, -0.5F);
            topLayer.setTextureSize(textureWidth, textureHeight);
            topLayer.mirror = true;

            stringLayer = new ModelRenderer(this, 25, 1);
            stringLayer.addBox(-0.5F, -0.5F, -0.5F, 3, 1, 1);
            stringLayer.setRotationPoint(0.5F, -3.75F, 0F);
            stringLayer.setTextureSize(textureWidth, textureHeight);
            stringLayer.mirror = true;
            stringLayer.rotateAngleX = 0.78539816F;

            danglingStringLayer = new ModelRenderer(this, 41, 1);
            danglingStringLayer.addBox(-0.5F, -0.5F, -0.5F, 3, 1, 1);
            danglingStringLayer.setRotationPoint(3F, -3.5F, 0F);
            danglingStringLayer.setTextureSize(textureWidth, textureHeight);
            danglingStringLayer.mirror = true;
            danglingStringLayer.rotateAngleX = 0.2268928F;
            danglingStringLayer.rotateAngleY = 0.78539816F;
            danglingStringLayer.rotateAngleZ = 1.20427718F;

            otherDanglingStringLayer = new ModelRenderer(this, 33, 9);
            otherDanglingStringLayer.addBox(-0.5F, -0.5F, -0.5F, 3, 1, 1);
            otherDanglingStringLayer.setRotationPoint(3F, -3.5F, 0F);
            otherDanglingStringLayer.setTextureSize(textureWidth, textureHeight);
            otherDanglingStringLayer.mirror = true;
            otherDanglingStringLayer.rotateAngleX = 0.2268928F;
            otherDanglingStringLayer.rotateAngleY = -0.9250245F;
            otherDanglingStringLayer.rotateAngleZ = 1.20427718F;
        }

        void render() {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.getTextureManager() == null) {
                return;
            }
            GlStateManager.pushMatrix();
            GlStateManager.enableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            // Seat on top of 8-unit head (y = -0.5F in bipedHead space)
            GlStateManager.translate(0.0F, -0.50F, 0.0F);
            mc.getTextureManager().bindTexture(TEX);
            baseLayer.render(0.0625F);
            topLayer.render(0.0625F);
            stringLayer.render(0.0625F);
            danglingStringLayer.render(0.0625F);
            otherDanglingStringLayer.render(0.0625F);
            GlStateManager.disableBlend();
            GlStateManager.popMatrix();
        }
    }

    private static final class LegoModel extends ModelBase {
        private static final ResourceLocation TEX =
                new ResourceLocation("mixclient/cosmetics/wardrobe/textures/lego.png");
        private final ModelRenderer brickBase;
        private final ModelRenderer topLeftBrick;
        private final ModelRenderer bottomLeftBrick;
        private final ModelRenderer bottomRightBrick;
        private final ModelRenderer topRightBrick;

        LegoModel() {
            this.textureWidth = 64;
            this.textureHeight = 32;

            brickBase = new ModelRenderer(this, 1, 1);
            brickBase.addBox(-4.5F, 0F, -4.5F, 9, 4, 9);
            brickBase.setRotationPoint(0F, -4F, 0F);
            brickBase.setTextureSize(64, 32);
            brickBase.mirror = true;

            topLeftBrick = new ModelRenderer(this, 33, 1);
            topLeftBrick.addBox(1F, -1F, -4F, 3, 1, 3);
            topLeftBrick.setRotationPoint(0F, -4F, 0F);
            topLeftBrick.setTextureSize(64, 32);
            topLeftBrick.mirror = true;

            bottomLeftBrick = new ModelRenderer(this, 49, 1);
            bottomLeftBrick.addBox(1F, -1F, 1F, 3, 1, 3);
            bottomLeftBrick.setRotationPoint(0F, -4F, 0F);
            bottomLeftBrick.setTextureSize(64, 32);
            bottomLeftBrick.mirror = true;

            bottomRightBrick = new ModelRenderer(this, 41, 9);
            bottomRightBrick.addBox(-4F, -1F, 1F, 3, 1, 3);
            bottomRightBrick.setRotationPoint(0F, -4F, 0F);
            bottomRightBrick.setTextureSize(64, 32);
            bottomRightBrick.mirror = true;

            topRightBrick = new ModelRenderer(this, 1, 17);
            topRightBrick.addBox(-4F, -1F, -4F, 3, 1, 3);
            topRightBrick.setRotationPoint(0F, -4F, 0F);
            topRightBrick.setTextureSize(64, 32);
            topRightBrick.mirror = true;
        }

        void render() {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.getTextureManager() == null) {
                return;
            }
            GlStateManager.pushMatrix();
            GlStateManager.enableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            GlStateManager.translate(0.0F, -0.49F, 0.0F);
            mc.getTextureManager().bindTexture(TEX);
            brickBase.render(0.0625F);
            topLeftBrick.render(0.0625F);
            bottomLeftBrick.render(0.0625F);
            bottomRightBrick.render(0.0625F);
            topRightBrick.render(0.0625F);
            GlStateManager.disableBlend();
            GlStateManager.popMatrix();
        }
    }

    private static final class HamsterShoulderModel extends ModelBase {
        private static final ResourceLocation TEX =
                new ResourceLocation("mixclient/cosmetics/wardrobe/textures/hamster_brown.png");
        private final ModelRenderer head;
        private final ModelRenderer body;
        private final ModelRenderer mane;
        private final ModelRenderer leg1;
        private final ModelRenderer leg2;
        private final ModelRenderer leg3;
        private final ModelRenderer leg4;

        HamsterShoulderModel() {
            this.textureWidth = 64;
            this.textureHeight = 32;

            head = new ModelRenderer(this, 0, 0);
            head.addBox(-3F, -3F, -2F, 6, 6, 4, 0);
            head.setRotationPoint(-1F, 11.5F, -7F);
            head.setTextureOffset(16, 14).addBox(-3F, -5F, 0.0F, 2, 2, 1, 0);
            head.setTextureOffset(16, 14).addBox(1.0F, -5F, 0.0F, 2, 2, 1, 0);
            head.setTextureOffset(0, 10).addBox(-1.5F, 0.0F, -3F, 3, 3, 4, 0);

            body = new ModelRenderer(this, 18, 14);
            body.addBox(-4F, -2F, -3F, 6, 9, 6, 0.0F);
            body.setRotationPoint(0.0F, 14F, 0.0F);
            body.rotateAngleX = (float) (Math.PI * 0.3F);

            mane = new ModelRenderer(this, 21, 0);
            mane.addBox(-4F, -3F, -3F, 8, 6, 7, 0.0F);
            mane.setRotationPoint(-1F, 14F, -3F);
            mane.rotateAngleX = (float) (Math.PI * 2.0F / 5.0F);

            leg1 = new ModelRenderer(this, 0, 18);
            leg1.addBox(-1F, 0.0F, -1F, 2, 4, 2, 0.5F);
            leg1.setRotationPoint(-2.4F, 19F, 5.0F);
            leg1.rotateAngleX = (float) (Math.PI * 3.0F / 2.0F);

            leg2 = new ModelRenderer(this, 0, 18);
            leg2.addBox(-1F, 0.0F, -1F, 2, 4, 2, 0.5F);
            leg2.setRotationPoint(0.4F, 19F, 5.0F);
            leg2.rotateAngleX = (float) (Math.PI * 3.0F / 2.0F);

            leg3 = new ModelRenderer(this, 0, 18);
            leg3.addBox(-1F, 0.0F, -1F, 2, 4, 2, 0.5F);
            leg3.setRotationPoint(-2.49F, 16F, -4F);

            leg4 = new ModelRenderer(this, 0, 18);
            leg4.addBox(-1F, 0.0F, -1F, 2, 4, 2, 0.5F);
            leg4.setRotationPoint(0.51F, 16F, -4F);
        }

        void render(float timeSec) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.getTextureManager() == null) {
                return;
            }
            float bob = (float) Math.sin(timeSec * 3.2F) * 0.012F;
            head.rotateAngleY = (float) Math.sin(timeSec * 1.4F) * 0.25F;
            head.rotateAngleX = (float) Math.sin(timeSec * 2.1F) * 0.08F;

            GlStateManager.pushMatrix();
            GlStateManager.enableTexture2D();
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

            // Sit on player's left shoulder (+X) in bipedBody space (+Y down)
            GlStateManager.translate(0.38F, -0.44F + bob, 0.04F);
            GlStateManager.scale(0.32F, 0.32F, 0.32F);
            mc.getTextureManager().bindTexture(TEX);
            head.render(0.0625F);
            body.render(0.0625F);
            mane.render(0.0625F);
            leg1.render(0.0625F);
            leg2.render(0.0625F);
            leg3.render(0.0625F);
            leg4.render(0.0625F);

            GlStateManager.disableBlend();
            GlStateManager.popMatrix();
        }
    }
}
