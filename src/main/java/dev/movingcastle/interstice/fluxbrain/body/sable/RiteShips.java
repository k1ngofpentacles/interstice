package dev.movingcastle.interstice.fluxbrain.body.sable;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * F8d: the rite's one door to Sable (reached only when {@code isLoaded("sable")}; ships travel as {@code Object} so no caller
 * names a Sable type). Calls: {@code SubLevelContainer.getContainer(ServerLevel)} and {@code queryIntersecting(BoundingBox3dc)}
 * (SubLevelContainer.java:58, :311), {@code SubLevelAssemblyHelper.assembleBlocks} (:61, the path the F7 tests use),
 * {@code RigidBodyHandle.of(ServerSubLevel)} and {@code teleport(Vector3dc, Quaterniondc)} (RigidBodyHandle.java:37, :108),
 * {@code Sable.HELPER.getContaining(Level, Vec3i)} (ActiveSableCompanion.java:85).
 */
public final class RiteShips {
    private RiteShips() {
    }

    /** The ship whose plot holds {@code pos}, or null. */
    public static Object containing(ServerLevel level, BlockPos pos) {
        return Sable.HELPER.getContaining(level, pos) instanceof ServerSubLevel s ? s : null;
    }

    /** The highest cell y of another ship whose bounds touch the box, or {@code MIN_VALUE}. */
    public static int shipTop(ServerLevel level, Predicate<Object> ignore, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        var container = SubLevelContainer.getContainer(level);
        if (container == null) {
            return Integer.MIN_VALUE;
        }
        int top = Integer.MIN_VALUE;
        for (SubLevel s : container.queryIntersecting(new BoundingBox3d(minX, minY, minZ, maxX, maxY, maxZ))) {
            if (!ignore.test(s)) {
                top = Math.max(top, (int) Math.ceil(s.boundingBox().maxY()) - 1);   // the highest cell it may fill
            }
        }
        return top;
    }

    /** The plot's size in blocks (x, y, z). */
    public static int[] plotSize(Object ship) {
        var b = ((ServerSubLevel) ship).getPlot().getBoundingBox();
        return new int[] {b.maxX() - b.minX() + 1, b.maxY() - b.minY() + 1, b.maxZ() - b.minZ() + 1};
    }

    /** The ship's position in the world (its logical pose). */
    public static Vec3 position(Object ship) {
        Vector3d p = ((ServerSubLevel) ship).logicalPose().position();
        return new Vec3(p.x, p.y, p.z);
    }

    /** Moves an assembled ship by {@code delta}, keeping its orientation (same dimension only; Sable has no cross-dimension move). */
    public static boolean teleportBy(Object ship, Vec3 delta) {
        ServerSubLevel s = (ServerSubLevel) ship;
        RigidBodyHandle handle = RigidBodyHandle.of(s);
        if (handle == null || !handle.isValid()) {
            return false;
        }
        Vector3d p = new Vector3d(s.logicalPose().position()).add(delta.x, delta.y, delta.z);
        handle.teleport(p, new Quaterniond(s.logicalPose().orientation()));
        return true;
    }

    /** Assembles the blocks inside the box (corners inclusive) round {@code anchor} into a ship, as the F7 tests do. */
    public static Object assemble(ServerLevel level, BlockPos anchor, List<BlockPos> blocks, BlockPos boxMin, BlockPos boxMax) {
        var bounds = new BoundingBox3i(boxMin.getX() - 1, boxMin.getY() - 1, boxMin.getZ() - 1,
                boxMax.getX() + 1, boxMax.getY() + 1, boxMax.getZ() + 1);
        return SubLevelAssemblyHelper.assembleBlocks(level, anchor, blocks, bounds);
    }
}
