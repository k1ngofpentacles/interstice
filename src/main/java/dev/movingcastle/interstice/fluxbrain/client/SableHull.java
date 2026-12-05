package dev.movingcastle.interstice.fluxbrain.client;

import dev.ryanhcode.sable.mixinterface.plot.SubLevelContainerHolder;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import java.util.UUID;
import net.minecraft.client.Minecraft;

/**
 * The Sable-naming class of the hull tint (reached only when Sable is loaded). Re-mesh of a ship: every section of the
 * plot's bounding box is marked dirty through the sub-level's own render data,
 * {@code ClientSubLevel.getRenderData().setDirty(x, y, z, playerChanged)} (SubLevelRenderData; the call Sable's ViewAreaMixin:23
 * and SodiumWorldRendererMixin:103 make for vanilla's {@code setSectionDirty} on plot coordinates). The plot's box is in plot
 * block coordinates (LevelPlot.updateBoundingBox adds each chunk's min block), inclusive.
 */
final class SableHull {
    private SableHull() {
    }

    static void remesh(UUID ship) {
        var level = Minecraft.getInstance().level;
        if (!(level instanceof SubLevelContainerHolder h) || h.sable$getPlotContainer() == null) {
            return;
        }
        SubLevel s = h.sable$getPlotContainer().getSubLevel(ship);
        if (!(s instanceof ClientSubLevel c)) {
            return;
        }
        var b = s.getPlot().getBoundingBox();
        if (b.maxX() < b.minX()) {
            return;
        }
        for (int x = b.minX() >> 4; x <= b.maxX() >> 4; x++) {
            for (int y = b.minY() >> 4; y <= b.maxY() >> 4; y++) {
                for (int z = b.minZ() >> 4; z <= b.maxZ() >> 4; z++) {
                    c.getRenderData().setDirty(x, y, z, false);
                }
            }
        }
    }
}
