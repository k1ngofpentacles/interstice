package dev.movingcastle.interstice.client.anim;

import dev.movingcastle.interstice.move.StepTiming;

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

    public static final int BOOTS = 4;

    /** PROVISIONAL(a0-stairs, a0-climb): the half-block (stairs, slabs) step: curve ticks, pose ticks, pose strength. */
    public static final double HALF_CURVE_TICKS = StepTiming.ticks(StepTiming.HALF);
    public static final double HALF_POSE_TICKS = HALF_CURVE_TICKS;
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
        /** Boots only: the tick-2 ring has been spawned. */
        public boolean ring;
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

    // ------------------------------------------------------------------ height tables (the approved sheet)
    /** PROVISIONAL(a0-climb): the most the summed lag of chained steps may sink the body below the hitbox (blocks); the tired sag is 1.19. */
    public static final double LAG_CAP = 1.25;
    /** How far above the hitbox the summed boots float may lift the body (blocks). */
    public static final double FLOAT_CAP = 0.25;

    /**
     * A table of heights (blocks above the start, a one-block step) at ticks, sampled with a monotone cubic
     * (Fritsch-Carlson): no overshoot except where the table itself overshoots (the boots float 1.07, the crouch below 0).
     */
    public static final class Table {
        final double[] x, y, m;

        public Table(double[] x, double[] y) {
            this.x = x;
            this.y = y;
            int n = x.length;
            double[] d = new double[n - 1];
            for (int k = 0; k < n - 1; k++) d[k] = (y[k + 1] - y[k]) / (x[k + 1] - x[k]);
            m = new double[n];
            m[0] = d[0];
            m[n - 1] = d[n - 2];
            for (int k = 1; k < n - 1; k++) m[k] = d[k - 1] * d[k] <= 0.0 ? 0.0 : 0.5 * (d[k - 1] + d[k]);
            for (int k = 0; k < n - 1; k++) {
                if (d[k] == 0.0) {
                    m[k] = 0.0;
                    m[k + 1] = 0.0;
                    continue;
                }
                double a = m[k] / d[k], b = m[k + 1] / d[k];
                if (a < 0.0) m[k] = 0.0;
                if (b < 0.0) m[k + 1] = 0.0;
                a = Math.max(a, 0.0);
                b = Math.max(b, 0.0);
                double s = a * a + b * b;
                if (s > 9.0) {
                    double tau = 3.0 / Math.sqrt(s);
                    m[k] = tau * a * d[k];
                    m[k + 1] = tau * b * d[k];
                }
            }
        }

        public double at(double t) {
            int n = x.length;
            if (t <= x[0]) return y[0];
            if (t >= x[n - 1]) return y[n - 1];
            int i = 1;
            while (x[i] < t) i++;
            double h = x[i] - x[i - 1];
            double u = (t - x[i - 1]) / h;
            double u2 = u * u, u3 = u2 * u;
            return (2 * u3 - 3 * u2 + 1) * y[i - 1] + (u3 - 2 * u2 + u) * h * m[i - 1]
                    + (-2 * u3 + 3 * u2) * y[i] + (u3 - u2) * h * m[i];
        }

        public double lengthTicks() {
            return x[x.length - 1];
        }
    }

    /** Ratio of the approved lengths (decisions.md:544) to the A0e ones: rested and tired 8/10 and 16/20. */
    private static final double R = 0.8;

    /** Rested (FRESH, SURGE): the A0e 10-tick table with every knot's tick x0.8 (knots at 0, 0.8 ... 8.0). 8 ticks. */
    static final Table RESTED = new Table(scale(new double[] {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10}, R),
            new double[] {0.00, -0.07, -0.11, 0.07, 0.22, 0.31, 0.48, 0.69, 0.86, 0.97, 1.00});
    /** Tired (SPENT, CRASH): the A0e 20-tick table with every knot's tick x0.8 (ends at 16). */
    static final Table TIRED = new Table(scale(new double[] {0, 1, 2, 5, 8, 11, 15, 18, 20}, R),
            new double[] {0.00, -0.12, -0.19, -0.09, 0.22, 0.41, 0.85, 0.96, 1.00});
    /** Boots of the Traveller: no crouch, the sheet's ticks 0..5; the float is the 1.07 at tick 4. 5 ticks. */
    static final Table BOOTS_TABLE = new Table(new double[] {0, 1, 2, 3, 4, 5},
            new double[] {0.02, 0.38, 0.72, 0.98, 1.07, 1.00});
    /** Worn: the mean of the rested and tired tables over the same share of their length, 12 ticks (sampled each tick). */
    static final Table WORN_TABLE = mean(RESTED, TIRED, 12);
    /** Stairs and half blocks: the rested table time-scaled to 4 ticks (the rise is half, so the heights are too). */
    static final Table HALF_TABLE = scaled(RESTED, 4);

    private static double[] scale(double[] x, double r) {
        double[] o = new double[x.length];
        for (int i = 0; i < x.length; i++) o[i] = x[i] * r;
        return o;
    }

    private static Table mean(Table a, Table b, int ticks) {
        double[] x = new double[ticks + 1], y = new double[ticks + 1];
        for (int i = 0; i <= ticks; i++) {
            double u = (double) i / ticks;
            x[i] = i;
            y[i] = 0.5 * (a.at(u * a.lengthTicks()) + b.at(u * b.lengthTicks()));
        }
        return new Table(x, y);
    }

    private static Table scaled(Table a, int ticks) {
        double[] x = new double[ticks + 1], y = new double[ticks + 1];
        for (int i = 0; i <= ticks; i++) {
            x[i] = i;
            y[i] = a.at((double) i / ticks * a.lengthTicks());
        }
        return new Table(x, y);
    }

    static Table table(int variant) {
        return switch (variant) {
            case SPENT -> TIRED;
            case WORN -> WORN_TABLE;
            case HALF -> HALF_TABLE;
            case BOOTS -> BOOTS_TABLE;
            default -> RESTED;
        };
    }

    /** Ticks the height curve of a variant takes (and the length of the step's pose and slow). */
    public static double curveTicks(int variant) {
        return StepTiming.ticks(variant);
    }

    /** Share of the rise the eased body has shown after {@code t} ticks: below 0 in the crouch, above 1 in the boots' float. */
    public static double curve(int variant, double t) {
        return table(variant).at(t);
    }

    /** Back offset (blocks, <= 0) of a variant {@code t} ticks after its step, from the common timing. */
    public static double back(int variant, double t) {
        return StepTiming.back(variant, t);
    }

    /** What the eased body still owes the hitbox: sum of rise * (1 - curve) over the steps (offsets add); below 0 in a float. */
    public static double lag(Step[] steps, int n, double now) {
        double sum = 0.0;
        for (int i = 0; i < n; i++) {
            Step s = steps[i];
            double el = Math.max(0.0, now - s.start);
            if (el < s.ticks) sum += s.rise * (1.0 - curve(s.variant, el));
        }
        return Math.max(-FLOAT_CAP, Math.min(sum, LAG_CAP));
    }

    /** The most backward offset of the running steps (they do not add: the body is never more than a quarter block back). */
    public static double backs(Step[] steps, int n, double now) {
        double low = 0.0;
        for (int i = 0; i < n; i++) {
            Step s = steps[i];
            double el = Math.max(0.0, now - s.start);
            if (el < s.ticks) low = Math.min(low, back(s.variant, el));
        }
        return low;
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
    public record Tracks(Track fresh, Track spent, Track chain, Track boots, double[] tired) {
        public Tracks {
            if (tired == null || tired.length != CHANNELS) tired = new double[CHANNELS];
        }
    }

    /**
     * A0d: strength (0..1) of the tired overlay for a band: spent and crash 1, worn 0.5, else 0. The first step of a spent
     * climb already plays the spent track, so it takes no overlay ({@code variant == SPENT}).
     */
    public static double tiredWeight(int band, int variant) {
        if (variant == SPENT || variant == BOOTS) return 0.0;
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
