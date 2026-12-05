package dev.movingcastle.interstice.fluxbrain.client;

import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import dev.movingcastle.interstice.fluxbrain.body.ShipBands;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * What the client reads of a ship's band (F5 and F6 use only this): band, period and stamp from the heart's synced
 * fields, and the phase of the current beat. No state kept per frame. PROVISIONAL(body-home).
 */
public final class ClientBands {
    private ClientBands() {
    }

    public static String band(BlockEntity heart) {
        return heart instanceof HeartBlockEntity h ? h.band() : ShipBands.DEFAULT;
    }

    /** Heartbeat period in ticks (synced in the update tag; 0 when not a heart). */
    public static int periodTicks(BlockEntity heart) {
        return heart instanceof HeartBlockEntity h ? h.periodTicks() : 0;
    }

    public static long stamp(BlockEntity heart) {
        return heart instanceof HeartBlockEntity h ? h.stamp() : 0L;
    }

    /** 0..1 through the current beat: beats start at the stamp. 0 when not a heart or no level. */
    public static double phase(BlockEntity heart, float partialTick) {
        if (!(heart instanceof HeartBlockEntity h) || h.getLevel() == null) {
            return 0.0;
        }
        double period = h.periodTicks();
        double t = (h.getLevel().getGameTime() - h.stamp()) + partialTick;
        double p = (t % period) / period;
        return p < 0 ? p + 1.0 : p;
    }
}
