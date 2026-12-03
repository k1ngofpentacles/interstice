package dev.movingcastle.interstice.ports.concilium.client;

import com.leclowndu93150.thaumaturge.content.particle.SparkleParticleOptions;
import dev.movingcastle.interstice.ports.concilium.fae.KnotCue;
import dev.movingcastle.interstice.ports.concilium.network.KnotCuePayload;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

/**
 * C4c part 4: the last Tally Knot cue per entity. {@link KnotClient} reads it for the item model state; arrival also spawns the
 * motes (answered: rising; thin land: falling and fading before the ground; cult and nothing to give: none).
 */
public final class KnotCues {
    /** A received cue; {@code at} is the client game time at receipt. */
    public record Cue(boolean offhand, byte cue, float dirX, float dirZ, long at) {
    }

    /** An entry older than this (ticks) is dropped when read. */
    public static final long KEEP_TICKS = 40L;
    /** PROVISIONAL(c4c-knot-motes): the pale light of the fae palette (crystal_ordo's pale end). */
    public static final int LIGHT = 0xD9E6FF;
    /** The motes' size (the host sparkle's scale) in the caller's own view and seen from outside. */
    public static final float MOTE_FIRST = 0.15F, MOTE_THIRD = 0.35F;
    private static final int ANSWER_MOTES = 8;
    private static final int THIN_MOTES = 6;

    private static final Map<Integer, Cue> CUES = new HashMap<>();

    private KnotCues() {
    }

    public static void put(KnotCuePayload p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        CUES.put(p.entityId(), new Cue(p.offhand(), p.cue(), p.dirX(), p.dirZ(), level.getGameTime()));
        Entity e = level.getEntity(p.entityId());
        if (e instanceof LivingEntity holder) {
            motes(level, holder, p.offhand(), KnotCue.byId(p.cue()));
        }
    }

    /** The last cue for an entity, or null; an entry older than {@link #KEEP_TICKS} is dropped here. */
    public static Cue get(int entityId) {
        Cue c = CUES.get(entityId);
        if (c == null) {
            return null;
        }
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || level.getGameTime() - c.at() >= KEEP_TICKS) {
            CUES.remove(entityId);
            return null;
        }
        return c;
    }

    /** Which arm holds the knot. */
    public static HumanoidArm armOf(LivingEntity holder, boolean offhand) {
        HumanoidArm main = holder.getMainArm();
        return offhand ? main.getOpposite() : main;
    }

    private static void motes(ClientLevel level, LivingEntity holder, boolean offhand, KnotCue cue) {
        if (cue != KnotCue.ANSWER && cue != KnotCue.THIN) {
            return;
        }
        double s = armOf(holder, offhand) == HumanoidArm.RIGHT ? 1.0 : -1.0;
        boolean firstPerson = holder == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson();
        double yaw = Math.toRadians(firstPerson ? holder.getYRot() : holder.yBodyRot);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);        // facing
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);       // the holder's right
        // first person: where the knot hangs in view, low at the right; otherwise below the fist, at the hip (the loop hangs there)
        double reach = firstPerson ? 0.6 : 0.3;
        double side = firstPerson ? 0.5 : 0.35;
        double x = holder.getX() + fx * reach + rx * side * s;
        double z = holder.getZ() + fz * reach + rz * side * s;
        double y = firstPerson ? holder.getEyeY() - 0.4 : holder.getY() + holder.getBbHeight() * 0.4;
        var rng = level.random;
        // The host's sparkle is drawn 0.2 blocks wide per unit of scale and doubles at mid life. In the own view the motes
        // are 0.8 blocks from the eye, so a mote the size of the bead is scale 0.15; seen from outside, 0.35 (lq-247: at 1.0
        // each was a puff as wide as the hand, and the rising ones crossed the upper half of the view).
        float size = firstPerson ? MOTE_FIRST : MOTE_THIRD;
        if (cue == KnotCue.ANSWER) {
            // light, lifting out of the loop and slowing: it ends about a hand above the knot, at the edge of the view
            for (int i = 0; i < ANSWER_MOTES; i++) {
                level.addParticle(new SparkleParticleOptions(LIGHT, size, i, 0.9F, 0.0F, 5, false),
                        x + (rng.nextDouble() - 0.5) * 0.1, y + (rng.nextDouble() - 0.5) * 0.08, z + (rng.nextDouble() - 0.5) * 0.1,
                        0.0, 0.02 + rng.nextDouble() * 0.012, 0.0);
            }
        } else {
            // light, falling: gentle gravity, and the particle's own fade ends it well before the ground
            for (int i = 0; i < THIN_MOTES; i++) {
                level.addParticle(new SparkleParticleOptions(LIGHT, size, i, 0.96F, 0.02F, 4, false),
                        x + (rng.nextDouble() - 0.5) * 0.1, y + (rng.nextDouble() - 0.5) * 0.08, z + (rng.nextDouble() - 0.5) * 0.1,
                        0.0, -0.01, 0.0);
            }
        }
    }
}
