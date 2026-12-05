package dev.movingcastle.interstice.fluxbrain.body;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The small seam later parts (the needs math, lq-386) feed: the ship's state band. PROVISIONAL(body-home): one
 * implementation now ({@link HeartShipBody}, on the Crimson Heart's block entity).
 */
public interface ShipBody {
    /** The band id of a heart ({@code fed} when the block entity is not a heart). */
    String band(BlockEntity heart);

    /** Sets the band of the heart at {@code heart}; throws {@link IllegalArgumentException} for an unknown id. */
    void setBand(ServerLevel level, BlockPos heart, String band);

    /** Heartbeat period in ticks at the heart's size. */
    int periodTicks(BlockEntity heart);

    /** Game time of the last band change. */
    long stamp(BlockEntity heart);
}
