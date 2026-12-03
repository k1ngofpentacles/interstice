package dev.movingcastle.interstice.ports.concilium.network;

import dev.movingcastle.interstice.ports.concilium.ConciliumContent;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * lq-247: "a fae has just cast its ward at you", to the warded player alone. The ward is the host's terra Imbue (vanilla Resistance),
 * whose swirls crossed the middle of that player's own view; with this their client leaves those swirls out of its own first-person
 * view ({@code client/FaeWardView}). Nobody else is told, and everybody else still sees the swirls. One packet per ward cast.
 */
public record FaeWardPayload() implements CustomPacketPayload {
    public static final FaeWardPayload INSTANCE = new FaeWardPayload();
    public static final Type<FaeWardPayload> TYPE = new Type<>(ConciliumContent.id("fae_ward"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FaeWardPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(FaeWardPayload payload, IPayloadContext context) {
        context.enqueueWork(dev.movingcastle.interstice.ports.concilium.client.FaeWardView::mark);
    }
}
