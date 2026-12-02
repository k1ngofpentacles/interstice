package dev.movingcastle.interstice;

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
        Ports.init(modBus, container);
    }
}
