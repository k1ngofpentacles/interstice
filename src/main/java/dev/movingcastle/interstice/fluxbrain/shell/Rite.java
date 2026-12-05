package dev.movingcastle.interstice.fluxbrain.shell;

import com.leclowndu93150.thaumaturge.api.warp.WarpHelper;
import com.leclowndu93150.thaumaturge.api.warp.WarpType;
import com.mojang.logging.LogUtils;
import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.fluxbrain.GutVats;
import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import dev.movingcastle.interstice.fluxbrain.OrganBlock;
import dev.movingcastle.interstice.fluxbrain.OrganBlockEntity;
import dev.movingcastle.interstice.fluxbrain.body.sable.RiteShips;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/**
 * F8d: the activation rite (server only). USER decisions.md:883: "the brain matches a template, a ritual offering of the player's
 * own flesh activates it, the player is sent back to their vat or spawn, and the brain appears above them in clear air."
 *
 * <p>Order (lane decision): {@link #plan} (template check, destination, clear-air search: no side effect, so a failure here takes
 * no cost); then {@link #payCost}; then form in place if it is not already; then the copy; then the player's teleport; then the
 * assembly as a Sable ship.
 *
 * <p>The move is always a copy (Sable has no cross-dimension move, scout s4 Q4): every block of the hull template that the level
 * holds, with its block entity and state ({@code FORMED}, the heart's record and cuts included), is placed at the target, then the
 * source is unformed and cleared without drops. Blocks inside the box that are not template blocks (a player's additions) stay.
 * A brain that is already an assembled ship, in the same dimension, is moved with {@code RigidBodyHandle.teleport} instead; in
 * another dimension the rite refuses, before any cost: {@code PROVISIONAL(ship-rite)}.
 *
 * <p>If the copy fails after the cost, the cells already placed are cleared, the source is left exactly as it stood (it is
 * removed only after the copy is whole), and the player is told; the cost stays taken: the offering was made.
 */
public final class Rite {
    private static final Logger LOG = LogUtils.getLogger();

    /** PROVISIONAL(rite-warp): temporary warp the offering gives (the host's own pressure event gives 2 to 5). */
    public static final int WARP = 4;
    /** USER decisions.md:891: health goes down to this fraction of max health ("a tenth"; none if already lower). */
    public static final float HEALTH_FRACTION = 0.1F;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final java.util.Map<Integer, int[][]> SHAPES = new ConcurrentHashMap<>();

    private Rite() {
    }

    /** Where the player is sent: the level, the standing point and which rule picked it ({@code vat}, {@code respawn}, {@code spawn}). */
    public record Dest(ServerLevel level, double x, double y, double z, String kind) {
    }

    /**
     * What the rite will do, found without any side effect. {@code failKey} is non-null when it cannot ({@code spot} then null).
     * {@code delta} is the copy's translation in blocks (a copy), {@code shipDelta} the ship's (a ship).
     */
    public record Plan(@Nullable String failKey, Object[] failArgs, @Nullable Dest dest, @Nullable ClearAir.Spot spot, int size,
                       int rotation, BlockPos delta, @Nullable Object ship, Vec3 shipDelta, BlockPos boxMin, BlockPos boxMax) {
        public boolean ok() {
            return failKey == null;
        }

        static Plan fail(String key, Object... args) {
            return new Plan(key, args, null, null, 0, 0, BlockPos.ZERO, null, Vec3.ZERO, BlockPos.ZERO, BlockPos.ZERO);
        }
    }

    /** What a run did. {@code key} is the message's lang key; {@code assembled} whether the copy became a ship. */
    public record Result(boolean done, String key, @Nullable Plan plan, boolean assembled, int blocks, double millis) {
    }

    private static boolean sable() {
        return ModList.get().isLoaded("sable");
    }

    // ---- the entry: runs the rite and tells the player ----

    public static Result run(ServerLevel level, HeartBlockEntity heart, ServerPlayer player) {
        return run(level, heart, player, null);
    }

    /** {@code override}: tests give a different world query for the search (a roof wider than the spiral cannot be built in a test). */
    public static Result run(ServerLevel level, HeartBlockEntity heart, ServerPlayer player, @Nullable ClearAir.Query override) {
        long t0 = System.nanoTime();
        Plan plan = plan(level, heart, player, override);
        if (!plan.ok()) {
            player.displayClientMessage(Component.translatable(plan.failKey(), plan.failArgs()), false);
            return new Result(false, plan.failKey(), plan, false, 0, (System.nanoTime() - t0) / 1e6);
        }
        payCost(player);
        Result r = plan.ship() != null ? moveShip(level, heart, player, plan) : moveCopy(level, heart, player, plan);
        double ms = (System.nanoTime() - t0) / 1e6;
        LOG.warn("REPORT f8d rite {} blocks={} assembled={} dest={} total={}ms", r.key(), r.blocks(), r.assembled(), plan.dest().kind(),
                String.format("%.1f", ms));
        player.displayClientMessage(r.done()
                ? Component.translatable(r.key(), Component.translatable("interstice.fluxbrain.rite.where." + plan.dest().kind()))
                : Component.translatable(r.key()), r.done());
        return new Result(r.done(), r.key(), plan, r.assembled(), r.blocks(), ms);
    }

    // ---- 1. the plan: template, destination, clear air (no cost, no change) ----

    public static Plan plan(ServerLevel level, HeartBlockEntity heart, ServerPlayer player, @Nullable ClearAir.Query override) {
        BlockPos hp = heart.getBlockPos();
        int size;
        int rot;
        if (heart.isFormed()) {
            size = heart.formedSize();
            rot = heart.formedRotation();
        } else {
            FormCheck.Result r = FormCheck.check(level, hp, heart.getBlockState().getValue(OrganBlock.FACING));
            if (!r.matched()) {
                return Plan.fail("interstice.fluxbrain.rite.no_template", r.describe());
            }
            size = r.size();
            rot = r.rotation();
        }
        Dest dest = destination(player);
        Object ship = sable() ? RiteShips.containing(level, hp) : null;
        if (ship != null && dest.level() != level) {
            return Plan.fail("interstice.fluxbrain.rite.ship_other_dimension");   // PROVISIONAL(ship-rite)
        }
        ShellMesh mesh = ShellMesh.of(size);
        BlockPos boxMin;
        BlockPos boxMax;
        int w;
        int h;
        int d;
        if (ship == null) {
            BlockPos a = FormCheck.place(mesh, hp, rot, 0, 0, 0);
            BlockPos b = FormCheck.place(mesh, hp, rot, mesh.dimX - 1, mesh.dimY - 1, mesh.dimZ - 1);
            boxMin = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
            boxMax = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
            w = boxMax.getX() - boxMin.getX() + 1;
            h = boxMax.getY() - boxMin.getY() + 1;
            d = boxMax.getZ() - boxMin.getZ() + 1;
        } else {
            // a ship may be turned any way: the box is the plot's height and its horizontal diagonal each way
            int[] s = RiteShips.plotSize(ship);
            int diag = (int) Math.ceil(Math.sqrt((double) s[0] * s[0] + (double) s[2] * s[2]));
            w = diag;
            d = diag;
            h = s[1];
            boxMin = BlockPos.ZERO;
            boxMax = BlockPos.ZERO;
        }
        ClearAir.Query q = override != null ? override : ClearAir.of(dest.level(), o -> ship != null && o == ship);
        long t0 = System.nanoTime();
        int chunksBefore = dest.level().getChunkSource().getLoadedChunksCount();
        ClearAir.Spot spot = ClearAir.find(q, (int) Math.floor(dest.x()), (int) Math.floor(dest.y()), (int) Math.floor(dest.z()), w, h, d);
        LOG.warn("REPORT f8d search {} {}", String.format("%.1f", (System.nanoTime() - t0) / 1e6),
                dest.level().getChunkSource().getLoadedChunksCount() - chunksBefore);
        if (spot == null) {
            return Plan.fail("interstice.fluxbrain.rite.no_room", ClearAir.RADIUS);
        }
        if (ship == null) {
            BlockPos delta = new BlockPos(spot.x() - boxMin.getX(), spot.y() - boxMin.getY(), spot.z() - boxMin.getZ());
            return new Plan(null, new Object[0], dest, spot, size, rot, delta, null, Vec3.ZERO, boxMin, boxMax);
        }
        Vec3 target = new Vec3(spot.x() + w / 2.0, spot.y() + h / 2.0, spot.z() + d / 2.0);
        return new Plan(null, new Object[0], dest, spot, size, rot, BlockPos.ZERO, ship, target.subtract(RiteShips.position(ship)),
                boxMin, boxMax);
    }

    // ---- 2. the destination: their vat, else their respawn point, else world spawn (USER decisions.md:892) ----

    public static Dest destination(ServerPlayer player) {
        var server = player.server;
        GlobalPos vat = GutVats.vatOf(server, player.getUUID());
        if (vat != null) {
            ServerLevel lvl = server.getLevel(vat.dimension());
            if (lvl != null) {
                Vec3 at = standNear(lvl, vat.pos(), 3, true);
                return new Dest(lvl, at.x, at.y, at.z, "vat");
            }
        }
        BlockPos rp = player.getRespawnPosition();
        ServerLevel rl = rp == null ? null : server.getLevel(player.getRespawnDimension());
        if (rp != null && rl != null) {
            Vec3 at = standNear(rl, rp, 3, false);
            return new Dest(rl, at.x, at.y, at.z, "respawn");
        }
        ServerLevel ov = server.overworld();
        BlockPos sp = ov.getSharedSpawnPos();
        BlockPos top = ov.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, sp);
        return new Dest(ov, sp.getX() + 0.5, top.getY(), sp.getZ() + 0.5, "spawn");
    }

    /** The nearest standable cell within {@code r} blocks of {@code pos} (not the cell of {@code pos} itself when {@code notSelf}); above it if none. */
    static Vec3 standNear(ServerLevel level, BlockPos pos, int r, boolean notSelf) {
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    BlockPos feet = pos.offset(dx, dy, dz);
                    if (notSelf && feet.equals(pos)) {
                        continue;
                    }
                    double dist = feet.distSqr(pos);
                    if (dist < bestD && standable(level, feet)) {
                        best = feet;
                        bestD = dist;
                    }
                }
            }
        }
        BlockPos p = best != null ? best : pos.above();
        return new Vec3(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
    }

    private static boolean standable(ServerLevel level, BlockPos feet) {
        BlockState below = level.getBlockState(feet.below());
        BlockState f = level.getBlockState(feet);
        BlockState head = level.getBlockState(feet.above());
        return below.isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)
                && f.getCollisionShape(level, feet).isEmpty() && f.getFluidState().isEmpty()
                && head.getCollisionShape(level, feet.above()).isEmpty() && head.getFluidState().isEmpty();
    }

    // ---- 3. the cost (USER decisions.md:891) ----

    /**
     * Bloodletting plus scar plus warp. The scar goes on first so "a tenth of max health" reads the max health the player now has;
     * a player already below that keeps their health (Blood Magic's rule, PlayerSacrificeHandler.java:41-46).
     */
    public static void payCost(ServerPlayer player) {
        Scar.apply(player);
        float cap = player.getMaxHealth() * HEALTH_FRACTION;
        if (player.getHealth() > cap) {
            player.setHealth(cap);
        }
        WarpHelper.addWarp(player, WARP, WarpType.TEMPORARY);
    }

    // ---- 4. the move: a copy ----

    private record Cell(BlockPos src, BlockState state, @Nullable CompoundTag be) {
    }

    private static Result moveCopy(ServerLevel level, HeartBlockEntity heart, ServerPlayer player, Plan plan) {
        long t0 = System.nanoTime();
        BlockPos hp = heart.getBlockPos();
        ServerLevel dl = plan.dest().level();
        List<Cell> cells = new ArrayList<>();
        List<BlockPos> placed = new ArrayList<>();
        try {
            if (!heart.isFormed() && !ShellForming.form(level, heart).formed()) {
                throw new IllegalStateException("the brain did not form after the offering");
            }
            ShellMesh mesh = ShellMesh.of(plan.size());
            Cell heartCell = null;
            for (int[] p : shape(plan.size())) {
                BlockPos src = FormCheck.place(mesh, hp, plan.rotation(), p[0], p[1], p[2]);
                BlockState st = level.getBlockState(src);
                if (st.isAir()) {
                    continue;
                }
                BlockEntity be = level.getBlockEntity(src);
                Cell c = new Cell(src, st, be == null ? null : be.saveWithFullMetadata(level.registryAccess()));
                if (src.equals(hp)) {
                    heartCell = c;
                } else {
                    cells.add(c);
                }
            }
            if (heartCell == null) {
                throw new IllegalStateException("no heart cell in the template shape");
            }
            cells.add(heartCell);   // last: the heart's record and index entry come once its blocks stand
            for (Cell c : cells) {
                BlockPos to = c.src().offset(plan.delta());
                placed.add(to);
                dl.setBlock(to, c.state(), FLAGS);
                if (c.be() != null && dl.getBlockEntity(to) instanceof BlockEntity nbe) {
                    nbe.loadWithComponents(c.be(), dl.registryAccess());
                }
            }
        } catch (Throwable e) {
            LOG.error("REPORT f8d copy failed: the cells placed so far are cleared, the source was not touched", e);
            for (BlockPos p : placed) {
                dl.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
            }
            return new Result(false, "interstice.fluxbrain.rite.copy_failed", plan, false, 0, (System.nanoTime() - t0) / 1e6);
        }
        // the copy stands: clear the source (unformed first, so no cut is recorded and no drops fall)
        if (heart.isFormed()) {
            ShellForming.unform(level, heart);
        }
        for (Cell c : cells) {
            level.setBlock(c.src(), Blocks.AIR.defaultBlockState(), FLAGS);
        }
        // a vat that travelled with the brain stays its owner's vat if they have none recorded now
        for (Cell c : cells) {
            if (c.state().getBlock() instanceof OrganBlock ob && ob.shape().equals("gut_vat")
                    && dl.getBlockEntity(c.src().offset(plan.delta())) instanceof OrganBlockEntity be && be.placedBy() != null
                    && GutVats.recorded(dl.getServer(), be.placedBy()) == null) {
                GutVats.placed(dl, c.src().offset(plan.delta()), be.placedBy());
            }
        }
        // the player
        Dest dest = plan.dest();
        player.teleportTo(dest.level(), dest.x(), dest.y(), dest.z(), Set.of(), player.getYRot(), player.getXRot());
        // the assembly
        boolean assembled = false;
        if (sable()) {
            try {
                List<BlockPos> targets = new ArrayList<>();
                int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
                int[] hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
                for (Cell c : cells) {
                    BlockPos to = c.src().offset(plan.delta());
                    targets.add(to);
                    lo[0] = Math.min(lo[0], to.getX());
                    lo[1] = Math.min(lo[1], to.getY());
                    lo[2] = Math.min(lo[2], to.getZ());
                    hi[0] = Math.max(hi[0], to.getX());
                    hi[1] = Math.max(hi[1], to.getY());
                    hi[2] = Math.max(hi[2], to.getZ());
                }
                BlockPos min = new BlockPos(lo[0], lo[1], lo[2]);
                BlockPos max = new BlockPos(hi[0], hi[1], hi[2]);
                BlockPos anchor = new BlockPos((lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2);
                assembled = RiteShips.assemble(dl, anchor, targets, min, max) != null;
            } catch (Throwable e) {
                // the copy stays placed, unassembled: the blocks are whole and the player can still assemble them
                LOG.error("REPORT f8d assembly failed: the copy is left placed and unassembled", e);
            }
        }
        return new Result(true, "interstice.fluxbrain.rite.done", plan, assembled, cells.size(), (System.nanoTime() - t0) / 1e6);
    }

    /** A brain that already flies, in the same dimension: forms in place if needed and moves the ship with Sable's own teleport. */
    private static Result moveShip(ServerLevel level, HeartBlockEntity heart, ServerPlayer player, Plan plan) {
        long t0 = System.nanoTime();
        try {
            if (!heart.isFormed()) {
                ShellForming.form(level, heart);
            }
            boolean moved = RiteShips.teleportBy(plan.ship(), plan.shipDelta());
            if (!moved) {
                throw new IllegalStateException("the ship has no physics body to move");
            }
        } catch (Throwable e) {
            LOG.error("REPORT f8d ship move failed: the ship stays where it was", e);
            return new Result(false, "interstice.fluxbrain.rite.copy_failed", plan, true, 0, (System.nanoTime() - t0) / 1e6);
        }
        Dest dest = plan.dest();
        player.teleportTo(dest.level(), dest.x(), dest.y(), dest.z(), Set.of(), player.getYRot(), player.getXRot());
        return new Result(true, "interstice.fluxbrain.rite.done", plan, true, 0, (System.nanoTime() - t0) / 1e6);
    }

    /** The template's non-air block positions {x, y, z}, from the mod's structure file, cached. */
    public static int[][] shape(int size) {
        return SHAPES.computeIfAbsent(size, s -> {
            String path = "/data/" + Interstice.MODID + "/structure/fluxbrain_hull_" + s + ".nbt";
            try (InputStream in = Rite.class.getResourceAsStream(path)) {
                if (in == null) {
                    throw new java.io.IOException("missing " + path);
                }
                CompoundTag root = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
                ListTag palette = root.getList("palette", Tag.TAG_COMPOUND);
                boolean[] air = new boolean[palette.size()];
                for (int i = 0; i < air.length; i++) {
                    String n = palette.getCompound(i).getString("Name");
                    air[i] = n.equals("minecraft:air") || n.equals("minecraft:cave_air") || n.equals("minecraft:void_air")
                            || n.equals("minecraft:structure_void");
                }
                ListTag blocks = root.getList("blocks", Tag.TAG_COMPOUND);
                List<int[]> out = new ArrayList<>();
                for (int i = 0; i < blocks.size(); i++) {
                    CompoundTag b = blocks.getCompound(i);
                    if (!air[b.getInt("state")]) {
                        ListTag p = b.getList("pos", Tag.TAG_INT);
                        out.add(new int[] {p.getInt(0), p.getInt(1), p.getInt(2)});
                    }
                }
                return out.toArray(new int[0][]);
            } catch (java.io.IOException e) {
                throw new IllegalStateException("hull template " + s + ": " + e, e);
            }
        });
    }
}
