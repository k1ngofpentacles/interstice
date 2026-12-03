package dev.movingcastle.interstice.client.anim;

import dev.movingcastle.castlelib.client.rig.PoseStates;
import dev.movingcastle.castlelib.physiology.BodyBand;
import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.client.anim.StepMath.Step;
import dev.movingcastle.interstice.move.StepHold;
import dev.movingcastle.interstice.move.StepUpConfig;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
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
        // the local player's forward and strafe impulse, scaled while a hold runs (Input.forwardImpulse / leftImpulse)
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, e -> {
            if (!StepHold.active()) return;
            double f = StepHold.scale(e.getEntity().level().getGameTime());
            if (f >= 1.0) return;
            e.getInput().forwardImpulse *= (float) f;
            e.getInput().leftImpulse *= (float) f;
        });
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            StepHold.clear();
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
        if (t.n > 0) {
            prune(t, now);
            for (int i = 0; i < t.n; i++) {
                Step s = t.steps[i];
                if (s.variant == StepMath.BOOTS && !s.ring && now - s.start >= 2) {
                    s.ring = true;
                    bootsRing(p);
                }
            }
        }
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
            // A0e: the variant is the band's (or the boots'), for a lone step and for every step of a chain; a chained
            // step runs its band's height table with the chain pose keys retimed to its length.
            boolean boots = hasTravellerStep(p);
            int band = BodyBand.band(BodyBand.of(p.getId()));
            s.variant = boots ? StepMath.BOOTS
                    : band == BodyBand.SPENT || band == BodyBand.CRASH ? StepMath.SPENT
                    : band == BodyBand.WORN ? StepMath.WORN : StepMath.FRESH;
            s.ticks = StepMath.curveTicks(s.variant);
            // offsets add and blend never restarts: a FULL step that fires while a FULL one runs chains onto it
            if (newest != null && !newest.half && now - newest.start < newest.ticks) {
                s.pred = newest;
                s.chain = newest.chain + 1;
                s.rightLead = !newest.rightLead;
                if (d != null) s.track = boots ? d.boots() : d.chain();
            } else {
                s.rightLead = leadFromWalk(p);
                if (d != null) s.track = boots ? d.boots() : s.variant == StepMath.SPENT ? d.spent() : d.fresh();
            }
            if (boots) bootsPuff(p, rise);
            // A0e part 2: the forward hold runs on the local player's input (variants and StepTiming kinds share numbers)
            if (p instanceof LocalPlayer && StepUpConfig.ENABLED.get() && StepUpConfig.SLOW.get()) StepHold.start(s.variant, now);
        }
        if (t.n == MAX_STEPS) {
            System.arraycopy(t.steps, 1, t.steps, 0, MAX_STEPS - 1);
            t.n--;
        }
        t.steps[t.n++] = s;
    }

    /**
     * Whether the player's step height carries the host's Boots of the Traveller modifier ({@code thaumaturge:traveller_step},
     * added by the boots on the server while they have vis and the wearer is neither flying nor sneaking). The attribute is
     * syncable (Attributes.java:94, interstice-a0-notes) and a sync carries its modifiers, so this holds on the client for
     * the local and for tracked remote players, with no host class on the path.
     */
    static boolean hasTravellerStep(Player p) {
        var step = p.getAttributes().getInstance(Attributes.STEP_HEIGHT);
        return step != null && step.hasModifier(TRAVELLER_STEP);
    }

    public static final ResourceLocation TRAVELLER_STEP = ResourceLocation.fromNamespaceAndPath("thaumaturge", "traveller_step");

    /** Boots wisps, tick 0: a small puff under the pushing sole (behind, at the old floor). */
    private static void bootsPuff(Player p, double rise) {
        double yaw = Math.toRadians(p.yBodyRot);
        double bx = p.getX() + Math.sin(yaw) * 0.25, bz = p.getZ() - Math.cos(yaw) * 0.25;
        for (int i = 0; i < 4; i++) {
            p.level().addParticle(ParticleTypes.CLOUD, bx + (p.getRandom().nextDouble() - 0.5) * 0.2, p.getY() - rise + 0.05,
                    bz + (p.getRandom().nextDouble() - 0.5) * 0.2, 0.0, 0.01, 0.0);
        }
    }

    /** Boots wisps, tick 2: a soft ring where the lead boot touches the top. */
    private static void bootsRing(Player p) {
        double yaw = Math.toRadians(p.yBodyRot);
        double cx = p.getX() - Math.sin(yaw) * 0.3, cz = p.getZ() + Math.cos(yaw) * 0.3;
        for (int i = 0; i < 6; i++) {
            double a = i * (Math.PI / 3.0);
            p.level().addParticle(ParticleTypes.CLOUD, cx + Math.cos(a) * 0.25, p.getY() + 0.05, cz + Math.sin(a) * 0.25,
                    Math.cos(a) * 0.015, 0.005, Math.sin(a) * 0.015);
        }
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
    public static double offset(LivingEntity e, float pt) {
        if (TRACKS.isEmpty()) return 0.0;
        Track t = TRACKS.get(e.getId());
        if (t == null || t.n == 0) return 0.0;
        double now = e.level().getGameTime() + (double) pt;
        double lag = StepMath.lag(t.steps, t.n, now);
        if (lag == 0.0) return 0.0;
        double rendered = Mth.lerp((double) pt, e.yo, e.getY());
        double eased = e.lerpTargetY() - lag;
        // A0e: the crouch of the tables is part of the lag (it owes more than the rise) and the boots' float owes less
        // than nothing, so the offset goes both ways (the old clamp at 0 is gone).
        return eased - rendered;
    }

    /** Third-person backward offset (blocks, <= 0, along the body's facing) while the lead foot is not yet on top. */
    public static double backOffset(LivingEntity e, float pt) {
        if (TRACKS.isEmpty()) return 0.0;
        Track t = TRACKS.get(e.getId());
        if (t == null || t.n == 0) return 0.0;
        return StepMath.backs(t.steps, t.n, e.level().getGameTime() + (double) pt);
    }

    /** First-person camera offset of the local player: eye height only (no back slide, no head nod). */
    public static double cameraOffset(LivingEntity e, float pt) {
        if (TRACKS.isEmpty() || !(e instanceof LocalPlayer)) return 0.0;
        return offset(e, pt);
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
