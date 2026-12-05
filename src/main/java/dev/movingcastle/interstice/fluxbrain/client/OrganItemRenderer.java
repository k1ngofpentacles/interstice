package dev.movingcastle.interstice.fluxbrain.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.movingcastle.interstice.fluxbrain.OrganBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Draws an organ's default pose scaled so the bounds' largest side is one block, centred in the item's cube. */
public class OrganItemRenderer extends BlockEntityWithoutLevelRenderer {
    public OrganItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!(stack.getItem() instanceof BlockItem bi) || !(bi.getBlock() instanceof OrganBlock ob)) return;
        OrganShapes.Shape shape = OrganShapes.get(ob.shape());
        if (shape == null) return;
        float[] quads = shape.poses().get(ob.defaultPose());
        if (quads == null) return;
        float[] b = shape.bounds();
        float side = Math.max(b[3] - b[0], Math.max(b[4] - b[1], b[5] - b[2]));
        float s = 1F / side;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.scale(s, s, s);
        pose.translate(-(b[0] + b[3]) / 2, -(b[1] + b[4]) / 2, -(b[2] + b[5]) / 2);
        OrganRenderer.draw(pose, buffers.getBuffer(RenderType.entityCutout(OrganRenderer.ATLAS)), quads, light, overlay);
        pose.popPose();
    }
}
