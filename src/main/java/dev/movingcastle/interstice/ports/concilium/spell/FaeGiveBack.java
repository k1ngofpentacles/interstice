package dev.movingcastle.interstice.ports.concilium.spell;

import com.leclowndu93150.thaumaturge.api.aura.AuraHelper;
import dev.movingcastle.castlelib.mobcast.CastBudget;
import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

/**
 * What a fae gives back to the aura (C4a part 1). After each cast: a small share, capped by the chunk's remaining capacity and by a
 * per-chunk daily cap kept here in memory (reset when the in-game day number changes). On death the unspent budget goes back once
 * through the capacity cap only. No tick work: everything runs on a cast or a death.
 */
public final class FaeGiveBack {
    /** PROVISIONAL(c4a-giveback): vis given back per cast. */
    public static final float PER_CAST = 2.0F;
    /** PROVISIONAL(c4a-giveback): vis given back per chunk per in-game day. */
    public static final float CHUNK_CAP_PER_DAY = 20.0F;

    private static final class Day {
        long day = Long.MIN_VALUE;
        final Long2FloatOpenHashMap given = new Long2FloatOpenHashMap();
    }

    private static final Map<ServerLevel, Day> DAYS = new WeakHashMap<>();

    private FaeGiveBack() {
    }

    private static Day dayOf(ServerLevel level) {
        Day d = DAYS.computeIfAbsent(level, l -> new Day());
        long today = level.getDayTime() / 24000L;
        if (d.day != today) {
            d.day = today;
            d.given.clear();
        }
        return d;
    }

    /** Vis already given to the chunk of {@code pos} today (for tests and part 2). */
    public static float givenToday(ServerLevel level, BlockPos pos) {
        return dayOf(level).given.get(ChunkPos.asLong(pos));
    }

    /** After a cast that spent {@code spentVis} (not used to size the share). Returns the vis given. */
    public static float afterCast(Fae fae, float spentVis) {
        if (!(fae.level() instanceof ServerLevel level)) {
            return 0.0F;
        }
        BlockPos pos = fae.blockPosition();
        Day d = dayOf(level);
        long key = ChunkPos.asLong(pos);
        float left = CHUNK_CAP_PER_DAY - d.given.get(key);
        float g = Math.min(PER_CAST, Math.min(AuraHelper.capacityRemaining(level, pos), left));
        if (g <= 0.0F) {
            return 0.0F;
        }
        AuraHelper.addVis(level, pos, g);
        d.given.put(key, d.given.get(key) + g);
        return g;
    }

    /** Death refund: the unspent budget in vis, capped by the aura's capacity only; the budget is emptied. Returns the vis given. */
    public static float refund(Fae fae) {
        if (!(fae.level() instanceof ServerLevel level)) {
            return 0.0F;
        }
        CastBudget budget = CastBudget.of(fae);
        float unspent = budget.stored() / 100.0F;
        budget.pay(budget.stored());
        BlockPos pos = fae.blockPosition();
        float g = Math.min(unspent, AuraHelper.capacityRemaining(level, pos));
        if (g > 0.0F) {
            AuraHelper.addVis(level, pos, g);
        }
        return Math.max(g, 0.0F);
    }
}
