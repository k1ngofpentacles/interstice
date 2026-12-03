// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy.registry;

import com.leclowndu93150.thaumaturge.content.golem.ItemSealPlacer;
import dev.movingcastle.interstice.Interstice;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Moved from Gadomancy's {@code GItems} (G3-E1, split 0.18.0): the essentia golem seals' placers (the seals are in {@link GSeals}). */
public final class GItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Interstice.MODID);

    public static final DeferredItem<ItemSealPlacer> SEAL_ESSENTIA_DRAW = ITEMS.register("seal_essentia_draw",
            () -> new ItemSealPlacer(ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "essentia_draw"), new Item.Properties()));
    public static final DeferredItem<ItemSealPlacer> SEAL_ESSENTIA_FILL = ITEMS.register("seal_essentia_fill",
            () -> new ItemSealPlacer(ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "essentia_fill"), new Item.Properties()));

    private GItems() {
    }
}
