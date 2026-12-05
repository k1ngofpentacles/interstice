package dev.movingcastle.interstice.fluxbrain.body;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** Ship lookups for the body band; safe when Sable is absent (no ship, positions unchanged). */
public final class ShipLocator {
    private static Boolean sable;

    private ShipLocator() {
    }

    private static boolean sable() {
        if (sable == null) {
            sable = ModList.get().isLoaded("sable");
        }
        return sable;
    }

    /** Longest side in blocks of the ship holding {@code pos}; 0 when not on a ship. */
    public static int longestSide(Level level, BlockPos pos) {
        return sable() ? SableLink.longestSide(level, pos) : 0;
    }

    /** The id of the ship holding {@code pos}; null when not on a ship (or Sable is absent). */
    @org.jetbrains.annotations.Nullable
    public static java.util.UUID shipId(Level level, BlockPos pos) {
        return sable() ? SableLink.shipId(level, pos) : null;
    }

    /** World position of a position that may lie in a ship's plot. */
    public static Vec3 toWorld(Level level, Vec3 pos) {
        return sable() ? SableLink.toWorld(level, pos) : pos;
    }
}
