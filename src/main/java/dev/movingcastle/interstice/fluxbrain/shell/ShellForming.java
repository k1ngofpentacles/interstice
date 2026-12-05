package dev.movingcastle.interstice.fluxbrain.shell;

import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import dev.movingcastle.interstice.fluxbrain.HullBlock;
import dev.movingcastle.interstice.fluxbrain.OrganBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * F8b: forming and unforming the brain (server). Forming runs the {@link FormCheck}; on a match it sets
 * {@link HullBlock#FORMED} once on every shell block whose mesh owner has quads, with {@code UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE}
 * (no neighbour updates, no shape updates), and stores {@code formed}, size and rotation in the heart. Owners without quads
 * (flag 0) stay ordinary, drawn blocks. Damage cut-out of the mesh is F8c: until then a broken formed block leaves a hole the
 * mesh does not show.
 */
public final class ShellForming {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private ShellForming() {
    }

    /** What a forming attempt did: the check, how many blocks were set, and how long the setting took. */
    public record Outcome(FormCheck.Result check, int blocksSet, double millis, boolean already) {
        public boolean formed() {
            return check.matched() || already;
        }
    }

    public static Outcome form(ServerLevel level, HeartBlockEntity heart) {
        if (heart.isFormed()) {
            return new Outcome(new FormCheck.Result(true, heart.formedSize(), heart.formedRotation(), heart.getBlockPos(), 0, false,
                    java.util.List.of()), 0, 0, true);
        }
        BlockPos hp = heart.getBlockPos();
        FormCheck.Result r = FormCheck.check(level, hp, heart.getBlockState().getValue(OrganBlock.FACING));
        if (!r.matched()) {
            return new Outcome(r, 0, 0, false);
        }
        long t0 = System.nanoTime();
        int n = setStates(level, hp, r.size(), r.rotation(), true);
        double ms = (System.nanoTime() - t0) / 1e6;
        heart.setFormed(true, r.size(), r.rotation());
        return new Outcome(r, n, ms, false);
    }

    /** F8c: a FORMED shell block at {@code pos} was removed: sets its bit in the owning brain's cut set (nothing if no brain owns it). */
    public static void cut(ServerLevel level, BlockPos pos) {
        FormedIndex.Hit hit = FormedIndex.lookup(level, pos);
        if (hit != null && level.getBlockEntity(hit.entry().heart()) instanceof HeartBlockEntity heart && heart.isFormed()
                && ShellMesh.of(hit.entry().size()).ownerDrawn(hit.owner())) {
            heart.setCut(hit.owner(), true);
        }
    }

    /**
     * F8c: a shell block of one of the four types was placed at {@code pos}. If a formed brain has a cut there, the block becomes
     * FORMED and the bit clears (the mesh closes). Any other block placed there never gets here: it draws as itself and the hole stays.
     */
    public static void regrow(ServerLevel level, BlockPos pos, BlockState placed) {
        FormedIndex.Hit hit = FormedIndex.lookup(level, pos);
        if (hit == null || !(level.getBlockEntity(hit.entry().heart()) instanceof HeartBlockEntity heart) || !heart.isCut(hit.owner())) {
            return;
        }
        if (!placed.getValue(HullBlock.FORMED)) {
            level.setBlock(pos, placed.setValue(HullBlock.FORMED, true), FLAGS);
        }
        heart.setCut(hit.owner(), false);
    }

    /** Clears the states (tests and the harness) and the heart's record. Returns the blocks changed. */
    public static int unform(ServerLevel level, HeartBlockEntity heart) {
        if (!heart.isFormed()) {
            return 0;
        }
        int n = setStates(level, heart.getBlockPos(), heart.formedSize(), heart.formedRotation(), false);
        heart.setFormed(false, 0, 0);
        return n;
    }

    private static int setStates(ServerLevel level, BlockPos heart, int size, int rotation, boolean formed) {
        ShellMesh mesh = ShellMesh.of(size);
        int n = 0;
        for (int i = 0; i < mesh.ownerCount; i++) {
            if (!mesh.ownerDrawn(i)) {
                continue;
            }
            BlockPos wp = FormCheck.place(mesh, heart, rotation, mesh.ownerX(i), mesh.ownerY(i), mesh.ownerZ(i));
            if (!level.hasChunkAt(wp)) {
                continue;
            }
            BlockState s = level.getBlockState(wp);
            if (s.getBlock() instanceof HullBlock && s.getValue(HullBlock.FORMED) != formed) {
                level.setBlock(wp, s.setValue(HullBlock.FORMED, formed), FLAGS);
                n++;
            }
        }
        return n;
    }
}
