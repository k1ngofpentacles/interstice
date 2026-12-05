package dev.movingcastle.interstice.fluxbrain.body.sable;

import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import dev.movingcastle.interstice.fluxbrain.OrganBlock;
import dev.movingcastle.interstice.fluxbrain.fin.FinTuning;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import org.joml.Quaterniond;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.physics.mass.MassData;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.physics.config.dimension_physics.DimensionPhysicsData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;

/**
 * The heart as a Sable block-entity actor (F3). Only created when Sable is loaded (through {@link HeartShips}); Sable
 * calls it only while the heart sits on a ship, so a heart on land costs nothing. Sable calls, all in the sub-level's own
 * frame for impulses and in the world frame for velocities (Sable's lift code does the same, BlockSubLevelLiftProvider.java:86-96):
 * <ul>
 * <li>{@code sable$tick(ServerSubLevel)} once a tick (BlockEntitySubLevelActor.java:9, SubLevelPhysicsSystem.java:138-139):
 * feeds the ship state machine of {@link HeartBlockEntity#shipTick}.</li>
 * <li>{@code sable$physicsTick(ServerSubLevel, RigidBodyHandle, double)} per physics step (BlockEntitySubLevelActor.java:12,
 * ServerSubLevel.java:182-187): no takeoff with a fin missing, and weaker flight in the air.</li>
 * <li>{@code RigidBodyHandle.getLinearVelocity/getAngularVelocity(Vector3d)} (:92,:96, world frame),
 * {@code applyLinearAndAngularImpulse(Vector3dc, Vector3dc)} (:66, ship frame), {@code getMassTracker()}
 * (ServerSubLevel.java:337) with {@code getMass()} and {@code getInertiaTensor()} (MassData.java:9,13),
 * {@code Pose3d.transformNormalInverse(Vector3d)} (world to ship frame), {@code DimensionPhysicsData.getGravity(Level)}.</li>
 * </ul>
 * The numbers are {@link FinTuning} (PROVISIONAL(fin-loss-turn), PROVISIONAL(fin-loss-pull)).
 */
public final class HeartShipActor extends HeartBlockEntity implements BlockEntitySubLevelActor {
    /**
     * PROVISIONAL(starve-sag): while airborne and starving the bow settles to this many degrees nose-down (sheet d
     * {@code sag=9.0}, the same number as {@code band_tints.json}); a soft pitch spring and damper, no fall. KP in 1/s^2
     * (a spring), KD in 1/s (about critical, 2 * sqrt(KP)).
     */
    static final double STARVE_SAG_DEG = 9.0;
    static final double SAG_KP = 3.0;
    static final double SAG_KD = 3.5;
    /** The sag acted on the ship and the bow has not yet come level again after the band changed. */
    private boolean sagged;
    private boolean haveLast;
    private double lastPostVy;

    public HeartShipActor(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    /** F7f: the world pin (a fixed constraint between the static world and the ship), or null. */
    private FixedConstraintHandle pin;

    /**
     * F7f: pins the ship at its current pose with a fixed constraint to the static world, the way Simulated's physics staff
     * locks a ship (PhysicsStaffServerHandler.java:88-95: {@code addConstraint(null, ship, new FixedConstraintConfiguration(
     * pose.position(), pose.rotationPoint(), pose.orientation()))}). The anchor is the ship's rotation point in the world.
     */
    @Override
    public boolean holdShip(boolean on) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel sl)) {
            return false;
        }
        if (!on) {
            dropPin();
            return false;
        }
        if (pin != null && pin.isValid()) {
            return true;
        }
        if (!(Sable.HELPER.getContaining(sl, worldPosition) instanceof ServerSubLevel ship)) {
            return false;
        }
        Pose3d pose = ship.logicalPose();
        pin = (FixedConstraintHandle) SubLevelContainer.getContainer(sl).physicsSystem().getPipeline().addConstraint(null, ship,
                new FixedConstraintConfiguration(new Vector3d(pose.position()), new Vector3d(pose.rotationPoint()),
                        new Quaterniond(pose.orientation())));
        return pin != null;
    }

    /** F7f: world height at which the ship pins itself (NaN: none). */
    private double holdAtY = Double.NaN;

    @Override
    public void holdWhenAbove(double y) {
        holdAtY = y;
    }

    private void dropPin() {
        holdAtY = Double.NaN;
        FixedConstraintHandle p = pin;
        pin = null;
        if (p != null && p.isValid()) {
            p.remove();
        }
    }

    @Override
    public void onChunkUnloaded() {
        dropPin();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        dropPin();
        super.setRemoved();
    }

    @Override
    public void sable$tick(ServerSubLevel ship) {
        if (pin != null && !pin.isValid()) {
            pin = null;   // the ship went away under the pin
        }
        Pose3d pose = ship.logicalPose();
        if (holdAtY == holdAtY && pose.position().y() >= holdAtY) {
            holdAtY = Double.NaN;
            holdShip(true);
        }
        var bb = ship.getPlot().getBoundingBox();
        shipTick(pose.position().x(), pose.position().y(), pose.position().z(), (bb.maxY() - bb.minY() + 1) / 2.0);
    }

    /**
     * A soft pitch spring toward {@code degDown} nose-down (angular impulse {@code I * alpha * dt}, in the ship frame like the
     * other terms here). Returns true while the bow is still off the target by more than half a degree (or moving).
     */
    private boolean sag(ServerSubLevel ship, RigidBodyHandle handle, double degDown, double dt) {
        MassData mass = ship.getMassTracker();
        if (mass.isInvalid()) {
            return false;
        }
        Pose3d pose = ship.logicalPose();
        Direction f = getBlockState().getValue(OrganBlock.FACING);
        Vector3d bow = new Vector3d(f.getStepX(), 0.0, f.getStepZ());
        pose.transformNormal(bow);                                   // the bow in the world frame
        double pitch = Math.asin(Math.max(-1.0, Math.min(1.0, bow.y)));   // positive: bow up
        double err = pitch + Math.toRadians(degDown);
        Vector3d axis = new Vector3d(0.0, 1.0, 0.0).cross(bow.x, 0.0, bow.z);   // up x bow: turning about it drops the bow
        double len = axis.length();
        if (len < 1e-6) {
            return false;
        }
        axis.div(len);
        double wa = handle.getAngularVelocity(new Vector3d()).dot(axis);
        double alpha = SAG_KP * err - SAG_KD * wa;
        var inertia = mass.getInertiaTensor();
        Vector3d ang = axis.mul(alpha * 0.5 * (inertia.m00() + inertia.m22()) * dt);
        pose.transformNormalInverse(ang);
        handle.applyLinearAndAngularImpulse(new Vector3d(), ang);
        return Math.abs(err) > Math.toRadians(0.5) || Math.abs(wa) > 0.01;
    }

    @Override
    public void sable$physicsTick(ServerSubLevel ship, RigidBodyHandle handle, double dt) {
        int mp = missingPort();
        int ms = missingStarboard();
        boolean air = airborne();
        if (air && "starving".equals(band())) {
            sag(ship, handle, STARVE_SAG_DEG, dt);
            sagged = true;
        } else if (sagged) {
            sagged = sag(ship, handle, 0.0, dt);   // the band changed: back to level, then nothing more is done
        }
        if (!air && mp + ms == 0) {
            return;   // grounded and whole: nothing to read, nothing to do
        }
        Pose3d pose = ship.logicalPose();
        Vector3d w = handle.getAngularVelocity(new Vector3d());
        pose.transformNormalInverse(w);
        noteYawRate(w.y);
        if (mp + ms == 0) {
            return;
        }
        MassData mass = ship.getMassTracker();
        if (mass.isInvalid()) {
            return;
        }
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        double g = DimensionPhysicsData.getGravity(ship.getLevel()).length();
        // Sable applies the queued lift after the actors run, so the speed the lift adds this step is estimated from the last:
        // what we saw now minus what we left after our last cancel (only while grounded with a fin missing)
        double gain = haveLast && !air ? Math.max(0.0, v.y - lastPostVy) : 0.0;
        FinTuning.Terms t = FinTuning.get().flight(mp, ms, air, mass.getMass(), mass.getInertiaTensor().m11(), g, v.y, gain, w.y, dt);
        haveLast = !air;
        lastPostVy = v.y + t.liftCancel() / mass.getMass();
        if (t.isNone()) {
            return;
        }
        Vector3d lin = new Vector3d(0.0, t.liftCancel(), 0.0);
        pose.transformNormalInverse(lin);
        Direction right = getBlockState().getValue(OrganBlock.FACING).getClockWise();
        lin.add(right.getStepX() * t.side(), 0.0, right.getStepZ() * t.side());
        handle.applyLinearAndAngularImpulse(lin, new Vector3d(0.0, t.yaw(), 0.0));
    }
}
