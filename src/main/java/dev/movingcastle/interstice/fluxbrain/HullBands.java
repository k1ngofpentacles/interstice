package dev.movingcastle.interstice.fluxbrain;

import dev.movingcastle.interstice.fluxbrain.body.ShipBands;
import dev.movingcastle.interstice.fluxbrain.body.ShipLocator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * F7a: the client's band per ship id for the hull blocks' tint. A client heart notes itself when it loads and when an update
 * tag brings a new band ({@link HeartBlockEntity}); only a ship whose heart is in a band other than {@code fed} is held, so
 * {@link #any()} is false (and the block colour returns white at once) until a ship leaves {@code fed}. Common-side and
 * client-free; the section re-mesh is a hook the client installs. Readable from the mesh threads (concurrent map).
 */
public final class HullBands {
    private record Entry(HeartBlockEntity heart, String band) {
    }

    private static final Map<UUID, Entry> SHIPS = new ConcurrentHashMap<>();
    /** Set by the client: re-mesh the sections of a ship whose hull colour changed. */
    public static volatile Consumer<UUID> onChange = id -> {
    };

    private HullBands() {
    }

    /** True when some ship's hull is tinted (a mesh thread asks before doing any lookup). */
    public static boolean any() {
        return !SHIPS.isEmpty();
    }

    /** The band tinting the hull of a ship, or null (not tinted: no heart, or {@code fed}). */
    public static String band(UUID ship) {
        Entry e = ship == null ? null : SHIPS.get(ship);
        return e == null ? null : e.band;
    }

    /** Client only: a heart loaded or its band changed. */
    public static void note(HeartBlockEntity heart) {
        if (heart.getLevel() == null) {
            return;
        }
        UUID ship = ShipLocator.shipId(heart.getLevel(), heart.getBlockPos());
        if (ship == null) {
            return;
        }
        String band = heart.band();
        Entry old = SHIPS.get(ship);
        if (ShipBands.DEFAULT.equals(band)) {
            if (old != null && old.heart == heart) {
                SHIPS.remove(ship);
                onChange.accept(ship);
            }
            return;
        }
        if (old != null && old.heart != heart && old.band.equals(band)) {
            return;
        }
        SHIPS.put(ship, new Entry(heart, band));
        if (old == null || !old.band.equals(band)) {
            onChange.accept(ship);
        }
    }

    /** Client only: a heart left (removed or its chunk unloaded). */
    public static void forget(HeartBlockEntity heart) {
        if (SHIPS.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, Entry> e : SHIPS.entrySet()) {
            if (e.getValue().heart == heart && SHIPS.remove(e.getKey(), e.getValue())) {
                onChange.accept(e.getKey());
            }
        }
    }

    public static void clear() {
        SHIPS.clear();
    }
}
