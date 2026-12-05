package dev.movingcastle.interstice;

import dev.movingcastle.castlelib.feature.CastleLibFeatures;
import dev.movingcastle.castlelib.feature.Feature;
import dev.movingcastle.interstice.client.IntersticeClient;
import dev.movingcastle.interstice.move.StepUp;
import dev.movingcastle.interstice.move.StepUpConfig;
import dev.movingcastle.interstice.ports.Ports;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;

/**
 * Interstice: a data-driven content mod spanning the pack's mods. Port content registers only through {@code ports/},
 * and only when its port is loaded. Nothing is registered here and nothing ticks.
 */
@Mod(Interstice.MODID)
public final class Interstice {
    public static final String MODID = "interstice";

    public Interstice(IEventBus modBus, ModContainer container) {
        // Castle Lib's electrum and silver ores are opt-in (split S1b); Interstice switches them on (USER ruling, lq-122).
        CastleLibFeatures.require(Feature.ELECTRUM);
        // lq-134: silver ores only generate for Deeper Darker's biomes, so they are switched on only when it is loaded.
        if (ModList.get().isLoaded("deeperdarker")) CastleLibFeatures.require(Feature.SILVER_ORES);
        // A0: players step up one block (server config, common), and the client-side step state and eye ease.
        container.registerConfig(ModConfig.Type.SERVER, StepUpConfig.SPEC, "interstice-server.toml");
        StepUp.init(modBus);
        dev.movingcastle.interstice.fluxbrain.FluxbrainRegistry.init(modBus);
        if (FMLEnvironment.dist.isClient()) IntersticeClient.init();
        Ports.init(modBus, container);
    }
}
