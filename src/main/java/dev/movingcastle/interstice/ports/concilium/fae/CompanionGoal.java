package dev.movingcastle.interstice.ports.concilium.fae;

import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * C4c: the companion fae follows its owner like a tame wolf and helps in a fight (K4): bolt at the foe every 40 ticks, ward on the
 * owner when hurt. It ends the day itself (TERM) and discards itself when its owner is gone or the record names another fae.
 */
public class CompanionGoal extends Goal {
    /** PROVISIONAL(c4c-companion-ward): the least gap between two wards on the owner, in ticks. */
    public static final int WARD_GAP_TICKS = 200;
    private static final int BOLT_GAP_TICKS = 40;
    private static final double FOLLOW_SQR = 4.0 * 4.0;
    private static final double TELEPORT_SQR = 24.0 * 24.0;
    private static final double FOE_RANGE = 16.0;

    private final Fae fae;
    private final UUID ownerId;
    private ServerPlayer owner;
    private int ticks;
    private int lastWard = -WARD_GAP_TICKS;
    private LivingEntity foe;
    private boolean done;

    public CompanionGoal(Fae fae, UUID ownerId) {
        this.fae = fae;
        this.ownerId = ownerId;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return !done;
    }

    @Override
    public boolean canContinueToUse() {
        return !done;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        ticks++;
        if (fae.level().isClientSide || fae.getServer() == null) {
            return;
        }
        if (ticks % 20 == 1 && !check()) {
            return;
        }
        if (owner == null) {
            return;
        }
        double d2 = fae.distanceToSqr(owner);
        if (d2 > TELEPORT_SQR) {
            FaeCompanion.teleportNear(fae, owner);
        } else if (d2 > FOLLOW_SQR) {
            if (ticks % 10 == 0 || fae.getNavigation().isDone()) {
                fae.getNavigation().moveTo(owner, 1.2);
            }
        } else if (d2 < 9.0) {
            fae.getNavigation().stop();
        }
        if (ticks % 10 == 0) {
            foe = findFoe();
            fae.setTarget(foe);
        }
        if (foe != null && !foe.isAlive()) {
            foe = null;
            fae.setTarget(null);
        }
        fae.getLookControl().setLookAt(foe != null ? foe : owner);
        if (foe != null && ticks % BOLT_GAP_TICKS == 0) {
            fae.castMove("bolt", foe);
        }
        if (owner.hurtTime > 0 && ticks - lastWard >= WARD_GAP_TICKS && fae.castMove("ward", owner)) {
            lastWard = ticks;
        }
    }

    /** Every 20 ticks: owner present and the record still ours, else discard; day over, else end it. False when the goal is finished. */
    private boolean check() {
        // the fae's own level: a player in another level (or offline) is simply not found, which is the discard case
        owner = fae.level().getPlayerByUUID(ownerId) instanceof ServerPlayer sp ? sp : null;
        if (owner == null || !owner.isAlive() || owner.level() != fae.level()
                || !FaeBond.of(owner).companionUuid().equals(Optional.of(fae.getUUID()))) {
            done = true;
            fae.setTarget(null);
            fae.discard();
            return false;
        }
        if (FaeCompanion.now(fae.getServer()) >= FaeBond.of(owner).companionUntil()) {
            done = true;
            fae.setTarget(null);
            FaeCompanion.end(owner, fae, FaeCompanion.Reason.TERM);
            return false;
        }
        return true;
    }

    private LivingEntity findFoe() {
        return findFoe(fae, owner);
    }

    /** The owner's foe: what last hurt them, else the nearest mob within 16 blocks that targets them. Shared with {@link SummonedGoal}. */
    static LivingEntity findFoe(Fae fae, ServerPlayer owner) {
        LivingEntity last = owner.getLastHurtByMob();
        if (last != null && last != fae && last.isAlive() && fae.distanceToSqr(last) <= FOE_RANGE * FOE_RANGE) {
            return last;
        }
        Mob best = null;
        double bestD = Double.MAX_VALUE;
        for (Mob m : fae.level().getEntitiesOfClass(Mob.class, fae.getBoundingBox().inflate(FOE_RANGE),
                m -> m != fae && m.isAlive() && m.getTarget() == owner)) {
            double d = fae.distanceToSqr(m);
            if (d < bestD) {
                bestD = d;
                best = m;
            }
        }
        return best;
    }
}
