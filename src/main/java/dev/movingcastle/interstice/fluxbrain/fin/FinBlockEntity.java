package dev.movingcastle.interstice.fluxbrain.fin;

import dev.movingcastle.interstice.fluxbrain.OrganBlockEntity;
import dev.movingcastle.interstice.fluxbrain.body.ShipLocator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * A fin's block entity. It never ticks. On a ship it joins {@link FinIndex} (keyed by the ship) when it loads and leaves
 * when it is removed or unloaded; a change of its {@code grown} state tells the index. The pose the heart chose for it is
 * sent in the update tag (not saved); a stump draws {@code stump} whatever the pose.
 */
public class FinBlockEntity extends OrganBlockEntity {
    @Nullable
    private UUID shipKey;
    @Nullable
    private String syncedPose;

    public FinBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    public boolean grown() {
        return getBlockState().getValue(FinBlock.GROWN);
    }

    @Nullable
    public UUID shipKey() {
        return shipKey;
    }

    @Override
    public String pose() {
        if (!grown()) {
            return "stump";
        }
        return syncedPose != null ? syncedPose : super.pose();
    }

    /** The pose the heart chose (server: stored and sent when it changes). */
    public void setSyncedPose(@Nullable String pose) {
        if (java.util.Objects.equals(pose, syncedPose)) {
            return;
        }
        syncedPose = pose;
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Nullable
    public String syncedPose() {
        return syncedPose;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel) {
            UUID key = ShipLocator.shipId(level, worldPosition);
            if (key != null) {
                shipKey = key;
                FinIndex.join(this, key);
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        leave();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        leave();
        super.setRemoved();
    }

    private void leave() {
        if (shipKey != null) {
            UUID key = shipKey;
            shipKey = null;
            FinIndex.leave(this, key);
        }
    }

    /** A change of state (grown or stump) is told to the index; event-driven, no scan. */
    @Override
    public void setBlockState(BlockState state) {
        boolean was = getBlockState().hasProperty(FinBlock.GROWN) && getBlockState().getValue(FinBlock.GROWN);
        super.setBlockState(state);
        if (shipKey != null && was != grown()) {
            FinIndex.changed(this, shipKey);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag t = saveWithoutMetadata(reg);
        if (syncedPose != null) {
            t.putString("pose", syncedPose);
        }
        return t;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        syncedPose = tag.contains("pose") ? tag.getString("pose") : null;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
