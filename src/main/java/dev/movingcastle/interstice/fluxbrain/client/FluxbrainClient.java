package dev.movingcastle.interstice.fluxbrain.client;

import dev.movingcastle.interstice.fluxbrain.FluxbrainRegistry;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Client wiring for the Fluxbrain organs: shape listener, block entity renderer, item renderer. */
public final class FluxbrainClient {
    private static OrganItemRenderer itemRenderer;

    private FluxbrainClient() {
    }

    public static void init(IEventBus bus) {
        bus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener(new OrganShapes()));
        ShellRenderer.register(bus);   // F8b: the formed hull's meshes
        HullTint.register(bus);   // F7a: the hull blocks' tint by the ship's band
        // F6: the far-reading particles, a client tick that walks only the hearts HeartWatch holds
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class,
                e -> StateFx.tick());
        bus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                e -> e.registerBlockEntityRenderer(FluxbrainRegistry.ORGAN_BE.get(), ctx -> new OrganRenderer()));
        bus.addListener(RegisterClientExtensionsEvent.class, e -> {
            IClientItemExtensions ext = new IClientItemExtensions() {
                @Override
                public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                    if (itemRenderer == null) itemRenderer = new OrganItemRenderer();
                    return itemRenderer;
                }
            };
            for (var o : FluxbrainRegistry.ORGANS) if (o.drawn()) e.registerItem(ext, o.item().get());
        });
    }
}
