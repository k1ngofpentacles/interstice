package dev.movingcastle.interstice.client.anim;

import dev.movingcastle.castlelib.client.rig.PoseStates;
import dev.movingcastle.castlelib.client.rig.RigPoses;
import dev.movingcastle.interstice.Interstice;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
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
 * A0 step detection (client render thread / client tick only). A step starts when a player is on the ground after a tick
 * that raised it by more than half a block and at most one block. Only a step makes an entry; idle players cost one
 * attribute-free comparison per tick and the camera and pose state cost one map miss.
 */
public final class StepTracker {
    private static final Logger LOGGER = LoggerFactory.getLogger("interstice");
    public static final ResourceLocation STATE_ID = ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "step_up");
    /** PROVISIONAL(a0-curve): ticks the step state and the eye ease take; the look worker sets the final curve. */
    public static final int STEP_TICKS = 8;

    private record Step(long startTime, double rise) {
    }

    private static final Map<Integer, Step> STEPS = new HashMap<>();
    private static boolean syncLogged;

    private StepTracker() {
    }

    public static void init() {
        PoseStates.register(STATE_ID, (e, pt) -> value(e, pt));
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, StepTracker::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EntityLeaveLevelEvent.class, e -> {
            if (e.getLevel().isClientSide) STEPS.remove(e.getEntity().getId());
        });
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> {
            STEPS.clear();
            syncLogged = false;
        });
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (!p.level().isClientSide) return;
        // A jump rises 0.42 in its first tick (LivingEntity.BASE_JUMP_POWER, LivingEntity.java:157) and leaves onGround false,
        // so "on the ground after a 0.5..1.0 rise" is a step, not a jump. (Jump Boost adds 0.1 per level, still airborne.)
        double rise = p.getY() - p.yo;
        if (rise > 0.5 && rise <= 1.0 + 1.0E-3 && p.onGround()) {
            STEPS.put(p.getId(), new Step(p.level().getGameTime(), rise));
            if (RigPoses.get(STATE_ID) != null) RigPoses.play(p, STATE_ID, 1, 2, 5);
        }
        if (!syncLogged && p == Minecraft.getInstance().player && p.tickCount < 400) {
            double h = p.getAttributeValue(Attributes.STEP_HEIGHT);
            if (h > 0.6 + 1.0E-6) {
                syncLogged = true;
                LOGGER.debug("[interstice] step height synced: {}", h);
            }
        }
    }

    /** Elapsed ticks since the tick after which the step showed, with the partial tick: 0 when the first frame draws. */
    private static double elapsed(Step s, LivingEntity e, float pt) {
        return (e.level().getGameTime() - s.startTime) + pt;
    }

    /** Ease-out over the step: 0..1, the share of the rise the eye has shown after progress p (0..1). */
    static double ease(double p) {
        double q = 1.0 - p;
        return 1.0 - q * q;
    }

    /** The pose state: 1 at the step, 0 after {@link #STEP_TICKS}; 0 with no entry. */
    public static float value(LivingEntity e, float pt) {
        Step s = STEPS.get(e.getId());
        if (s == null) return 0F;
        double p = elapsed(s, e, pt) / STEP_TICKS;
        if (p >= 1.0) {
            STEPS.remove(e.getId());
            return 0F;
        }
        double q = 1.0 - Math.max(0.0, p);
        return (float) (q * q);
    }

    /**
     * Vertical camera offset (<= 0) for the local player in first person. The vanilla camera already interpolates the rise
     * from yo to y over the first frame span (elapsed 0..1), so the offset is what turns that into the eased rise:
     * rise * (ease(e / STEP_TICKS) - min(e, 1)). Zero once the curve is done or with no step.
     */
    public static double cameraOffset(LivingEntity e, float pt) {
        if (STEPS.isEmpty()) return 0.0;
        Step s = STEPS.get(e.getId());
        if (s == null) return 0.0;
        double el = Math.max(0.0, elapsed(s, e, pt));
        if (el >= STEP_TICKS) {
            STEPS.remove(e.getId());
            return 0.0;
        }
        return s.rise * (ease(el / STEP_TICKS) - Math.min(el, 1.0));
    }
}
