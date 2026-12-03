package dev.movingcastle.interstice.ports.concilium.fae;

import dev.movingcastle.interstice.ports.concilium.registry.CDataComponents;
import dev.movingcastle.interstice.ports.concilium.ConciliumConfig;
import dev.movingcastle.thaumicconcilium.TCConfig;
import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Creative test kit for the companion and the Tally Knot (the {@code qa knot} and {@code qa companion} commands). */
public final class FaeQa {
    private FaeQa() {
    }

    /** {@code state}: ready, resting, frayed, dead or cut. Returns false for an unknown state. */
    public static boolean knot(ServerPlayer player, String state) {
        FaeBond bond = FaeBond.of(player);
        long now = FaeCompanion.now(player.server);
        if (state.equals("cut")) {
            FaeBond.grant(player, TallyKnot.cutThread(player));
            return true;
        }
        int serial = bond.knotTied() ? bond.knotSerial() : bond.knotSerial() + 1;
        ItemStack stack;
        switch (state) {
            case "ready" -> {
                FaeBond.set(player, bond.withKnot(true, serial));
                stack = TallyKnot.make(player, serial);
            }
            case "resting" -> {
                FaeBond.set(player, bond.withKnot(true, serial));
                stack = TallyKnot.make(player, serial);
                set(stack, now + ConciliumConfig.KNOT_COOLDOWN.get(), 0L);
            }
            case "frayed" -> {
                FaeBond.set(player, bond.withKnot(true, serial));
                stack = TallyKnot.make(player, serial);
                set(stack, 0L, now + KnotCall.FRAY_TICKS);
            }
            case "dead" -> {
                stack = TallyKnot.make(player, serial);   // the knot keeps the old serial; the record moves on
                FaeBond.set(player, bond.withKnot(true, serial + 1));
            }
            default -> {
                return false;
            }
        }
        FaeBond.grant(player, stack);
        return true;
    }

    private static void set(ItemStack stack, long rest, long fray) {
        TallyKnot.Knot k = stack.get(CDataComponents.KNOT.get());
        stack.set(CDataComponents.KNOT.get(), new TallyKnot.Knot(k.owner(), k.ownerName(), k.serial(), rest, fray));
    }

    /** A freed fae beside the player as its companion for {@code seconds} (as a bold free with an empty record would). */
    public static Fae companion(ServerPlayer player, int seconds) {
        FaeBond bond = FaeBond.of(player);
        long until = FaeCompanion.now(player.server) + seconds * 20L;
        FaeBond.set(player, bond.withKnot(false, bond.knotSerial()).withCompanion(until, Optional.empty()));
        return FaeCompanion.spawnFor(player);
    }
}
