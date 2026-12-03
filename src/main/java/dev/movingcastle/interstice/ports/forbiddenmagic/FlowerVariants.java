package dev.movingcastle.interstice.ports.forbiddenmagic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.mixins.BlockEntityTypeAccessor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import velrondevs.botania.api.block_entity.SpecialFlowerBlockEntity;
import velrondevs.botania.common.block.FloatingSpecialFlowerBlock;
import velrondevs.botania.common.item.block.SpecialFlowerBlockItem;

/**
 * The floating and potted variants of Forbidden Magic's Botania flowers, moved from the Forbidden Magic port
 * ({@code integration/botania/BotaniaFlowers}, {@code BloodthornFlower}; port code MIT, flowers by Spiwn, WTFPL;
 * registration pattern after Botania Revived's add-on flowers). Loaded only when Botania is present; the Bloodthorn's
 * two variants only with Neo Vitae too (Forbidden Magic registers that flower under the same condition).
 *
 * <p>No compile dependency on Forbidden Magic: its flowers, items and block entity types are found by id, lazily. A
 * floating block is added to Forbidden Magic's block entity type {@code forbiddenmagic:<flower>} at common setup (see
 * {@link #addToBlockEntityType}), so it shares that type's block entity, renderer and wand HUD.
 */
public final class FlowerVariants {
    private static final String FM = "forbiddenmagic";
    private static final String NS = "interstice";
    private static final ResourceKey<CreativeModeTab> FM_TAB =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, ResourceLocation.fromNamespaceAndPath(FM, "forbidden"));

    /** The plain flowers that have variants; the last needs Neo Vitae as well. */
    public static final List<String> FLOWERS = List.of("euclidaisy", "whisperweed", "tainthistle", "bloodthorn");

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(NS);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NS);

    private record Variant(String flower, DeferredBlock<Block> floating, DeferredBlock<Block> potted,
            DeferredItem<Item> floatingItem) {
    }

    private static final List<Variant> VARIANTS = new ArrayList<>();

    private FlowerVariants() {
    }

    private static ResourceLocation fm(String path) {
        return ResourceLocation.fromNamespaceAndPath(FM, path);
    }

    /** Botania's own floating flower blocks use these properties. */
    private static BlockBehaviour.Properties floatingProps() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).strength(0.5F).sound(SoundType.GRAVEL)
                .lightLevel(s -> 15);
    }

    @SuppressWarnings("unchecked")
    private static Supplier<BlockEntityType<? extends SpecialFlowerBlockEntity>> beType(String flower) {
        ResourceLocation id = fm(flower);
        return () -> (BlockEntityType<? extends SpecialFlowerBlockEntity>) BuiltInRegistries.BLOCK_ENTITY_TYPE.get(id);
    }

    private static void add(String flower) {
        Supplier<BlockEntityType<? extends SpecialFlowerBlockEntity>> type = beType(flower);
        ResourceLocation plain = fm(flower);
        DeferredBlock<Block> floating = BLOCKS.register("floating_" + flower,
                () -> new FloatingSpecialFlowerBlock(floatingProps(), type));
        DeferredBlock<Block> potted = BLOCKS.register("potted_" + flower, () -> new FlowerPotBlock(
                () -> (FlowerPotBlock) Blocks.FLOWER_POT, () -> BuiltInRegistries.BLOCK.get(plain),
                BlockBehaviour.Properties.of().instabreak().noOcclusion().pushReaction(PushReaction.DESTROY)));
        DeferredItem<Item> floatingItem = ITEMS.register("floating_" + flower,
                () -> new SpecialFlowerBlockItem(floating.get(), new Item.Properties()));
        VARIANTS.add(new Variant(flower, floating, potted, floatingItem));
    }

    public static void register(IEventBus modBus, boolean neoVitae) {
        for (String flower : FLOWERS) {
            if (!flower.equals("bloodthorn") || neoVitae) {
                add(flower);
            }
        }
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(FlowerVariants::onCreativeTab);
        modBus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> {
            for (Variant v : VARIANTS) {
                ((FlowerPotBlock) Blocks.FLOWER_POT).addPlant(fm(v.flower), v.potted);
                addToBlockEntityType(v);
            }
        }));
    }

    /**
     * Adds the floating block to Forbidden Magic's block entity type {@code forbiddenmagic:<flower>}. NeoForge's
     * {@code BlockEntityTypeAddBlocksEvent.modify} refuses it (the type's only block is a {@code SpecialFlowerBlock}, a
     * {@code FloatingSpecialFlowerBlock} shares no subclass with it: IllegalArgumentException at load, 2026-12-03), so
     * the valid set is replaced the way that event does it, through NeoForge's own {@code BlockEntityTypeAccessor}.
     * The original registered both blocks in the type when it was built; the result is the same.
     */
    private static void addToBlockEntityType(Variant v) {
        BlockEntityType<?> type = BuiltInRegistries.BLOCK_ENTITY_TYPE.get(fm(v.flower));
        Set<Block> valid = new HashSet<>(type.getValidBlocks());
        valid.add(v.floating.get());
        ((BlockEntityTypeAccessor) type).neoforge$setValidBlocks(valid);
    }

    /** The floating items go after each plain flower in Forbidden Magic's tab, where they were. */
    private static void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (!event.getTabKey().equals(FM_TAB)) {
            return;
        }
        for (Variant v : VARIANTS) {
            Item plainItem = BuiltInRegistries.ITEM.get(fm(v.flower));
            ItemStack floating = new ItemStack(v.floatingItem.get());
            ItemStack plain = new ItemStack(plainItem);
            if (plainItem != net.minecraft.world.item.Items.AIR && event.getParentEntries().contains(plain)) {
                event.insertAfter(plain, floating, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            } else {
                event.accept(floating, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            }
        }
    }
}
