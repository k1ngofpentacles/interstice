// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy;

import dev.movingcastle.gadomancy.familiar.FamiliarController;
import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.gadomancy.registry.GAttachments;
import dev.movingcastle.interstice.ports.gadomancy.registry.GItems;
import dev.movingcastle.interstice.ports.gadomancy.registry.GSeals;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;

/**
 * Content moved from Gadomancy (split 0.18.0, lq-111): the essentia golem seals with the golem carry, and the Ethereal Familiar's aura
 * upkeep. {@code Ports} calls this only when Gadomancy is loaded. The data (two infusion recipes, the Alchemy Seals research entry,
 * aspects) and the lang are built-in packs under {@code packs/}, enabled only here (generator {@code tools/gen_gadomancy.py}).
 */
public final class GadomancyContent {
    private static final ResourceKey<CreativeModeTab> GADOMANCY_TAB =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath("gadomancy", "main"));

    /** True once {@link #init} has set the familiar upkeep hook (the hook has no getter; read by the pack tests). */
    public static volatile boolean upkeepSetAtInit;

    private GadomancyContent() {}

    /** Sets the familiar's aura upkeep hook (also used by the tests, whose other cases clear it). */
    public static void installUpkeep() {
        FamiliarController.setUpkeep(new FamiliarUpkeep());
    }

    public static void init(IEventBus modBus, ModContainer container) {
        GadomancyState.loaded = true;
        GAttachments.ATTACHMENTS.register(modBus);
        GItems.ITEMS.register(modBus);
        GSeals.SEALS.register(modBus);
        modBus.addListener(GadomancyContent::onTabContents);
        modBus.addListener(GadomancyContent::onAddPackFinders);
        // The familiar's aura upkeep (it was Gadomancy's own before the split): the hook is read on every familiar tick.
        installUpkeep();
        upkeepSetAtInit = true;
        if (FMLEnvironment.dist.isClient()) {
            dev.movingcastle.interstice.ports.gadomancy.client.GadomancyClient.init();
        }
    }

    /** The seal items sit in Gadomancy's creative tab, as they did before the split (looked up by key, no Gadomancy class). */
    private static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(GADOMANCY_TAB)) {
            event.accept(GItems.SEAL_ESSENTIA_DRAW.get());
            event.accept(GItems.SEAL_ESSENTIA_FILL.get());
        }
    }

    /** Data and lang packs, always on (like Castle Lib's add-on aspect packs); only registered here, so only with Gadomancy. */
    private static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() == PackType.SERVER_DATA) {
            event.addPackFinders(ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "packs/gadomancy"), PackType.SERVER_DATA,
                    Component.literal("Interstice: Gadomancy seals"), PackSource.FEATURE, true, Pack.Position.TOP);
        } else if (event.getPackType() == PackType.CLIENT_RESOURCES) {
            event.addPackFinders(ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "packs/gadomancy_assets"), PackType.CLIENT_RESOURCES,
                    Component.literal("Interstice: Gadomancy seals (assets)"), PackSource.FEATURE, true, Pack.Position.TOP);
        }
    }
}
