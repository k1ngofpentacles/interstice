// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.horizons.network;

import dev.movingcastle.interstice.ports.horizons.HorizonsRegistry;
import dev.movingcastle.interstice.ports.horizons.tenancy.TenancyData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server to client: the player's own Second Tenancy record, on change, login, respawn and dimension change. */
public record TenancySyncPayload(TenancyData data) implements CustomPacketPayload {
    public static final Type<TenancySyncPayload> TYPE = new Type<>(HorizonsRegistry.id("tenancy_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TenancySyncPayload> STREAM_CODEC =
            TenancyData.SYNC_CODEC.map(TenancySyncPayload::new, TenancySyncPayload::data);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(TenancySyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> context.player().setData(HorizonsRegistry.TENANCY, payload.data()));
    }
}
