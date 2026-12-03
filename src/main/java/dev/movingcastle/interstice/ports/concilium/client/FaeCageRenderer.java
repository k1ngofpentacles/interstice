package dev.movingcastle.interstice.ports.concilium.client;

import dev.movingcastle.interstice.ports.concilium.client.CModelLayers;
import dev.movingcastle.interstice.ports.concilium.ConciliumContent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.movingcastle.interstice.ports.concilium.client.mob.CartRide;
import dev.movingcastle.interstice.ports.concilium.client.mob.GibbetCartModel;
import dev.movingcastle.interstice.ports.concilium.entity.FaeCage;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/**
 * The fae cage cart as the gibbet cart (C4b look 2): {@link GibbetCartModel} on {@code gibbet_cart.png}, and a second pass of
 * {@code gibbet_cart_glow.png} with {@link RenderType#eyes} (the lantern always, the jar while closed), as the fae's slit is drawn.
 * <p>The cage's yaw points it at its ravager ({@code FaeCage.tow}: yRot = atan2(dz, dx) - 90 degrees, so the entity's +z, the front with
 * the pole, is the way to the ravager); the model is drawn in the entity's local space turned by 180 - yaw, as every entity model is.
 * <p>Sway, client only: the cage swings a few degrees on its chain from the cart's own motion (position now minus position at the last
 * draw, smoothed over partial-tick time), lagging behind a start and leaning out of a turn, and eases back to rest when the cart is parked.
 * <p>The ride, client only as well (lq-247, {@link CartRide}): the wheels turn by the distance the cart has gone, the outer one further
 * in a turn; the drawn height is eased after a step up or down, which the game takes in one tick; and the bed tips about the axle while
 * the ravager that carries the pole stands higher or lower than the wheels. The caged fae is moved along ({@link #riderShift}).
 * Going up a step the cart rises before it gets there: once a client tick a moving, drawn cart looks {@link CartRide#STEP_REACH}
 * ahead for a step the game is about to lift it onto, and climbs with the ground it covers, so no wheel is drawn inside the step.
 * The pole is hinged on the bed and turned to the iron ring under the ravager's girth strap, so the two stay joined when their
 * heights differ. Nothing is synced, nothing ticks: the figures live in a weak map and are only touched when the cart is drawn.
 */
public class FaeCageRenderer extends EntityRenderer<FaeCage> {
    private static final ResourceLocation TEXTURE = ConciliumContent.id("textures/entity/gibbet_cart.png");
    private static final ResourceLocation GLOW = ConciliumContent.id("textures/entity/gibbet_cart_glow.png");
    /** Degrees of lean per block per tick of speed (a ravager's walk is about 0.2 to 0.3). */
    private static final float SWAY_DEG_PER_SPEED = 14.0F;
    private static final float SWAY_MAX_DEG = 6.0F;
    /** The little roll while it is moving, in degrees, and its speed in radians per tick. */
    private static final float BOB_DEG = 0.8F;
    private static final float BOB_RATE = 0.45F;
    /** The share of the gap to the target closed per tick. */
    private static final float EASE = 0.12F;

    private final GibbetCartModel model;
    private static final Map<FaeCage, Sway> SWAYS = new WeakHashMap<>();

    public FaeCageRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new GibbetCartModel(context.bakeLayer(CModelLayers.GIBBET_CART));
        this.shadowRadius = 0.9F;
    }

    /** The strike box is one block wide but the cart is four long with its pole: cull on a box that holds all of it. */
    @Override
    public boolean shouldRender(FaeCage cage, Frustum frustum, double camX, double camY, double camZ) {
        return frustum.isVisible(cage.getBoundingBox().inflate(2.8, 0.5, 2.8));
    }

    @Override
    public void render(FaeCage cage, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        int state = cage.openState();
        Sway s = SWAYS.computeIfAbsent(cage, c -> new Sway());
        s.update(cage, yaw, partialTick);
        float pitch = state >= 2 ? 0.0F : s.pitch;   // a smashed cart lies where it fell: its wreck is not tipped
        s.shift(yaw, pitch);
        model.pose(state, s.ax, s.az, s.rollLeft, s.rollRight, pitch);
        if (s.hitched && state < 2) {
            CartRide.pole(s.ringRise, s.ringAhead, pitch, s.pole);
            model.hitch(s.pole[0], s.pole[1]);
        }
        pose.pushPose();
        pose.translate(0.0F, s.lift, 0.0F);
        pose.mulPose(Axis.YP.rotationDegrees(180.0F - yaw));
        pose.scale(-1.0F, -1.0F, 1.0F);
        pose.translate(0.0F, -1.501F, 0.0F);
        if (pitch != 0.0F) {   // about the axle; the model's y runs down from 1.5 at the ground
            float axle = 1.5F - CartRide.AXLE_HEIGHT;
            pose.translate(0.0F, axle, 0.0F);
            pose.mulPose(Axis.XP.rotation(-pitch));
            pose.translate(0.0F, -axle, 0.0F);
        }
        model.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        model.render(pose, buffers.getBuffer(RenderType.eyes(GLOW)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(cage, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(FaeCage cage) {
        return TEXTURE;
    }

    /**
     * Where a cart's last draw put the foot of its chain, against where the entity stands (world blocks): the caged fae is its own
     * entity and is drawn by its own renderer, which moves it by this so it stays in the cage. Null before the cart's first draw.
     */
    public static Vector3f riderShift(FaeCage cage) {
        Sway s = SWAYS.get(cage);
        return s == null ? null : s.shift;
    }

    /**
     * One cart's motion as drawn, and where it was at the last draw: the cage's smoothed sway (degrees about the cart's local x and
     * z), each wheel's turn, the eased height and the tilt ({@link CartRide}).
     */
    private static final class Sway {
        private boolean seen;
        private double lastX;
        private double lastZ;
        private float lastYaw;
        private float lastTime;
        private double axleY;
        private double tipY;
        float ax;
        float az;
        float rollLeft;
        float rollRight;
        /** Blocks the cart is drawn above where it stands: above zero just before a step up and while it settles after a step down. */
        float lift;
        /** Radians, nose up. */
        float pitch;
        final Vector3f shift = new Vector3f();
        /** The ravager is close enough to carry the pole; then how far ahead of the axle its ring is and how much higher than the drawn wheels. */
        boolean hitched;
        double ringAhead;
        double ringRise;
        final float[] pole = new float[2];
        /** The way it last went (unit, world x and z) and when; the client tick of the last look ahead and the step top it found. */
        private double wayX;
        private double wayZ;
        private float movedAt = Float.NEGATIVE_INFINITY;
        private long lookedAt = Long.MIN_VALUE;
        private double stepTop = Double.NaN;

        /** The chain's top swings back about the axle when the nose goes up; the cage under it hangs plumb. */
        void shift(float yaw, float drawnPitch) {
            float back = CartRide.HANG_ABOVE_AXLE * Mth.sin(drawnPitch);
            float rad = yaw * Mth.DEG_TO_RAD;
            shift.set(back * Mth.sin(rad), lift - CartRide.HANG_ABOVE_AXLE * (1.0F - Mth.cos(drawnPitch)), -back * Mth.cos(rad));
        }

        /** The height the pole's tip is carried at: the ravager's while it is close enough to pull, else the cart's own. */
        private double poleTip(FaeCage cage, float partialTick, double x, double y, double z) {
            int id = cage.ravagerId();
            Entity r = id >= 0 ? cage.level().getEntity(id) : null;
            hitched = false;
            if (r == null || !r.isAlive()) {
                return y;
            }
            double dx = Mth.lerp(partialTick, r.xo, r.getX()) - x;
            double dz = Mth.lerp(partialTick, r.zo, r.getZ()) - z;
            if (dx * dx + dz * dz > CartRide.HITCH_RANGE * CartRide.HITCH_RANGE) {
                return y;
            }
            hitched = true;
            ringAhead = Math.sqrt(dx * dx + dz * dz) - CartRide.RING_BEHIND;
            return Mth.lerp(partialTick, r.yo, r.getY());
        }

        /**
         * The height the wheels are heading for: the cart's own, or the top of a step it is about to be lifted onto. The game lifts
         * the cart only when its front meets the step; drawn from then on, the wheels were inside the step's corner on the way up
         * (the user: "fix the cart dip"). Looked up once a client tick, and only while the cart has moved in the last few ticks.
         */
        private double groundAhead(FaeCage cage, double y, float now) {
            if (now - movedAt > 4.0F) {
                stepTop = Double.NaN;
                return y;
            }
            Level level = cage.level();
            long tick = level.getGameTime();
            if (tick != lookedAt) {
                lookedAt = tick;
                stepTop = Double.NaN;
                AABB box = cage.getBoundingBox();
                AABB ahead = box.move(wayX * CartRide.STEP_REACH, 0.01, wayZ * CartRide.STEP_REACH);
                double top = Double.NEGATIVE_INFINITY;
                for (VoxelShape shape : level.getBlockCollisions(cage, ahead)) {
                    top = Math.max(top, shape.max(Direction.Axis.Y));
                }
                double rise = top - box.minY;
                if (rise > 0.01 && rise <= cage.maxUpStep() + 0.01 && level.noCollision(cage, ahead.move(0.0, rise, 0.0))) {
                    stepTop = top;
                }
            }
            return Double.isNaN(stepTop) ? y : Math.max(y, stepTop);
        }

        void update(FaeCage cage, float yaw, float partialTick) {
            float now = cage.level().getGameTime() + partialTick;
            double x = Mth.lerp(partialTick, cage.xo, cage.getX());
            double z = Mth.lerp(partialTick, cage.zo, cage.getZ());
            double y = Mth.lerp(partialTick, cage.yo, cage.getY());
            double tip = poleTip(cage, partialTick, x, y, z);
            if (!seen) {
                seen = true;
                lastX = x;
                lastZ = z;
                lastYaw = yaw;
                lastTime = now;
                axleY = y;
                tipY = tip;
                return;
            }
            float dt = now - lastTime;
            if (dt < 1.0E-3F) {
                return;   // a second draw in the same frame
            }
            float vx = 0.0F;
            float vz = 0.0F;
            if (dt <= 10.0F) {   // longer than half a second unseen counts as a fresh start: no jerk from the gap
                double wx = (x - lastX) / dt;
                double wz = (z - lastZ) / dt;
                double rad = yaw * Mth.DEG_TO_RAD;
                vx = (float) (wx * Mth.cos((float) rad) + wz * Mth.sin((float) rad));      // local +x
                vz = (float) (-wx * Mth.sin((float) rad) + wz * Mth.cos((float) rad));     // local +z, the way the pole points
                float turn = Mth.wrapDegrees(yaw - lastYaw);
                rollLeft = (rollLeft + CartRide.roll(vz * dt, turn, true)) % Mth.TWO_PI;
                rollRight = (rollRight + CartRide.roll(vz * dt, turn, false)) % Mth.TWO_PI;
                double travelled = Math.sqrt((x - lastX) * (x - lastX) + (z - lastZ) * (z - lastZ));
                if (travelled > 1.0E-4) {
                    wayX = (x - lastX) / travelled;
                    wayZ = (z - lastZ) / travelled;
                    movedAt = now;
                }
                axleY = CartRide.ride(axleY, groundAhead(cage, y, now), dt, travelled);
                tipY = CartRide.ease(tipY, tip, dt);
            } else {
                axleY = y;
                tipY = tip;
            }
            lastX = x;
            lastZ = z;
            lastYaw = yaw;
            lastTime = now;
            lift = (float) (axleY - y);
            ringRise = tip - axleY;
            pitch = CartRide.pitch(tipY, axleY);
            float speed = Mth.sqrt(vx * vx + vz * vz);
            float tx = Mth.clamp(vz * SWAY_DEG_PER_SPEED, -SWAY_MAX_DEG, SWAY_MAX_DEG);
            float tz = Mth.clamp(-vx * SWAY_DEG_PER_SPEED, -SWAY_MAX_DEG, SWAY_MAX_DEG);
            float bob = Math.min(1.0F, speed * 4.0F) * BOB_DEG * Mth.sin(now * BOB_RATE);
            float k = 1.0F - (float) Math.pow(1.0F - EASE, dt);
            ax += (tx + bob - ax) * k;
            az += (tz + bob * 0.4F - az) * k;
            if (speed == 0.0F && Math.abs(ax) < 0.01F && Math.abs(az) < 0.01F) {
                ax = 0.0F;
                az = 0.0F;
            }
        }
    }
}
