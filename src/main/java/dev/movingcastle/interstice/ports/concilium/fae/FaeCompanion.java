package dev.movingcastle.interstice.ports.concilium.fae;

import dev.movingcastle.interstice.ports.concilium.registry.CDataComponents;
import dev.movingcastle.interstice.ports.concilium.registry.CEntities;
import com.leclowndu93150.thaumaturge.content.particle.SparkleParticleOptions;
import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * C4c: the fae companion's rules (one per player, one in-game day, the record is {@link FaeBond}). A bold free routes here; the
 * companion's own goal ({@link CompanionGoal}) and the owner events ({@link FaeBondEvents}) call {@link #end}. Game time is the overworld's.
 */
public final class FaeCompanion {
    /** One in-game day, in ticks (G2). */
    public static final long DAY_TICKS = 24000L;

    /** Why a day ends. TERM and RELEASE tie the knot; DEATH leaves a cut thread. */
    public enum Reason { TERM, RELEASE, DEATH }

    private FaeCompanion() {
    }

    public static long now(MinecraftServer server) {
        return server.overworld().getGameTime();
    }

    /**
     * A bold free of {@code fae} by {@code owner}. Marks the fae as the companion when the day is earned; otherwise the freed help runs as
     * today (and a live knot's rest is cleared, or a lost knot is replaced).
     */
    public static void onBoldFree(ServerPlayer owner, Fae fae) {
        long now = now(owner.server);
        if (FaeBond.of(owner).companionUntil() != 0L && FaeBond.of(owner).companionUntil() <= now) {
            end(owner, null, Reason.TERM);   // triage c4c row 16: a day that ran out unseen (companion left in unloaded land) is settled first
        }
        FaeBond bond = FaeBond.of(owner);
        if (bond.companionUntil() > now) {
            return;
        }
        if (bond.knotTied()) {
            if (!clearRestOfLiveKnot(owner)) {
                int serial = bond.knotSerial() + 1;   // K3: a new knot; every older knot is dead
                FaeBond.set(owner, bond.withKnot(true, serial));
                FaeBond.grant(owner, TallyKnot.make(owner, serial));
            }
            return;
        }
        FaeBond.set(owner, bond.withCompanion(now + DAY_TICKS, Optional.of(fae.getUUID())));
        fae.setCompanionOf(owner.getUUID());
    }

    private static boolean clearRestOfLiveKnot(ServerPlayer owner) {
        var inv = owner.getInventory();
        for (var list : java.util.List.of(inv.items, inv.offhand)) {
            for (ItemStack s : list) {
                if (TallyKnot.isOwnersLive(s, owner)) {
                    TallyKnot.Knot k = s.get(CDataComponents.KNOT.get());
                    s.set(CDataComponents.KNOT.get(), new TallyKnot.Knot(k.owner(), k.ownerName(), k.serial(), 0L, k.frayedUntil()));
                    return true;
                }
            }
        }
        return false;
    }

    /** Ends the companion's day. Idempotent: it reads and clears {@code companionUntil}. {@code fae} may be null (no entity loaded). */
    public static void end(ServerPlayer owner, Fae fae, Reason reason) {
        FaeBond bond = FaeBond.of(owner);
        if (bond.companionUntil() == 0L) {
            return;
        }
        FaeBond cleared = bond.withCompanion(0L, Optional.empty());
        if (reason == Reason.DEATH) {
            FaeBond.set(owner, cleared);
            FaeBond.grant(owner, TallyKnot.cutThread(owner));
            return;
        }
        int serial = bond.knotSerial() + 1;
        FaeBond.set(owner, cleared.withKnot(true, serial));
        FaeBond.grant(owner, TallyKnot.make(owner, serial));
        if (fae != null && fae.isAlive()) {
            fae.refundOnce();
            if (fae.level() instanceof ServerLevel level) {
                poof(level, fae.position().add(0.0, fae.getBbHeight() / 2.0, 0.0));
            }
            fae.discard();
        }
    }

    /** The companion died: a cut thread for its owner (online, or queued by uuid), and the record is cleared when the owner is loaded. */
    public static void onCompanionDied(Fae fae) {
        UUID ownerId = fae.getCompanionOf();
        MinecraftServer server = fae.getServer();
        if (ownerId == null || server == null) {
            return;
        }
        ServerPlayer owner = fae.level().getPlayerByUUID(ownerId) instanceof ServerPlayer sp ? sp : server.getPlayerList().getPlayer(ownerId);
        if (owner == null) {
            // offline: the thread is queued; the record (a fae that is not loaded cannot be this one) is checked at login
            return;
        }
        if (FaeBond.of(owner).companionUuid().equals(Optional.of(fae.getUUID()))) {
            end(owner, fae, Reason.DEATH);
        }
    }

    /** The pale poof of a fae that leaves alive: about 12 sparkles, colour 0xD9E6FF. */
    public static void poof(ServerLevel level, Vec3 at) {
        SparkleParticleOptions sparkle = new SparkleParticleOptions(0xD9E6FF, 1.5F, 0, 0.0F, 0.0F, 18, false);
        level.sendParticles(sparkle, at.x, at.y, at.z, 12, 0.3, 0.4, 0.3, 0.0);
    }

    /** A standing spot within 3 blocks of {@code owner} (up to 10 tries), or null. */
    public static Vec3 findSpotNear(ServerLevel level, Fae fae, LivingEntity owner) {
        RandomSource r = fae.getRandom();
        BlockPos o = owner.blockPosition();
        var dims = fae.getDimensions(Pose.STANDING);
        for (int i = 0; i < 10; i++) {
            int dx = r.nextIntBetweenInclusive(-3, 3);
            int dz = r.nextIntBetweenInclusive(-3, 3);
            int dy = r.nextIntBetweenInclusive(-1, 1);
            if (Math.abs(dx) < 1 && Math.abs(dz) < 1) {
                continue;
            }
            BlockPos p = o.offset(dx, dy, dz);
            BlockPos below = p.below();
            if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                continue;
            }
            Vec3 spot = new Vec3(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
            if (level.noCollision(dims.makeBoundingBox(spot))) {
                return spot;
            }
        }
        return null;
    }

    /** Teleports {@code fae} next to its owner like a tame wolf; false when no spot was found. */
    public static boolean teleportNear(Fae fae, LivingEntity owner) {
        if (!(fae.level() instanceof ServerLevel level)) {
            return false;
        }
        Vec3 spot = findSpotNear(level, fae, owner);
        if (spot == null) {
            return false;
        }
        fae.moveTo(spot.x, spot.y, spot.z, fae.getYRot(), fae.getXRot());
        fae.getNavigation().stop();
        return true;
    }

    /** Spawns a fresh companion fae next to the player (login, respawn, dimension change); the ward cast is skipped. */
    public static Fae spawnFor(ServerPlayer owner) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return null;
        }
        Fae fae = CEntities.FAE.get().create(level);
        if (fae == null) {
            return null;
        }
        Vec3 spot = findSpotNear(level, fae, owner);
        if (spot == null) {
            spot = owner.position();
        }
        fae.moveTo(spot.x, spot.y, spot.z, owner.getYRot(), 0.0F);
        fae.setCompanionOf(owner.getUUID());
        fae.setBoldFree(true);
        fae.beFreed(null, false, spot);
        level.addFreshEntity(fae);
        FaeBond.set(owner, FaeBond.of(owner).withCompanion(FaeBond.of(owner).companionUntil(), Optional.of(fae.getUUID())));
        return fae;
    }

    /** Login, respawn, dimension change: a day that ran out is ended (knot granted); a running day gets its fae back if none is loaded. */
    public static void onOwnerEvent(ServerPlayer owner) {
        FaeBond bond = FaeBond.of(owner);
        if (bond.companionUntil() == 0L) {
            return;
        }
        long now = now(owner.server);
        if (bond.companionUntil() <= now) {
            end(owner, null, Reason.TERM);
            return;
        }
        if (owner.level() instanceof ServerLevel level) {
            Entity existing = bond.companionUuid().map(level::getEntity).orElse(null);
            if (existing instanceof Fae f && f.isAlive()) {
                return;
            }
            spawnFor(owner);
        }
    }
}
