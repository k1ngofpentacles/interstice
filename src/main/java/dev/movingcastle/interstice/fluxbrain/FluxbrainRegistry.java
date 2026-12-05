package dev.movingcastle.interstice.fluxbrain;

import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.fluxbrain.fin.FinBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registries for the Fluxbrain organ blocks (F1b). Core Interstice content, not a port. */
public final class FluxbrainRegistry {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Interstice.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Interstice.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Interstice.MODID);
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Interstice.MODID);

    /** One organ: the block id, the shape file it draws (null: a plain cube), its default pose. */
    public record Organ(String id, String shape, String pose, DeferredBlock<Block> block, DeferredItem<BlockItem> item) {
        public boolean drawn() {
            return shape != null;
        }
    }

    public static final List<Organ> ORGANS = new ArrayList<>();

    static {
        // flesh-like: SLIME_BLOCK sound, hardness 1.5
        organ("crimson_heart", "crimson_heart", "rest");
        organ("flux_gland", "flux_gland", "idle");
        organ("fin", "fin", "moored");   // off a ship a fin rests folded (PROVISIONAL(fin-pose))
        organ("eye_ring", "eye_ring", "open");
        organ("gut_vat", "gut_vat", "empty");
        organ("sinew_duct", "conduits", "rooted");
        organ("pilot_seat", "pilot_seat", "default");
        organ("quickflesh", null, null);
        organ("paste_pot", "paste_pot", "default");
        organ("bladder_membrane", null, null);
    }

    /** F7a: the hull blocks, plain full cubes (models and tint spec by {@code gen_fluxbrain.py}). */
    public record Hull(String id, DeferredBlock<Block> block, DeferredItem<BlockItem> item) {
    }

    public static final List<Hull> HULL = new ArrayList<>();

    static {
        for (String id : List.of("grey_matter", "grey_matter_stained", "white_matter", "deck_plate", "eye_lens", "taint_pustule")) {
            // flesh-like like the organs; the pustule glows through its model only: no lightLevel, so no light is cast
            // F8b: the four shell blocks carry the `formed` state (HullBlock); white matter and the deck plate stay plain
            boolean shell = id.equals("grey_matter") || id.equals("grey_matter_stained") || id.equals("eye_lens")
                    || id.equals("taint_pustule");
            DeferredBlock<Block> block = BLOCKS.register(id, () -> shell ? new HullBlock(props(false)) : new Block(props(false)));
            HULL.add(new Hull(id, block, ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties()))));
        }
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OrganBlockEntity>> ORGAN_BE =
            BLOCK_ENTITIES.register("organ", () -> BlockEntityType.Builder.of(OrganBlockEntity::create,
                    ORGANS.stream().filter(Organ::drawn).map(o -> o.block().get()).toArray(Block[]::new)).build(null));

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("fluxbrain",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.interstice.fluxbrain"))
                    .icon(() -> new ItemStack(ORGANS.get(0).item().get()))
                    .displayItems((params, out) -> {
                        ORGANS.forEach(o -> out.accept(o.item().get()));
                        HULL.forEach(h -> out.accept(h.item().get()));
                    })
                    .build());

    private FluxbrainRegistry() {
    }

    private static BlockBehaviour.Properties props(boolean drawn) {
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(1.5F)
                .sound(SoundType.SLIME_BLOCK);
        return drawn ? p.noOcclusion() : p;
    }

    private static void organ(String id, String shape, String pose) {
        DeferredBlock<Block> block = shape == null
                ? BLOCKS.register(id, () -> new Block(props(false)))
                : id.equals("fin") ? BLOCKS.register(id, () -> FinBlock.create(props(true), shape, pose))
                : id.equals("flux_gland") ? BLOCKS.register(id, () -> new dev.movingcastle.interstice.fluxbrain.gland.GlandBlock(props(true), shape, pose))
                : BLOCKS.register(id, () -> new OrganBlock(props(true), shape, pose));
        DeferredItem<BlockItem> item = ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties()));
        ORGANS.add(new Organ(id, shape, pose, block, item));
    }

    /** The item of an organ block by its id. */
    public static Item item(String id) {
        for (Organ o : ORGANS) {
            if (o.id().equals(id)) {
                return o.item().get();
            }
        }
        throw new IllegalArgumentException("no organ " + id);
    }

    public static void init(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        TABS.register(modBus);
        // F4: the gland's goo intake for pipes, on every side, fill only
        modBus.addListener(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent.class, e -> e.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, ORGAN_BE.get(),
                (be, side) -> be instanceof dev.movingcastle.interstice.fluxbrain.gland.GlandBlockEntity g ? g.intake() : null));
        FluxbrainEvents.init();
        // F7e: Flux Gas, a lifting gas of ours, only when Aeronautics is loaded
        if (net.neoforged.fml.ModList.get().isLoaded("aeronautics")) {
            dev.movingcastle.interstice.fluxbrain.gland.aero.FluxGases.init(modBus);
        }
    }
}
