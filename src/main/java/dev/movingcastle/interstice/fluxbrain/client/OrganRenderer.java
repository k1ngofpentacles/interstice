package dev.movingcastle.interstice.fluxbrain.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import dev.movingcastle.interstice.fluxbrain.OrganBlock;
import dev.movingcastle.interstice.fluxbrain.OrganBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

/** Draws the baked pose of an organ's shape at its block, turned to FACING. One renderer for every organ type. */
public class OrganRenderer implements BlockEntityRenderer<OrganBlockEntity> {
    public static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "textures/block/fluxbrain/palette.png");

    @Override
    public void render(OrganBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (be instanceof HeartBlockEntity heart && heart.isFormed()) {
            ShellRenderer.draw(heart, pose, light);   // F8b: the formed hull shell, one draw call; the heart itself is drawn below
        }
        OrganShapes.Shape shape = OrganShapes.get(be.shapeId());
        if (shape == null) return;
        BandTints.begin(be, partial);   // F6: the band's tint for every draw below, cleared in the finally
        try {
            if (be instanceof dev.movingcastle.interstice.fluxbrain.ring.EyeRingBlockEntity ring) {
                EyeRingClient.render(ring, partial, pose, buffers, light, overlay, shape);   // F5: base + lid layers
                return;
            }
            drawOrgan(be, shape, pose, buffers, light, overlay);
        } finally {
            BandTints.end();
        }
    }

    private static void drawOrgan(OrganBlockEntity be, OrganShapes.Shape shape, PoseStack pose, MultiBufferSource buffers, int light,
                                  int overlay) {
        float[] quads = shape.poses().get(be.pose());
        if (quads == null) return;
        Direction facing = be.getBlockState().getValue(OrganBlock.FACING);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(-shape.origin()[0], -shape.origin()[1], -shape.origin()[2]);
        boolean port = be.getBlockState().hasProperty(dev.movingcastle.interstice.fluxbrain.fin.FinBlock.SIDE)
                && be.getBlockState().getValue(dev.movingcastle.interstice.fluxbrain.fin.FinBlock.SIDE)
                        == dev.movingcastle.interstice.fluxbrain.fin.FinBlock.Side.PORT;
        draw(pose, buffers.getBuffer(RenderType.entityCutout(ATLAS)), quads, light, overlay, port, 2F * shape.origin()[0]);
        pose.popPose();
    }

    /** Pushes every quad of a baked pose. Lit quads are drawn at full bright. */
    public static void draw(PoseStack pose, VertexConsumer vc, float[] q, int light, int overlay) {
        draw(pose, vc, q, light, overlay, false, 0F);
    }

    /**
     * F7c: with {@code mirrorX} each vertex goes to {@code x' = axis2 - x} (the mirror plane through the shape's origin, across
     * its sweep) and the corner order is reversed, so the faces stay counter-clockwise seen from outside and are not culled
     * (a negative scale would flip them); the normal's x is negated.
     */
    public static void draw(PoseStack pose, VertexConsumer vc, float[] q, int light, int overlay, boolean mirrorX, float axis2) {
        PoseStack.Pose p = pose.last();
        BandTints.Entry tint = BandTints.active();   // F6: null for fed and for any band that changes nothing
        float[] white = OrganShapes.whiteUv();
        for (int i = 0; i < q.length; i += OrganShapes.QUAD) {
            boolean lit = q[i + 23] > 0.5F;
            int r = 255;
            int g = 255;
            int b = 255;
            boolean tinted = false;
            int group = (int) q[i + 24];
            if (tint != null && group != BandTints.NONE) {
                int res = tint.resolve(group, (int) q[i + 25], BandTints.quadHash(q, i), BandTints.step());
                if (res != -1) {
                    tinted = true;
                    r = (res >> 16) & 255;
                    g = (res >> 8) & 255;
                    b = res & 255;
                    if ((res & BandTints.FORCE_LIT) != 0) lit = true;
                    if ((res & BandTints.FORCE_DARK) != 0) lit = false;
                }
            }
            int l = lit ? LightTexture.FULL_BRIGHT : light;
            float nx = mirrorX ? -q[i + 20] : q[i + 20];
            for (int c0 = 0; c0 < 4; c0++) {
                int c = mirrorX ? (4 - c0) & 3 : c0;   // 0,3,2,1 when mirrored: the winding is kept
                int o = i + c * 5;
                // a tinted quad is drawn on the palette's white cell: the tint (already a colour, not a multiplier) is the vertex colour
                float u = tinted ? (c == 0 || c == 1 ? white[0] : white[2]) : q[o + 3];
                float v = tinted ? (c == 1 || c == 2 ? white[1] : white[3]) : q[o + 4];
                float x = mirrorX ? axis2 - q[o] : q[o];
                vc.addVertex(p.pose(), x, q[o + 1], q[o + 2]).setColor(r, g, b, 255).setUv(u, v)
                        .setOverlay(overlay).setLight(l).setNormal(p, nx, q[i + 21], q[i + 22]);
            }
        }
    }

    /** The shape's bounds, turned to the facing and moved to the block, so culling neither drops nor over-draws it. */
    @Override
    public AABB getRenderBoundingBox(OrganBlockEntity be) {
        if (be instanceof HeartBlockEntity heart && heart.isFormed()) {
            return ShellRenderer.bounds(heart);   // F8b: the whole hull
        }
        BlockPos pos = be.getBlockPos();
        OrganShapes.Shape s = OrganShapes.get(be.shapeId());
        if (s == null) return new AABB(pos);
        float[] b = s.bounds(), o = s.origin();
        double x0 = b[0] - o[0], y0 = b[1] - o[1], z0 = b[2] - o[2], x1 = b[3] - o[0], y1 = b[4] - o[1], z1 = b[5] - o[2];
        var st = be.getBlockState();
        if (st.hasProperty(dev.movingcastle.interstice.fluxbrain.fin.FinBlock.SIDE)
                && st.getValue(dev.movingcastle.interstice.fluxbrain.fin.FinBlock.SIDE)
                        == dev.movingcastle.interstice.fluxbrain.fin.FinBlock.Side.PORT) {
            double t = x0;   // mirrored across the origin's x
            x0 = -x1;
            x1 = -t;
        }
        double yaw = Math.toRadians(-be.getBlockState().getValue(OrganBlock.FACING).toYRot());
        double c = Math.cos(yaw), sn = Math.sin(yaw);
        double minX = 1e9, maxX = -1e9, minZ = 1e9, maxZ = -1e9;
        for (double x : new double[] {x0, x1}) {
            for (double z : new double[] {z0, z1}) {
                double rx = x * c + z * sn, rz = -x * sn + z * c;
                minX = Math.min(minX, rx);
                maxX = Math.max(maxX, rx);
                minZ = Math.min(minZ, rz);
                maxZ = Math.max(maxZ, rz);
            }
        }
        return new AABB(pos.getX() + 0.5 + minX, pos.getY() + y0, pos.getZ() + 0.5 + minZ,
                pos.getX() + 0.5 + maxX, pos.getY() + y1, pos.getZ() + 0.5 + maxZ);
    }

    @Override
    public boolean shouldRenderOffScreen(OrganBlockEntity be) {
        // F8b: a formed hull is far larger than the heart's block and the heart sits inside it, so its section is often hidden
        // from outside. The flag is read when the section compiles, and forming does not recompile the heart's section, so
        // EVERY heart is a "global" block entity (drawn whenever its box is in the frustum); hearts are rare.
        return be instanceof HeartBlockEntity;
    }

    @Override
    public int getViewDistance() {
        return 64;   // organs; a formed heart is handled in shouldRender
    }

    @Override
    public boolean shouldRender(OrganBlockEntity be, net.minecraft.world.phys.Vec3 camera) {
        if (be instanceof HeartBlockEntity heart && heart.isFormed()) {
            return net.minecraft.world.phys.Vec3.atCenterOf(be.getBlockPos()).closerThan(camera, ShellRenderer.viewDistance(heart));
        }
        return BlockEntityRenderer.super.shouldRender(be, camera);
    }
}
