package dev.movingcastle.interstice.move;

/**
 * A0e part 2: the forward hold of a one-block step, kept on the client where the local player's movement input is decided
 * (the server's detection was unreliable and its speed modifier arrived a sync late). Plain Java (no game classes) so a
 * {@code main} can check it: the client's input listener calls {@link #scale}, {@code StepTracker.fire} calls {@link #start}.
 * One hold at a time: a new step restarts it (never stacks). Moving slower is always valid for the server.
 */
public final class StepHold {
    private static int kind = -1;
    private static long start;

    private StepHold() {
    }

    /** Starts or restarts the hold for a kind at game tick {@code now}; kinds that do not slow (boots, half) change nothing. */
    public static void start(int k, long now) {
        if (!StepTiming.slows(k)) return;
        kind = k;
        start = now;
    }

    /** The factor for the forward and strafe impulse at game tick {@code now}; 1.0 with no hold, and the hold ends itself. */
    public static double scale(long now) {
        if (kind < 0) return 1.0;
        long el = now - start;
        if (el >= StepTiming.ticks(kind)) {
            kind = -1;
            return 1.0;
        }
        return StepTiming.speedFactor(kind, Math.max(el, 0));
    }

    public static boolean active() {
        return kind >= 0;
    }

    public static void clear() {
        kind = -1;
    }
}
