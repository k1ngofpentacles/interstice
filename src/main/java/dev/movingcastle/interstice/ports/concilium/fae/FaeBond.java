package dev.movingcastle.interstice.ports.concilium.fae;

import dev.movingcastle.interstice.ports.concilium.registry.CAttachments;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * C4c: what a player keeps of the fae companion and the Tally Knot. One attachment (copied on death), nothing ticks.
 * Game time is the overworld's.
 *
 * @param companionUntil game time the companion's day ends; 0 = none
 * @param companionUuid  the companion entity, when one exists
 * @param knotTied       a knot has been tied (a bold free no longer earns the day)
 * @param knotSerial     serial of the player's one live knot; every older knot is dead
 * @param pendingGrants  items waiting for the owner to be loaded and alive (inventory, or at the feet if full)
 */
public record FaeBond(long companionUntil, Optional<UUID> companionUuid, boolean knotTied, int knotSerial,
                      List<ItemStack> pendingGrants, long knotFrayedUntil) {
    public static final Codec<FaeBond> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.optionalFieldOf("companion_until", 0L).forGetter(FaeBond::companionUntil),
            UUIDUtil.CODEC.optionalFieldOf("companion_uuid").forGetter(FaeBond::companionUuid),
            Codec.BOOL.optionalFieldOf("knot_tied", false).forGetter(FaeBond::knotTied),
            Codec.INT.optionalFieldOf("knot_serial", 0).forGetter(FaeBond::knotSerial),
            ItemStack.CODEC.listOf().optionalFieldOf("pending_grants", List.of()).forGetter(FaeBond::pendingGrants),
            Codec.LONG.optionalFieldOf("knot_frayed_until", 0L).forGetter(FaeBond::knotFrayedUntil)
    ).apply(i, FaeBond::new));

    public static final FaeBond NONE = new FaeBond(0L, Optional.empty(), false, 0, List.of(), 0L);

    /** K1: the sweet foods a call takes one of. */
    public static final TagKey<Item> FOLK_FOOD = TagKey.create(Registries.ITEM,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("interstice", "folk_food"));

    public static FaeBond of(ServerPlayer player) {
        return player.getData(CAttachments.FAE_BOND.get());
    }

    public static void set(ServerPlayer player, FaeBond bond) {
        player.setData(CAttachments.FAE_BOND.get(), bond);
    }

    public FaeBond withCompanion(long until, Optional<UUID> uuid) {
        return new FaeBond(until, uuid, knotTied, knotSerial, pendingGrants, knotFrayedUntil);
    }

    /** C4c part 3 (H2): a called fae was killed; the knot is frayed until this game time. */
    public FaeBond withFray(long until) {
        return new FaeBond(companionUntil, companionUuid, knotTied, knotSerial, pendingGrants, until);
    }

    public FaeBond withKnot(boolean tied, int serial) {
        return new FaeBond(companionUntil, companionUuid, tied, serial, pendingGrants, knotFrayedUntil);
    }

    public FaeBond withPending(List<ItemStack> pending) {
        return new FaeBond(companionUntil, companionUuid, knotTied, knotSerial, List.copyOf(pending), knotFrayedUntil);
    }

    /** True when the player can be handed an item now: connected and alive. */
    static boolean reachable(ServerPlayer player) {
        return player.isAlive() && !player.hasDisconnected() && player.connection != null;
    }

    /** Gives the stack: into the inventory, at the feet if it is full; queued when the player is dead or gone. */
    public static void grant(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (reachable(player)) {
            if (!player.getInventory().add(stack) && !stack.isEmpty()) {
                player.drop(stack, false);
            }
        } else {
            List<ItemStack> list = new ArrayList<>(of(player).pendingGrants());
            list.add(stack.copy());
            set(player, of(player).withPending(list));
        }
    }

    /** For an owner who may be offline: online -> {@link #grant}; offline -> saved server side, drained at login. */
    public static void grantByUuid(MinecraftServer server, UUID owner, ItemStack stack) {
        ServerPlayer online = server.getPlayerList().getPlayer(owner);
        if (online != null) {
            grant(online, stack);
        } else {
            FaeGrants.of(server).add(owner, stack);
        }
    }

    /** Hands over everything queued for the player (login, respawn). */
    public static void deliverPending(ServerPlayer player) {
        if (!reachable(player)) {
            return;
        }
        List<ItemStack> saved = FaeGrants.of(player.server).take(player.getUUID());
        FaeBond bond = of(player);
        List<ItemStack> all = new ArrayList<>(bond.pendingGrants());
        all.addAll(saved);
        if (all.isEmpty()) {
            return;
        }
        set(player, bond.withPending(List.of()));
        all.forEach(s -> grant(player, s));
    }
}
