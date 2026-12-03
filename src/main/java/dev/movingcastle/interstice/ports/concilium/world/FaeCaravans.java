package dev.movingcastle.interstice.ports.concilium.world;

import dev.movingcastle.interstice.ports.concilium.entity.CaravanLoopGoal;
import dev.movingcastle.interstice.ports.concilium.entity.FaeCage;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

/**
 * The loaded fae cages of each server level (C4a part 3), kept from the join and leave events. <b>Only loaded cages are
 * known</b>: a cage in an unloaded chunk is not counted, so the "one caravan per 256 blocks" check cannot see it (nothing
 * here loads a chunk). No tick work: the set changes only when a cage joins or leaves a level.
 * Also re-adds the loop goal to a tagged caravan ravager when it joins (goals are not saved).
 */
public final class FaeCaravans {
    private static final Map<ServerLevel, Set<FaeCage>> LOADED = new WeakHashMap<>();

    private FaeCaravans() {
    }

    private static Set<FaeCage> set(ServerLevel level) {
        return LOADED.computeIfAbsent(level, l -> Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    /** Whether a loaded cage is within {@code range} blocks of {@code pos}, horizontally. */
    public static boolean anyWithin(ServerLevel level, BlockPos pos, double range) {
        Set<FaeCage> s = LOADED.get(level);
        if (s == null) {
            return false;
        }
        double r2 = range * range;
        for (FaeCage c : s) {
            double dx = c.getX() - pos.getX();
            double dz = c.getZ() - pos.getZ();
            if (dx * dx + dz * dz <= r2) {
                return true;
            }
        }
        return false;
    }

    /** The loaded cages of a level (a copy; for tests). */
    public static java.util.List<FaeCage> loaded(ServerLevel level) {
        Set<FaeCage> s = LOADED.get(level);
        return s == null ? java.util.List.of() : new java.util.ArrayList<>(s);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        if (event.getEntity() instanceof FaeCage cage) {
            set(level).add(cage);
        } else if (event.getEntity() instanceof PathfinderMob mob && mob.getPersistentData().contains(CaravanLoopGoal.TAG_HOME)) {
            CaravanLoopGoal.attach(mob);
        } else if (event.getEntity() instanceof dev.movingcastle.thaumicconcilium.entity.mob.CrimsonBulwark bulwark && !bulwark.getTags().isEmpty()) {
            for (String tag : bulwark.getTags()) {
                if (tag.startsWith(FaeCage.GUARD_TAG_PREFIX)) {
                    dev.movingcastle.interstice.ports.concilium.entity.CaravanEscortGoal.attach(bulwark);   // goals are not saved
                    break;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof FaeCage cage) {
            Set<FaeCage> s = LOADED.get(level);
            if (s != null) {
                s.remove(cage);
            }
        }
    }
}
