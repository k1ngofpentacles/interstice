package dev.movingcastle.interstice.client.anim;

import dev.movingcastle.castlelib.client.rig.PoseStates;
import dev.movingcastle.castlelib.physiology.BodyBand;
import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.client.anim.StepMath.Step;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A0b step detection and the eased height (client only). Per player: the last tick's target height and up to
 * {@link #MAX_STEPS} active steps. A step is a rise in the target height while on the ground: FULL above half a block and
 * at most one (a jump's first tick leaves onGround false, LivingEntity.jumpFromGround), HALF above 0.3 and up to half
 * (stairs, slabs). The target height is {@code lerpTargetY()} (Entity.java:2117, LivingEntity.java:2925): for a remote
 * player that is the network position the render position is still lerping toward (RemotePlayer.aiStep:47), for the local
 * player it is {@code getY()}. Idle players cost one comparison per tick; a player with no steps costs one map miss per frame.
 */
public final class StepTracker {
    private static final Logger LOGGER = LoggerFactory.getLogger("interstice");
    public static final ResourceLocation STATE_ID = ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "step_up");
    public static final int MAX_STEPS = 4;
    public static final double FULL_MIN = 0.5;
    public static final double HALF_MIN = 0.3;

    /** The steps of one player. */
    static final class Track {
        double lastY;
        boolean seen;
        final Step[] steps = new Step[MAX_STEPS];
        int n;
    }

    private static final Map<Integer, Track> TRACKS = new HashMap<>();
    private static boolean syncLogged;
    private static volatile StepMath.Tracks data;

    private StepTracker() {
    }

    public static void init() {
        PoseStates.register(STATE_ID, (e, pt) -> value(e, pt));
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, StepTracker::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, e -> {
            if (e.getLevel().isClientSide) TRACKS.remove(e.getEntity().getId());
        });
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            TRACKS.clear();
            syncLogged = false;
        });
    }

    static StepMath.Tracks data() {
        return data;
    }

    static void setData(StepMath.Tracks t) {
        data = t;
    }

    static boolean idle() {
        return TRACKS.isEmpty();
    }

    /** The active steps of an entity (client), or null. Render thread. */
    static Track track(int entityId) {
        return TRACKS.get(entityId);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (!p.level().isClientSide) return;
        Track t = TRACKS.computeIfAbsent(p.getId(), k -> new Track());
        double y = p.lerpTargetY();
        long now = p.level().getGameTime();
        if (t.n > 0) prune(t, now);
        if (t.seen && !p.isPassenger() && !p.isFallFlying() && !p.getAbilities().flying && p.onGround()) {
            double rise = y - t.lastY;
            if (rise > HALF_MIN && rise <= 1.0 + 1.0E-3) fire(p, t, rise, rise <= FULL_MIN, now);
        }
        t.lastY = y;
        t.seen = true;
        if (t.n == 0 && !p.isAlive()) TRACKS.remove(p.getId());
        if (!syncLogged && p == Minecraft.getInstance().player && p.tickCount < 400) {
            double h = p.getAttributeValue(Attributes.STEP_HEIGHT);
            if (h > 0.6 + 1.0E-6) {
                syncLogged = true;
                LOGGER.debug("[interstice] step height synced: {}", h);
            }
        }
    }

    private static void prune(Track t, long now) {
        int w = 0;
        for (int i = 0; i < t.n; i++) {
            Step s = t.steps[i];
            if (now - s.start < s.ticks) t.steps[w++] = s;
        }
        for (int i = w; i < t.n; i++) t.steps[i] = null;
        t.n = w;
    }

    private static void fire(Player p, Track t, double rise, boolean half, long now) {
        StepMath.Tracks d = data;
        Step s = new Step();
        s.start = now;
        s.rise = rise;
        s.half = half;
        Step newest = t.n > 0 ? t.steps[t.n - 1] : null;
        if (half) {
            s.variant = StepMath.HALF;
            s.ticks = StepMath.HALF_POSE_TICKS;
            s.rightLead = newest != null ? newest.rightLead : leadFromWalk(p);
            if (d != null) s.track = d.fresh();
        } else {
            // offsets add and blend never restarts: a FULL step that fires while a FULL one runs chains onto it
            if (newest != null && !newest.half && now - newest.start < newest.ticks) {
                s.pred = newest;
                s.chain = newest.chain + 1;
                s.rightLead = !newest.rightLead;
                s.variant = StepMath.FRESH; // round 2, 3: later steps of a climb take the fresh 8-tick curve
                s.ticks = StepMath.curveTicks(StepMath.FRESH);
                if (d != null) s.track = d.chain();
            } else {
                s.rightLead = leadFromWalk(p);
                int band = BodyBand.band(BodyBand.of(p.getId()));
                s.variant = band == BodyBand.SPENT || band == BodyBand.CRASH ? StepMath.SPENT
                        : band == BodyBand.WORN ? StepMath.WORN : StepMath.FRESH;
                s.ticks = StepMath.curveTicks(s.variant);
                if (d != null) s.track = s.variant == StepMath.SPENT ? d.spent() : d.fresh();
            }
        }
        if (t.n == MAX_STEPS) {
            System.arraycopy(t.steps, 1, t.steps, 0, MAX_STEPS - 1);
            t.n--;
        }
        t.steps[t.n++] = s;
    }

    /** The leg in front in the walk cycle: the right leg swings forward where cos(position * 0.6662) < 0 (HumanoidModel.java:154). */
    private static boolean leadFromWalk(Player p) {
        return Math.cos(p.walkAnimation.position() * 0.6662F) < 0.0;
    }

    /** The pose state of the newest step: 1 at the step, 0 after its ticks; 0 with none. */
    public static float value(LivingEntity e, float pt) {
        if (TRACKS.isEmpty()) return 0F;
        Track t = TRACKS.get(e.getId());
        if (t == null || t.n == 0) return 0F;
        Step s = t.steps[t.n - 1];
        double p = (e.level().getGameTime() - s.start + pt) / s.ticks;
        if (p >= 1.0) return 0F;
        double q = 1.0 - Math.max(0.0, p);
        return (float) (q * q);
    }

    /**
     * The vertical offset (<= 0) that lowers the drawn body or the camera to the eased height: the target height minus
     * what the steps still owe (offsets add), plus the plant dips when {@code withDip}, minus the height vanilla draws at
     * (the {@code yo}..{@code y} interpolation the renderer and the camera use). Never above 0: the body is never drawn
     * higher than the game puts it. 0 with no active step.
     */
    public static double offset(LivingEntity e, float pt, boolean withDip) {
        if (TRACKS.isEmpty()) return 0.0;
        Track t = TRACKS.get(e.getId());
        if (t == null || t.n == 0) return 0.0;
        double now = e.level().getGameTime() + (double) pt;
        double lag = StepMath.lag(t.steps, t.n, now);
        double dip = withDip ? StepMath.dips(t.steps, t.n, now) : 0.0;
        if (lag == 0.0 && dip == 0.0) return 0.0;
        double rendered = Mth.lerp((double) pt, e.yo, e.getY());
        double eased = e.lerpTargetY() - lag + dip;
        return Math.min(0.0, eased - rendered);
    }

    /** First-person camera offset of the local player: the same sum plus the plant dip when view bobbing is on. */
    public static double cameraOffset(LivingEntity e, float pt) {
        if (TRACKS.isEmpty() || !(e instanceof LocalPlayer)) return 0.0;
        return offset(e, pt, Minecraft.getInstance().options.bobView().get());
    }

    /** The newest step of an entity with its tracks loaded, or null. For {@link StepPose}. */
    static Step newest(LivingEntity e) {
        if (TRACKS.isEmpty()) return null;
        Track t = TRACKS.get(e.getId());
        if (t == null || t.n == 0) return null;
        Step s = t.steps[t.n - 1];
        return s.track == null ? null : s;
    }
}
