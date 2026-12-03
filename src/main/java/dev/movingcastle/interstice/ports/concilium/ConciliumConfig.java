package dev.movingcastle.interstice.ports.concilium;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The fae group's common config, moved from Thaumic Concilium's {@code TCConfig} (split, 2026-12-03): same keys, defaults and
 * ranges. File {@code interstice-concilium-common.toml}.
 */
public final class ConciliumConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    /** PROVISIONAL(c4a-caravan-share) */
    public static final ModConfigSpec.IntValue FAE_CARAVAN_SHARE = B
            .comment("Percent chance that a lesser crimson portal's wave also sends out a fae caravan (one per portal; never where the aura base is 0; at most one per 256 blocks)")
            .defineInRange("mobs.faeCaravanShare", 10, 0, 100);

    /** PROVISIONAL(fae3-token-cost) */
    public static final ModConfigSpec.IntValue KNOT_COST = B
            .comment("Vis a Tally Knot call drains from the caller's chunk (also the least the chunk must hold).")
            .defineInRange("fae.knotCallVisCost", 40, 0, 1000);
    /** PROVISIONAL(fae3-token-cooldown) */
    public static final ModConfigSpec.IntValue KNOT_COOLDOWN = B
            .comment("Ticks a Tally Knot rests after a call (12000 = 10 minutes).")
            .defineInRange("fae.knotRestTicks", 12000, 0, 1728000);
    /** PROVISIONAL(fae3-token-length) */
    public static final ModConfigSpec.IntValue KNOT_LENGTH = B
            .comment("Ticks a called fae stays and helps (400 = 20 seconds).")
            .defineInRange("fae.knotCallTicks", 400, 20, 24000);
    /** PROVISIONAL(fae3-crimson-radius) */
    public static final ModConfigSpec.IntValue KNOT_CRIMSON_RADIUS = B
            .comment("A Tally Knot call is refused while a crimson cultist is within this many blocks.")
            .defineInRange("fae.knotCrimsonRadius", 32, 1, 256);

    public static final ModConfigSpec SPEC = B.build();

    private ConciliumConfig() {
    }
}
