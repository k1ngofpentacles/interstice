// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy;

import dev.movingcastle.gadomancy.familiar.FamiliarController;
import net.minecraft.server.level.ServerPlayer;

/**
 * The Ethereal Familiar's aura upkeep, moved from Gadomancy's {@code FamiliarController} (split 0.18.0, behaviour and numbers unchanged):
 * a worn familiar draws vis from the wearer's chunk aura to stay active, and idles while the aura cannot pay. Gadomancy alone has no
 * upkeep (the familiar is always active); {@link GadomancyContent#init} sets this as the hook.
 */
public final class FamiliarUpkeep implements FamiliarController.Upkeep {
    /** PROVISIONAL(G5-1 upkeep): vis drawn from the wearer's chunk aura to keep a worn familiar active (plain or augmented). */
    public static final float UPKEEP_VIS = 1.0F;
    /** PROVISIONAL(G5-1 upkeep): ticks between upkeep draws while the familiar is active. */
    public static final int UPKEEP_PERIOD = 200;
    /** PROVISIONAL(G5-1 upkeep): ticks between draws while the familiar idles (a failed draw). */
    public static final int UPKEEP_RETRY = 20;

    /** One upkeep draw from the aura of the wearer's chunk: simulated first, only a whole {@link #UPKEEP_VIS} counts; never where the host preserves the aura. */
    @Override
    public boolean draw(ServerPlayer player) {
        var level = player.serverLevel();
        var pos = player.blockPosition();
        if (com.leclowndu93150.thaumaturge.api.aura.AuraHelper.shouldPreserveAura(level, player, pos)) {
            return false;
        }
        if (com.leclowndu93150.thaumaturge.api.aura.AuraHelper.drainVis(level, pos, UPKEEP_VIS, true) < UPKEEP_VIS) {
            return false;
        }
        return com.leclowndu93150.thaumaturge.api.aura.AuraHelper.drainVis(level, pos, UPKEEP_VIS, false) >= UPKEEP_VIS;
    }

    @Override
    public int period() {
        return UPKEEP_PERIOD;
    }

    @Override
    public int retry() {
        return UPKEEP_RETRY;
    }
}
