package dev.movingcastle.interstice.ports.concilium.client;

import dev.movingcastle.interstice.ports.concilium.registry.CDataComponents;
import dev.movingcastle.interstice.ports.concilium.registry.CItems;
import dev.movingcastle.interstice.ports.concilium.ConciliumContent;
import dev.movingcastle.interstice.ports.concilium.fae.KnotCue;
import dev.movingcastle.interstice.ports.concilium.fae.TallyKnot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * C4c part 4: the Tally Knot's model state, the item property {@code interstice:knot}. Values (the generator
 * {@code gen_c4c_knot.py} writes the overrides): 0 ready, 0.1 resting, 0.2 frayed; while a cue for the holding entity is younger
 * than {@link #CUE_TICKS} and the knot is in that hand: 0.5 lit (answered), 0.6 gutter (thin land), 0.7 pull left, 0.8 pull right
 * (cult near), 0.9 slack (nothing to give). Nothing ticks: the property is read when the stack is drawn.
 */
public final class KnotClient {
    public static final float READY = 0.0F, RESTING = 0.1F, FRAYED = 0.2F, LIT = 0.5F, GUTTER = 0.6F, PULL_LEFT = 0.7F,
            PULL_RIGHT = 0.8F, SLACK = 0.9F;
    /** A cue shows for this many ticks (about one second). */
    public static final long CUE_TICKS = 20L;
    /** PROVISIONAL(c4c-knot-slip): nothing-to-give shows the resting frame this long, then the slack frame (the bead slips). */
    public static final long SLIP_AFTER_TICKS = 6L;

    private KnotClient() {
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(CItems.TALLY_KNOT.get(), ConciliumContent.id("knot"),
                (stack, level, entity, seed) -> state(stack, level, entity)));
    }

    /** The pure choice of model state, so a test or a tool can read it: {@code side} is +1 when the cult is to the holder's right. */
    public static float cueState(KnotCue cue, long age, int side, boolean leftArm) {
        return switch (cue) {
            case ANSWER -> LIT;
            case THIN -> GUTTER;
            case CULT -> (side > 0) != leftArm ? PULL_RIGHT : PULL_LEFT;   // a left-hand model is drawn mirrored
            case EMPTY -> age < SLIP_AFTER_TICKS ? RESTING : SLACK;
        };
    }

    private static float state(ItemStack stack, Level level, LivingEntity entity) {
        Level l = level != null ? level : Minecraft.getInstance().level;
        long now = l == null ? 0L : l.getGameTime();
        if (entity != null) {
            KnotCues.Cue c = KnotCues.get(entity.getId());
            if (c != null && now - c.at() < CUE_TICKS
                    && entity.getItemInHand(c.offhand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND) == stack) {
                double yaw = Math.toRadians(entity.getYRot());
                double dot = c.dirX() * -Math.cos(yaw) + c.dirZ() * -Math.sin(yaw);     // against the holder's right
                boolean left = KnotCues.armOf(entity, c.offhand()) == HumanoidArm.LEFT;
                return cueState(KnotCue.byId(c.cue()), now - c.at(), dot >= 0 ? 1 : -1, left);
            }
        }
        TallyKnot.Knot k = stack.get(CDataComponents.KNOT.get());
        if (k == null) {
            return READY;
        }
        if (now < k.frayedUntil()) {
            return FRAYED;
        }
        return now < k.restUntil() ? RESTING : READY;
    }
}
