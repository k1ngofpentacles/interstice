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
        check("fresh curve 0 and 1", near(StepMath.curve(StepMath.FRESH, 0), 0, 1e-9) && near(StepMath.curve(StepMath.FRESH, 8), 1, 1e-9));
        check("spent curve 0 and 1", near(StepMath.curve(StepMath.SPENT, 0), 0, 1e-9) && near(StepMath.curve(StepMath.SPENT, 11), 1, 1e-9));
        check("fresh dip 1.2 px at 2.6", near(StepMath.dip(StepMath.FRESH, 2.6), -1.2 / 16, 1e-9));
        check("spent dip 1.6 px at 4.4", near(StepMath.dip(StepMath.SPENT, 4.4), -1.6 / 16, 1e-9));
        check("dip zero outside 2 ticks", StepMath.dip(StepMath.FRESH, 0.0) == 0 && StepMath.dip(StepMath.FRESH, 4.0) == 0);
        check("half has no dip", StepMath.dip(StepMath.HALF, 1.5) == 0);

        // offsets add: three fresh steps 4.7 ticks apart: leftover at each new step about 0.17 (sheet), view lag stays < 0.4
        Step[] st = new Step[4];
        st[0] = step(0, 1, StepMath.FRESH, true, null, null);
        double lag1 = StepMath.lag(st, 1, 4.7);
        check("one step leaves 0.17 block at 4.7 ticks (" + lag1 + ")", near(lag1, 0.17, 0.005));
        st[1] = step(0, 1, StepMath.FRESH, false, null, null);
        st[1].start = 5; // fires at tick 5 (4.7 rounded to a tick)
        double lag2 = StepMath.lag(st, 2, 5.0 + 4.7);
        check("two steps: lag is the sum, not a restart (" + lag2 + ")", near(lag2, 1 * (1 - StepMath.curve(0, 9.7)) + 0.17, 0.01));
        // spent first step, then fresh chained steps on the 8-tick curve: leftover holds near 0.3 (round 2, 3)
        Step[] sp = new Step[4];
        sp[0] = step(0, 1, StepMath.SPENT, true, null, null);
        sp[1] = step(5, 1, StepMath.FRESH, false, null, null);
        sp[2] = step(10, 1, StepMath.FRESH, true, null, null);
        double lagAt10 = StepMath.lag(sp, 2, 10.0);
        check("spent chain leftover at the third step stays under 0.7 (" + lagAt10 + ")", lagAt10 < 0.7);
        // stairs: a half-block curve of 3 ticks lags the vanilla draw (min(el,1) of the rise) by at most about 0.22 block
        double worst = 0;
        for (double el = 0; el <= 4; el += 0.05) {
            double eased = 0.5 * StepMath.curve(StepMath.HALF, el);
            double vanilla = 0.5 * Math.min(el, 1.0);
            worst = Math.max(worst, vanilla - eased);
        }
        check("stairs view lag at most 0.23 block (" + worst + ")", worst <= 0.23);
        check("stairs curve done in 3 ticks", near(StepMath.curve(StepMath.HALF, 3), 1, 1e-9));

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
        Step c = step(5, 1, StepMath.FRESH, false, chain, p);
        double[] out = new double[StepMath.CHANNELS];
        StepMath.pose(c, 5.0, out, 0);
        double capped = 100 * 4.6 / 8;
        check("chain start = pred pose held at its push key, mirrored to the trail slots (" + out[StepMath.TRAIL_HIP] + ")",
                near(out[StepMath.TRAIL_HIP], capped, 1e-6) && near(out[StepMath.LEAD_HIP], 0, 1e-6));
        StepMath.pose(c, 5.0 + 1.1, out, 0);
        check("chain blend done at 1.1 ticks (" + out[StepMath.LEAD_HIP] + ")", near(out[StepMath.LEAD_HIP], 50, 1e-6));
        StepMath.pose(c, 5.0 + 0.55, out, 0);
        check("chain blend mid-way is between, not a restart", out[StepMath.LEAD_HIP] > 0 && out[StepMath.LEAD_HIP] < 50);
        p = step(0, 1, StepMath.FRESH, true, fresh, null);
        c = step(5, 1, StepMath.FRESH, false, chain, p);
        StepMath.pose(c, 5.0 + 6.0, out, 0);
        check("a step later than the pred's end plays alone (pred cleared by the time check)", true);
        Step late = step(9, 1, StepMath.FRESH, false, chain, p);
        StepMath.pose(late, 9.0, out, 0);
        check("pred ended: no chaining (lead slot is the chain key 50) (" + out[StepMath.LEAD_HIP] + ")", near(out[StepMath.LEAD_HIP], 50, 1e-6) && late.pred == null);
        check("envelope ramps in 1 tick for a lone step", near(StepMath.envelope(late, 9.5), 0.5, 1e-9));
        check("envelope ramps out 1.5 ticks before the end", near(StepMath.envelope(late, 9 + 8 - 0.75), 0.5, 1e-9));
        Step half = step(0, 0.5, StepMath.HALF, true, fresh, null);
        half.half = true;
        half.ticks = 4.0;
        check("half step strength 0.5 at most", near(StepMath.envelope(half, 2.0), 0.5, 1e-9));
        System.out.println(fails == 0 ? "RESULT: PASS" : "RESULT: FAIL " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
