package dev.movingcastle.interstice.ports.concilium.entity;

import dev.movingcastle.thaumicconcilium.entity.mob.CrimsonBulwark;
import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import dev.movingcastle.thaumicconcilium.registry.TCSounds;
import java.util.EnumSet;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * The Alarm hunter's lunge at an escaping fae (C4b part 2, design note item 5): walk at it; within {@link #TRIGGER} blocks stop and
 * wind up {@link #WINDUP} ticks standing still and facing it; leap toward it ({@link #LEAP_SPEED}) with one hit on contact; then
 * {@link #RECOVERY} ticks of doing nothing. One lunge per Alarm, no re-cage, and the leash ({@link CaravanEscortGoal#LEASH}) ends it.
 * Runs only on the Alarm's hunter while the quarry is a fae. Priority 1; MOVE, JUMP and LOOK.
 */
public class EscortLungeGoal extends Goal {
    /** PROVISIONAL(c4b-lunge): ticks of windup, standing still and facing the fae. */
    public static final int WINDUP = 15;
    /** PROVISIONAL(c4b-lunge): ticks of recovery after the leap. */
    public static final int RECOVERY = 30;
    /** PROVISIONAL(c4b-lunge): distance at which the approach stops and the windup begins. */
    public static final double TRIGGER = 3.0;
    /** PROVISIONAL(c4b-lunge): the leap's horizontal speed (blocks per tick) and its small upward part. */
    public static final double LEAP_SPEED = 0.9;
    public static final double LEAP_UP = 0.3;
    private static final int LEAP_MAX_TICKS = 12;

    private enum Phase { APPROACH, WINDUP, LEAP, RECOVER }

    private final PathfinderMob mob;
    private final CaravanEscortGoal.CageRef ref;
    private Phase phase = Phase.APPROACH;
    private int ticks;
    private boolean hit;
    private boolean finished;
    /** Game times of the last windup and leap, and the hits landed, for the tests. */
    public long windupAt = -1L;
    public long leapAt = -1L;
    public int hits;
    /** Test hook: the least distance to the fae seen during the last leap, and the ticks it lasted. */
    public double leapMin = Double.MAX_VALUE;
    public int leapTicks;

    public EscortLungeGoal(PathfinderMob mob) {
        this.mob = mob;
        this.ref = new CaravanEscortGoal.CageRef(mob);
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
    }

    /** The look hook: the windup begins (the telegraph: {@code docs/consults/concilium-c4b-captor-look.md}). Sets the synced phase and plays the wind-up sound. */
    public static void onWindup(PathfinderMob bulwark, LivingEntity fae) {
        setPhase(bulwark, CrimsonBulwark.LUNGE_WINDUP);
        bulwark.level().playSound(null, bulwark.getX(), bulwark.getY(), bulwark.getZ(), TCSounds.BULWARK_WINDUP.get(),
                SoundSource.HOSTILE, 1.0F, 1.0F);
    }

    /** The look hook: the leap begins. Sets the synced phase. */
    public static void onLeap(PathfinderMob bulwark, LivingEntity fae) {
        setPhase(bulwark, CrimsonBulwark.LUNGE_LEAP);
    }

    private static void setPhase(PathfinderMob mob, byte phase) {
        if (mob instanceof CrimsonBulwark b) {
            b.setLungePhase(phase);
        }
    }

    /** Called by the escort goal outside Alarm: the next Alarm may lunge again. */
    void reset() {
        finished = false;
    }

    private Fae fae() {
        FaeCage c = ref.get();
        return c != null && c.quarryEntity() instanceof Fae f && f.isAlive() ? f : null;
    }

    /** Whether this goal should run (or run again): the Alarm's hunter, a living fae quarry, inside the leash, not yet lunged. */
    boolean wantsToRun() {
        FaeCage c = ref.get();
        if (c == null || !c.playerNear() || !mob.isAlive()) {
            return false;
        }
        if (c.state() != CaptorState.ALARM) {
            finished = false;
            return false;
        }
        return !finished && mob.getUUID().equals(c.hunter()) && fae() != null
                && mob.distanceToSqr(c) <= CaravanEscortGoal.LEASH * CaravanEscortGoal.LEASH;
    }

    @Override
    public boolean canUse() {
        return wantsToRun();
    }

    @Override
    public boolean canContinueToUse() {
        FaeCage c = ref.get();
        if (c == null || !c.playerNear() || !mob.isAlive() || mob.distanceToSqr(c) > CaravanEscortGoal.LEASH * CaravanEscortGoal.LEASH) {
            return false;
        }
        if (phase == Phase.RECOVER) {
            return ticks < RECOVERY;
        }
        return c.state() == CaptorState.ALARM && fae() != null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        phase = Phase.APPROACH;
        ticks = 0;
        hit = false;
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        if (phase != Phase.APPROACH) {
            finished = true;   // a lunge that began is spent, however it ended
        }
        phase = Phase.APPROACH;
        setPhase(mob, CrimsonBulwark.LUNGE_NONE);
    }

    @Override
    public void tick() {
        Fae fae = fae();
        long now = mob.level().getGameTime();
        switch (phase) {
            case APPROACH -> {
                if (fae == null) {
                    return;
                }
                mob.getLookControl().setLookAt(fae, 30.0F, 30.0F);
                if (mob.distanceTo(fae) <= TRIGGER) {
                    mob.getNavigation().stop();
                    phase = Phase.WINDUP;
                    ticks = 0;
                    windupAt = now;
                    onWindup(mob, fae);
                } else if (mob.getNavigation().isDone() || now % 10 == 0) {
                    mob.getNavigation().moveTo(fae, 1.0);
                }
            }
            case WINDUP -> {
                if (fae == null) {
                    return;
                }
                mob.getNavigation().stop();
                mob.getLookControl().setLookAt(fae, 60.0F, 60.0F);
                if (++ticks >= WINDUP) {
                    Vec3 d = new Vec3(fae.getX() - mob.getX(), 0.0, fae.getZ() - mob.getZ());
                    d = d.lengthSqr() < 1.0E-6 ? Vec3.ZERO : d.normalize();
                    mob.setDeltaMovement(d.x * LEAP_SPEED, LEAP_UP, d.z * LEAP_SPEED);
                    mob.hasImpulse = true;
                    phase = Phase.LEAP;
                    ticks = 0;
                    hit = false;
                    leapAt = now;
                    onLeap(mob, fae);
                }
            }
            case LEAP -> {
                ticks++;
                leapTicks = ticks;
                if (fae != null) {
                    leapMin = Math.min(leapMin, mob.distanceTo(fae));
                }
                if (!hit && fae != null && mob.getBoundingBox().inflate(0.4).intersects(fae.getBoundingBox())) {
                    mob.doHurtTarget(fae);   // the one hit of this lunge
                    hit = true;
                    hits++;
                }
                if (hit || ticks >= LEAP_MAX_TICKS || (ticks > 2 && mob.onGround())) {
                    phase = Phase.RECOVER;
                    setPhase(mob, CrimsonBulwark.LUNGE_RECOVERY);
                    ticks = 0;
                    finished = true;
                }
            }
            case RECOVER -> {
                ticks++;
                mob.getNavigation().stop();
            }
        }
    }
}
