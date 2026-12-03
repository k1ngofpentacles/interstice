package dev.movingcastle.interstice.move;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * A0c/A0e: the forward hold of a one-block step used to be a server speed modifier. From A0e part 2 it runs on the client's
 * movement input ({@link StepHold}, timing in {@link StepTiming}), so nothing is applied here any more. What stays: the host's
 * boots modifier id (used by {@link StepUp}) and a clean-up at login of any {@code interstice:step_slow} modifier a saved
 * player may still carry from the old server hold (it was transient, so this is only a safety).
 */
public final class StepSlow {
    public static final ResourceLocation MODIFIER_ID = ResourceLocation.fromNamespaceAndPath("interstice", "step_slow");
    /** The host's Boots of the Traveller step modifier (host TravellerBootsItem.STEP_MODIFIER). */
    public static final ResourceLocation TRAVELLER_STEP = ResourceLocation.fromNamespaceAndPath("thaumaturge", "traveller_step");

    private StepSlow() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) remove(p);
        });
    }

    public static void remove(ServerPlayer p) {
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(MODIFIER_ID);
    }
}
