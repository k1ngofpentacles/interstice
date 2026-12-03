package dev.movingcastle.interstice.ports.concilium.client.mob;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;

/**
 * The gibbet cart (C4b look 2): the fae cage's body in the three {@code openState()} values, drawn from the parts of the generated
 * {@link GibbetCartParts} (sketch: {@code docs/concepts/fae/gen/figures.py cart_gibbet}). Closed: the cage hangs from its chain, solid floor,
 * door latch, the jar lit. Opened (O1): the floor hangs straight down from its rear hinge, the cage a few degrees askew, the jar dark.
 * Smashed: the post leans, the arm is a stub with the chain hanging, the cage lies burst beside the cart, the jar a stub, loose bars about.
 * The renderer gives the sway (degrees about the sketch's x and z axes, from the cart's own motion).
 */
public final class GibbetCartModel {
    /** The opened cage's rest angle about the chain (the sketch's {@code sway - 7}, with its z part 0.4 of x). */
    private static final float ASKEW_DEG = -7.0F;
    private static final float Z_PART = 0.4F;
    /** The smashed post's lean, the sketch's (-7, 0, 5) about its foot, as the part's x and z angles. */
    private static final float LEAN_X_DEG = -7.0F;
    private static final float LEAN_Z_DEG = -5.0F;

    private final ModelPart root;
    private final ModelPart jarLit;
    private final ModelPart jarDark;
    private final ModelPart jarCaps;
    private final ModelPart jarBroken;
    private final ModelPart mast;
    private final ModelPart armFull;
    private final ModelPart armStub;
    private final ModelPart chainStub;
    private final ModelPart hang;
    private final ModelPart floorSolid;
    private final ModelPart frame;
    private final ModelPart trap;
    private final ModelPart latch;
    private final ModelPart pennant;
    private final ModelPart burst;
    private final ModelPart ruin;
    private final ModelPart wheelL;
    private final ModelPart wheelR;
    private final ModelPart pole;

    public GibbetCartModel(ModelPart root) {
        this.root = root;
        this.jarLit = root.getChild("jar_lit");
        this.jarDark = root.getChild("jar_dark");
        this.jarCaps = root.getChild("jar_caps");
        this.jarBroken = root.getChild("jar_broken");
        this.mast = root.getChild("mast");
        this.armFull = mast.getChild("arm_full");
        this.armStub = mast.getChild("arm_stub");
        this.chainStub = mast.getChild("chain_stub");
        this.hang = root.getChild("hang");
        ModelPart cage = hang.getChild("cage");
        this.floorSolid = cage.getChild("floor_solid");
        this.frame = cage.getChild("frame");
        this.trap = cage.getChild("trap");
        this.latch = cage.getChild("latch");
        this.pennant = root.getChild("pennant");
        this.burst = root.getChild("burst");
        this.ruin = root.getChild("ruin");
        this.wheelL = root.getChild("wheel_l");
        this.wheelR = root.getChild("wheel_r");
        this.pole = root.getChild("pole");
    }

    public static LayerDefinition createLayer() {
        return GibbetCartParts.create();
    }

    /**
     * Sets what each state shows. {@code swayX} and {@code swayZ} are degrees about the sketch's x and z axes at the chain's top (positive x
     * swings the cage toward the back); the part's z angle is the sketch's negated.
     */
    public void pose(int state, float swayX, float swayZ) {
        pose(state, swayX, swayZ, 0.0F, 0.0F, 0.0F);
    }

    /**
     * As {@link #pose(int, float, float)}, with the wheels' turn and the bed's tilt. {@code rollLeft} and {@code rollRight} are radians
     * rolled forward by the wheel on the cart's own left and right (looking along the pole). {@code pitch} is the radians the renderer
     * has tipped the whole cart nose up about its axle: the cage hangs from a chain, so it is turned back by as much and stays plumb.
     */
    public void pose(int state, float swayX, float swayZ, float rollLeft, float rollRight, float pitch) {
        pose0(state, swayX, swayZ);
        // forward is the model's -z and up its -y, so a wheel whose top goes forward turns by a positive x angle; the part named
        // wheel_r sits at the model's +x, which is the cart's own left (the renderer mirrors x)
        wheelR.xRot = rollLeft;
        wheelL.xRot = rollRight;
        hang.xRot += pitch;
        pole.xRot = 0.0F;
        pole.zScale = 1.0F;
    }

    /**
     * After {@code pose}: the pole turned up at its hinge by {@code turn} radians against the bed and stretched along its length, so its
     * pin stays in the ring under the ravager ({@code CartRide.pole}). The pole runs along the model's -z, so up is a negative x angle.
     */
    public void hitch(float turn, float stretch) {
        pole.xRot = -turn;
        pole.zScale = stretch;
    }

    private void pose0(int state, float swayX, float swayZ) {
        boolean closed = state == 0;
        boolean opened = state == 1;
        boolean smashed = state >= 2;
        jarLit.visible = closed;
        jarDark.visible = opened;
        jarCaps.visible = !smashed;
        jarBroken.visible = smashed;
        armFull.visible = !smashed;
        armStub.visible = smashed;
        chainStub.visible = smashed;
        mast.xRot = smashed ? LEAN_X_DEG * Deg.RAD : 0.0F;
        mast.zRot = smashed ? LEAN_Z_DEG * Deg.RAD : 0.0F;
        hang.visible = !smashed;
        pennant.visible = !smashed;
        burst.visible = smashed;
        ruin.visible = smashed;
        floorSolid.visible = closed;
        latch.visible = closed;
        frame.visible = opened;
        trap.visible = opened;
        float ax = swayX + (opened ? ASKEW_DEG : 0.0F);
        float az = swayZ + (opened ? ASKEW_DEG * Z_PART : 0.0F);
        hang.xRot = ax * Deg.RAD;
        hang.zRot = -az * Deg.RAD;
    }

    public void render(PoseStack pose, VertexConsumer consumer, int light, int overlay) {
        root.render(pose, consumer, light, overlay, -1);
    }

    private static final class Deg {
        static final float RAD = (float) (Math.PI / 180.0);
    }
}
