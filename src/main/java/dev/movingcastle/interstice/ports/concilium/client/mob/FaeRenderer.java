package dev.movingcastle.interstice.ports.concilium.client.mob;

import dev.movingcastle.interstice.ports.concilium.client.CModelLayers;
import dev.movingcastle.interstice.ports.concilium.ConciliumContent;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.movingcastle.interstice.ports.concilium.client.FaeCageRenderer;
import dev.movingcastle.interstice.ports.concilium.entity.FaeCage;
import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

/**
 * The Small Folk (C4b look 1): {@link FaeModel} on {@code textures/entity/fae.png}. The chest slit is the fae's only state display:
 * while it is lit, a second pass draws {@code fae_glow.png} (only the slit, {@code #d9e6ff}) with {@link RenderType#eyes}, which
 * ignores world light, so the slit does not darken at night; spent, the pass is skipped and the base texture's {@code #59607a} slit shows.
 */
public final class FaeRenderer extends MobRenderer<Fae, FaeModel> {
    private static final ResourceLocation TEXTURE = ConciliumContent.id("textures/entity/fae.png");
    private static final ResourceLocation GLOW = ConciliumContent.id("textures/entity/fae_glow.png");

    public FaeRenderer(EntityRendererProvider.Context context) {
        super(context, new FaeModel(context.bakeLayer(CModelLayers.FAE)), 0.3F);
        addLayer(new GlowLayer(this));
    }

    /** A caged fae is drawn where its cart's last draw put the cage (the cart eases steps and tips; see {@code FaeCageRenderer}). */
    @Override
    public void render(Fae fae, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        Vector3f shift = fae.getVehicle() instanceof FaeCage cage ? FaeCageRenderer.riderShift(cage) : null;
        if (shift == null) {
            super.render(fae, yaw, partialTick, pose, buffers, light);
            return;
        }
        pose.pushPose();
        pose.translate(shift.x, shift.y, shift.z);
        super.render(fae, yaw, partialTick, pose, buffers, light);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(Fae fae) {
        return TEXTURE;
    }

    /** The light: the slit, full bright, only while the fae can pay a move. */
    private static final class GlowLayer extends RenderLayer<Fae, FaeModel> {
        GlowLayer(RenderLayerParent<Fae, FaeModel> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, Fae fae, float limbSwing, float limbSwingAmount,
                float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (!fae.isLit() || fae.isInvisible()) {
                return;
            }
            getParentModel().renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, -1);
        }
    }
}
