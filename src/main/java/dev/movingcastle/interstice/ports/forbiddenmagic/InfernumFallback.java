package dev.movingcastle.interstice.ports.forbiddenmagic;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * Built-in datapack that stands in for content another mod normally provides. Moved from Forbidden Magic's
 * {@code TtFallbackPacks} (MIT, port code).
 *
 * <p>Forbidden Magic's infernus is Thaumic Additions CE's {@code thaumadditions:infernum}. When that mod is absent we
 * define the aspect ourselves. The definition can't sit at {@code data/thaumadditions/...} in our own jar, even behind
 * a "mod not loaded" condition: datapacks override by path, so our copy would shadow TA CE's and, with the condition
 * failing, leave the aspect undefined. It lives in a separate pack that is only offered when TA CE is missing.
 */
public final class InfernumFallback {
    /** Path inside this jar; tools/gen_forbiddenmagic.py writes it. */
    private static final String INFERNUM_PACK = "packs/forbiddenmagic/infernum_fallback";

    private InfernumFallback() {
    }

    public static void register(IEventBus modBus) {
        if (!ModList.get().isLoaded("thaumadditions")) {
            modBus.addListener(InfernumFallback::onAddPackFinders);
        }
    }

    private static void onAddPackFinders(AddPackFindersEvent event) {
        event.addPackFinders(ResourceLocation.fromNamespaceAndPath("interstice", INFERNUM_PACK), PackType.SERVER_DATA,
                Component.literal("Interstice: infernum for Forbidden Magic"), PackSource.BUILT_IN, true,
                Pack.Position.TOP);
    }
}
