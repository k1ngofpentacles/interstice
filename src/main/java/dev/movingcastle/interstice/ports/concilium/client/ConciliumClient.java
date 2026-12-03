package dev.movingcastle.interstice.ports.concilium.client;

import dev.movingcastle.interstice.ports.concilium.client.mob.FaeModel;
import dev.movingcastle.interstice.ports.concilium.client.mob.FaeRenderer;
import dev.movingcastle.interstice.ports.concilium.client.mob.GibbetCartModel;
import dev.movingcastle.interstice.ports.concilium.client.mob.RavagerGear;
import dev.movingcastle.interstice.ports.concilium.registry.CEntities;
import net.minecraft.client.renderer.entity.RavagerRenderer;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client wiring of the fae group, moved from Thaumic Concilium's {@code TCClient} (split, 2026-12-03). Called only on the client
 * from {@code ConciliumContent.init}; the one line {@code IntersticeClient} would need is none (this is reached from there).
 */
public final class ConciliumClient {
    private ConciliumClient() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(ConciliumClient::renderers);
        modBus.addListener(ConciliumClient::layerDefinitions);
        modBus.addListener(ConciliumClient::addLayers);
        modBus.addListener(KnotClient::setup);
        NeoForge.EVENT_BUS.register(DaggerInput.class);
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CEntities.FAE.get(), FaeRenderer::new);
        event.registerEntityRenderer(CEntities.FAE_CAGE.get(), FaeCageRenderer::new);
    }

    private static void layerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(CModelLayers.FAE, FaeModel::createLayer);
        event.registerLayerDefinition(CModelLayers.GIBBET_CART, GibbetCartModel::createLayer);
        event.registerLayerDefinition(CModelLayers.RAVAGER_GEAR, RavagerGear::createLayer);
    }

    /** C4b look 4: the cult's gear on a caravan's ravager (drawn only for the ids the caravan cages sync). */
    private static void addLayers(EntityRenderersEvent.AddLayers event) {
        if (event.getRenderer(EntityType.RAVAGER) instanceof RavagerRenderer rr) {
            rr.addLayer(new CaravanRavagerGearLayer(rr, event.getEntityModels()));
        }
    }
}
