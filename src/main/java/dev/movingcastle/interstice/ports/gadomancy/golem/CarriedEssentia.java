// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy.golem;

import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.gadomancy.registry.GAttachments;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import javax.annotation.Nullable;

/**
 * The essentia a host golem carries (original {@code EntityGolemBase.essentia} and {@code essentiaAmount}): one aspect and an
 * amount, held as a data attachment on the golem entity. It saves with the golem and is synced to the clients tracking it by
 * NeoForge's own attachment sync (no payload of ours), and it is gone when the golem dies or is picked up, as in the original.
 * Nothing of it is an item, so no host seal ever sees it. An empty carry is never stored: the attachment is removed instead.
 */
public record CarriedEssentia(ResourceKey<IAspect> aspect, int amount) {
    public static final Codec<CarriedEssentia> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceKey.codec(IAspect.REGISTRY_KEY).fieldOf("aspect").forGetter(CarriedEssentia::aspect),
            Codec.intRange(1, Integer.MAX_VALUE).fieldOf("amount").forGetter(CarriedEssentia::amount)).apply(i, CarriedEssentia::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, CarriedEssentia> STREAM_CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(IAspect.REGISTRY_KEY), CarriedEssentia::aspect,
            ByteBufCodecs.VAR_INT, CarriedEssentia::amount,
            CarriedEssentia::new);

    /** The attachment's default supplier value; never stored ({@link #get} and {@link #set} only use the existing data). */
    public static final CarriedEssentia PLACEHOLDER = new CarriedEssentia(ResourceKey.create(IAspect.REGISTRY_KEY, ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "none")), 0);

    /** What the entity carries, or null when nothing. */
    @Nullable
    public static CarriedEssentia get(Entity golem) {
        CarriedEssentia held = golem.getExistingDataOrNull(GAttachments.CARRIED_ESSENTIA);
        return held == null || held.amount <= 0 ? null : held;
    }

    /** Sets what the entity carries; null or an amount of 0 or less removes it. Each call syncs to the tracking clients. */
    public static void set(Entity golem, @Nullable ResourceKey<IAspect> aspect, int amount) {
        if (aspect == null || amount <= 0) {
            if (golem.hasData(GAttachments.CARRIED_ESSENTIA)) {
                golem.removeData(GAttachments.CARRIED_ESSENTIA);
            }
        } else {
            golem.setData(GAttachments.CARRIED_ESSENTIA, new CarriedEssentia(aspect, amount));
        }
    }
}
