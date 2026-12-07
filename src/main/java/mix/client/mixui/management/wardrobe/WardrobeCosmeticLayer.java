package mix.client.mixui.management.wardrobe;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderPlayer;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;

/**
 * Renders the local player's equipped Wardrobe 3D cosmetics (Wings, Hats, Halos, Bandanas)
 * directly on the player model in-game (F5 / third-person / inventory).
 */
public final class WardrobeCosmeticLayer implements LayerRenderer<AbstractClientPlayer> {

    private final RenderPlayer renderer;

    public WardrobeCosmeticLayer(RenderPlayer renderer) {
        this.renderer = renderer;
    }

    @Override
    public void doRenderLayer(AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                              float partialTicks, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
        Minecraft mc = Minecraft.getMinecraft();
        if (player == null || player.isInvisible() || player.isSpectator()) {
            return;
        }
        if (mc.thePlayer == null || player.getEntityId() != mc.thePlayer.getEntityId()) {
            return;
        }
        if (WardrobeCosmeticManager.getInstance().getEquippedCount() == 0) {
            return;
        }

        ModelPlayer model = renderer.getMainModel();
        float timeSec = (player.ticksExisted + partialTicks) / 20.0F;

        // Head-attached cosmetics (Hat, Halo, Bandana)
        GlStateManager.pushMatrix();
        if (player.isSneaking()) {
            GlStateManager.translate(0.0F, 0.2F, 0.0F);
        }
        model.bipedHead.postRender(0.0625F);
        WardrobeCosmeticRenderer.renderHeadCosmetics(timeSec);
        GlStateManager.popMatrix();

        // Body-attached cosmetics (Wings)
        GlStateManager.pushMatrix();
        if (player.isSneaking()) {
            GlStateManager.translate(0.0F, 0.2F, 0.0F);
        }
        model.bipedBody.postRender(0.0625F);
        WardrobeCosmeticRenderer.renderBodyCosmetics(timeSec, player.isSprinting() || !player.onGround);
        GlStateManager.popMatrix();
    }

    @Override
    public boolean shouldCombineTextures() {
        return false;
    }
}
