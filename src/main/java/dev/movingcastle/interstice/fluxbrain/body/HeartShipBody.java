package dev.movingcastle.interstice.fluxbrain.body;

import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** {@link ShipBody} over the Crimson Heart's block entity. PROVISIONAL(body-home). */
public final class HeartShipBody implements ShipBody {
    public static final HeartShipBody INSTANCE = new HeartShipBody();

    private HeartShipBody() {
    }

    @Override
    public String band(BlockEntity heart) {
        return heart instanceof HeartBlockEntity h ? h.band() : ShipBands.DEFAULT;
    }

    @Override
    public void setBand(ServerLevel level, BlockPos pos, String band) {
        if (!ShipBands.has(band)) {
            throw new IllegalArgumentException("unknown ship band: " + band);
        }
        if (level.getBlockEntity(pos) instanceof HeartBlockEntity h) {
            h.setBand(band);
        }
    }

    @Override
    public int periodTicks(BlockEntity heart) {
        return heart instanceof HeartBlockEntity h ? h.periodTicks() : SizeClass.periodTicks(ShipBands.get(ShipBands.DEFAULT), SizeClass.S28);
    }

    @Override
    public long stamp(BlockEntity heart) {
        return heart instanceof HeartBlockEntity h ? h.stamp() : 0L;
    }
}
