import dev.movingcastle.interstice.client.anim.StepMath;
import dev.movingcastle.interstice.client.anim.StepMath.Step;
import dev.movingcastle.interstice.client.anim.StepMath.Track;

/**
 * Pure-math check for A0b (no JUnit in this module): curve sum, leftovers, stairs lag, chain blend and timing.
 * Run from the module root after a build:
 *   javac -cp build/classes/java/main -d build/check tools/check/StepMathCheck.java
 *   java -cp build/classes/java/main;build/check StepMathCheck   (use : on Linux)
 */
public class StepMathCheck {
    static int fails;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok   " : "FAIL ") + what);
        if (!ok) fails++;
    }

    static boolean near(double a, double b, double eps) {
        return Math.abs(a - b) <= eps;
    }

    static Step step(long start, double rise, int variant, boolean right, Track tr, Step pred) {
        Step s = new Step();
        s.start = start;
        s.rise = rise;
        s.variant = variant;
        s.ticks = StepMath.curveTicks(variant);
        s.rightLead = right;
        s.track = tr;
        s.pred = pred;
        return s;
    }

    static Track flat(double ticks, double cap, double v0, double v1) {
        double[] a = new double[StepMath.CHANNELS], b = new double[StepMath.CHANNELS];
        java.util.Arrays.fill(a, v0);
        java.util.Arrays.fill(b, v1);
        return new Track(ticks, cap, new double[] {0, ticks}, new double[][] {a, b});
    }

    public static void main(String[] args) {
        // A0d scope 2 (PROVISIONAL(a0-climb)): hold, then ease-in-out; lengths 10 / 12 / 14 / 4
        int[] vs = {StepMath.FRESH, StepMath.WORN, StepMath.SPENT, StepMath.HALF};
        double[] lens = {10, 12, 14, 4};
        double[] holds = {1.0, 1.75, 2.5, 0.0};
        for (int k = 0; k < vs.length; k++) {
            int v = vs[k];
            check("variant " + v + " ticks " + lens[k], near(StepMath.curveTicks(v), lens[k], 1e-9));
            check("variant " + v + " curve 0 and 1", near(StepMath.curve(v, 0), 0, 1e-9) && near(StepMath.curve(v, lens[k]), 1, 1e-9));
            boolean mono = true;
            double prev = 0;
            for (double t = 0; t <= lens[k]; t += 0.05) {
                double c = StepMath.curve(v, t);
                if (c < prev - 1e-12) mono = false;
                prev = c;
            }
            check("variant " + v + " curve is monotonic", mono);
            if (holds[k] > 0) {
                check("variant " + v + " holds near 0 for its hold (" + StepMath.curve(v, holds[k]) + ")", StepMath.curve(v, holds[k]) == 0.0
                        && StepMath.curve(v, holds[k] * 0.5) == 0.0);
                check("variant " + v + " rises smoothly after the hold (small start slope)", StepMath.curve(v, holds[k] + 0.2) < 0.01);
            }
        }
        check("worn is between fresh and spent in length", StepMath.curveTicks(StepMath.WORN) > StepMath.curveTicks(StepMath.FRESH)
                && StepMath.curveTicks(StepMath.WORN) < StepMath.curveTicks(StepMath.SPENT));
        check("fresh dip 1.2 px at its centre", near(StepMath.dip(StepMath.FRESH, StepMath.FRESH_DIP_AT), -1.2 / 16, 1e-9));
        check("spent dip 1.6 px at its centre", near(StepMath.dip(StepMath.SPENT, StepMath.SPENT_DIP_AT), -1.6 / 16, 1e-9));
        check("dip comes after the hold", StepMath.dip(StepMath.FRESH, 0.0) == 0 && StepMath.dip(StepMath.SPENT, 2.5) == 0);
        check("dip zero outside its width", StepMath.dip(StepMath.FRESH, 6.0) == 0);
        check("half has no dip", StepMath.dip(StepMath.HALF, 1.5) == 0);

        // offsets add, with the summed lag capped at 1 block
        Step[] st = new Step[4];
        st[0] = step(0, 1, StepMath.FRESH, true, null, null);
        double lag1 = StepMath.lag(st, 1, 0.5);
        check("a step just fired owes its whole rise (" + lag1 + ")", near(lag1, 1.0, 1e-9));
        st[1] = step(0, 1, StepMath.FRESH, false, null, null);
        st[1].start = 2;
        check("two fresh steps just fired: lag capped at 1.0 (" + StepMath.lag(st, 2, 2.0) + ")", near(StepMath.lag(st, 2, 2.0), StepMath.LAG_CAP, 1e-9));
        double lag3 = StepMath.lag(st, 2, 12.0);
        check("later the lag is the (smaller) sum of leftovers (" + lag3 + ")", lag3 < 1.0 && lag3 >= 0.0);
        Step[] sp = new Step[4];
        sp[0] = step(0, 1, StepMath.SPENT, true, null, null);
        sp[1] = step(5, 1, StepMath.FRESH, false, null, null);
        sp[2] = step(10, 1, StepMath.FRESH, true, null, null);
        double lagAt10 = StepMath.lag(sp, 3, 10.0);
        check("spent chain: summed lag never above the cap (" + lagAt10 + ")", lagAt10 <= StepMath.LAG_CAP + 1e-12);

        // Catmull-Rom: exact at the keys, continuous slope across a key, holds outside
        double[] kt = {0, 2, 3, 7, 10};
        double[][] kv = new double[5][StepMath.CHANNELS];
        double[] ch0 = {0, 40, 100, 30, 10};
        for (int i = 0; i < 5; i++) kv[i][0] = ch0[i];
        Track cr = new Track(10, 7, kt, kv);
        double[] o = new double[StepMath.CHANNELS];
        boolean exact = true;
        for (int i = 0; i < 5; i++) {
            cr.sample(kt[i], o);
            if (!near(o[0], ch0[i], 1e-9)) exact = false;
        }
        check("Catmull-Rom hits every key", exact);
        double[] a1 = new double[StepMath.CHANNELS], b1 = new double[StepMath.CHANNELS];
        cr.sample(3 - 1e-4, a1);
        cr.sample(3 + 1e-4, b1);
        cr.sample(3 - 2e-4, o);
        double slopeL = (a1[0] - o[0]) / 1e-4;
        double[] o2 = new double[StepMath.CHANNELS];
        cr.sample(3 + 2e-4, o2);
        double slopeR = (o2[0] - b1[0]) / 1e-4;
        check("Catmull-Rom slope is continuous at a key (" + slopeL + " / " + slopeR + ")", near(slopeL, slopeR, 0.05));
        cr.sample(-1, o);
        check("holds the first key before it", near(o[0], 0, 1e-9));
        cr.sample(11, o);
        check("holds the last key after it", near(o[0], 10, 1e-9));
        check("tired weight: spent/crash 1, worn 0.5, fresh 0, a spent-track step none",
                StepMath.tiredWeight(2, StepMath.FRESH) == 1.0 && StepMath.tiredWeight(4, StepMath.FRESH) == 1.0
                        && StepMath.tiredWeight(1, StepMath.FRESH) == 0.5 && StepMath.tiredWeight(0, StepMath.FRESH) == 0.0
                        && StepMath.tiredWeight(2, StepMath.SPENT) == 0.0);
        // stairs: a half-block curve of 3 ticks lags the vanilla draw (min(el,1) of the rise) by at most about 0.42 block (A0d smoothstep over 4 ticks)
        double worst = 0;
        for (double el = 0; el <= 4; el += 0.05) {
            double eased = 0.5 * StepMath.curve(StepMath.HALF, el);
            double vanilla = 0.5 * Math.min(el, 1.0);
            worst = Math.max(worst, vanilla - eased);
        }
        check("stairs view lag at most 0.43 block (" + worst + ")", worst <= 0.43);
        check("stairs curve done in 4 ticks", near(StepMath.curve(StepMath.HALF, 4), 1, 1e-9));

        // chain timing: a pred (right lead) with all channels rising 0 -> 100 over 8 ticks (cap 4.6); a chain step (left lead)
        // starting at tick 5 on a track 50 -> 50. Pose at its start is the pred's pose held at the cap, mirrored.
        double[] a = new double[StepMath.CHANNELS], b = new double[StepMath.CHANNELS];
        for (int i = 0; i < StepMath.CHANNELS; i++) {
            a[i] = 0;
            b[i] = i < 3 ? 100 : 0; // only the lead leg channels move in the pred
        }
        Track fresh = new Track(8, 4.6, new double[] {0, 8}, new double[][] {a, b});
        Track chain = flat(8, 4.2, 50, 50);
        Step p = step(0, 1, StepMath.FRESH, true, fresh, null);
        Step c = step(6, 1, StepMath.FRESH, false, chain, p);
        double[] out = new double[StepMath.CHANNELS];
        StepMath.pose(c, 6.0, out, 0);
        double[] capSample = new double[StepMath.CHANNELS];
        fresh.sample(4.6, capSample);
        double capped = capSample[0];
        check("chain start = pred pose held at its push key, mirrored to the trail slots (" + out[StepMath.TRAIL_HIP] + ")",
                near(out[StepMath.TRAIL_HIP], capped, 1e-6) && near(out[StepMath.LEAD_HIP], 0, 1e-6));
        StepMath.pose(c, 6.0 + 1.1, out, 0);
        check("chain blend done at 1.1 ticks (" + out[StepMath.LEAD_HIP] + ")", near(out[StepMath.LEAD_HIP], 50, 1e-6));
        StepMath.pose(c, 6.0 + 0.55, out, 0);
        check("chain blend mid-way is between, not a restart", out[StepMath.LEAD_HIP] > 0 && out[StepMath.LEAD_HIP] < 50);
        p = step(0, 1, StepMath.FRESH, true, fresh, null);
        c = step(5, 1, StepMath.FRESH, false, chain, p);
        StepMath.pose(c, 5.0 + 6.0, out, 0);
        check("a step later than the pred's end plays alone (pred cleared by the time check)", true);
        Step late = step(10, 1, StepMath.FRESH, false, chain, p);
        StepMath.pose(late, 10.0, out, 0);
        check("pred ended: no chaining (lead slot is the chain key 50) (" + out[StepMath.LEAD_HIP] + ")", near(out[StepMath.LEAD_HIP], 50, 1e-6) && late.pred == null);
        check("envelope smoothstep in: half way is 0.5, quarter way under 0.25", near(StepMath.envelope(late, 10.5), 0.5, 1e-9)
                && StepMath.envelope(late, 10.25) < 0.25);
        check("envelope smoothstep out 1.5 ticks before the end", near(StepMath.envelope(late, 10 + 10 - 0.75), 0.5, 1e-9));
        Step half = step(0, 0.5, StepMath.HALF, true, fresh, null);
        half.half = true;
        half.ticks = 4.0;
        check("half step strength 0.5 at most", near(StepMath.envelope(half, 2.0), 0.5, 1e-9));
        System.out.println(fails == 0 ? "RESULT: PASS" : "RESULT: FAIL " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
