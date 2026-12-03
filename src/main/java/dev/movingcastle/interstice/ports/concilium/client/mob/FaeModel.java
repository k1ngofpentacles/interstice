package dev.movingcastle.interstice.ports.concilium.client.mob;

import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;

/**
 * The Small Folk's body A, the wick (C4b look 1): about 14 pixels tall, standing on the 0.5 x 0.9 box. Legs 1x4x1, body 3x5x2,
 * head 5x5x5, arms 1x5x1, ears 1 wide laid back, a rag over the back and two front strips leaving the chest slit (1 wide, 3 tall),
 * the iron collar with its gold tag, the ankle shackle with two trailing links (only out of the cage), and one render-only
 * instrument, each in its own place and its own colour so they read apart (a pale reed pipe across the small of the back, a
 * brass-belled chime upright in the right hand, a dark iron jaw harp hung at the left hip; no items). Texture
 * 64x64, drawn by {@code tools/gen_c4b_fae_art.py}, whose UV boxes mirror this class. Only a walk swing and the head turn move.
 * The instruments' wind-up and release keys wait on Castle Lib's {@code CastHand.INSTRUMENT} and the smooth-joint rig (lq-214).
 */
public final class FaeModel extends HierarchicalModel<Fae> {
    /** Where each instrument rides at rest, in the body's pixels (0 = the collar, 5 = the hip, the ground is at 9). */
    static final float PIPE_Y = 3.6F, PIPE_TILT = 0.35F, HARP_Y = 2.2F;
    /** The harp is modelled in half pixels: iron half a pixel thick reads as metal, a whole pixel as a plank. */
    static final float HARP_SCALE = 0.5F;

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightLeg;
    private final ModelPart leftLeg;
    private final ModelPart shackle;
    private final ModelPart links;
    private final ModelPart pipe;
    private final ModelPart chime;
    private final ModelPart harp;
    private final ModelPart pipeSling;
    private final ModelPart harpThong;

    public FaeModel(ModelPart root) {
        super(RenderType::entityCutoutNoCull);
        this.root = root;
        this.head = root.getChild("head");
        this.rightArm = root.getChild("right_arm");
        this.leftArm = root.getChild("left_arm");
        this.rightLeg = root.getChild("right_leg");
        this.leftLeg = root.getChild("left_leg");
        this.shackle = leftLeg.getChild("shackle");
        this.links = root.getChild("links");
        ModelPart body = root.getChild("body");
        this.pipe = body.getChild("pipe");
        this.harp = body.getChild("harp");
        this.pipeSling = body.getChild("pipe_sling");
        this.harpThong = body.getChild("harp_thong");
        this.chime = rightArm.getChild("chime");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 10).addBox(-1.5F, 0.0F, -1.0F, 3, 5, 2)
                .texOffs(10, 10).addBox(-2.0F, 0.0F, 1.0F, 4, 5, 1)            // the rag over the back
                .texOffs(20, 10).addBox(-1.5F, 0.0F, -2.0F, 1, 5, 1)           // the two front strips, the slit between them
                .texOffs(20, 10).addBox(0.5F, 0.0F, -2.0F, 1, 5, 1)
                .texOffs(0, 17).addBox(-2.0F, 0.0F, -1.5F, 4, 1, 3)            // the iron collar
                .texOffs(14, 17).addBox(-0.5F, 1.0F, -2.0F, 1, 1, 1),         // its gold tag
                PartPose.offset(0.0F, 15.0F, 0.0F));

        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2.5F, -5.0F, -2.5F, 5, 5, 5), PartPose.offset(0.0F, 15.0F, 0.0F));
        // ears laid back along the head, tips a little out and down
        head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(28, 0).mirror().addBox(-1.0F, -1.0F, 0.0F, 1, 2, 4),
                PartPose.offsetAndRotation(-2.5F, -3.5F, 0.5F, -0.25F, -0.23F, 0.0F));
        head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(28, 0).addBox(0.0F, -1.0F, 0.0F, 1, 2, 4),
                PartPose.offsetAndRotation(2.5F, -3.5F, 0.5F, -0.25F, 0.23F, 0.0F));

        CubeListBuilder arm = CubeListBuilder.create().texOffs(24, 0).addBox(-0.5F, 0.0F, -0.5F, 1, 5, 1);
        PartDefinition rightArm = root.addOrReplaceChild("right_arm", arm, PartPose.offset(-2.0F, 15.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(24, 0).mirror().addBox(-0.5F, 0.0F, -0.5F, 1, 5, 1),
                PartPose.offset(2.0F, 15.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(20, 0).addBox(-0.5F, 0.0F, -0.5F, 1, 4, 1),
                PartPose.offset(-1.0F, 20.0F, 0.0F));
        PartDefinition leftLeg = root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(20, 0).mirror().addBox(-0.5F, 0.0F, -0.5F, 1, 4, 1),
                PartPose.offset(1.0F, 20.0F, 0.0F));
        // the broken shackle: a ring at the left ankle, two links trailing behind on the ground (the links are dropped first if it does not fit)
        leftLeg.addOrReplaceChild("shackle", CubeListBuilder.create().texOffs(30, 10).addBox(-1.0F, 3.0F, -1.0F, 2, 1, 2), PartPose.ZERO);
        root.addOrReplaceChild("links", CubeListBuilder.create()
                .texOffs(30, 13).addBox(0.5F, 23.0F, 1.5F, 1, 1, 2)
                .texOffs(30, 13).addBox(1.0F, 23.0F, 3.5F, 1, 1, 2), PartPose.ZERO);

        // reed pipe 1x1x9, pale, slung across the small of the back: it shows on both sides of the body, well under the ears
        // (lq-247: at 7 long and steeper its upper end sat beside the head and read as a third ear). Three finger holes on the
        // faces turned up and out, two dark bands, a pale bead at the end (hardly swollen: at 0.2 it was a white cube at the hip).
        body.addOrReplaceChild("pipe", CubeListBuilder.create()
                .texOffs(0, 22).addBox(-0.5F, -0.5F, -4.5F, 1, 1, 9)
                .texOffs(20, 22).addBox(-0.5F, -0.5F, -3.0F, 1, 1, 1, new CubeDeformation(0.15F))
                .texOffs(20, 22).addBox(-0.5F, -0.5F, 1.5F, 1, 1, 1, new CubeDeformation(0.15F))
                .texOffs(24, 22).addBox(-0.5F, -0.5F, 3.5F, 1, 1, 1, new CubeDeformation(0.06F)),
                PartPose.offsetAndRotation(0.0F, PIPE_Y, 2.7F, 0.0F, (float) (Math.PI / 2), PIPE_TILT));
        // jaw harp, modelled in HALF pixels (setupAnim draws the part at 0.5): hung by a thong at the left hip, flat against the
        // body and turned a little outward. A bow (5 x 4 with a hole), two arms 3 long, a brass tongue through the bow and
        // between the arms with a bent trigger at its end. About 5 pixels long in all; its foot stays 2 pixels off the ground
        // (lq-247: the old fork stuck 6 pixels down and forward from the belt and reached below the feet).
        body.addOrReplaceChild("harp", CubeListBuilder.create()
                .texOffs(0, 34).addBox(-0.5F, 0.0F, -0.5F, 1, 1, 1)             // the thong
                .texOffs(4, 34).addBox(-2.5F, 1.0F, -0.5F, 5, 1, 1)             // bow, top
                .texOffs(16, 34).addBox(-2.5F, 2.0F, -0.5F, 1, 2, 1)            // bow, sides
                .texOffs(16, 34).addBox(1.5F, 2.0F, -0.5F, 1, 2, 1)
                .texOffs(20, 34).addBox(-2.5F, 4.0F, -0.5F, 2, 1, 1)            // shoulders
                .texOffs(20, 34).addBox(0.5F, 4.0F, -0.5F, 2, 1, 1)
                .texOffs(26, 34).addBox(-1.5F, 5.0F, -0.5F, 1, 3, 1)            // arms
                .texOffs(26, 34).addBox(0.5F, 5.0F, -0.5F, 1, 3, 1)
                .texOffs(30, 34).addBox(-0.5F, 2.0F, -0.5F, 1, 7, 1, new CubeDeformation(-0.05F, 0.0F, 0.1F))   // the tongue
                .texOffs(34, 34).addBox(-0.5F, 9.0F, -1.5F, 1, 1, 2),          // its trigger, bent forward
                PartPose.offsetAndRotation(1.9F, HARP_Y, -2.35F, -0.12F, -0.4F, -0.12F));
        // What carries them (lq-247, the engineering rule: connections are visible and true). Both hang from the iron collar, so no
        // cord crosses the chest slit. The pipe: two hemp cords down the back from the collar to the pipe. The harp: a hemp thong
        // from the collar's front left corner down and forward to the harp's bow. Hemp by reference: the chime threads' texels.
        body.addOrReplaceChild("pipe_sling", CubeListBuilder.create()
                .texOffs(56, 22).addBox(-1.8F, 0.8F, 1.6F, 1, 3, 1, new CubeDeformation(-0.3F, 0.0F, -0.3F))
                .texOffs(56, 22).addBox(0.8F, 0.8F, 1.6F, 1, 3, 1, new CubeDeformation(-0.3F, 0.0F, -0.3F)), PartPose.ZERO);
        body.addOrReplaceChild("harp_thong", CubeListBuilder.create()
                .texOffs(52, 22).addBox(-0.5F, -0.25F, -0.5F, 1, 2, 1, new CubeDeformation(-0.3F, -0.2F, -0.3F)),
                PartPose.offsetAndRotation(1.9F, 0.9F, -1.6F, -0.56F, 0.0F, 0.0F));
        // bell chime: a stem 6 long up from the hand, a crossbar 7 wide, three brass bells on threads of unequal length
        rightArm.addOrReplaceChild("chime", CubeListBuilder.create()
                .texOffs(28, 22).addBox(-0.5F, -6.0F, -0.5F, 1, 6, 1)
                .texOffs(32, 22).addBox(-3.5F, -7.0F, -0.5F, 7, 1, 1)
                .texOffs(52, 22).addBox(-3.5F, -6.0F, -0.5F, 1, 2, 1)
                .texOffs(48, 22).addBox(-3.5F, -4.0F, -0.5F, 1, 1, 1, new CubeDeformation(0.25F))
                .texOffs(56, 22).addBox(-2.0F, -6.0F, -0.5F, 1, 3, 1)
                .texOffs(48, 22).addBox(-2.0F, -3.0F, -0.5F, 1, 1, 1, new CubeDeformation(0.25F))
                .texOffs(60, 22).addBox(2.0F, -6.0F, -0.5F, 1, 4, 1)
                .texOffs(48, 22).addBox(2.0F, -2.0F, -0.5F, 1, 1, 1, new CubeDeformation(0.25F)),
                PartPose.offsetAndRotation(0.0F, 5.0F, -0.5F, 0.0F, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(Fae fae, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        root.getAllParts().forEach(ModelPart::resetPose);
        head.yRot = netHeadYaw * ((float) Math.PI / 180F);
        head.xRot = headPitch * ((float) Math.PI / 180F);
        float swing = (float) Math.cos(limbSwing * 0.6662F) * 1.4F * limbSwingAmount;
        rightLeg.xRot = swing;
        leftLeg.xRot = -swing;
        leftArm.xRot = swing * 0.8F;
        int instrument = fae.getInstrument();
        pipe.visible = instrument == Fae.INSTRUMENT_PIPE;
        chime.visible = instrument == Fae.INSTRUMENT_CHIME;
        harp.visible = instrument == Fae.INSTRUMENT_HARP;
        harp.xScale = harp.yScale = harp.zScale = HARP_SCALE;
        pipeSling.visible = pipe.visible;
        harpThong.visible = harp.visible;
        // the chime hand holds it upright a little forward and swings less
        rightArm.xRot = chime.visible ? -0.45F + swing * -0.2F : -swing * 0.8F;
        boolean caged = fae.isCaged();
        shackle.visible = !caged;
        links.visible = !caged;
    }
}
