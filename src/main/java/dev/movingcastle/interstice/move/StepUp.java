package dev.movingcastle.interstice.move;

import dev.movingcastle.interstice.Interstice;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * A0 player step-up: a transient {@code ADD_VALUE} modifier on {@code generic.step_height} lifts players from the vanilla
 * 0.6 to the configured height (1.0). Applied on login, respawn and dimension change, and re-applied when the config
 * reloads; nothing ticks and nothing checks blocks. Transient, so nothing is saved. Players only.
 */
public final class StepUp {
    public static final ResourceLocation MODIFIER_ID = ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "step_up");
    /** Vanilla base value of {@code Attributes.STEP_HEIGHT} (Attributes.java:94). */
    public static final double VANILLA_STEP_HEIGHT = 0.6;

    private StepUp() {
    }

    /** Game-bus listeners (server and client; the handlers act on server players only). */
    public static void init(net.neoforged.bus.api.IEventBus modBus) {
        StepSlow.init();
        BodyCommand.init();
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> applyIfServer(e.getEntity()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> applyIfServer(e.getEntity()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> applyIfServer(e.getEntity()));
        // A0e: keep the total at the configured height when the host's boots add or drop their step bonus
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent.class, e -> {
            if (e.getSlot() == net.minecraft.world.entity.EquipmentSlot.FEET && e.getEntity() instanceof ServerPlayer p) tickCheck(p);
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p) tickCheck(p);
        });
        modBus.addListener(ModConfigEvent.Reloading.class, e -> {
            if (e.getConfig().getSpec() == StepUpConfig.SPEC) reapplyAll();
        });
    }

    private static void applyIfServer(Player player) {
        if (player instanceof ServerPlayer) apply(player);
    }

    /** Adds the modifier (or removes it when the config is off or the height is the vanilla one). Players only. */
    public static void apply(Player player) {
        if (player == null) return;
        AttributeInstance step = player.getAttribute(Attributes.STEP_HEIGHT);
        if (step == null) return;
        double amount = StepUpConfig.HEIGHT.get() - VANILLA_STEP_HEIGHT;
        if (!StepUpConfig.ENABLED.get() || amount <= 1.0E-6) {
            step.removeModifier(MODIFIER_ID);
            return;
        }
        // A0e: while the host's Boots of the Traveller modifier (+0.5) is present, ours shrinks by that much so the total
        // stays the configured height (1.0, not 1.5 or 1.1); it returns to the full amount when the host's goes.
        AttributeModifier host = step.getModifier(StepSlow.TRAVELLER_STEP);
        if (host != null && host.operation() == AttributeModifier.Operation.ADD_VALUE) amount -= host.amount();
        AttributeModifier old = step.getModifier(MODIFIER_ID);
        if (old != null && Math.abs(old.amount() - amount) < 1.0E-9) return;
        step.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER_ID, amount, AttributeModifier.Operation.ADD_VALUE));
    }

    /** The server-player tick check: one modifier lookup and a compare; rewrites only when the host's boots modifier came or went. */
    private static void tickCheck(ServerPlayer p) {
        AttributeInstance step = p.getAttribute(Attributes.STEP_HEIGHT);
        if (step == null || !StepUpConfig.ENABLED.get() || StepUpConfig.HEIGHT.get() - VANILLA_STEP_HEIGHT <= 1.0E-6) return;
        AttributeModifier ours = step.getModifier(MODIFIER_ID);
        AttributeModifier host = step.getModifier(StepSlow.TRAVELLER_STEP);
        if (ours == null) {
            apply(p);
        } else if (Math.abs(ours.amount() - (StepUpConfig.HEIGHT.get() - VANILLA_STEP_HEIGHT - (host == null ? 0.0 : host.amount()))) > 1.0E-9) {
            apply(p);
        }
    }

    public static void remove(Player player) {
        if (player == null) return;
        AttributeInstance step = player.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) step.removeModifier(MODIFIER_ID);
    }

    /** Config reload: re-apply to every online player of the running server, on the server thread. */
    private static void reapplyAll() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        server.execute(() -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) apply(p);
        });
    }
}
