package dev.movingcastle.interstice.client.anim;

/**
 * A0b step-up maths with no game classes (so a plain {@code main} can check it, see {@code tools/check/StepMathCheck}):
 * the height curves and plant dips of the approved look (docs/consults/interstice-a0-step-up/gen/sheet.py: p_fresh, p_spent,
 * dip_fresh, dip_spent), the keyed pose tracks and the chain blend. Times are ticks; heights are blocks.
 */
public final class StepMath {
    public static final int FRESH = 0;
    public static final int WORN = 1;
    public static final int SPENT = 2;
    public static final int HALF = 3;

    /** PROVISIONAL(a0-stairs, a0-climb): the half-block (stairs, slabs) step: curve ticks, pose ticks, pose strength. */
    public static final double HALF_CURVE_TICKS = 4.0; // PROVISIONAL(a0-climb) (was 3, ease-out)
    public static final double HALF_POSE_TICKS = 4.0;
    public static final double HALF_POSE_STRENGTH = 0.5;

    /** Ticks a chained step takes to leave the previous step's pose (the drive key time of the sheets). */
    public static final double CHAIN_BLEND = 1.1;
    /** Pose ease-in at the start of a lone step and ease-out at its end (blend with the walk cycle). */
    public static final double POSE_IN = 1.0;
    public static final double POSE_OUT = 1.5;

    public static final int CHANNELS = 12;
    public static final int LEAD_HIP = 0, LEAD_KNEE = 1, LEAD_ANKLE = 2, TRAIL_HIP = 3, TRAIL_KNEE = 4, TRAIL_ANKLE = 5,
            LEAD_SHOULDER = 6, LEAD_ELBOW = 7, TRAIL_SHOULDER = 8, TRAIL_ELBOW = 9, WAIST = 10, NECK = 11;

    private StepMath() {
    }

    /** One active step. Plain fields, written by the tracker on the client thread. */
    public static final class Step {
        public long start;
        public double rise;
        public boolean half;
        public int variant;
        public double ticks;
        public boolean rightLead;
        public int chain;
        /** The step this one followed while it was still running (null when it started alone, or when that one ended). */
        public Step pred;
        public Track track;
    }

    // ------------------------------------------------------------------ curves
    static double easeOut(double u) {
        u = Math.min(Math.max(u, 0.0), 1.0);
        double q = 1.0 - u;
        return 1.0 - q * q;
    }

    static double smoothstep(double u) {
        u = Math.min(Math.max(u, 0.0), 1.0);
        return u * u * (3 - 2 * u);
    }

    static double bump(double t, double c, double w) {
        double x = (t - c) / w;
        if (Math.abs(x) >= 1.0) return 0.0;
        double k = Math.cos(x * Math.PI / 2);
        return k * k;
    }

    /**
     * PROVISIONAL(a0-climb): the climb reads as a climb, not a pop (user, 2026-12-03). Each variant's height curve holds near 0
     * for {@code HOLD} ticks (the body gathers), then rises on a smootherstep to the full rise at {@code ticks}. Worn is halfway
     * between fresh and spent. The half-block step (stairs, slabs) rises on a smoothstep with no hold.
     */
    public static final double FRESH_TICKS = 10.0, WORN_TICKS = 12.0, SPENT_TICKS = 14.0;
    public static final double FRESH_HOLD = 1.0, WORN_HOLD = 1.75, SPENT_HOLD = 2.5;
    /** PROVISIONAL(a0-climb): the most the summed lag of chained steps may sink the body below the hitbox (blocks). */
    public static final double LAG_CAP = 1.0;
    /** PROVISIONAL(a0-climb): plant dip centre and half width in ticks (after the hold), by variant. */
    public static final double FRESH_DIP_AT = 3.2, FRESH_DIP_W = 1.4, SPENT_DIP_AT = 5.4, SPENT_DIP_W = 2.0;

    /** Ticks the height curve of a variant takes (and the length of the step's pose and slow). */
    public static double curveTicks(int variant) {
        return switch (variant) {
            case SPENT -> SPENT_TICKS;
            case WORN -> WORN_TICKS;
            case HALF -> HALF_CURVE_TICKS;
            default -> FRESH_TICKS;
        };
    }

    /** Ticks the curve holds near 0 before it rises. */
    public static double holdTicks(int variant) {
        return switch (variant) {
            case SPENT -> SPENT_HOLD;
            case WORN -> WORN_HOLD;
            case HALF -> 0.0;
            default -> FRESH_HOLD;
        };
    }

    static double smootherstep(double u) {
        u = Math.min(Math.max(u, 0.0), 1.0);
        return u * u * u * (u * (u * 6 - 15) + 10);
    }

    /** Share (0..1) of the rise the eased body has shown after {@code t} ticks: a hold, then an ease-in-out. */
    public static double curve(int variant, double t) {
        double hold = holdTicks(variant);
        double u = (t - hold) / (curveTicks(variant) - hold);
        return variant == HALF ? smoothstep(u) : smootherstep(u);
    }

    /** The plant dip in blocks (<= 0): 1.2 px fresh, 1.6 px spent, halfway worn, none for a half step. */
    public static double dip(int variant, double t) {
        double fresh = -bump(t, FRESH_DIP_AT, FRESH_DIP_W) * 1.2 / 16.0;
        double spent = -bump(t, SPENT_DIP_AT, SPENT_DIP_W) * 1.6 / 16.0;
        return switch (variant) {
            case SPENT -> spent;
            case WORN -> 0.5 * (fresh + spent);
            case HALF -> 0.0;
            default -> fresh;
        };
    }

    /** What the eased body still owes the hitbox: sum of rise * (1 - curve) over the steps (offsets add). */
    public static double lag(Step[] steps, int n, double now) {
        double sum = 0.0;
        for (int i = 0; i < n; i++) {
            Step s = steps[i];
            double el = Math.max(0.0, now - s.start);
            if (el < s.ticks) sum += s.rise * (1.0 - curve(s.variant, el));
        }
        return Math.min(sum, LAG_CAP);
    }

    public static double dips(Step[] steps, int n, double now) {
        double sum = 0.0;
        for (int i = 0; i < n; i++) {
            Step s = steps[i];
            double el = Math.max(0.0, now - s.start);
            if (el < s.ticks) sum += dip(s.variant, el);
        }
        return sum;
    }

    // ------------------------------------------------------------------ keyed pose tracks
    /** Keys of one move: times, 12 channel values per key (see CHANNELS), the tick the push key sits at (cap), total ticks. */
    public static final class Track {
        public final double ticks;
        public final double cap;
        final double[] times;
        final double[][] values;

        public Track(double ticks, double cap, double[] times, double[][] values) {
            this.ticks = ticks;
            this.cap = cap;
            this.times = times;
            this.values = values;
        }

        /**
         * Catmull-Rom (C1, a cubic Hermite with finite-difference tangents) between the two keys around t, exact at the
         * keys; the end keys are clamped (the tangent there is the one-sided slope over two spans). Holds the first and last
         * key outside. PROVISIONAL(a0-climb): linear blending stopped and started at every key (choppy at a distance).
         */
        public void sample(double t, double[] out) {
            int n = times.length;
            if (t <= times[0]) {
                System.arraycopy(values[0], 0, out, 0, CHANNELS);
                return;
            }
            if (t >= times[n - 1]) {
                System.arraycopy(values[n - 1], 0, out, 0, CHANNELS);
                return;
            }
            int i = 1;
            while (times[i] < t) i++;
            double dt = times[i] - times[i - 1];
            double u = (t - times[i - 1]) / dt;
            double u2 = u * u, u3 = u2 * u;
            double h00 = 2 * u3 - 3 * u2 + 1, h10 = u3 - 2 * u2 + u, h01 = -2 * u3 + 3 * u2, h11 = u3 - u2;
            double[] a = values[i - 1], b = values[i];
            for (int c = 0; c < CHANNELS; c++) {
                double ma = tangent(i - 1, c), mb = tangent(i, c);
                out[c] = h00 * a[c] + h10 * dt * ma + h01 * b[c] + h11 * dt * mb;
            }
        }

        private double tangent(int k, int c) {
            int n = times.length;
            if (k == 0) return (values[1][c] - values[0][c]) / (2 * (times[1] - times[0]));
            if (k == n - 1) return (values[n - 1][c] - values[n - 2][c]) / (2 * (times[n - 1] - times[n - 2]));
            return (values[k + 1][c] - values[k - 1][c]) / (times[k + 1] - times[k - 1]);
        }
    }

    /** The three tracks of the data file. */
    public record Tracks(Track fresh, Track spent, Track chain, double[] tired) {
        public Tracks {
            if (tired == null || tired.length != CHANNELS) tired = new double[CHANNELS];
        }
    }

    /**
     * A0d: strength (0..1) of the tired overlay for a band: spent and crash 1, worn 0.5, else 0. The first step of a spent
     * climb already plays the spent track, so it takes no overlay ({@code variant == SPENT}).
     */
    public static double tiredWeight(int band, int variant) {
        if (variant == SPENT) return 0.0;
        return switch (band) {
            case 2, 4 -> 1.0; // BodyBand.SPENT, CRASH
            case 1 -> 0.5; // BodyBand.WORN
            default -> 0.0;
        };
    }

    private static void swapSides(double[] v) {
        for (int i = 0; i < 3; i++) {
            double t = v[i];
            v[i] = v[i + 3];
            v[i + 3] = t;
        }
        double s = v[LEAD_SHOULDER], e = v[LEAD_ELBOW];
        v[LEAD_SHOULDER] = v[TRAIL_SHOULDER];
        v[LEAD_ELBOW] = v[TRAIL_ELBOW];
        v[TRAIL_SHOULDER] = s;
        v[TRAIL_ELBOW] = e;
    }

    /** True when the step has a predecessor that is still running at {@code now}; drops the link when it has ended. */
    private static boolean chained(Step s, double now) {
        Step p = s.pred;
        if (p == null) return false;
        if (now - p.start >= p.ticks || p.track == null) {
            s.pred = null;
            return false;
        }
        return true;
    }

    private static double[][] scratch = new double[8][CHANNELS];

    /**
     * The step's pose in its own lead frame into {@code out}, at game time {@code now} (ticks plus partial tick), not yet
     * eased in or out against the walk cycle. A step that followed a running one blends from that one's pose (held at its push
     * key, never restarted), mirrored into this step's frame, over {@link #CHAIN_BLEND} ticks, then plays the chain track.
     */
    public static void pose(Step s, double now, double[] out, int depth) {
        double el = Math.max(0.0, now - s.start);
        Track tr = s.track;
        double own = el * tr.ticks / s.ticks;
        boolean c = depth < scratch.length - 1 && chained(s, now);
        tr.sample(own, out);
        if (c) {
            Step p = s.pred;
            double pel = Math.min(Math.max(0.0, now - p.start), p.track.cap * p.ticks / p.track.ticks);
            double[] pv = scratch[depth];
            pose(p, p.start + pel, pv, depth + 1);
            if (p.rightLead != s.rightLead) swapSides(pv);
            double w = smoothstep(el / CHAIN_BLEND);
            for (int k = 0; k < CHANNELS; k++) out[k] = pv[k] + (out[k] - pv[k]) * w;
        }
    }

    /** Strength (0..1) of the pose against the walk cycle: eased in at a lone step's start, out at its end. */
    public static double envelope(Step s, double now) {
        double el = now - s.start;
        // PROVISIONAL(a0-climb): smoothstep ease in and out (a linear ramp showed a kink at both ends)
        double in = (s.pred != null && chained(s, now)) ? 1.0 : smoothstep(el / POSE_IN);
        double out = smoothstep((s.ticks - el) / POSE_OUT);
        double w = Math.max(0.0, Math.min(in, out));
        return s.half ? w * HALF_POSE_STRENGTH : w;
    }
}
