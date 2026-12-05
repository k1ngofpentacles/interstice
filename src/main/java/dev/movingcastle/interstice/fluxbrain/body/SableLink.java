package dev.movingcastle.interstice.fluxbrain.body;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The only Sable-naming class of the body band. Reached only when {@code isLoaded("sable")}.
 * Calls: {@code getContaining(Level, Vec3i)} (ActiveSableCompanion.java:85), {@code SubLevel.getPlot().getBoundingBox()}
 * (SubLevel.java:95, LevelPlot.java:208; inclusive int min/max), {@code projectOutOfSubLevel(Level, Vec3)}
 * (ActiveSableCompanion.java:179). PROVISIONAL(size-from-length).
 */
final class SableLink {
    private SableLink() {
    }

    /** Longest side in blocks of the ship holding {@code pos}; 0 when it is not on a ship. */
    static int longestSide(Level level, BlockPos pos) {
        SubLevel s = Sable.HELPER.getContaining(level, pos);
        if (s == null) {
            return 0;
        }
        var b = s.getPlot().getBoundingBox();
        return Math.max(b.maxX() - b.minX() + 1, Math.max(b.maxY() - b.minY() + 1, b.maxZ() - b.minZ() + 1));
    }

    /** The ship's id ({@code SubLevel.getUniqueId()}, SubLevel.java:119); null off a ship. */
    static java.util.UUID shipId(Level level, BlockPos pos) {
        SubLevel s = Sable.HELPER.getContaining(level, pos);
        return s == null ? null : s.getUniqueId();
    }

    /** A position inside a ship's plot projected to the world through the ship's pose (unchanged off a ship). */
    static Vec3 toWorld(Level level, Vec3 pos) {
        return Sable.HELPER.projectOutOfSubLevel(level, pos);
    }
}
