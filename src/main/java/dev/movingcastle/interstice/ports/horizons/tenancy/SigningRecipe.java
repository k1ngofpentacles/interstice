// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.horizons.tenancy;

import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.movingcastle.interstice.ports.horizons.HorizonsRegistry;
import dev.movingcastle.thaumichorizons.vat.CreatureInfusionRecipe;
import dev.movingcastle.thaumichorizons.vat.RitualRecipe;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * The Signing (H9-1b): a vat ritual that seals a Tenancy rank on the player who starts it. JSON:
 * {@code {"type": "interstice:signing", "rank": 2|3, "components": [ingredient], "aspects": [{"aspect", "amount"}],
 * "research": id, "hints": [id], "conditioning": {"mode": "any|all|sum", "min": float}}}. Read only by the vat. Never any instability.
 */
public record SigningRecipe(int rank, List<Ingredient> components, List<CreatureInfusionRecipe.AspectAmount> aspects, ResourceLocation research,
                            List<ResourceLocation> hints, Conditioning conditioning) implements Recipe<RecipeInput>, RitualRecipe {

    public enum Mode implements StringRepresentable {
        ANY("any"), ALL("all"), SUM("sum");

        public static final Codec<Mode> CODEC = StringRepresentable.fromEnum(Mode::values);
        private final String id;

        Mode(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    /** {@code any}: some branch at least min; {@code all}: every branch; {@code sum}: the four added up (user, H3: any). */
    public record Conditioning(Mode mode, float min) {
        public static final Codec<Conditioning> CODEC = RecordCodecBuilder.create(i -> i.group(
                Mode.CODEC.fieldOf("mode").forGetter(Conditioning::mode),
                Codec.FLOAT.fieldOf("min").forGetter(Conditioning::min)).apply(i, Conditioning::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Conditioning> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(i -> Mode.values()[i], Mode::ordinal), Conditioning::mode,
                ByteBufCodecs.FLOAT, Conditioning::min,
                Conditioning::new);

        /** The record's conditioning list (missing branches count as 0). */
        public boolean test(List<Float> values) {
            float sum = 0f;
            float max = 0f;
            boolean all = true;
            for (int b = 0; b < TenancyData.BRANCHES; b++) {
                float v = b < values.size() ? values.get(b) : 0f;
                sum += v;
                max = Math.max(max, v);
                all &= v >= min;
            }
            return switch (mode) {
                case ANY -> max >= min;
                case ALL -> all;
                case SUM -> sum >= min;
            };
        }
    }

    public static final MapCodec<SigningRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(2, 3).fieldOf("rank").forGetter(SigningRecipe::rank),
            Ingredient.CODEC_NONEMPTY.listOf().fieldOf("components").forGetter(SigningRecipe::components),
            CreatureInfusionRecipe.AspectAmount.CODEC.listOf().fieldOf("aspects").forGetter(SigningRecipe::aspects),
            ResourceLocation.CODEC.fieldOf("research").forGetter(SigningRecipe::research),
            ResourceLocation.CODEC.listOf().fieldOf("hints").forGetter(SigningRecipe::hints),
            Conditioning.CODEC.fieldOf("conditioning").forGetter(SigningRecipe::conditioning)).apply(i, SigningRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, SigningRecipe> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SigningRecipe::rank,
            Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()), SigningRecipe::components,
            CreatureInfusionRecipe.AspectAmount.STREAM_CODEC.apply(ByteBufCodecs.list()), SigningRecipe::aspects,
            ResourceLocation.STREAM_CODEC, SigningRecipe::research,
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list()), SigningRecipe::hints,
            Conditioning.STREAM_CODEC, SigningRecipe::conditioning,
            SigningRecipe::new);

    @Override
    public Map<ResourceKey<IAspect>, Integer> aspectMap() {
        Map<ResourceKey<IAspect>, Integer> m = new LinkedHashMap<>();
        for (CreatureInfusionRecipe.AspectAmount a : aspects) {
            m.merge(ResourceKey.create(IAspect.REGISTRY_KEY, a.aspect()), a.amount(), Integer::sum);
        }
        return m;
    }

    /** A Signing never adds instability. */
    @Override
    public int instability() {
        return 0;
    }

    @Override
    public boolean matchesItems(List<ItemStack> items) {
        return RitualRecipe.multiset(components, items);
    }

    @Override
    public boolean matches(RecipeInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return HorizonsRegistry.SIGNING.get();
    }

    @Override
    public RecipeType<?> getType() {
        return HorizonsRegistry.SIGNING_TYPE.get();
    }

    public static final class Serializer implements RecipeSerializer<SigningRecipe> {
        @Override
        public MapCodec<SigningRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, SigningRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
