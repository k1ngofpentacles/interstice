package dev.movingcastle.interstice.ports.concilium.registry;

import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.concilium.fae.FaeBond;
import java.util.function.Supplier;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** The fae bond attachment, moved from Thaumic Concilium's {@code TCAttachments} (split, 2026-12-03). */
public final class CAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Interstice.MODID);

    /** The fae companion and Tally Knot record; serialized, copied on death. */
    public static final Supplier<AttachmentType<FaeBond>> FAE_BOND = ATTACHMENTS.register("fae_bond",
            () -> AttachmentType.builder(() -> FaeBond.NONE).serialize(FaeBond.CODEC).copyOnDeath().build());

    private CAttachments() {
    }
}
