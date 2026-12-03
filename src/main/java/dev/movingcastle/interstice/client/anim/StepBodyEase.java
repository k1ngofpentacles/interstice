package dev.movingcastle.interstice.client.anim;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A0b body ease, third person, every player (the local one too): the model is drawn lowered by the offset between the
 * eased height and the height vanilla draws at ({@link StepTracker#offset}), as a push and translate in
 * {@code RenderPlayerEvent.Pre} and a pop in {@code Post}. No mixin. {@code Pre} listens at LOWEST so a player another mod
 * cancelled (no {@code Post} then) is never pushed. The plant dip is part of the body offset (it is the sheet's hip curve).
 */
public final class StepBodyEase {
    private static final boolean[] PUSHED = new boolean[8];
    private static int depth;

    private StepBodyEase() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, RenderPlayerEvent.Pre.class, StepBodyEase::pre);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, RenderPlayerEvent.Post.class, StepBodyEase::post);
    }

    private static void pre(RenderPlayerEvent.Pre e) {
        double off = StepTracker.offset(e.getEntity(), e.getPartialTick(), true);
        // Past the array, depth still counts (nothing pushed) so Post stays paired with its Pre.
        boolean push = off < 0.0 && depth < PUSHED.length;
        if (depth < PUSHED.length) PUSHED[depth] = push;
        depth++;
        if (push) {
            e.getPoseStack().pushPose();
            e.getPoseStack().translate(0.0, off, 0.0);
        }
    }

    private static void post(RenderPlayerEvent.Post e) {
        if (depth == 0) return;
        --depth;
        if (depth < PUSHED.length && PUSHED[depth]) e.getPoseStack().popPose();
    }
}
