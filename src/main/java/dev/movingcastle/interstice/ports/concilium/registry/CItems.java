package dev.movingcastle.interstice.ports.concilium.registry;

import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.concilium.entity.FaeCage;
import dev.movingcastle.interstice.ports.concilium.fae.CutThread;
import dev.movingcastle.interstice.ports.concilium.fae.TallyKnot;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The fae group's items, moved from Thaumic Concilium's {@code TCItems} (split, 2026-12-03). They join Concilium's creative tab by key. */
public final class CItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Interstice.MODID);

    public static final DeferredItem<TallyKnot> TALLY_KNOT = ITEMS.register("tally_knot",
            () -> new TallyKnot(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<CutThread> CUT_THREAD = ITEMS.register("cut_thread",
            () -> new CutThread(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<DeferredSpawnEggItem> FAE_SPAWN_EGG = ITEMS.register("fae_spawn_egg",
            () -> new DeferredSpawnEggItem(CEntities.FAE, 0x00FFFF, 0x00008B, new Item.Properties()));
    /** C4a part 2, PROVISIONAL(c4a-qa-item): creative-only (no recipe) item that places a fae caravan, for tests and QA. */
    public static final DeferredItem<FaeCage.SpawnerItem> FAE_CARAVAN_SPAWNER = ITEMS.register("fae_caravan_spawner",
            () -> new FaeCage.SpawnerItem(new Item.Properties().stacksTo(1)));

    private CItems() {
    }
}
