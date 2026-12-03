package dev.movingcastle.interstice.ports.concilium.entity;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

/**
 * The caravan ravager's short walk (C4a part 3): out to a point {@link #LOOP_BLOCKS} away (a direction picked once and saved),
 * then home, then a rest of {@link #REST_TICKS}, and again. It runs only while a player is within 48 blocks (looked up every 20
 * ticks and cached) and only toward a point in a loaded chunk, so nothing travels across unloaded land or loads a chunk. Home and
 * direction live in the ravager's persistent data under {@link #TAG_HOME}; goals are not saved, so the module's join listener
 * re-adds the goal ({@link #attach}). Priority 5: the ravager's own attack goal (4) takes over whenever it has a target.
 * Idle cost: while no player is near, {@code canUse} is one tick-count comparison.
 */
public class CaravanLoopGoal extends Goal {
    /** PROVISIONAL(c4a-loop): how far out the loop goes, in blocks. */
    public static final double LOOP_BLOCKS = 24.0;
    /** PROVISIONAL(c4a-loop): ticks of rest after each loop. */
    public static final int REST_TICKS = 200;
    public static final int PLAYER_RANGE = 48;
    public static final String TAG_HOME = "interstice_caravan_home";
    /** The ravager's persistent-data key for its cage's UUID (set by {@code FaeCage.spawnCaravan}). */
    public static final String TAG_CAGE = "interstice_caravan_cage";
    private static final String TAG_ANGLE = "interstice_caravan_angle";
    private static final int PRIORITY = 5;

    private final PathfinderMob mob;
    private long nextPlayerCheck;
    private boolean playerNear;
    private long restUntil;
    private boolean headingHome;
    private BlockPos target;

    public CaravanLoopGoal(PathfinderMob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    /** Marks {@code mob} as a caravan ravager whose home is {@code home}, with a loop direction picked now, and adds the goal. */
    public static void markAndAttach(PathfinderMob mob, BlockPos home) {
        CompoundTag data = mob.getPersistentData();
        data.putIntArray(TAG_HOME, new int[]{home.getX(), home.getY(), home.getZ()});
        data.putDouble(TAG_ANGLE, mob.getRandom().nextDouble() * Math.PI * 2.0);
        attach(mob);
    }

    /** Adds the goal once (a tagged ravager that joins a level again gets it back). */
    public static void attach(PathfinderMob mob) {
        for (WrappedGoal g : mob.goalSelector.getAvailableGoals()) {
            if (g.getGoal() instanceof CaravanLoopGoal) {
                return;
            }
        }
        mob.goalSelector.addGoal(PRIORITY, new CaravanLoopGoal(mob));
        CaravanRoutGoal.attachTo(mob);   // the rout goal and the gated player target (C4b)
    }

    /** The ravager's cage, looked up by the UUID in its persistent data, or null (none stored, unloaded, gone). */
    public static FaeCage cageOf(PathfinderMob mob) {
        CompoundTag data = mob.getPersistentData();
        if (!data.hasUUID(TAG_CAGE) || !(mob.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return null;
        }
        return level.getEntity(data.getUUID(TAG_CAGE)) instanceof FaeCage c && !c.isRemoved() ? c : null;
    }

    /** Sets the cage's state, only out of MARCH or GUARD (never out of ALARM or ROUT). */
    private void flip(CaptorState to) {
        FaeCage c = cageOf(mob);
        if (c != null && (c.state() == CaptorState.MARCH || c.state() == CaptorState.GUARD)) {
            c.setState(to);
        }
    }

    public static boolean hasLoopGoal(PathfinderMob mob) {
        for (WrappedGoal g : mob.goalSelector.getAvailableGoals()) {
            if (g.getGoal() instanceof CaravanLoopGoal) {
                return true;
            }
        }
        return false;
    }

    private BlockPos home() {
        int[] h = mob.getPersistentData().getIntArray(TAG_HOME);
        return h.length == 3 ? new BlockPos(h[0], h[1], h[2]) : null;
    }

    private BlockPos outPoint(BlockPos home) {
        double a = mob.getPersistentData().getDouble(TAG_ANGLE);
        return BlockPos.containing(home.getX() + 0.5 + Math.cos(a) * LOOP_BLOCKS, home.getY(), home.getZ() + 0.5 + Math.sin(a) * LOOP_BLOCKS);
    }

    @Override
    public boolean canUse() {
        long now = mob.level().getGameTime();
        if (now < restUntil) {
            return false;
        }
        if (now >= nextPlayerCheck) {
            playerNear = mob.level().hasNearbyAlivePlayer(mob.getX(), mob.getY(), mob.getZ(), PLAYER_RANGE);
            nextPlayerCheck = now + 20;
        }
        if (!playerNear || mob.getTarget() != null) {
            return false;
        }
        BlockPos home = home();
        if (home == null) {
            return false;
        }
        BlockPos to = headingHome ? home : outPoint(home);
        if (!mob.level().isLoaded(to)) {
            return false;
        }
        target = to;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return playerNear && mob.getTarget() == null && !mob.getNavigation().isDone() && target != null && mob.level().isLoaded(target);
    }

    @Override
    public void start() {
        flip(CaptorState.MARCH);
        if (!mob.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.0)) {
            finishLeg(false);   // no path: rest, then try again
        }
    }

    @Override
    public void stop() {
        flip(CaptorState.GUARD);
        if (target != null && mob.getNavigation().isDone()) {
            finishLeg(mob.distanceToSqr(target.getX() + 0.5, target.getY(), target.getZ() + 0.5) < 16.0);
        }
        mob.getNavigation().stop();
        target = null;
    }

    private void finishLeg(boolean arrived) {
        long now = mob.level().getGameTime();
        if (arrived && !headingHome) {
            headingHome = true;
        } else {
            headingHome = false;
            restUntil = now + REST_TICKS;
        }
        target = null;
    }
}
