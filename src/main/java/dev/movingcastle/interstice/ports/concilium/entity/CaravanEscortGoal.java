package dev.movingcastle.interstice.ports.concilium.entity;

import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A caravan Bulwark's escort duty (C4b part 2, design note {@code docs/design/c4b-captor-states.md} items 4, 5, 7): the leash
 * to its cage, the flank point in MARCH, the fixed post in GUARD (facing the nearest player), and the holder's post in ALARM.
 * The Alarm's hunter either takes the striker as target (here) or lunges at an escaping fae ({@link EscortLungeGoal}).
 * Priority 1, MOVE and LOOK. It yields to the Bulwark's own combat goals while the Bulwark has a target inside its leash.
 * Idle cost: while the cage reports no player within 48, {@code canUse} is one cached-reference read and one boolean.
 */
public class CaravanEscortGoal extends Goal {
    /** PROVISIONAL(c4b-leash): an escort beyond this many blocks of its cage drops its target and walks back. */
    public static final double LEASH = 12.0;
    /** PROVISIONAL(c4b-leash): a player becomes a target of an escort only within this many blocks of the cage (or by hurting it). */
    public static final double REACH = 6.0;
    private static final double START_OFF_POST = 2.0;
    private static final double STOP_OFF_POST = 1.0;
    private static final double FACE_RANGE = 16.0;
    private static final int PRIORITY = 0;   // the brief says 1, but the Castle Lib kit goal (MOVE+LOOK) is also 1 and an equal priority never interrupts it

    private final PathfinderMob mob;
    private final CageRef ref;
    private EscortLungeGoal lunge;
    private Vec3 post;
    private long nextRead;

    public CaravanEscortGoal(PathfinderMob mob) {
        this.mob = mob;
        this.ref = new CageRef(mob);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    /** Adds the escort goal, the lunge goal and the gated player target once (a tagged Bulwark that joins a level again gets them back). */
    public static void attach(PathfinderMob mob) {
        for (WrappedGoal g : mob.goalSelector.getAvailableGoals()) {
            if (g.getGoal() instanceof CaravanEscortGoal) {
                return;
            }
        }
        mob.goalSelector.addGoal(PRIORITY, new CaravanEscortGoal(mob));
        mob.goalSelector.addGoal(PRIORITY, new EscortLungeGoal(mob));
        for (WrappedGoal g : new ArrayList<>(mob.targetSelector.getAvailableGoals())) {
            Goal inner = g.getGoal();
            if (inner instanceof GatedBulwarkTarget) {
                return;
            }
            // the cultist base adds NearestAttackableTargetGoal<Player> at priority 2 (host EntityCultist.addTargetGoals)
            if (g.getPriority() == 2 && inner instanceof NearestAttackableTargetGoal<?>) {
                mob.targetSelector.removeGoal(inner);
                mob.targetSelector.addGoal(2, new GatedBulwarkTarget(mob));
            }
        }
    }

    /** The escort's cage, found by the tag UUID and cached; re-looked-up (at most every 20 ticks) only when null or removed. */
    static final class CageRef {
        private final PathfinderMob mob;
        private FaeCage cage;
        private UUID id;
        private long nextLookup;

        CageRef(PathfinderMob mob) {
            this.mob = mob;
        }

        FaeCage get() {
            if (cage != null && !cage.isRemoved()) {
                return cage;
            }
            cage = null;
            long now = mob.level().getGameTime();
            if (now < nextLookup || !(mob.level() instanceof ServerLevel level)) {
                return null;
            }
            nextLookup = now + 20;
            if (id == null) {
                for (String tag : mob.getTags()) {
                    if (tag.startsWith(FaeCage.GUARD_TAG_PREFIX)) {
                        try {
                            id = UUID.fromString(tag.substring(FaeCage.GUARD_TAG_PREFIX.length()));
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                }
            }
            if (id != null && level.getEntity(id) instanceof FaeCage c && !c.isRemoved()) {
                cage = c;
            }
            return cage;
        }
    }

    private EscortLungeGoal lunge() {
        if (lunge == null) {
            for (WrappedGoal g : mob.goalSelector.getAvailableGoals()) {
                if (g.getGoal() instanceof EscortLungeGoal l) {
                    lunge = l;
                }
            }
        }
        return lunge;
    }

    private Vec3 post(FaeCage c) {
        long now = mob.level().getGameTime();
        if (post == null || now >= nextRead) {
            post = c.post(mob);   // MARCH flank points move with the cage: re-read every 10 ticks
            nextRead = now + 10;
        }
        return post;
    }

    /** Whether the escort has something to do now; {@code starting} uses the wider start margin. Also hands the hunter its striker. */
    private boolean need(boolean starting) {
        FaeCage c = ref.get();
        if (c == null || !c.playerNear() || !mob.isAlive()) {
            return false;
        }
        if (mob.distanceToSqr(c) > LEASH * LEASH) {
            return true;
        }
        CaptorState s = c.state();
        EscortLungeGoal l = lunge();
        if (s != CaptorState.ALARM && l != null) {
            l.reset();
        }
        LivingEntity target = mob.getTarget();
        if (target != null && target.isAlive()) {
            return false;   // its own combat goals run
        }
        boolean hunter = false;
        if (s == CaptorState.ALARM) {
            hunter = mob.getUUID().equals(c.hunter());
            Entity q = c.quarryEntity();
            if (hunter && q instanceof Fae fae && fae.isAlive() && l != null && l.wantsToRun()) {
                return false;   // the lunge goal has it
            }
            if (hunter && q instanceof LivingEntity striker && !(q instanceof Fae) && striker.isAlive()) {
                mob.setTarget(striker);   // the hunter on a struck cage: the striker (the leash still ends it)
                return false;
            }
        }
        Vec3 p = post(c);
        double off = Math.sqrt(mob.distanceToSqr(p.x, p.y, p.z));
        if (off > (starting ? START_OFF_POST : STOP_OFF_POST)) {
            return true;
        }
        if (s == CaptorState.GUARD) {
            return mob.level().getNearestPlayer(mob, FACE_RANGE) != null;
        }
        return s == CaptorState.ALARM && !hunter && c.quarryEntity() != null;
    }

    @Override
    public boolean canUse() {
        return need(true);
    }

    @Override
    public boolean canContinueToUse() {
        return need(false);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        FaeCage c = ref.get();
        if (c != null && mob.distanceToSqr(c) > LEASH * LEASH) {
            mob.setTarget(null);   // beyond the leash: drop the target and walk back
        }
        post = null;
        nextRead = 0L;
    }

    @Override
    public void tick() {
        FaeCage c = ref.get();
        if (c == null) {
            return;
        }
        if (mob.getTarget() != null && mob.distanceToSqr(c) > LEASH * LEASH) {
            mob.setTarget(null);   // a target given or kept while beyond the leash
        }
        Vec3 p = post(c);
        if (mob.distanceToSqr(p.x, p.y, p.z) > STOP_OFF_POST * STOP_OFF_POST) {
            if (mob.getNavigation().isDone() || mob.level().getGameTime() % 10 == 0) {
                mob.getNavigation().moveTo(p.x, p.y, p.z, 1.0);
            }
            return;
        }
        mob.getNavigation().stop();
        Entity look = null;
        if (c.state() == CaptorState.GUARD) {
            look = mob.level().getNearestPlayer(mob, FACE_RANGE);
        } else if (c.state() == CaptorState.ALARM) {
            look = c.quarryEntity();
        }
        if (look != null) {
            mob.getLookControl().setLookAt(look, 30.0F, 30.0F);
        }
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
    }

    // ------------------------------------------------------------------------------------------------ gated player target

    /**
     * The cultist base's {@code NearestAttackableTargetGoal<Player>} that picks a player only within {@link #REACH} of the cage and
     * only while the cage reports a player within 48 (PROVISIONAL(c4b-leash)). Being hurt still targets the attacker (the base's own
     * hurt-by goal, priority 1), and the leash drops it again.
     */
    public static final class GatedBulwarkTarget extends NearestAttackableTargetGoal<Player> {
        private final CageRef ref;

        public GatedBulwarkTarget(PathfinderMob owner) {
            super(owner, Player.class, true);
            this.ref = new CageRef(owner);
        }

        @Override
        public boolean canUse() {
            FaeCage c = ref.get();
            if (c == null || !c.playerNear() || !super.canUse()) {
                return false;
            }
            if (target == null || target.distanceToSqr(c) > REACH * REACH) {
                target = null;
                return false;
            }
            return true;
        }
    }
}
