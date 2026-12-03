package dev.movingcastle.interstice.move;

import dev.movingcastle.castlelib.physiology.Body;
import dev.movingcastle.castlelib.physiology.BodyBand;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * A0c: a one-block step slows the player for the step's length, a little when fresh, more when tired (user, 2026-12-03,
 * "Slow, tied to fatigue"). Stairs and slabs (a rise of 0.5 or less) keep full speed. A transient movement-speed modifier,
 * server players only; the band comes from {@code Body.read(player).band()}. A chained step refreshes the end tick.
 */
public final class StepSlow {
    public static final ResourceLocation MODIFIER_ID = ResourceLocation.fromNamespaceAndPath("interstice", "step_slow");

    /** PROVISIONAL(a0-slow): speed factor by band (FRESH, WORN, SPENT, SURGE, CRASH). */
    private static final double[] FACTOR = {0.85, 0.70, 0.50, 0.90, 0.50};
    /** PROVISIONAL(a0-slow): slow length in ticks by band (same order): the step's length (A0d: the climb is 10 / 12 / 14). */
    private static final int[] TICKS = {10, 12, 14, 10, 14};

    /** Players with a slow running: UUID to the game tick it ends on. Server thread only. */
    private static final Map<UUID, Long> ACTIVE = new HashMap<>();

    private StepSlow() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) tick(p, p.getY() - p.yo, p.onGround(), p.level().getGameTime());
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                ACTIVE.remove(p.getUUID());
                remove(p);
            }
        });
    }

    public static double factor(int band) {
        return FACTOR[Math.floorMod(band, FACTOR.length)];
    }

    public static int ticks(int band) {
        return TICKS[Math.floorMod(band, TICKS.length)];
    }

    /** Whether a rise on the ground is a one-block step (stairs and slabs rise 0.5 or less). */
    public static boolean isStep(boolean onGround, double rise) {
        return onGround && rise > 0.5 && rise <= 1.0 + 1.0E-3;
    }

    /** One player tick (the event body, split out for tests). */
    public static void tick(ServerPlayer p, double rise, boolean onGround, long now) {
        if (rise > 0.5 && isStep(onGround, rise) && StepUpConfig.ENABLED.get() && StepUpConfig.SLOW.get()) {
            step(p, BodyBand.band(Body.read(p).band()), now);
        }
        if (!ACTIVE.isEmpty()) {
            Long end = ACTIVE.get(p.getUUID());
            if (end != null && now >= end) {
                ACTIVE.remove(p.getUUID());
                remove(p);
            }
        }
    }

    /** Applies or refreshes the slow for the band, ending {@code ticks(band)} after {@code now}. */
    public static void step(ServerPlayer p, int band, long now) {
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER_ID, factor(band) - 1.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        ACTIVE.put(p.getUUID(), now + ticks(band));
    }

    public static void remove(ServerPlayer p) {
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(MODIFIER_ID);
    }

    /** Test and debug: whether a slow is running for the player. */
    public static boolean active(ServerPlayer p) {
        return ACTIVE.containsKey(p.getUUID());
    }

    /** Config off: drop every running slow. */
    static void clearAll(Iterable<ServerPlayer> players) {
        ACTIVE.clear();
        for (ServerPlayer p : players) remove(p);
    }
}
