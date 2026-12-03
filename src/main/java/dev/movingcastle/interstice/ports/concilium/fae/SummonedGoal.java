package dev.movingcastle.interstice.ports.concilium.fae;

import dev.movingcastle.interstice.ports.concilium.ConciliumConfig;
import dev.movingcastle.thaumicconcilium.TCConfig;
import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * C4c part 3: a called fae. Opening ward on the caller, then the freed help's bolt every 40 ticks at the caller's foe; it leaves
 * (poof, discard, no refund) after the call's length, or when the caller is gone, dead, in another level or farther than 24 blocks.
 */
public class SummonedGoal extends Goal {
    private static final int BOLT_GAP_TICKS = 40;
    private static final double LEASH_SQR = 24.0 * 24.0;
    private static final double FOLLOW_SQR = 4.0 * 4.0;

    private final Fae fae;
    private final UUID callerId;
    private ServerPlayer caller;
    private int ticks;
    private boolean done;
    private LivingEntity foe;

    public SummonedGoal(Fae fae, UUID callerId) {
        this.fae = fae;
        this.callerId = callerId;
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
        if (fae.level().isClientSide) {
            return;
        }
        ticks++;
        caller = fae.level().getPlayerByUUID(callerId) instanceof ServerPlayer sp ? sp : null;
        if (caller == null || !caller.isAlive() || caller.level() != fae.level() || fae.distanceToSqr(caller) > LEASH_SQR
                || ticks > ConciliumConfig.KNOT_LENGTH.get()) {
            leave();
            return;
        }
        if (ticks == 1) {
            fae.castMove("ward", caller);
        }
        double d2 = fae.distanceToSqr(caller);
        if (d2 > FOLLOW_SQR) {
            if (ticks % 10 == 0 || fae.getNavigation().isDone()) {
                fae.getNavigation().moveTo(caller, 1.2);
            }
        } else if (d2 < 9.0) {
            fae.getNavigation().stop();
        }
        if (ticks % 10 == 0) {
            foe = CompanionGoal.findFoe(fae, caller);
            fae.setTarget(foe);
        }
        if (foe != null && !foe.isAlive()) {
            foe = null;
            fae.setTarget(null);
        }
        fae.getLookControl().setLookAt(foe != null ? foe : caller);
        if (foe != null && ticks % BOLT_GAP_TICKS == 0) {
            fae.castMove("bolt", foe);
        }
    }

    private void leave() {
        done = true;
        fae.setTarget(null);
        if (fae.level() instanceof ServerLevel level) {
            FaeCompanion.poof(level, fae.position().add(0.0, fae.getBbHeight() / 2.0, 0.0));
        }
        fae.discard();
    }
}
