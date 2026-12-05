package dev.movingcastle.interstice.fluxbrain.fin;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.movingcastle.interstice.fluxbrain.body.SizeClass;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * The fins' numbers, read from {@code data/interstice/fluxbrain/fins.json} (written by {@code tools/gen_fluxbrain.py}),
 * so they tune without code. Pairs per size: user, decisions.md:777. Everything else is a first guess, each marked in the
 * generator: PROVISIONAL(fin-loss-turn), PROVISIONAL(fin-loss-pull), PROVISIONAL(fin-regrow), PROVISIONAL(fin-airborne),
 * PROVISIONAL(fin-pose), PROVISIONAL(fin-collision). The defaults below are used only when the data is not loaded.
 */
public record FinTuning(double turnCutPerMissing, double turnFloor, double pullTorquePerMissing, double pullForcePerMissing,
                        int regrowTicks, double riseBlocks, double stillSpeed, int stillTicks, double groundSlack,
                        double turnThreshold, double collisionVelocity, int pairs28, int pairs36, int pairs48) {
    public static final FinTuning DEFAULT = new FinTuning(0.35, 0.3, 0.04, 0.02, 600, 1.0, 0.05, 100, 1.5, 0.1, 8.0, 1, 2, 3);
    private static volatile FinTuning current = DEFAULT;

    public static FinTuning get() {
        return current;
    }

    /** Test hook: replaces the numbers until the next reload. */
    public static void set(FinTuning t) {
        current = t;
    }

    /** Fin pairs the brain needs: 1 on the 28, 2 on the 36, 3 on the 48. */
    public int pairs(SizeClass size) {
        return switch (size) {
            case S28 -> pairs28;
            case S36 -> pairs36;
            case S48 -> pairs48;
        };
    }

    /** Fins missing on one side: required minus grown, never below 0. */
    public static int missing(int required, int grown) {
        return Math.max(0, required - grown);
    }

    /** The factor the yaw rate is scaled by per second with {@code missing} fins gone (floored). */
    public double turnFactor(int missing) {
        return Math.max(turnFloor, 1.0 - turnCutPerMissing * missing);
    }

    /**
     * What one physics step does, in the ship's own frame (y up): {@code liftCancel} is a world-up linear impulse,
     * {@code yaw} an angular impulse about local Y, {@code side} a linear impulse along the starboard axis (negative toward port).
     */
    public record Terms(double liftCancel, double yaw, double side) {
        public static final Terms NONE = new Terms(0, 0, 0);

        public boolean isNone() {
            return liftCancel == 0 && yaw == 0 && side == 0;
        }
    }

    /**
     * The flight terms of one physics step of {@code dt} seconds. Not airborne with a fin missing: cancel upward velocity
     * ({@code -mass * vy}, plus {@code gainEstimate}: the upward speed the lift is about to add this step, which Sable applies
     * after the actors run, estimated by the caller from the last step; without it the ship creeps up). Airborne with fins missing: scale the yaw rate by {@code turnFactor^dt} and pull toward the side
     * with more fins gone (yaw torque {@code pullTorque * net * inertiaYaw} per second, sideways force
     * {@code pullForce * net * mass * gravity}); equal losses on both sides cancel the pull, not the cut.
     */
    public Terms flight(int missingPort, int missingStar, boolean airborne, double mass, double inertiaYaw, double gravity,
                        double vyWorld, double gainEstimate, double yawRate, double dt) {
        int total = missingPort + missingStar;
        if (total == 0) {
            return Terms.NONE;
        }
        if (!airborne) {
            double up = vyWorld + Math.max(0.0, gainEstimate);
            return up > 0 ? new Terms(-mass * up, 0, 0) : Terms.NONE;
        }
        int net = missingPort - missingStar;   // positive: toward port (left, yaw about +Y)
        double yaw = inertiaYaw * yawRate * (Math.pow(turnFactor(total), dt) - 1.0) + inertiaYaw * pullTorquePerMissing * net * dt;
        double side = -pullForcePerMissing * net * mass * gravity * dt;
        return new Terms(0, yaw, side);
    }

    /** Reads {@code interstice:fins}; the directory {@code fluxbrain} is shared with the bands listener. */
    public static final class Loader extends SimpleJsonResourceReloadListener {
        public Loader() {
            super(new Gson(), "fluxbrain");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> in, ResourceManager rm, ProfilerFiller profiler) {
            for (Map.Entry<ResourceLocation, JsonElement> e : in.entrySet()) {
                if (!e.getKey().getNamespace().equals("interstice") || !e.getKey().getPath().equals("fins")
                        || !e.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject o = e.getValue().getAsJsonObject();
                JsonObject p = o.getAsJsonObject("pairs");
                FinTuning d = DEFAULT;
                current = new FinTuning(num(o, "turn_cut_per_missing", d.turnCutPerMissing), num(o, "turn_floor", d.turnFloor),
                        num(o, "pull_torque_per_missing", d.pullTorquePerMissing),
                        num(o, "pull_force_per_missing", d.pullForcePerMissing), (int) num(o, "regrow_ticks", d.regrowTicks),
                        num(o, "rise_blocks", d.riseBlocks), num(o, "still_speed", d.stillSpeed),
                        (int) num(o, "still_ticks", d.stillTicks), num(o, "ground_slack", d.groundSlack),
                        num(o, "turn_threshold", d.turnThreshold), num(o, "collision_velocity", d.collisionVelocity),
                        p == null ? d.pairs28 : (int) num(p, "28", d.pairs28), p == null ? d.pairs36 : (int) num(p, "36", d.pairs36),
                        p == null ? d.pairs48 : (int) num(p, "48", d.pairs48));
                return;
            }
            current = DEFAULT;
        }

        private static double num(JsonObject o, String k, double dflt) {
            return o.has(k) ? o.get(k).getAsDouble() : dflt;
        }
    }
}
