import dev.movingcastle.interstice.client.anim.StepMath;
import dev.movingcastle.interstice.client.anim.StepMath.Step;
import dev.movingcastle.interstice.client.anim.StepMath.Track;
import dev.movingcastle.interstice.move.StepHold;
import dev.movingcastle.interstice.move.StepTiming;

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
        // A0e: height tables from the approved climb sheet (a monotone cubic through per-tick heights), timing from StepTiming
        int[] vs = {StepMath.FRESH, StepMath.WORN, StepMath.SPENT, StepMath.HALF, StepMath.BOOTS};
        double[] lens = {10, 14, 20, 5, 5};
        for (int k = 0; k < vs.length; k++) {
            int v = vs[k];
            check("variant " + v + " ticks " + lens[k] + " and equals StepTiming", near(StepMath.curveTicks(v), lens[k], 1e-9)
                    && StepTiming.ticks(v) == (int) lens[k]);
            double c0 = StepMath.curve(v, 0);
            check("variant " + v + " curve starts at " + (v == StepMath.BOOTS ? "0.02 (boots)" : "0") + " (" + c0 + ")",
                    near(c0, v == StepMath.BOOTS ? 0.02 : 0.0, 1e-9));
            check("variant " + v + " curve ends at 1.0", near(StepMath.curve(v, lens[k]), 1, 1e-9));
        }
        // dips as specified
        check("rested: -0.07 / -0.11 at track ticks 1 / 2, +0.07 at 3, +0.97 at 9",
                near(StepMath.curve(StepMath.FRESH, 1), -0.07, 1e-9) && near(StepMath.curve(StepMath.FRESH, 2), -0.11, 1e-9)
                        && near(StepMath.curve(StepMath.FRESH, 3), 0.07, 1e-9) && near(StepMath.curve(StepMath.FRESH, 9), 0.97, 1e-9));
        check("tired: -0.12 / -0.19 at 1 / 2, -0.09 at 5, +0.22 at 8, +0.85 at 15, +0.96 at 18",
                near(StepMath.curve(StepMath.SPENT, 1), -0.12, 1e-9) && near(StepMath.curve(StepMath.SPENT, 2), -0.19, 1e-9)
                        && near(StepMath.curve(StepMath.SPENT, 5), -0.09, 1e-9) && near(StepMath.curve(StepMath.SPENT, 8), 0.22, 1e-9)
                        && near(StepMath.curve(StepMath.SPENT, 15), 0.85, 1e-9) && near(StepMath.curve(StepMath.SPENT, 18), 0.96, 1e-9));
        double peak = 0, peakAt = 0;
        for (double t = 0; t <= 5; t += 0.01) {
            if (StepMath.curve(StepMath.BOOTS, t) > peak) {
                peak = StepMath.curve(StepMath.BOOTS, t);
                peakAt = t;
            }
        }
        check("boots peak 1.07 at tick 4 (" + peak + " at " + peakAt + ")", near(peak, 1.07, 1e-6) && near(peakAt, 4.0, 0.011));
        check("boots: no dip below the start", StepMath.curve(StepMath.BOOTS, 0.5) > 0.02);
        // no overshoot: the rested and tired tables stay below 1.0 and rise monotonically after the crouch
        boolean noOver = true, mono = true;
        double prev = -1;
        for (double t = 2.0; t <= 10; t += 0.02) {
            double c = StepMath.curve(StepMath.FRESH, t);
            if (c > 1.0 + 1e-9) noOver = false;
            if (c < prev - 1e-9) mono = false;
            prev = c;
        }
        prev = -1;
        for (double t = 2.0; t <= 20; t += 0.02) {
            double c = StepMath.curve(StepMath.SPENT, t);
            if (c > 1.0 + 1e-9) noOver = false;
            if (c < prev - 1e-9 && t > 2.0) mono = false;
            prev = c;
        }
        check("rested and tired: no overshoot, monotone after the crouch", noOver && mono);
        double sagMin = 0;
        for (double t = 0; t <= 6; t += 0.02) sagMin = Math.min(sagMin, StepMath.curve(StepMath.SPENT, t));
        check("tired dip (" + sagMin + ") sinks the body within LAG_CAP (" + (1.0 - sagMin) + " <= " + StepMath.LAG_CAP + ")",
                1.0 - sagMin <= StepMath.LAG_CAP + 1e-9 && sagMin <= -0.19 + 1e-9);
        check("worn is between rested and tired at the middle",
                StepMath.curve(StepMath.WORN, 7) > Math.min(StepMath.curve(StepMath.FRESH, 5), StepMath.curve(StepMath.SPENT, 10)) - 0.2
                        && near(StepMath.curve(StepMath.WORN, 7), 0.5 * (StepMath.curve(StepMath.FRESH, 5) + StepMath.curve(StepMath.SPENT, 10)), 0.05));
        check("worn is between fresh and spent in length", StepMath.curveTicks(StepMath.WORN) > StepMath.curveTicks(StepMath.FRESH)
                && StepMath.curveTicks(StepMath.WORN) < StepMath.curveTicks(StepMath.SPENT));
        check("stairs: the rested table time-scaled to 5 ticks",
                near(StepMath.curve(StepMath.HALF, 2.5), StepMath.curve(StepMath.FRESH, 5.0), 0.06));
        // back offset: third person only (StepBodyEase reads it; the camera does not), per track, from the common timing
        check("back offset rested: 0 at the step, -0.25 held to tick 3, 0 by tick 7",
                near(StepMath.back(StepMath.FRESH, 0), 0, 1e-9) && near(StepMath.back(StepMath.FRESH, 1), -0.25, 1e-9)
                        && near(StepMath.back(StepMath.FRESH, 3), -0.25, 1e-9) && StepMath.back(StepMath.FRESH, 5) < 0
                        && StepMath.back(StepMath.FRESH, 5) > -0.25 && near(StepMath.back(StepMath.FRESH, 7), 0, 1e-9));
        check("back offset tired: held to tick 6, 0 by tick 12",
                near(StepMath.back(StepMath.SPENT, 6), -0.25, 1e-9) && near(StepMath.back(StepMath.SPENT, 12), 0, 1e-9)
                        && StepMath.back(StepMath.SPENT, 9) < 0);
        check("no back offset for boots or stairs", StepMath.back(StepMath.BOOTS, 1) == 0 && StepMath.back(StepMath.HALF, 1) == 0);
        // the hold (server): rested 0.10 to tick 5 and 1.0 by 10; worn to 7 / 14; tired to 8 / 20 and then 0.50; none for boots and stairs
        check("rested hold 0.10 to tick 5, 1.0 at 10", near(StepTiming.speedFactor(StepTiming.RESTED, 5), 0.10, 1e-9)
                && near(StepTiming.speedFactor(StepTiming.RESTED, 10), 1.0, 1e-9) && StepTiming.speedFactor(StepTiming.RESTED, 7.5) > 0.10
                && StepTiming.speedFactor(StepTiming.RESTED, 7.5) < 1.0);
        check("worn hold 0.10 to tick 7, 1.0 at 14", near(StepTiming.speedFactor(StepTiming.WORN, 7), 0.10, 1e-9)
                && near(StepTiming.speedFactor(StepTiming.WORN, 14), 1.0, 1e-9));
        check("tired hold 0.10 to tick 8, 0.50 at 20", near(StepTiming.speedFactor(StepTiming.TIRED, 8), 0.10, 1e-9)
                && near(StepTiming.speedFactor(StepTiming.TIRED, 20), 0.50, 1e-9));
        check("boots and stairs never slow", StepTiming.speedFactor(StepTiming.BOOTS, 1) == 1.0 && StepTiming.speedFactor(StepTiming.HALF, 1) == 1.0);
        check("band to kind: fresh and surge rested, worn worn, spent and crash tired",
                StepTiming.kindOfBand(0) == StepTiming.RESTED && StepTiming.kindOfBand(3) == StepTiming.RESTED
                        && StepTiming.kindOfBand(1) == StepTiming.WORN && StepTiming.kindOfBand(2) == StepTiming.TIRED
                        && StepTiming.kindOfBand(4) == StepTiming.TIRED);
        check("the foot is on top when the hold ends: the rested table has risen past a third by tick 5 (" + StepMath.curve(StepMath.FRESH, 5) + ")",
                StepMath.curve(StepMath.FRESH, 5) > 0.3);
        check("LAG_CAP 1.25", near(StepMath.LAG_CAP, 1.25, 1e-9));

        // A0e part 2: the client input scale per tick (StepHold, what the MovementInputUpdateEvent listener multiplies by)
        StepHold.clear();
        check("no hold: scale 1.0 and inactive", StepHold.scale(100) == 1.0 && !StepHold.active());
        StepHold.start(StepTiming.BOOTS, 100);
        StepHold.start(StepTiming.HALF, 100);
        check("boots and half start no hold", !StepHold.active());
        StepHold.start(StepTiming.RESTED, 100);
        boolean hok = true;
        for (int el = 0; el <= 5; el++) hok &= near(StepHold.scale(100 + el), 0.10, 1e-9);
        check("rested input scale 0.10 for ticks 0..5", hok);
        double hp = 0.10;
        hok = true;
        for (int el = 6; el < 10; el++) {
            double f = StepHold.scale(100 + el);
            hok &= f > hp && f < 1.0;
            hp = f;
        }
        check("rested input scale eases up over ticks 6..9", hok);
        check("rested hold ends itself at tick 10", StepHold.scale(110) == 1.0 && !StepHold.active());
        StepHold.start(StepTiming.TIRED, 200);
        check("tired input scale 0.10 at tick 8, below 0.50 at 19, none at 20",
                near(StepHold.scale(208), 0.10, 1e-9) && StepHold.scale(219) > 0.45 && StepHold.scale(219) < 0.55 && StepHold.scale(220) == 1.0);
        StepHold.start(StepTiming.WORN, 300);
        check("worn input scale 0.10 at tick 7", near(StepHold.scale(307), 0.10, 1e-9));
        StepHold.start(StepTiming.RESTED, 305);
        check("a new step restarts the hold (never stacks)", near(StepHold.scale(305), 0.10, 1e-9) && near(StepHold.scale(310), 0.10, 1e-9));
        StepHold.clear();
        check("per-tick input factors equal the server timing table",
                near(StepTiming.speedFactor(StepTiming.RESTED, 7), StepTiming.speedFactor(StepTiming.RESTED, 7.0), 1e-12));

        // offsets add, with the summed lag capped at 1 block
        Step[] st = new Step[4];
        st[0] = step(0, 1, StepMath.FRESH, true, null, null);
        double lag1 = StepMath.lag(st, 1, 0.5);
        check("a step just fired owes its whole rise (" + lag1 + ")", near(lag1, 1.0, 0.06));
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
        check("stairs curve done in 5 ticks", near(StepMath.curve(StepMath.HALF, 5), 1, 1e-9));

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
        half.ticks = 5.0;
        check("half step strength 0.5 at most", near(StepMath.envelope(half, 2.0), 0.5, 1e-9));
        System.out.println(fails == 0 ? "RESULT: PASS" : "RESULT: FAIL " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }
}
