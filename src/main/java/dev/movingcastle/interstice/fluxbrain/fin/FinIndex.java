package dev.movingcastle.interstice.fluxbrain.fin;

import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The runtime index of a ship's fins and hearts, keyed by the ship's id. A fin or heart on a ship joins when it loads and
 * leaves when it is removed or unloaded, so nothing scans a ship's blocks; a heart is told (and recounts) when a fin joins,
 * leaves or changes state. Server thread only. Land content is not indexed (no ship, no key).
 */
public final class FinIndex {
    private static final Map<UUID, Ship> SHIPS = new HashMap<>();

    private static final class Ship {
        final Set<FinBlockEntity> fins = Collections.newSetFromMap(new IdentityHashMap<>());
        final Set<HeartBlockEntity> hearts = Collections.newSetFromMap(new IdentityHashMap<>());

        final Set<dev.movingcastle.interstice.fluxbrain.ring.EyeRingBlockEntity> rings =
                Collections.newSetFromMap(new IdentityHashMap<>());

        /** F6: every other organ (gland, vat, ...) told the heart's band for its tint. */
        final Set<dev.movingcastle.interstice.fluxbrain.OrganBlockEntity> organs =
                Collections.newSetFromMap(new IdentityHashMap<>());

        boolean empty() {
            return fins.isEmpty() && hearts.isEmpty() && rings.isEmpty() && organs.isEmpty();
        }
    }

    private FinIndex() {
    }

    public static void join(FinBlockEntity fin, UUID key) {
        Ship s = SHIPS.computeIfAbsent(key, k -> new Ship());
        s.fins.add(fin);
        if (s.hearts.isEmpty()) {
            fin.setSyncedPose("hanging");   // a ship with no heart: the fin hangs slack
        }
        for (HeartBlockEntity h : List.copyOf(s.hearts)) {
            h.recount();
        }
    }

    public static void leave(FinBlockEntity fin, UUID key) {
        Ship s = SHIPS.get(key);
        if (s == null) {
            return;
        }
        s.fins.remove(fin);
        for (HeartBlockEntity h : List.copyOf(s.hearts)) {
            h.recount();
        }
        if (s.empty()) {
            SHIPS.remove(key);
        }
    }

    public static void changed(FinBlockEntity fin, UUID key) {
        Ship s = SHIPS.get(key);
        if (s != null) {
            for (HeartBlockEntity h : List.copyOf(s.hearts)) {
                h.recount();
            }
        }
    }

    public static void join(HeartBlockEntity heart, UUID key) {
        Ship s = SHIPS.computeIfAbsent(key, k -> new Ship());
        s.hearts.add(heart);
        heart.recount();
        heart.pushPoses();
        heart.pushRings();
        heart.pushTints();
    }

    /** F6: an organ on a ship joins and is told the heart's band (or {@code fed} when the ship has no heart). */
    public static void joinOrgan(dev.movingcastle.interstice.fluxbrain.OrganBlockEntity organ, UUID key) {
        Ship s = SHIPS.computeIfAbsent(key, k -> new Ship());
        s.organs.add(organ);
        HeartBlockEntity h = s.hearts.isEmpty() ? null : s.hearts.iterator().next();
        if (h != null) {
            organ.setTint(h.band(), h.stamp(), h.periodTicks());
        } else {
            organ.setTint(dev.movingcastle.interstice.fluxbrain.body.ShipBands.DEFAULT, 0L, 24);
        }
    }

    public static void leaveOrgan(dev.movingcastle.interstice.fluxbrain.OrganBlockEntity organ, UUID key) {
        Ship s = SHIPS.get(key);
        if (s == null) {
            return;
        }
        s.organs.remove(organ);
        if (s.empty()) {
            SHIPS.remove(key);
        }
    }

    /** F6: the organs of a ship (a copy; empty when none). */
    public static Collection<dev.movingcastle.interstice.fluxbrain.OrganBlockEntity> organsOf(UUID key) {
        Ship s = SHIPS.get(key);
        return s == null ? List.of() : List.copyOf(s.organs);
    }

    /** F5: an eye ring on a ship joins and reads the ship's heart (or {@code fed} when there is none). */
    public static void join(dev.movingcastle.interstice.fluxbrain.ring.EyeRingBlockEntity ring, UUID key) {
        Ship s = SHIPS.computeIfAbsent(key, k -> new Ship());
        s.rings.add(ring);
        ring.follow(s.hearts.isEmpty() ? null : s.hearts.iterator().next());
    }

    public static void leave(dev.movingcastle.interstice.fluxbrain.ring.EyeRingBlockEntity ring, UUID key) {
        Ship s = SHIPS.get(key);
        if (s == null) {
            return;
        }
        s.rings.remove(ring);
        if (s.empty()) {
            SHIPS.remove(key);
        }
    }

    /** The eye rings of a ship (a copy; empty when none). */
    public static Collection<dev.movingcastle.interstice.fluxbrain.ring.EyeRingBlockEntity> ringsOf(UUID key) {
        Ship s = SHIPS.get(key);
        return s == null ? List.of() : List.copyOf(s.rings);
    }

    public static void leave(HeartBlockEntity heart, UUID key) {
        Ship s = SHIPS.get(key);
        if (s == null) {
            return;
        }
        s.hearts.remove(heart);
        if (s.hearts.isEmpty()) {
            for (FinBlockEntity f : List.copyOf(s.fins)) {
                f.setSyncedPose("hanging");
            }
        }
        for (var r : List.copyOf(s.rings)) {
            r.follow(s.hearts.isEmpty() ? null : s.hearts.iterator().next());
        }
        if (s.hearts.isEmpty()) {
            for (var o : List.copyOf(s.organs)) {
                o.setTint(dev.movingcastle.interstice.fluxbrain.body.ShipBands.DEFAULT, 0L, 24);
            }
        }
        if (s.empty()) {
            SHIPS.remove(key);
        }
    }

    /** The fins of a ship (a copy; empty when none). */
    public static Collection<FinBlockEntity> finsOf(UUID key) {
        Ship s = SHIPS.get(key);
        return s == null ? List.of() : List.copyOf(s.fins);
    }

    /** A heart of the ship (the first one the index holds), or null when the ship has none. F4: the gland asks it. */
    @org.jetbrains.annotations.Nullable
    public static HeartBlockEntity heartOf(UUID key) {
        Ship s = SHIPS.get(key);
        return s == null || s.hearts.isEmpty() ? null : s.hearts.iterator().next();
    }

    public static void clear() {
        SHIPS.clear();
    }

    public static int shipCount() {
        return SHIPS.size();
    }
}
