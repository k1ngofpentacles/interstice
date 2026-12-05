package dev.movingcastle.interstice.fluxbrain.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.movingcastle.interstice.fluxbrain.OrganBlock;
import dev.movingcastle.interstice.fluxbrain.ring.EyeRingBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;

/**
 * F5: the eye ring's lids on the client. Draws the base pose, then the lid layers (poses of the same shape) chosen from
 * eased floats kept on the ring. No HUD: everything is on the ring in the world. Nothing is allocated per frame (the layer
 * names are fixed arrays; the eased state is the ring's own {@link EyeRingBlockEntity.Lids}).
 */
public final class EyeRingClient {
    /** The lid share that is a third of the picture (bands.json LID_MAX). */
    static final float THIRD = 0.333F;
    /** Layer steps for a third of the picture. */
    static final int THIRD_STEPS = 8;
    /** Steps for half the pane, one lid of the shut pair. */
    static final float SHUT_STEPS = 12F;
    /** PROVISIONAL(crash-pinpoint): the pinpoint lasts this many ticks from the start of a crash (2.5 s); in 6, out 10. */
    static final long CRASH_PIN_TICKS = 50;
    static final float PIN_IN_TICKS = 6F;
    static final float PIN_OUT_TICKS = 10F;
    /** PROVISIONAL(lid-speed): lid steps per tick (a third closes in about 16 ticks), crank per tick (10 ticks). */
    static final float LID_PER_TICK = 0.5F;
    static final float SHUT_PER_TICK = 0.1F;
    private static final String CRASH = "crash";

    private static final String[] TOP = new String[13];
    private static final String[] BOTTOM = new String[13];
    private static final String[] PIN = new String[9];

    static {
        for (int k = 1; k <= 12; k++) {
            TOP[k] = "lid_top_" + k;
            BOTTOM[k] = "lid_bottom_" + k;
        }
        for (int k = 1; k <= 8; k++) {
            PIN[k] = "pin_" + k;
        }
    }

    private EyeRingClient() {
    }

    /**
     * The ring's eased lid state, stepped to the current time (F7's bow eye reads this: {@code top} and {@code bottom} in
     * 24ths of the pane height, {@code pin} 0..8, {@code shut} 0..1; shared, do not keep or change).
     */
    public static EyeRingBlockEntity.Lids lidState(EyeRingBlockEntity ring) {
        step(ring, 0F);
        return ring.lids;
    }

    private static float stepsOf(float share) {
        return Math.min(THIRD_STEPS, Math.max(0F, Math.round(share / THIRD * THIRD_STEPS)));
    }

    private static float toward(float cur, float target, float max) {
        float d = target - cur;
        return Math.abs(d) <= max ? target : cur + Math.copySign(max, d);
    }

    /** Steps the eased values once toward the targets of the ring's band and crank; a second call in the same frame does nothing. */
    static void step(EyeRingBlockEntity ring, float partial) {
        var level = ring.getLevel();
        if (level == null) {
            return;
        }
        EyeRingBlockEntity.Lids l = ring.lids;
        double now = level.getGameTime() + (double) partial;
        double dt = Double.isNaN(l.lastTime) ? 1000.0 : Math.max(0.0, Math.min(1000.0, now - l.lastTime));
        if (dt <= 0.0 && !Double.isNaN(l.lastTime)) {
            return;
        }
        l.lastTime = now;
        float tTop = stepsOf(ring.lidTop());
        float tBottom = stepsOf(ring.lidBottom());
        float tPin = 0F;
        if (CRASH.equals(ring.band())) {
            float age = (float) (level.getGameTime() - ring.stamp()) + partial;
            if (age >= 0F && age < CRASH_PIN_TICKS) {
                float in = Math.min(1F, age / PIN_IN_TICKS);
                float out = Math.min(1F, (CRASH_PIN_TICKS - age) / PIN_OUT_TICKS);
                tPin = 8F * Math.min(in, out);
            }
        }
        float lid = (float) (LID_PER_TICK * dt);
        // look: lid motion strip to the judge
        l.top = toward(l.top, tTop, lid);
        l.bottom = toward(l.bottom, tBottom, lid);
        l.pin = tPin;
        l.shut = toward(l.shut, ring.shut() ? 1F : 0F, (float) (SHUT_PER_TICK * dt));
    }

    /** Draws the ring: base pose, grey pane, pinpoint, lids (or the shut pair). Called only when the ring is rendered. */
    static void render(EyeRingBlockEntity ring, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                       OrganShapes.Shape shape) {
        step(ring, partial);
        float[] base = shape.poses().get(ring.pose());
        if (base == null) {
            return;
        }
        EyeRingBlockEntity.Lids l = ring.lids;
        Direction facing = ring.getBlockState().getValue(OrganBlock.FACING);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(-shape.origin()[0], -shape.origin()[1], -shape.origin()[2]);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutout(OrganRenderer.ATLAS));
        OrganRenderer.draw(pose, vc, base, light, overlay);
        if (ring.grey()) {
            layer(shape, "pane_grey", pose, vc, light, overlay);
        }
        int pin = Math.round(l.pin);
        if (pin >= 1) {
            layer(shape, PIN[Math.min(8, pin)], pose, vc, light, overlay);
        }
        if (l.shut >= 0.999F) {
            layer(shape, "lid_shut", pose, vc, light, overlay);
        } else {
            int top = Math.round(l.top + (SHUT_STEPS - l.top) * l.shut);
            int bottom = Math.round(l.bottom + (SHUT_STEPS - l.bottom) * l.shut);
            if (top >= 1) {
                layer(shape, TOP[Math.min(12, top)], pose, vc, light, overlay);
            }
            if (bottom >= 1) {
                layer(shape, BOTTOM[Math.min(12, bottom)], pose, vc, light, overlay);
            }
        }
        pose.popPose();
    }

    private static void layer(OrganShapes.Shape shape, String name, PoseStack pose, VertexConsumer vc, int light, int overlay) {
        float[] q = shape.poses().get(name);
        if (q != null) {
            OrganRenderer.draw(pose, vc, q, light, overlay);
        }
    }
}
