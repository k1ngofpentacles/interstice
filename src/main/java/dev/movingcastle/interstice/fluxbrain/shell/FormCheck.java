package dev.movingcastle.interstice.fluxbrain.shell;

import dev.movingcastle.interstice.Interstice;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * F8b: the completion check. From the heart, the level's blocks are compared with a hull template's blocks of the six hull
 * ids, by exact block type (organs are already counted by the heart's own checks). The heart's facing fixes the rotation:
 * the template's heart faces east, so exactly one of the four yaw rotations carries it to the heart's FACING.
 * PROVISIONAL(form-match): an exact match is required (every hull block of the template, nothing else is compared).
 */
public final class FormCheck {
    /** PROVISIONAL(form-match): a size stops counting at this many mismatches (the report says "N or more"). */
    public static final int COUNT_CAP = 64;
    /** How many mismatches a result lists. */
    public static final int LISTED = 5;

    private static final List<String> HULL_IDS = List.of("grey_matter", "grey_matter_stained", "white_matter", "deck_plate",
            "eye_lens", "taint_pustule");
    private static final ConcurrentHashMap<Integer, Template> TEMPLATES = new ConcurrentHashMap<>();

    private FormCheck() {
    }

    /** The hull blocks of one template: position and the hull id's index. */
    public record Template(int size, int[] xs, int[] ys, int[] zs, byte[] kinds) {
        public int count() {
            return kinds.length;
        }
    }

    public record Mismatch(BlockPos world, BlockPos template, String wanted, String found) {
        @Override
        public String toString() {
            return "(" + world.getX() + " " + world.getY() + " " + world.getZ() + ") wants " + wanted + ", found " + found;
        }
    }

    /** {@code size} 0 and {@code mismatches} > 0: no size matched; the report is the nearest one. */
    public record Result(boolean matched, int size, int rotation, BlockPos origin, int mismatches, boolean capped,
                         List<Mismatch> first) {
        public String describe() {
            if (matched) {
                return "matches the " + size + " hull (" + rotation * 90 + " degrees)";
            }
            return "does not match the " + size + " hull: " + mismatches + (capped ? " or more" : "") + " wrong"
                    + (first.isEmpty() ? "" : ", first " + first.get(0));
        }
    }

    /** The hull blocks of a size from the mod's jar (the structure file), cached. */
    public static Template template(int size) {
        return TEMPLATES.computeIfAbsent(size, s -> {
            String path = "/data/" + Interstice.MODID + "/structure/fluxbrain_hull_" + s + ".nbt";
            try (InputStream in = FormCheck.class.getResourceAsStream(path)) {
                if (in == null) {
                    throw new IOException("missing " + path);
                }
                CompoundTag root = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
                ListTag palette = root.getList("palette", Tag.TAG_COMPOUND);
                byte[] kindOf = new byte[palette.size()];
                for (int i = 0; i < kindOf.length; i++) {
                    String name = palette.getCompound(i).getString("Name");
                    int k = name.startsWith(Interstice.MODID + ":") ? HULL_IDS.indexOf(name.substring(Interstice.MODID.length() + 1)) : -1;
                    kindOf[i] = (byte) (k + 1);   // 0 = not a hull block
                }
                ListTag blocks = root.getList("blocks", Tag.TAG_COMPOUND);
                int n = 0;
                for (int i = 0; i < blocks.size(); i++) {
                    if (kindOf[blocks.getCompound(i).getInt("state")] != 0) {
                        n++;
                    }
                }
                int[] xs = new int[n];
                int[] ys = new int[n];
                int[] zs = new int[n];
                byte[] kinds = new byte[n];
                int j = 0;
                for (int i = 0; i < blocks.size(); i++) {
                    CompoundTag b = blocks.getCompound(i);
                    byte k = kindOf[b.getInt("state")];
                    if (k != 0) {
                        ListTag p = b.getList("pos", Tag.TAG_INT);
                        xs[j] = p.getInt(0);
                        ys[j] = p.getInt(1);
                        zs[j] = p.getInt(2);
                        kinds[j++] = (byte) (k - 1);
                    }
                }
                return new Template(s, xs, ys, zs, kinds);
            } catch (IOException e) {
                throw new IllegalStateException("hull template " + s + ": " + e, e);
            }
        });
    }

    /** The world position of a template block when the heart at {@code heart} faces {@code rotation} quarter turns from the template's. */
    public static BlockPos place(ShellMesh mesh, BlockPos heart, int rotation, int x, int y, int z) {
        int ox = heart.getX() - ShellMesh.rotX(mesh.heartX, mesh.heartZ, rotation);
        int oy = heart.getY() - mesh.heartY;
        int oz = heart.getZ() - ShellMesh.rotZ(mesh.heartX, mesh.heartZ, rotation);
        return new BlockPos(ox + ShellMesh.rotX(x, z, rotation), oy + y, oz + ShellMesh.rotZ(x, z, rotation));
    }

    /** Checks all three sizes at the heart; the first match wins, else the size with the fewest mismatches. */
    public static Result check(Level level, BlockPos heart, Direction facing) {
        Result best = null;
        for (int size : ShellMesh.SIZES) {
            Result r = check(level, heart, facing, size);
            if (r.matched()) {
                return r;
            }
            if (best == null || r.mismatches() < best.mismatches()) {
                best = r;
            }
        }
        return best;
    }

    public static Result check(Level level, BlockPos heart, Direction facing, int size) {
        ShellMesh mesh = ShellMesh.of(size);
        Template t = template(size);
        int rot = mesh.rotationFor(facing);
        Block[] blocks = new Block[HULL_IDS.size()];
        for (int i = 0; i < blocks.length; i++) {
            blocks[i] = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(Interstice.MODID, HULL_IDS.get(i)));
        }
        BlockPos origin = place(mesh, heart, rot, 0, 0, 0);
        List<Mismatch> first = new ArrayList<>();
        int bad = 0;
        for (int i = 0; i < t.count() && bad < COUNT_CAP; i++) {
            BlockPos wp = place(mesh, heart, rot, t.xs()[i], t.ys()[i], t.zs()[i]);
            Block want = blocks[t.kinds()[i]];
            String found;
            if (level.isOutsideBuildHeight(wp) || !level.hasChunkAt(wp)) {
                found = "nothing loaded";
            } else {
                Block have = level.getBlockState(wp).getBlock();
                if (have == want) {
                    continue;
                }
                found = BuiltInRegistries.BLOCK.getKey(have).getPath();
            }
            bad++;
            if (first.size() < LISTED) {
                first.add(new Mismatch(wp, new BlockPos(t.xs()[i], t.ys()[i], t.zs()[i]), HULL_IDS.get(t.kinds()[i]), found));
            }
        }
        return new Result(bad == 0, size, rot, origin, bad, bad >= COUNT_CAP, first);
    }
}
