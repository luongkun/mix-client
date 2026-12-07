package mix.client.mixui.management.wardrobe.models;

import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;

/**
 * Ported from opencosmetics/opencosmetics (1.8.9 open-source) MiniGolemModel.
 * Renders a miniature UV-textured Iron Golem companion sitting on the player's shoulder.
 */
public final class MiniGolemPetModel extends ModelBase {

    private static final ResourceLocation TEXTURE =
            new ResourceLocation("mixclient/cosmetics/wardrobe/textures/mini_golem.png");

    private final ModelRenderer body;

    public MiniGolemPetModel() {
        this.textureWidth = 16;
        this.textureHeight = 16;

        this.body = new ModelRenderer(this);
        this.body.setRotationPoint(0.0F, 24.0F, 0.0F);
        this.body.cubeList.add(new ModelBox(this.body, 0, 13, -7.5F, -14.0F, 0.0F, 1, 2, 1, 0.0F, true));
        this.body.cubeList.add(new ModelBox(this.body, 0, 5, -8.0F, -17.0F, -1.0F, 4, 3, 3, 0.0F, false));
        this.body.cubeList.add(new ModelBox(this.body, 12, 0, -4.0F, -16.0F, 0.0F, 1, 3, 1, 0.0F, true));
        this.body.cubeList.add(new ModelBox(this.body, 12, 0, -9.0F, -16.0F, 0.0F, 1, 3, 1, 0.0F, false));
        this.body.cubeList.add(new ModelBox(this.body, 0, 13, -5.5F, -14.0F, 0.0F, 1, 2, 1, 0.0F, false));
        this.body.cubeList.add(new ModelBox(this.body, 0, 0, -7.0F, -18.0F, -2.0F, 2, 3, 2, 0.0F, false));
    }

    public void render(float timeSec) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.getTextureManager() == null) {
            return;
        }
        float bob = (float) Math.sin(timeSec * 3.0F) * 0.015F;

        GlStateManager.pushMatrix();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);

        // Seat cleanly on right shoulder in bipedBody space (+Y down)
        GlStateManager.translate(0.02F, -0.75F + bob, 0.0F);
        mc.getTextureManager().bindTexture(TEXTURE);
        this.body.render(0.0625F);

        GlStateManager.disableBlend();
        GlStateManager.popMatrix();
    }
}
