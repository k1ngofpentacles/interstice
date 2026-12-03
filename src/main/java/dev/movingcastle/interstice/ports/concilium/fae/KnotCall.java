package dev.movingcastle.interstice.ports.concilium.fae;

import dev.movingcastle.interstice.ports.concilium.registry.CDataComponents;
import dev.movingcastle.interstice.ports.concilium.registry.CEntities;
import dev.movingcastle.interstice.ports.concilium.registry.CSounds;
import dev.movingcastle.interstice.ports.concilium.ConciliumConfig;
import com.leclowndu93150.thaumaturge.api.aura.AuraHelper;
import dev.movingcastle.thaumicconcilium.TCConfig;
import dev.movingcastle.thaumicconcilium.entity.mob.CrimsonCultist;
import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import dev.movingcastle.interstice.ports.concilium.network.KnotCuePayload;
import java.util.List;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** C4c part 3: the call of a Tally Knot. Refusals (cult near, thin land, nothing to give) spend nothing and start no rest. */
public final class KnotCall {
    /** H2: a called fae killed frays the knot for one in-game day. */
    public static final long FRAY_TICKS = FaeCompanion.DAY_TICKS;

    private KnotCall() {
    }

    /** The larger of the stack's and the record's fray end. */
    public static long frayedUntil(TallyKnot.Knot knot, FaeBond bond) {
        return Math.max(knot.frayedUntil(), bond.knotFrayedUntil());
    }

    /** Server side, a live knot that is neither resting nor frayed was used: run the checks and answer or refuse. */
    public static void call(ServerPlayer player, ItemStack stack, InteractionHand hand, long now) {
        ServerLevel level = player.serverLevel();
        boolean offhand = hand == InteractionHand.OFF_HAND;
        int radius = ConciliumConfig.KNOT_CRIMSON_RADIUS.get();
        CrimsonCultist nearest = null;
        double best = Double.MAX_VALUE;
        for (CrimsonCultist c : level.getEntitiesOfClass(CrimsonCultist.class, player.getBoundingBox().inflate(radius), e -> e.isAlive())) {
            double d = c.distanceToSqr(player);
            if (d <= (double) radius * radius && d < best) {
                best = d;
                nearest = c;
            }
        }
        if (nearest != null) {
            Vec3 dir = new Vec3(nearest.getX() - player.getX(), 0.0, nearest.getZ() - player.getZ()).normalize();
            cue(player, KnotCue.CULT, offhand, (float) dir.x, (float) dir.z);
            return;
        }
        int cost = ConciliumConfig.KNOT_COST.get();
        if (thin(level, player, cost)) {
            cue(player, KnotCue.THIN, offhand, 0.0F, 0.0F);
            return;
        }
        ItemStack food = findFood(player);
        if (food == null) {
            cue(player, KnotCue.EMPTY, offhand, 0.0F, 0.0F);
            return;
        }
        AuraHelper.drainVis(level, player.blockPosition(), cost, false);
        if (!player.getAbilities().instabuild) {
            food.shrink(1);
        }
        TallyKnot.Knot k = stack.get(CDataComponents.KNOT.get());
        stack.set(CDataComponents.KNOT.get(), new TallyKnot.Knot(k.owner(), k.ownerName(), k.serial(), now + ConciliumConfig.KNOT_COOLDOWN.get(), k.frayedUntil()));
        summon(level, player, k.serial());
        cue(player, KnotCue.ANSWER, offhand, 0.0F, 0.0F);
    }

    /** Aura base 0, vis below the cost, or an aura call that throws: thin land. */
    private static boolean thin(ServerLevel level, ServerPlayer player, int cost) {
        try {
            return AuraHelper.getAuraBase(level, player.blockPosition()) == 0 || AuraHelper.getVis(level, player.blockPosition()) < cost;
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static ItemStack findFood(ServerPlayer player) {
        var inv = player.getInventory();
        for (List<ItemStack> list : List.of(inv.items, inv.offhand)) {
            for (ItemStack s : list) {
                if (!s.isEmpty() && s.is(FaeBond.FOLK_FOOD)) {
                    return s;
                }
            }
        }
        return null;
    }

    private static void summon(ServerLevel level, ServerPlayer player, int serial) {
        Fae fae = CEntities.FAE.get().create(level);
        if (fae == null) {
            return;
        }
        Vec3 side = Vec3.directionFromRotation(0.0F, player.getYRot() + 90.0F).scale(1.5);
        fae.moveTo(player.getX() + side.x, player.getY(), player.getZ() + side.z, player.getYRot(), 0.0F);
        fae.beSummoned(player, serial);
        level.addFreshEntity(fae);
    }

    private static void cue(ServerPlayer player, KnotCue cue, boolean offhand, float dirX, float dirZ) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new KnotCuePayload(player.getId(), offhand, cue.id(), dirX, dirZ));
        playCueSound(player, cue);
    }

    /** PROVISIONAL(c4c-knot-volume): the cue sounds are quiet; one place to change it. */
    public static final float CUE_VOLUME = 0.7F;

    /** One sound per cue at the player, category players, so others hear it too (the caller is not excluded: the client plays nothing itself). */
    public static void playCueSound(ServerPlayer player, KnotCue cue) {
        player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), CSounds.knotSound(cue),
                SoundSource.PLAYERS, CUE_VOLUME, 1.0F);
    }

    /** A called fae was killed: the caller's record and live knot fray for a day (H2). */
    public static void onSummonedDied(Fae fae) {
        if (fae.getSummonedBy() == null || fae.getServer() == null) {
            return;
        }
        ServerPlayer owner = fae.level().getPlayerByUUID(fae.getSummonedBy()) instanceof ServerPlayer sp ? sp
                : fae.getServer().getPlayerList().getPlayer(fae.getSummonedBy());
        if (owner == null) {
            return;
        }
        long until = FaeCompanion.now(fae.getServer()) + FRAY_TICKS;
        FaeBond.set(owner, FaeBond.of(owner).withFray(until));
        var inv = owner.getInventory();
        for (List<ItemStack> list : List.of(inv.items, inv.offhand)) {
            for (ItemStack s : list) {
                if (TallyKnot.isOwnersLive(s, owner)) {
                    TallyKnot.Knot k = s.get(CDataComponents.KNOT.get());
                    s.set(CDataComponents.KNOT.get(), new TallyKnot.Knot(k.owner(), k.ownerName(), k.serial(), k.restUntil(), until));
                }
            }
        }
    }
}
