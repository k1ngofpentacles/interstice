// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.horizons;

import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.horizons.tenancy.SigningRecipe;
import dev.movingcastle.interstice.ports.horizons.tenancy.TenancyData;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Interstice's own registrations for the content moved from Thaumic Horizons (the Second Tenancy): the soul record
 * attachment and the Signing recipe serializer and type. Reached only through {@link HorizonsContent#init}.
 */
public final class HorizonsRegistry {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Interstice.MODID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Interstice.MODID);
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, Interstice.MODID);

    /** The Second Tenancy's soul record (H9-1): kept across death. */
    public static final Supplier<AttachmentType<TenancyData>> TENANCY = ATTACHMENTS.register("tenancy",
            () -> AttachmentType.builder(() -> TenancyData.EMPTY).serialize(TenancyData.CODEC, d -> !d.isEmpty()).copyOnDeath().build());

    public static final DeferredHolder<RecipeSerializer<?>, SigningRecipe.Serializer> SIGNING =
            SERIALIZERS.register("signing", SigningRecipe.Serializer::new);
    public static final DeferredHolder<RecipeType<?>, RecipeType<SigningRecipe>> SIGNING_TYPE =
            TYPES.register("signing", () -> RecipeType.simple(id("signing")));

    private HorizonsRegistry() {
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Interstice.MODID, path);
    }

    static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        SERIALIZERS.register(modBus);
        TYPES.register(modBus);
    }
}
