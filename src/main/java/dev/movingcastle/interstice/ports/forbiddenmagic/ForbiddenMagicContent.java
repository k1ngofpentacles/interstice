package dev.movingcastle.interstice.ports.forbiddenmagic;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;

/** Content moved from forbiddenmagic registers here. */
public final class ForbiddenMagicContent {
    private ForbiddenMagicContent() {}

    public static void init(IEventBus modBus, ModContainer container) {
        InfernumFallback.register(modBus);
        ModList mods = ModList.get();
        // FlowerVariants touches Botania classes: it is reached only after this check.
        if (mods.isLoaded("botania")) {
            FlowerVariants.register(modBus, mods.isLoaded("neovitae"));
        }
    }
}
