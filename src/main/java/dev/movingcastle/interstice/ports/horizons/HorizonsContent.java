package dev.movingcastle.interstice.ports.horizons;

import dev.movingcastle.castlelib.feature.CastleLibFeatures;
import dev.movingcastle.castlelib.feature.Feature;
import dev.movingcastle.interstice.ports.horizons.network.TenancySyncPayload;
import dev.movingcastle.interstice.ports.horizons.tenancy.Conditioning;
import dev.movingcastle.interstice.ports.horizons.tenancy.Hints;
import dev.movingcastle.interstice.ports.horizons.tenancy.Tenancy;
import dev.movingcastle.thaumichorizons.api.SoulRebirthEvent;
import dev.movingcastle.thaumichorizons.api.vat.PlayerRituals;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Content moved from thaumichorizons: the Second Tenancy (soul record, Signing, Conditioning, Hints, sync payload) and the
 * {@code /interstice plane} command. Reached only when Thaumic Horizons is loaded (see {@code Ports}); every Horizons class is
 * referenced from inside this package only. Nothing here ticks.
 */
public final class HorizonsContent {
    private HorizonsContent() {}

    public static void init(IEventBus modBus, ModContainer container) {
        // Tenancy and Conditioning read combat windows; this runs during mod construction, as the feature needs.
        CastleLibFeatures.require(Feature.COMBAT_WINDOWS);
        HorizonsRegistry.register(modBus);
        modBus.addListener(HorizonsContent::registerPayloads);
        PlayerRituals.register(new SigningRitual());
        NeoForge.EVENT_BUS.addListener((SoulRebirthEvent e) -> Tenancy.onRebirth(e.player(), e.anyInfusion()));
        NeoForge.EVENT_BUS.addListener(PlaneCommands::register);
        // The game-bus handlers the moved classes carried as @EventBusSubscriber, registered explicitly.
        NeoForge.EVENT_BUS.register(Tenancy.class);
        NeoForge.EVENT_BUS.register(Conditioning.class);
        NeoForge.EVENT_BUS.register(Hints.class);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TenancySyncPayload.TYPE, TenancySyncPayload.STREAM_CODEC, TenancySyncPayload::handle);
    }
}
