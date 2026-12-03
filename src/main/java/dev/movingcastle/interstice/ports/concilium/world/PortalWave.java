package dev.movingcastle.interstice.ports.concilium.world;

import com.leclowndu93150.thaumaturge.api.aura.AuraHelper;
import dev.movingcastle.interstice.ports.concilium.ConciliumConfig;
import dev.movingcastle.interstice.ports.concilium.entity.FaeCage;
import dev.movingcastle.thaumicconcilium.entity.mob.LesserCrimsonPortal;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The fae caravan's send-out, moved from Concilium's {@code LesserCrimsonPortal.maybeSendCaravan} (split, 2026-12-03) and set as the
 * {@code PortalHooks} wave listener. The "already sent" flag was a saved field on the portal; it is now the portal's persistent data
 * key {@link #SENT_KEY} (no save migration).
 */
public final class PortalWave {
    public static final String SENT_KEY = "interstice:sent_caravan";

    private PortalWave() {
    }

    public static boolean sentCaravan(LesserCrimsonPortal portal) {
        return portal.getPersistentData().getBoolean(SENT_KEY);
    }

    public static void setSentCaravan(LesserCrimsonPortal portal, boolean sent) {
        CompoundTag data = portal.getPersistentData();
        if (sent) {
            data.putBoolean(SENT_KEY, true);
        } else {
            data.remove(SENT_KEY);
        }
    }

    /**
     * C4a part 3: a config share of waves also sends out one fae caravan per portal (the flag is set only when one was sent),
     * never where the aura base is 0, never within 256 blocks of a loaded caravan, on loaded ground 6 to 10 blocks away.
     */
    public static void onWave(LesserCrimsonPortal portal, ServerLevel server) {
        var random = portal.getRandom();
        if (sentCaravan(portal) || random.nextInt(100) >= ConciliumConfig.FAE_CARAVAN_SHARE.get()
                || AuraHelper.getAuraBase(server, portal.blockPosition()) <= 0 || FaeCaravans.anyWithin(server, portal.blockPosition(), 256.0)) {
            return;
        }
        for (int i = 0; i < 8; i++) {
            double a = random.nextDouble() * Math.PI * 2.0;
            double d = 6.0 + random.nextDouble() * 4.0;
            int x = Mth.floor(portal.getX() + Math.cos(a) * d);
            int z = Mth.floor(portal.getZ() + Math.sin(a) * d);
            if (!server.isLoaded(new BlockPos(x, portal.blockPosition().getY(), z))) {
                continue;
            }
            int y = server.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos spot = new BlockPos(x, y, z);
            if (Math.abs(y - portal.getY()) > 12 || !server.getBlockState(spot).getCollisionShape(server, spot).isEmpty()
                    || !server.getBlockState(spot.above()).getCollisionShape(server, spot.above()).isEmpty()
                    || !server.getFluidState(spot.below()).isEmpty() || !server.getFluidState(spot).isEmpty()) {
                continue;
            }
            FaeCage.spawnCaravan(server, spot);
            setSentCaravan(portal, true);
            return;
        }
    }
}
