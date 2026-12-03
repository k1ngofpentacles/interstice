package dev.movingcastle.interstice.ports.concilium.entity;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.lang.ref.WeakReference;
import net.minecraft.world.level.Level;

/**
 * The entity ids of the caravans' ravagers, as the client knows them (C4b look 4). Entity tags are not synced, so each {@link FaeCage}
 * syncs its ravager's id and keeps this set current from {@code onSyncedDataUpdated} and {@code onClientRemoval}; the ravager's gear
 * layer asks {@link #contains}. The set belongs to one client level: entity ids restart in a new level (dimension change, reconnect),
 * so a set from another level is dropped rather than read (triage c4b-looks row 15). Touched on the client thread only; plain data,
 * so common code may hold it.
 */
public final class CaravanRavagers {
    private static final IntOpenHashSet IDS = new IntOpenHashSet();
    private static WeakReference<Level> owner = new WeakReference<>(null);

    private CaravanRavagers() {
    }

    public static boolean contains(Level level, int entityId) {
        return level == owner.get() && !IDS.isEmpty() && IDS.contains(entityId);
    }

    /** One cage's ravager changed from {@code from} to {@code to} (-1: none), in {@code level}. */
    static void replace(Level level, int from, int to) {
        if (level != owner.get()) {
            IDS.clear();
            owner = new WeakReference<>(level);
            from = -1;
        }
        if (from >= 0) {
            IDS.remove(from);
        }
        if (to >= 0) {
            IDS.add(to);
        }
    }
}
