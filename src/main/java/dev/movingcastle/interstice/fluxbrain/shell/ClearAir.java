package dev.movingcastle.interstice.fluxbrain.shell;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * F8d: the clear-air search (USER decisions.md:895): "the lowest height above the destination where the hull's box (as rotated)
 * plus a 4-block margin is empty, at least 24 blocks above the ground under it, spiralling out up to 64 blocks. With no room the
 * rite fails before any cost is taken, and a message says why."
 *
 * <p>A pure function over {@link Query}, so it is tested without a level; {@link #of(ServerLevel, java.util.function.Predicate)}
 * is the level adapter.
 *
 * <p>How the search reads the world (lane calls, mechanical):
 * <ul>
 * <li><b>Blocked</b> is any cell that is not air: stone, leaves, water and lava, plants. A tree or a leaf canopy in the margin
 * pushes the box up; so does a fluid.</li>
 * <li><b>The ground under the box</b> is, per column, the highest cell that is not air (the {@code MOTION_BLOCKING} height map:
 * blocks and fluids; leaves count). A roof, a cave ceiling or the sea surface is therefore ground: the box goes above it.
 * The box's bottom is at least {@link #ABOVE_GROUND} above the highest such cell in any column under the box and its margin.</li>
 * <li><b>Build height:</b> the box plus margin must fit between the level's lowest and highest cell; a candidate that cannot is
 * skipped without a scan.</li>
 * <li><b>Other Sable ships</b> in the box: {@link Query#shipIn} asks Sable's own bounding-box query (the level adapter); a hit
 * pushes the box above the ship. Sable offers no block query for ships (scout s4 Q4), so this is by bounds, not by cell.</li>
 * <li><b>Spiral:</b> the destination column first, then square rings every {@link #STEP} blocks out to {@link #RADIUS}; the first
 * candidate that fits wins (the nearest to the destination, and on it the lowest height). The step is a mechanical cost bound.</li>
 * </ul>
 */
public final class ClearAir {
    /** USER decisions.md:895: the margin round the hull's box. */
    public static final int MARGIN = 4;
    /** USER decisions.md:895: the lowest the box may float above the ground under it. */
    public static final int ABOVE_GROUND = 24;
    /** USER decisions.md:895: how far the spiral goes out from the destination. */
    public static final int RADIUS = 64;
    /** Lane call (mechanical, bounds the scan cost): the spiral's step in blocks. */
    public static final int STEP = 8;

    private ClearAir() {
    }

    /** What the search asks of the world. */
    public interface Query {
        /** Lowest cell y of the level. */
        int minY();

        /** One above the highest cell y of the level (build height). */
        int maxY();

        /** The first y above the highest non-air cell of the column (its ground top); {@code minY} for a column of air. */
        int groundTop(int x, int z);

        /** Whether the cell is not air. */
        boolean blocked(int x, int y, int z);

        /** Whether another ship's bounds touch this box (min inclusive, max exclusive); returns the highest cell y the ship may fill, or {@code Integer.MIN_VALUE} for none. */
        default int shipTop(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            return Integer.MIN_VALUE;
        }
    }

    /** A box that fits: its minimum corner (the hull's own box, margin excluded) and the work done. */
    public record Spot(int x, int y, int z, int ring, int candidates, long cells) {
    }

    /**
     * @param dx,dz the destination column; {@code dy} the destination's height (the box is never put below it)
     * @param w,h,d the hull's box as rotated, in blocks
     * @return the first spot that fits, or {@code null} for no room within {@link #RADIUS}
     */
    public static Spot find(Query q, int dx, int dy, int dz, int w, int h, int d) {
        int bx0 = -w / 2;
        int bz0 = -d / 2;
        long[] cells = {0};
        int candidates = 0;
        for (int r = 0; r <= RADIUS; r += STEP) {
            for (int[] off : ring(r)) {
                candidates++;
                int bx = dx + off[0] + bx0;
                int bz = dz + off[1] + bz0;
                int by = fit(q, bx, bz, dy, w, h, d, cells);
                if (by != Integer.MIN_VALUE) {
                    return new Spot(bx, by, bz, r, candidates, cells[0]);
                }
            }
        }
        return null;
    }

    /** The lowest box bottom at this corner, or {@code MIN_VALUE} when the box (with margin) does not fit under the build height. */
    private static int fit(Query q, int bx, int bz, int destY, int w, int h, int d, long[] cells) {
        int m = MARGIN;
        int minX = bx - m, maxX = bx + w + m, minZ = bz - m, maxZ = bz + d + m;
        int ground = q.minY();
        for (int x = minX; x < maxX; x++) {
            for (int z = minZ; z < maxZ; z++) {
                ground = Math.max(ground, q.groundTop(x, z));
            }
        }
        int y0 = Math.max(destY, ground + ABOVE_GROUND);
        while (true) {
            if (y0 - m < q.minY()) {
                y0 = q.minY() + m;
            }
            if (y0 + h + m > q.maxY()) {
                return Integer.MIN_VALUE;
            }
            int lo = y0 - m, hi = y0 + h + m;      // region cells lo .. hi - 1
            int highest = Integer.MIN_VALUE;
            for (int x = minX; x < maxX; x++) {
                for (int z = minZ; z < maxZ; z++) {
                    for (int y = hi - 1; y >= lo; y--) {
                        cells[0]++;
                        if (q.blocked(x, y, z)) {
                            highest = Math.max(highest, y);
                            break;
                        }
                    }
                }
            }
            int ship = q.shipTop(minX, lo, minZ, maxX, hi, maxZ);
            if (ship != Integer.MIN_VALUE) {
                highest = Math.max(highest, ship);
            }
            if (highest == Integer.MIN_VALUE) {
                return y0;
            }
            // every bottom up to highest + margin leaves that cell inside the region: jump past it (exact, never skips a fit)
            y0 = highest + m + 1;
        }
    }

    /** The cells of the square ring {@code r} blocks out, in order starting at the north-west corner; ring 0 is the centre. */
    static java.util.List<int[]> ring(int r) {
        java.util.List<int[]> out = new java.util.ArrayList<>();
        if (r == 0) {
            out.add(new int[] {0, 0});
            return out;
        }
        for (int i = -r; i < r; i += STEP) {
            out.add(new int[] {i, -r});
        }
        for (int i = -r; i < r; i += STEP) {
            out.add(new int[] {r, i});
        }
        for (int i = r; i > -r; i -= STEP) {
            out.add(new int[] {i, r});
        }
        for (int i = r; i > -r; i -= STEP) {
            out.add(new int[] {-r, i});
        }
        return out;
    }

    /** The level adapter. {@code ignoreShip} lets the source ship (if the brain already flies) not count as in the way. */
    public static Query of(ServerLevel level, java.util.function.Predicate<Object> ignoreShip) {
        return new LevelQuery(level, ignoreShip);
    }

    private static final class LevelQuery implements Query {
        private final ServerLevel level;
        private final java.util.function.Predicate<Object> ignoreShip;
        private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final boolean sable = net.neoforged.fml.ModList.get().isLoaded("sable");

        LevelQuery(ServerLevel level, java.util.function.Predicate<Object> ignoreShip) {
            this.level = level;
            this.ignoreShip = ignoreShip;
        }

        @Override
        public int minY() {
            return level.getMinBuildHeight();
        }

        @Override
        public int maxY() {
            return level.getMaxBuildHeight();
        }

        @Override
        public int groundTop(int x, int z) {
            return level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        }

        @Override
        public boolean blocked(int x, int y, int z) {
            return !level.getBlockState(cursor.set(x, y, z)).isAir();
        }

        @Override
        public int shipTop(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            return sable ? dev.movingcastle.interstice.fluxbrain.body.sable.RiteShips.shipTop(level, ignoreShip, minX, minY, minZ, maxX,
                    maxY, maxZ) : Integer.MIN_VALUE;
        }
    }

    /** The search's height of a level, for messages. */
    public static int buildHeight(Level level) {
        return level.getHeight();
    }
}
