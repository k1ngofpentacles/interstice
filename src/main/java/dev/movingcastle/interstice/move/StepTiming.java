package dev.movingcastle.interstice.move;

/**
 * A0e: the one place the timing of a climb lives, read by the server hold ({@link StepSlow}) and by the client height
 * curves ({@code client.anim.StepMath}), so both agree. No game classes: a plain {@code main} can check it.
 * Approved look: tools/concept-art/out/interstice-climb (user, 2026-12-03, "go back to jump timing"). Approved lengths
 * (user, docs/showcase/decisions.md:544): rested 8 ticks, tired 16, boots 5; the sheet's crouch is inside those totals.
 * Worn is the mean of rested and tired (12), half a block is half of rested (4). Ticks are game ticks counted from the
 * server step (contact).
 */
public final class StepTiming {
    /** Track kinds (the same numbers as {@code StepMath}'s variants: FRESH, WORN, SPENT, HALF, BOOTS). */
    public static final int RESTED = 0, WORN = 1, TIRED = 2, HALF = 3, BOOTS = 4;

    /** Length of the climb in ticks, by kind. */
    private static final int[] TICKS = {8, 12, 16, 4, 5};
    /** The forward hold: speed factor while the foot is not on top, and the tick it ends (the factor then eases back). */
    public static final double HOLD_FACTOR = 0.10;
    private static final int[] HOLD_END = {4, 6, 6, 0, 0};
    /** The body's drawn offset behind the hitbox (blocks) while the lead foot is not yet on top (third person). */
    public static final double BACK_BLOCKS = 0.25;
    /** Ticks the back offset holds, and the tick it has eased to 0 (rested, worn, tired); none for half and boots. */
    private static final double[] BACK_HOLD = {3.0 * 0.8, 4.5 * 12.0 / 14.0, 6.0 * 0.8, 0, 0};
    private static final double[] BACK_END = {7.0 * 0.8, 9.5 * 12.0 / 14.0, 12.0 * 0.8, 0, 0};

    private StepTiming() {
    }

    /** The kind of a body band (BodyBand: FRESH 0, WORN 1, SPENT 2, SURGE 3, CRASH 4). */
    public static int kindOfBand(int band) {
        return switch (band) {
            case 1 -> WORN;
            case 2, 4 -> TIRED;
            default -> RESTED;
        };
    }

    public static int ticks(int kind) {
        return TICKS[Math.floorMod(kind, TICKS.length)];
    }

    public static int holdEnd(int kind) {
        return HOLD_END[Math.floorMod(kind, HOLD_END.length)];
    }

    /** True for a kind that slows the player at all (stairs and boots do not). */
    public static boolean slows(int kind) {
        return kind == RESTED || kind == WORN || kind == TIRED;
    }

    private static double smoothstep(double u) {
        u = Math.min(Math.max(u, 0.0), 1.0);
        return u * u * (3 - 2 * u);
    }

    /** Speed factor {@code el} ticks after the step: {@link #HOLD_FACTOR} to the hold end, then eased (smoothstep) back to exactly 1.0 by the track's last tick, for every kind. */
    public static double speedFactor(int kind, double el) {
        if (!slows(kind)) return 1.0;
        int end = ticks(kind);
        if (el >= end) return 1.0;
        int hold = holdEnd(kind);
        if (el <= hold) return HOLD_FACTOR;
        return HOLD_FACTOR + (1.0 - HOLD_FACTOR) * smoothstep((el - hold) / (end - hold));
    }

    /** The back offset (blocks, <= 0, negative = behind the facing) {@code t} ticks after the step. Eases in over the first tick. */
    public static double back(int kind, double t) {
        int k = Math.floorMod(kind, TICKS.length);
        if (BACK_END[k] <= 0.0 || t >= BACK_END[k]) return 0.0;
        double in = Math.min(Math.max(t, 0.0), 1.0);
        double out = t <= BACK_HOLD[k] ? 1.0 : 1.0 - smoothstep((t - BACK_HOLD[k]) / (BACK_END[k] - BACK_HOLD[k]));
        return -BACK_BLOCKS * in * out;
    }
}
