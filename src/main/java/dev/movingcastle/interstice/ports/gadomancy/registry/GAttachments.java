// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy.registry;

import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.gadomancy.golem.CarriedEssentia;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Moved from Gadomancy's {@code GAttachments} (split 0.18.0): the carried-essentia attachment, now {@code interstice:carried_essentia}. */
public final class GAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Interstice.MODID);

    /** The essentia a host golem carries: saved with the golem, synced to its trackers by NeoForge (no payload of ours). */
    public static final Supplier<AttachmentType<CarriedEssentia>> CARRIED_ESSENTIA = ATTACHMENTS.register("carried_essentia",
            () -> AttachmentType.builder(() -> CarriedEssentia.PLACEHOLDER)
                    .serialize(CarriedEssentia.CODEC)
                    .sync(CarriedEssentia.STREAM_CODEC)
                    .build());

    private GAttachments() {
    }
}
