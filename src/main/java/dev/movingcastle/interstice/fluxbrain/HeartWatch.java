package dev.movingcastle.interstice.fluxbrain;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Predicate;

/**
 * F6: the client's small set of hearts that are in a band that reads from afar (not {@code fed}, and the state-effects data
 * has an entry for it). A heart notes itself when it loads on the client and when an update tag brings a new band; the
 * client particle handler walks only this set, so a ship that is fed, hungry, tired or overfed costs nothing per tick.
 * Common-side and client-free: the client installs {@link #far} when its effects data loads (default: nothing reads from
 * afar, so a server never fills the set). Render thread / client tick only.
 */
public final class HeartWatch {
    private static final Set<HeartBlockEntity> SET = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Set by the client when {@code state_fx.json} loads: does this band have far-reading effects? */
    public static volatile Predicate<String> far = b -> false;

    private HeartWatch() {
    }

    public static void note(HeartBlockEntity heart) {
        if (far.test(heart.band())) {
            SET.add(heart);
        } else {
            SET.remove(heart);
        }
    }

    public static void forget(HeartBlockEntity heart) {
        SET.remove(heart);
    }

    /** The hearts to walk (live view; the caller must not add to it). */
    public static Set<HeartBlockEntity> hearts() {
        return SET;
    }

    public static void clear() {
        SET.clear();
    }
}
