package dev.movingcastle.interstice.ports.concilium.fae;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** C4c: keep on death (H4) and the hand-over of queued grants at login and respawn. */
public final class FaeBondEvents {
    private FaeBondEvents() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(FaeBondEvents::onDrops);
        NeoForge.EVENT_BUS.addListener(FaeBondEvents::onLogin);
        NeoForge.EVENT_BUS.addListener(FaeBondEvents::onRespawn);
        NeoForge.EVENT_BUS.addListener(FaeBondEvents::onDimension);
        NeoForge.EVENT_BUS.addListener(FaeBondEvents::onLogout);
    }

    /** Own knots and cut threads leave the drops and wait in the bond; the respawn hand-over gives them back. */
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        List<ItemStack> kept = new ArrayList<>();
        for (Iterator<ItemEntity> it = event.getDrops().iterator(); it.hasNext(); ) {
            ItemStack stack = it.next().getItem();
            if (TallyKnot.isOwners(stack, player.getUUID())) {
                kept.add(stack.copy());
                it.remove();
            }
        }
        if (!kept.isEmpty()) {
            FaeBond bond = FaeBond.of(player);
            List<ItemStack> pending = new ArrayList<>(bond.pendingGrants());
            pending.addAll(kept);
            FaeBond.set(player, bond.withPending(pending));
        }
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            FaeBond.deliverPending(p);
            FaeCompanion.onOwnerEvent(p);
        }
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            FaeBond.deliverPending(p);
            FaeCompanion.onOwnerEvent(p);
        }
    }

    /** Triage c4c row 14: the companion leaves with its owner at once, so it can never die (unrecorded) while the owner is offline. */
    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            FaeBond.of(p).companionUuid().ifPresent(id -> {
                if (p.serverLevel().getEntity(id) instanceof net.minecraft.world.entity.Entity e) {
                    e.discard();
                }
            });
        }
    }

    private static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            FaeCompanion.onOwnerEvent(p);
        }
    }
}
