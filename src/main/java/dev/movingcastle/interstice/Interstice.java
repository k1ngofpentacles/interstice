package dev.movingcastle.interstice;

import dev.movingcastle.castlelib.feature.CastleLibFeatures;
import dev.movingcastle.castlelib.feature.Feature;
import dev.movingcastle.interstice.ports.Ports;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

/**
 * Interstice: a data-driven content mod spanning the pack's mods. Port content registers only through {@code ports/},
 * and only when its port is loaded. Nothing is registered here and nothing ticks.
 */
@Mod(Interstice.MODID)
public final class Interstice {
    public static final String MODID = "interstice";

    public Interstice(IEventBus modBus, ModContainer container) {
        // Castle Lib's electrum and silver ores are opt-in (split S1b); Interstice switches them on (USER ruling, lq-122).
        CastleLibFeatures.require(Feature.ELECTRUM, Feature.SILVER_ORES);
        Ports.init(modBus, container);
    }
}
