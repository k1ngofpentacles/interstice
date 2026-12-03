package dev.movingcastle.interstice.client.anim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.movingcastle.castlelib.client.rig.PoseModifier;
import dev.movingcastle.castlelib.client.rig.PoseModifiers;
import dev.movingcastle.castlelib.client.rig.PoseView;
import dev.movingcastle.castlelib.physiology.BodyBand;
import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.client.anim.StepMath.Step;
import java.io.Reader;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A0b step-up pose: a Castle Lib {@link PoseModifier} (priority -10, so the band offsets at priority 100 stack after it)
 * that plays the keys of {@code assets/interstice/rig/moves/step_up.json} by each step's phase (elapsed / ticks), not by the
 * decaying {@code interstice:step_up} state. Returns at once with no active step, in first person (no hand, round 1, 3) and
 * for any pose but standing. Keys are in the lead leg's frame; a left lead mirrors by naming the other sides.
 */
public final class StepPose implements PoseModifier, ResourceManagerReloadListener {
    private static final Logger LOGGER = LoggerFactory.getLogger("interstice");
    public static final int PRIORITY = -10;
    static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "rig/moves/step_up.json");
    private static final double[] OUT = new double[StepMath.CHANNELS];

    public static void register() {
        StepPose p = new StepPose();
        PoseModifiers.register(PRIORITY, p);
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        StepTracker.setData(load(manager));
    }

    static StepMath.Tracks load(ResourceManager manager) {
        try (Reader r = manager.openAsReader(FILE)) {
            JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
            JsonObject tracks = root.getAsJsonObject("tracks");
            return new StepMath.Tracks(track(tracks.getAsJsonObject("fresh")), track(tracks.getAsJsonObject("spent")),
                    track(tracks.getAsJsonObject("chain")), track(tracks.getAsJsonObject("boots")), overlay(root.getAsJsonArray("tired_overlay")));
        } catch (Exception ex) {
            LOGGER.warn("[interstice] step-up pose keys not loaded: {}", ex.toString());
            return null;
        }
    }

    private static double[] overlay(JsonArray a) {
        double[] out = new double[StepMath.CHANNELS];
        if (a == null || a.size() != out.length) return out;
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsDouble();
        return out;
    }

    private static StepMath.Track track(JsonObject o) {
        JsonArray keys = o.getAsJsonArray("keys");
        double[] times = new double[keys.size()];
        double[][] vals = new double[keys.size()][StepMath.CHANNELS];
        for (int i = 0; i < times.length; i++) {
            JsonObject k = keys.get(i).getAsJsonObject();
            times[i] = k.get("t").getAsDouble();
            JsonArray v = k.getAsJsonArray("v");
            if (v.size() != StepMath.CHANNELS) throw new IllegalStateException("key " + i + " has " + v.size() + " values");
            int c = 0;
            for (JsonElement el : v) vals[i][c++] = el.getAsDouble();
        }
        return new StepMath.Track(o.get("ticks").getAsDouble(), o.get("cap").getAsDouble(), times, vals);
    }

    @Override
    public void apply(HumanoidModel<?> model, LivingEntity e, PoseView v) {
        if (v.firstPerson()) return;
        Step s = StepTracker.newest(e);
        if (s == null || e.getPose() != Pose.STANDING || e.isPassenger()) return;
        double now = e.level().getGameTime() + (double) v.partialTick();
        double w = StepMath.envelope(s, now);
        if (w <= 0.0) return;
        double[] o = OUT;
        StepMath.pose(s, now, o, 0);
        StepMath.Tracks data = StepTracker.data();
        if (data != null) {
            double tw = StepMath.tiredWeight(BodyBand.band(BodyBand.of(e.getId())), s.variant);
            if (tw > 0.0) for (int k = 0; k < StepMath.CHANNELS; k++) o[k] += data.tired()[k] * tw;
        }
        String lead = s.rightLead ? "right" : "left";
        String trail = s.rightLead ? "left" : "right";
        var leadLeg = s.rightLead ? model.rightLeg : model.leftLeg;
        var trailLeg = s.rightLead ? model.leftLeg : model.rightLeg;
        var leadArm = s.rightLead ? model.rightArm : model.leftArm;
        var trailArm = s.rightLead ? model.leftArm : model.rightArm;
        // hip and shoulder blend against what the walk cycle already set (xRot, forward = negative); the hinges start at 0
        v.set("hip", "flexion", lead, mix(-Math.toDegrees(leadLeg.xRot), o[StepMath.LEAD_HIP], w));
        v.set("hip", "flexion", trail, mix(-Math.toDegrees(trailLeg.xRot), o[StepMath.TRAIL_HIP], w));
        v.set("knee", "flexion", lead, o[StepMath.LEAD_KNEE] * w);
        v.set("knee", "flexion", trail, o[StepMath.TRAIL_KNEE] * w);
        v.set("ankle", "dorsiflexion", lead, o[StepMath.LEAD_ANKLE] * w);
        v.set("ankle", "dorsiflexion", trail, o[StepMath.TRAIL_ANKLE] * w);
        v.set("shoulder", "flexion", lead, mix(-Math.toDegrees(leadArm.xRot), o[StepMath.LEAD_SHOULDER], w));
        v.set("shoulder", "flexion", trail, mix(-Math.toDegrees(trailArm.xRot), o[StepMath.TRAIL_SHOULDER], w));
        v.set("elbow", "flexion", lead, o[StepMath.LEAD_ELBOW] * w);
        v.set("elbow", "flexion", trail, o[StepMath.TRAIL_ELBOW] * w);
        v.add("waist", "flexion", null, o[StepMath.WAIST] * w);
        v.add("neck", "flexion", null, o[StepMath.NECK] * w);
    }

    private static double mix(double current, double key, double w) {
        return current + (key - current) * w;
    }
}
