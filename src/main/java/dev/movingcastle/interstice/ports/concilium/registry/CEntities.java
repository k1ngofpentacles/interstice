package dev.movingcastle.interstice.ports.concilium.registry;

import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.concilium.entity.FaeCage;
import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The fae group's entity types, moved from Thaumic Concilium's {@code TCEntities} (split, 2026-12-03). */
public final class CEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, Interstice.MODID);

    /** C4a part 1: the fae, "Small Folk" (no natural spawn). */
    public static final DeferredHolder<EntityType<?>, EntityType<Fae>> FAE = ENTITY_TYPES.register("fae",
            () -> EntityType.Builder.<Fae>of(Fae::new, MobCategory.CREATURE)
                    .sized(0.5F, 0.9F).clientTrackingRange(8).build("fae"));

    /** C4a part 2: the fae cage cart (a non-living entity; one caged fae as its passenger). */
    public static final DeferredHolder<EntityType<?>, EntityType<FaeCage>> FAE_CAGE = ENTITY_TYPES.register("fae_cage",
            () -> EntityType.Builder.<FaeCage>of(FaeCage::new, MobCategory.MISC)
                    .sized(1.0F, 2.8F).passengerAttachments(1.625F).clientTrackingRange(8).updateInterval(3).build("fae_cage"));

    private CEntities() {
    }
}
