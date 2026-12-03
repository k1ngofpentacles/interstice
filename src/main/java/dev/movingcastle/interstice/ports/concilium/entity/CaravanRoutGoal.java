package dev.movingcastle.interstice.ports.concilium.entity;

import java.util.ArrayList;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * The caravan ravager's rout (C4b part 1): while its cage is in ROUT it clears its target and walks away from the nearest player,
 * to loaded points about {@link #STEP} blocks off, re-picked on arrival, until no player is within {@link #SAFE} blocks or
 * {@link #ROUT_TICKS} pass; then it sets the cage to GUARD. Priority 1, MOVE. Idle cost: {@code canUse} reads a cached cage
 * reference (looked up at most every 20 ticks) and one enum compare.
 * <p>
 * Also holds the two gated vanilla target goals that {@link #attachTo} swaps in (see {@link GatedPlayerTarget},
 * {@link GatedHurtBy}).
 */
public class CaravanRoutGoal extends Goal {
    /** PROVISIONAL(c4b-rout): ticks a rout lasts at most. */
    public static final int ROUT_TICKS = 600;
    /** PROVISIONAL(c4b-rout): no player within this many blocks ends the rout. */
    public static final double SAFE = 32.0;
    /** PROVISIONAL(c4b-rout): how far off each step of the rout aims. */
    public static final int STEP = 16;
    /** PROVISIONAL(c4b-leash): the ravager may take a player as target only within this many blocks of its cage, in ALARM. */
    public static final double CHARGE_REACH = 6.0;

    private final PathfinderMob mob;
    private FaeCage cage;
    private long nextLookup;
    private int ticks;

    public CaravanRoutGoal(PathfinderMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    /** The mob's cage, re-looked-up at most every 20 ticks (null when gone or unloaded). */
    private FaeCage cage() {
        long now = mob.level().getGameTime();
        if (now >= nextLookup || (cage != null && cage.isRemoved())) {
            cage = CaravanLoopGoal.cageOf(mob);
            nextLookup = now + 20;
        }
        return cage;
    }

    /** Adds this goal and swaps the vanilla ravager's player target goal and hurt-by goal for the gated ones. Called once from {@code attach}. */
    public static void attachTo(PathfinderMob mob) {
        mob.goalSelector.addGoal(1, new CaravanRoutGoal(mob));
        if (!(mob instanceof Ravager)) {
            return;
        }
        for (WrappedGoal g : new ArrayList<>(mob.targetSelector.getAvailableGoals())) {
            Goal inner = g.getGoal();
            if (inner instanceof GatedPlayerTarget || inner instanceof GatedHurtBy) {
                return;
            }
        }
        for (WrappedGoal g : new ArrayList<>(mob.targetSelector.getAvailableGoals())) {
            Goal inner = g.getGoal();
            if (g.getPriority() == 3 && inner instanceof NearestAttackableTargetGoal<?>) {
                mob.targetSelector.removeGoal(inner);
                mob.targetSelector.addGoal(3, new GatedPlayerTarget(mob));
            } else if (g.getPriority() == 2 && inner instanceof HurtByTargetGoal) {
                mob.targetSelector.removeGoal(inner);
                mob.targetSelector.addGoal(2, new GatedHurtBy(mob).setAlertOthers());
            }
        }
    }

    @Override
    public boolean canUse() {
        FaeCage c = cage();
        return c != null && c.state() == CaptorState.ROUT && mob.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        FaeCage c = cage;
        return c != null && !c.isRemoved() && c.state() == CaptorState.ROUT && ticks < ROUT_TICKS && nearestPlayer() != null;
    }

    private Player nearestPlayer() {
        return mob.level().getNearestPlayer(mob, SAFE);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        ticks = 0;
        mob.setTarget(null);
        pickStep();
    }

    @Override
    public void tick() {
        ticks++;
        if (mob.getTarget() != null) {
            mob.setTarget(null);
        }
        if (mob.getNavigation().isDone()) {
            pickStep();
        }
    }

    private void pickStep() {
        Player p = nearestPlayer();
        if (p == null) {
            return;
        }
        for (int attempt = 0; attempt < 3; attempt++) {
            Vec3 pos = DefaultRandomPos.getPosAway(mob, STEP, 7, p.position());
            if (pos != null && mob.level().isLoaded(BlockPos.containing(pos))
                    && mob.getNavigation().moveTo(pos.x, pos.y, pos.z, 1.0)) {
                return;
            }
        }
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        FaeCage c = cage;
        if (c != null && !c.isRemoved() && c.state() == CaptorState.ROUT) {
            c.setState(CaptorState.GUARD);   // the rout is over: no escorts left, the loop goes on
        }
    }

    // ------------------------------------------------------------------------------------------------ gated vanilla goals

    /** The ravager's cage for the gated goals, looked up at most every 20 ticks or when the cached one is removed (triage c4b row 1). */
    static final class CageCache {
        private FaeCage cage;
        private long next;

        FaeCage get(PathfinderMob owner) {
            long now = owner.level().getGameTime();
            if (now >= next || (cage != null && cage.isRemoved())) {
                cage = CaravanLoopGoal.cageOf(owner);
                next = now + 20;
            }
            return cage;
        }
    }

    /** Vanilla {@code NearestAttackableTargetGoal<Player>} that may run only while its cage is in ALARM and the player is within {@link #CHARGE_REACH} of the cage (PROVISIONAL(c4b-leash)). */
    public static final class GatedPlayerTarget extends NearestAttackableTargetGoal<Player> {
        private final PathfinderMob owner;
        private final CageCache cache = new CageCache();

        public GatedPlayerTarget(PathfinderMob owner) {
            super(owner, Player.class, true);
            this.owner = owner;
        }

        private FaeCage alarmCage() {
            FaeCage c = cache.get(owner);
            return c != null && c.state() == CaptorState.ALARM ? c : null;
        }

        @Override
        public boolean canUse() {
            FaeCage c = alarmCage();
            if (c == null || !super.canUse()) {
                return false;
            }
            if (target == null || target.distanceToSqr(c) > CHARGE_REACH * CHARGE_REACH) {
                target = null;
                return false;
            }
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return alarmCage() != null && super.canContinueToUse();
        }
    }

    /** Vanilla {@code HurtByTargetGoal} that takes no target while its cage is in ROUT. */
    public static final class GatedHurtBy extends HurtByTargetGoal {
        private final PathfinderMob owner;
        private final CageCache cache = new CageCache();

        public GatedHurtBy(PathfinderMob owner) {
            super(owner, Raider.class);
            this.owner = owner;
        }

        private boolean routing() {
            FaeCage c = cache.get(owner);
            return c != null && c.state() == CaptorState.ROUT;
        }

        @Override
        public boolean canUse() {
            return super.canUse() && !routing();
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse() && !routing();
        }
    }
}
