package dev.movingcastle.interstice.ports.concilium.network;

import dev.movingcastle.interstice.ports.concilium.ConciliumContent;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** C4c: what a Tally Knot use showed, for the caller and the players tracking them. Part 4 draws it ({@code client/KnotCues}). */
public record KnotCuePayload(int entityId, boolean offhand, byte cue, float dirX, float dirZ) implements CustomPacketPayload {
    public static final Type<KnotCuePayload> TYPE = new Type<>(ConciliumContent.id("knot_cue"));

    public static final StreamCodec<RegistryFriendlyByteBuf, KnotCuePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, KnotCuePayload::entityId,
            ByteBufCodecs.BOOL, KnotCuePayload::offhand,
            ByteBufCodecs.BYTE, KnotCuePayload::cue,
            ByteBufCodecs.FLOAT, KnotCuePayload::dirX,
            ByteBufCodecs.FLOAT, KnotCuePayload::dirZ,
            KnotCuePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(KnotCuePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> dev.movingcastle.interstice.ports.concilium.client.KnotCues.put(payload));
    }
}
