package dev.movingcastle.interstice.fluxbrain.body.sable;

import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The one door to the Sable-aware heart: {@code OrganBlockEntity.create} calls it only when {@code isLoaded("sable")}, so
 * {@link HeartShipActor} (which names a Sable interface) is never loaded without Sable. Returns the plain supertype.
 */
public final class HeartShips {
    private HeartShips() {
    }

    public static HeartBlockEntity make(BlockPos pos, BlockState state) {
        return new HeartShipActor(pos, state);
    }
}
