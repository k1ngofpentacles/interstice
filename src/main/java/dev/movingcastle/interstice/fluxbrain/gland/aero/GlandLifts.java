package dev.movingcastle.interstice.fluxbrain.gland.aero;

import dev.movingcastle.interstice.fluxbrain.OrganBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** The one door to {@link FluxGlandLift}: called only when Aeronautics is loaded, so that class is never loaded without it. */
public final class GlandLifts {
    private GlandLifts() {
    }

    public static OrganBlockEntity make(BlockPos pos, BlockState state) {
        return new FluxGlandLift(pos, state);
    }
}
