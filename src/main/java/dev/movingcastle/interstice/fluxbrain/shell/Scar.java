package dev.movingcastle.interstice.fluxbrain.shell;

import dev.movingcastle.interstice.Interstice;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * F8d: the scar of the offering (USER decisions.md:891: "two hearts of max health lost for one in-game day"). An attribute
 * modifier {@code interstice:rite_scar} of {@link #LOSS} max health; its expiry (overworld game time) lives in the player's
 * persistent data. A second rite while scarred refreshes the timer and does not stack (one modifier id, replaced).
 *
 * <p>No per-tick work for a player without the tag: the checked set holds only scarred players, filled at login (the tag is
 * read once) and at the rite; the server tick returns at once when the set is empty and acts only every {@link #CADENCE} ticks.
 */
public final class Scar {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "rite_scar");
    /** USER decisions.md:891: two hearts. */
    public static final double LOSS = 4.0;
    /** USER decisions.md:891: one in-game day. */
    public static final long DURATION = 24000L;
    /** Lane call (mechanical): how often a scarred player's expiry is checked. */
    public static final int CADENCE = 100;
    public static final String TAG = "interstice_rite_scar_until";

    private static final Set<UUID> SCARRED = new HashSet<>();

    private Scar() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer sp && sp.getPersistentData().contains(TAG)) {
                SCARRED.add(sp.getUUID());
                check(sp);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> SCARRED.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            if (!SCARRED.isEmpty() && e.getServer().getTickCount() % CADENCE == 0) {
                checkAll(e.getServer());
            }
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class, e -> SCARRED.clear());
    }

    /** Game time the clock of the scar runs on: the overworld's. */
    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    /** Puts the scar on (or refreshes it): one modifier, a fresh expiry. */
    public static void apply(ServerPlayer player) {
        player.getPersistentData().putLong(TAG, now(player.server) + DURATION);
        SCARRED.add(player.getUUID());
        modifier(player, true);
    }

    /** The game time the player's scar ends, or -1 for none. */
    public static long until(ServerPlayer player) {
        CompoundTag d = player.getPersistentData();
        return d.contains(TAG) ? d.getLong(TAG) : -1L;
    }

    public static boolean scarred(ServerPlayer player) {
        AttributeInstance a = player.getAttribute(Attributes.MAX_HEALTH);
        return a != null && a.getModifier(ID) != null;
    }

    /** Ends the scar if its time has come; re-applies a missing modifier while it lasts. Returns whether the player is still scarred. */
    public static boolean check(ServerPlayer player) {
        long until = until(player);
        if (until < 0) {
            SCARRED.remove(player.getUUID());
            modifier(player, false);
            return false;
        }
        if (now(player.server) >= until) {
            player.getPersistentData().remove(TAG);
            SCARRED.remove(player.getUUID());
            modifier(player, false);
            player.displayClientMessage(Component.translatable("interstice.fluxbrain.rite.scar_ended"), true);
            return false;
        }
        if (!scarred(player)) {
            modifier(player, true);
        }
        return true;
    }

    public static void checkAll(MinecraftServer server) {
        for (UUID id : Set.copyOf(SCARRED)) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) {
                SCARRED.remove(id);
            } else {
                check(p);
            }
        }
    }

    private static void modifier(ServerPlayer player, boolean on) {
        AttributeInstance a = player.getAttribute(Attributes.MAX_HEALTH);
        if (a == null) {
            return;
        }
        if (on) {
            a.addOrReplacePermanentModifier(new AttributeModifier(ID, -LOSS, AttributeModifier.Operation.ADD_VALUE));
        } else {
            a.removeModifier(ID);
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }
}
