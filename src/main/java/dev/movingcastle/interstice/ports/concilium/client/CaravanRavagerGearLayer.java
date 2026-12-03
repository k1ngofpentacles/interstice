package dev.movingcastle.interstice.ports.concilium.client;

import dev.movingcastle.interstice.ports.concilium.client.CModelLayers;
import dev.movingcastle.interstice.ports.concilium.ConciliumContent;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.movingcastle.interstice.ports.concilium.client.mob.RavagerGear;
import dev.movingcastle.interstice.ports.concilium.entity.CaravanRavagers;
import net.minecraft.client.model.RavagerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.Ravager;

/**
 * The cult's gear on a caravan's ravager (C4b look 4): a crimson blanket with a gold hem over its back and an iron collar at the base of
 * its neck, as boxes that follow the vanilla ravager model (the collar turns with the neck part). Drawn only for an entity id the caravan
 * cages sync ({@link CaravanRavagers}); every other ravager is untouched. One set lookup per ravager per frame; nothing per tick.
 */
public final class CaravanRavagerGearLayer extends RenderLayer<Ravager, RavagerModel> {
    private static final ResourceLocation TEXTURE = ConciliumContent.id("textures/entity/ravager_gear.png");

    private final RavagerGear gear;

    public CaravanRavagerGearLayer(RenderLayerParent<Ravager, RavagerModel> parent, EntityModelSet models) {
        super(parent);
        this.gear = new RavagerGear(models.bakeLayer(CModelLayers.RAVAGER_GEAR));
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, Ravager ravager, float limbSwing, float limbSwingAmount,
            float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (ravager.isInvisible() || !CaravanRavagers.contains(ravager.level(), ravager.getId())) {
            return;
        }
        var consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int overlay = LivingEntityRenderer.getOverlayCoords(ravager, 0.0F);
        gear.renderBlanket(pose, consumer, light, overlay);
        pose.pushPose();
        getParentModel().root().getChild("neck").translateAndRotate(pose);
        gear.renderCollar(pose, consumer, light, overlay);
        pose.popPose();
    }
}
