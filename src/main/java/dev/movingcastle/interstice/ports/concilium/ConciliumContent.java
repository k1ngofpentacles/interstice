package dev.movingcastle.interstice.ports.concilium;

import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.concilium.client.ConciliumClient;
import dev.movingcastle.interstice.ports.concilium.entity.FaeCage;
import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import dev.movingcastle.interstice.ports.concilium.fae.FaeBondEvents;
import dev.movingcastle.interstice.ports.concilium.item.DaggerEvents;
import dev.movingcastle.interstice.ports.concilium.item.DaggerMechanics;
import dev.movingcastle.interstice.ports.concilium.network.DaggerStabPayload;
import dev.movingcastle.interstice.ports.concilium.network.FaeWardPayload;
import dev.movingcastle.interstice.ports.concilium.network.KnotCuePayload;
import dev.movingcastle.interstice.ports.concilium.registry.CAttachments;
import dev.movingcastle.interstice.ports.concilium.registry.CDataComponents;
import dev.movingcastle.interstice.ports.concilium.registry.CEffects;
import dev.movingcastle.interstice.ports.concilium.registry.CEntities;
import dev.movingcastle.interstice.ports.concilium.registry.CItems;
import dev.movingcastle.interstice.ports.concilium.registry.CSounds;
import dev.movingcastle.interstice.ports.concilium.world.FaeCaravans;
import dev.movingcastle.interstice.ports.concilium.world.PortalWave;
import dev.movingcastle.thaumicconcilium.api.DaggerHooks;
import dev.movingcastle.thaumicconcilium.api.PortalHooks;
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
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Content moved from Thaumic Concilium (split, lq-113, 2026-12-03): the fae group (Small Folk, the caravan and its cage, the Tally Knot
 * and Cut Thread, the bond and companion) and the Crimson Dagger's mechanics (raise, gaze, stab, self-cut, Bleed, Stunned). {@code Ports}
 * calls this only when Thaumic Concilium is loaded. Concilium's two seams are set here: {@code PortalHooks} (the caravan rides a portal
 * wave) and {@code DaggerHooks}. Data, lang and art are built-in packs under {@code packs/}, enabled only here (generator
 * {@code tools/gen_concilium.py}). The Crimson Bulwark stays in Concilium; the caravan places it through its public holder.
 */
public final class ConciliumContent {
    private static final ResourceKey<CreativeModeTab> CONCILIUM_TAB =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath("thaumicconcilium", "main"));

    private ConciliumContent() {}

    /** An id in Interstice's namespace (what {@code ThaumicConcilium.id} was for the moved content). */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Interstice.MODID, path);
    }

    public static void init(IEventBus modBus, ModContainer container) {
        CEntities.ENTITY_TYPES.register(modBus);
        CItems.ITEMS.register(modBus);
        CAttachments.ATTACHMENTS.register(modBus);
        CDataComponents.COMPONENTS.register(modBus);
        CSounds.SOUNDS.register(modBus);
        CEffects.EFFECTS.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, ConciliumConfig.SPEC, "interstice-concilium-common.toml");
        modBus.addListener(ConciliumContent::onAttributes);
        modBus.addListener(ConciliumContent::onTabContents);
        modBus.addListener(ConciliumContent::onAddPackFinders);
        modBus.addListener(ConciliumContent::registerPayloads);
        // The seams: the caravan rides a portal wave, the dagger's mechanics reach the item.
        PortalHooks.setWaveListener(PortalWave::onWave);
        DaggerHooks.setMechanics(new DaggerMechanics());
        // The game-bus handlers the moved classes carried as @EventBusSubscriber, registered explicitly.
        FaeBondEvents.register();
        NeoForge.EVENT_BUS.register(FaeCaravans.class);
        NeoForge.EVENT_BUS.register(FaeCage.GuardDeaths.class);
        NeoForge.EVENT_BUS.register(DaggerEvents.class);
        NeoForge.EVENT_BUS.addListener(ConciliumCommands::register);
        if (FMLEnvironment.dist.isClient()) {
            ConciliumClient.init(modBus);
        }
    }

    private static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(CEntities.FAE.get(), Fae.createAttributes().build());
    }

    /** The moved items sit in Concilium's creative tab, as they did before the split (looked up by key, no Concilium class). */
    private static void onTabContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(CONCILIUM_TAB)) {
            CItems.ITEMS.getEntries().forEach(item -> event.accept(item.get()));
        }
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(DaggerStabPayload.TYPE, DaggerStabPayload.STREAM_CODEC, DaggerStabPayload::handle);
        registrar.playToClient(KnotCuePayload.TYPE, KnotCuePayload.STREAM_CODEC, KnotCuePayload::handle);
        registrar.playToClient(FaeWardPayload.TYPE, FaeWardPayload.STREAM_CODEC, FaeWardPayload::handle);
    }

    /** Data and asset packs, always on once registered here (so only with Concilium). */
    private static void onAddPackFinders(AddPackFindersEvent event) {
        if (event.getPackType() == PackType.SERVER_DATA) {
            event.addPackFinders(ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "packs/concilium"), PackType.SERVER_DATA,
                    Component.literal("Interstice: Concilium fae and dagger"), PackSource.FEATURE, true, Pack.Position.TOP);
        } else if (event.getPackType() == PackType.CLIENT_RESOURCES) {
            event.addPackFinders(ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "packs/concilium_assets"), PackType.CLIENT_RESOURCES,
                    Component.literal("Interstice: Concilium fae and dagger (assets)"), PackSource.FEATURE, true, Pack.Position.TOP);
        }
    }
}
