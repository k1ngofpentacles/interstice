package dev.movingcastle.interstice.fluxbrain.shell;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * F8c: the in-memory index of the formed brains of each loaded level (server and client levels are different keys, so each side
 * has its own entries). Filled when a formed heart loads, forms or syncs; emptied when it unloads, unforms or is removed. A
 * removed or placed shell block asks {@link #lookup}: a handful of brains, a bounds test, then the owner grid. No per-tick
 * work, no world scan.
 */
public final class FormedIndex {
    private static final Map<Level, Map<BlockPos, Entry>> LEVELS = new ConcurrentHashMap<>();

    private FormedIndex() {
    }

    /** One formed brain: heart position, size, rotation and its world bounds (inclusive). */
    public record Entry(BlockPos heart, int size, int rotation, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        boolean contains(BlockPos p) {
            return p.getX() >= minX && p.getX() <= maxX && p.getY() >= minY && p.getY() <= maxY && p.getZ() >= minZ && p.getZ() <= maxZ;
        }
    }

    /** What a lookup found: the brain and the owner index of the block. */
    public record Hit(Entry entry, int owner) {
    }

    public static Entry entryFor(BlockPos heart, int size, int rotation) {
        ShellMesh m = ShellMesh.of(size);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int i = 0; i < 8; i++) {
            BlockPos p = FormCheck.place(m, heart, rotation, (i & 1) == 0 ? 0 : m.dimX - 1, (i & 2) == 0 ? 0 : m.dimY - 1,
                    (i & 4) == 0 ? 0 : m.dimZ - 1);
            minX = Math.min(minX, p.getX());
            minY = Math.min(minY, p.getY());
            minZ = Math.min(minZ, p.getZ());
            maxX = Math.max(maxX, p.getX());
            maxY = Math.max(maxY, p.getY());
            maxZ = Math.max(maxZ, p.getZ());
        }
        return new Entry(heart.immutable(), size, rotation & 3, minX, minY, minZ, maxX, maxY, maxZ);
    }

    public static void put(Level level, BlockPos heart, int size, int rotation) {
        LEVELS.computeIfAbsent(level, l -> new ConcurrentHashMap<>()).put(heart.immutable(), entryFor(heart, size, rotation));
    }

    public static void remove(Level level, BlockPos heart) {
        Map<BlockPos, Entry> m = LEVELS.get(level);
        if (m != null) {
            m.remove(heart);
            if (m.isEmpty()) {
                LEVELS.remove(level, m);
            }
        }
    }

    public static boolean has(Level level, BlockPos heart) {
        Map<BlockPos, Entry> m = LEVELS.get(level);
        return m != null && m.containsKey(heart);
    }

    public static int count(Level level) {
        Map<BlockPos, Entry> m = LEVELS.get(level);
        return m == null ? 0 : m.size();
    }

    /** Server stop: the server levels' entries go (client levels are emptied by their hearts unloading). */
    public static void clearServer() {
        LEVELS.keySet().removeIf(l -> !l.isClientSide);
    }

    /** The brain whose shell holds an owner block at {@code pos}, and that owner's index; null when none. */
    @Nullable
    public static Hit lookup(Level level, BlockPos pos) {
        Map<BlockPos, Entry> m = LEVELS.get(level);
        if (m == null) {
            return null;
        }
        for (Entry e : m.values()) {
            if (!e.contains(pos)) {
                continue;
            }
            ShellMesh mesh = ShellMesh.of(e.size());
            int r = (4 - e.rotation()) & 3;
            int dx = pos.getX() - (e.heart().getX() - ShellMesh.rotX(mesh.heartX, mesh.heartZ, e.rotation()));
            int dz = pos.getZ() - (e.heart().getZ() - ShellMesh.rotZ(mesh.heartX, mesh.heartZ, e.rotation()));
            int dy = pos.getY() - (e.heart().getY() - mesh.heartY);
            int owner = mesh.ownerAt(ShellMesh.rotX(dx, dz, r), dy, ShellMesh.rotZ(dx, dz, r));
            if (owner >= 0) {
                return new Hit(e, owner);
            }
        }
        return null;
    }
}
