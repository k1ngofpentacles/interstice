package dev.movingcastle.interstice.ports.concilium.client.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;

/** The baked boxes of the caravan ravager's gear (C4b look 4): {@code blanket} and {@code collar}, from {@link RavagerGearParts}. */
public final class RavagerGear {
    private final ModelPart blanket;
    private final ModelPart collar;

    public RavagerGear(ModelPart root) {
        this.blanket = root.getChild("blanket");
        this.collar = root.getChild("collar");
    }

    public static LayerDefinition createLayer() {
        return RavagerGearParts.create();
    }

    public void renderBlanket(PoseStack pose, VertexConsumer consumer, int light, int overlay) {
        blanket.render(pose, consumer, light, overlay);
    }

    /** The pose is already the ravager's neck part's. */
    public void renderCollar(PoseStack pose, VertexConsumer consumer, int light, int overlay) {
        collar.render(pose, consumer, light, overlay);
    }
}
