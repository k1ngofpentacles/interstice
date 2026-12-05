package dev.movingcastle.interstice.fluxbrain.fin;

import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;

/** The no-takeoff rule in one place, for the Flux Gland (F4) and anything else that lifts the ship. */
public final class FinGate {
    private FinGate() {
    }

    /**
     * Whether the brain's ship may lift off: every fin grown, or already airborne (a fin lost in flight weakens the flight
     * instead of dropping it). A null heart (no brain) is not gated here.
     */
    public static boolean mayLift(HeartBlockEntity heart) {
        return heart == null || heart.mayLift();
    }
}
