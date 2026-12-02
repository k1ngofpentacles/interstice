package dev.movingcastle.interstice.ports;

import com.mojang.logging.LogUtils;
import dev.movingcastle.interstice.ports.bases.BasesContent;
import dev.movingcastle.interstice.ports.concilium.ConciliumContent;
import dev.movingcastle.interstice.ports.forbiddenmagic.ForbiddenMagicContent;
import dev.movingcastle.interstice.ports.gadomancy.GadomancyContent;
import dev.movingcastle.interstice.ports.horizons.HorizonsContent;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;

/**
 * The five ports whose unfinished content moves here, in a fixed order. A port's init lives in its own class and is
 * reached only through a direct call in {@code run} after the port's mod is known to be loaded, so no port type loads otherwise.
 */
public final class Ports {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static final List<String> ENTRIES = List.of(
            "thaumicconcilium", "thaumichorizons", "thaumicbases", "gadomancy", "forbiddenmagic");

    private static volatile List<String> loaded = List.of();

    private Ports() {}

    /** The port mod ids whose content was registered, in the fixed order. */
    public static List<String> loaded() {
        return loaded;
    }

    /** Direct calls: a port's content class is resolved only when its case runs, which needs its mod loaded. */
    private static void run(String id, IEventBus modBus, ModContainer container) {
        switch (id) {
            case "thaumicconcilium" -> ConciliumContent.init(modBus, container);
            case "thaumichorizons" -> HorizonsContent.init(modBus, container);
            case "thaumicbases" -> BasesContent.init(modBus, container);
            case "gadomancy" -> GadomancyContent.init(modBus, container);
            case "forbiddenmagic" -> ForbiddenMagicContent.init(modBus, container);
            default -> throw new IllegalStateException(id);
        }
    }

    public static void init(IEventBus modBus, ModContainer container) {
        ModList mods = ModList.get();
        List<String> done = new ArrayList<>();
        List<String> absent = new ArrayList<>();
        for (String id : ENTRIES) {
            if (mods.isLoaded(id)) {
                run(id, modBus, container);
                done.add(id);
            } else {
                absent.add(id);
            }
        }
        loaded = List.copyOf(done);
        LOGGER.info("Interstice: port content for {} registered; absent: {}", done, absent);
    }
}
