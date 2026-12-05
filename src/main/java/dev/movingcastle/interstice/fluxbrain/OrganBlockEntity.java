package dev.movingcastle.interstice.fluxbrain;

import dev.movingcastle.interstice.fluxbrain.body.ShipBands;
import dev.movingcastle.interstice.fluxbrain.body.ShipLocator;
import dev.movingcastle.interstice.fluxbrain.body.sable.HeartShips;
import dev.movingcastle.interstice.fluxbrain.fin.FinBlockEntity;
import dev.movingcastle.interstice.fluxbrain.fin.FinIndex;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.ModList;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Holds nothing saved and never ticks; the renderer reads the shape and pose from it. */
public class OrganBlockEntity extends BlockEntity {
    /** Client-side pose a later part may set; null draws the block's default pose. Not saved, not synced. */
    @Nullable
    public String clientPose;

    public OrganBlockEntity(BlockPos pos, BlockState state) {
        super(FluxbrainRegistry.ORGAN_BE.get(), pos, state);
    }

    /**
     * The Crimson Heart gets a {@link HeartBlockEntity} (F2, the ship's band), a {@code HeartShipActor} when Sable is loaded
     * (F3; the Sable class is reached only through {@code HeartShips}); a fin a {@link FinBlockEntity}; every other organ
     * this class.
     */
    public static OrganBlockEntity create(BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof OrganBlock b) {
            if (b.shape().equals("crimson_heart")) {
                return ModList.get().isLoaded("sable") ? HeartShips.make(pos, state) : new HeartBlockEntity(pos, state);
            }
            if (b.shape().equals("flux_gland")) {
                // F4: the Aeronautics lift source only when Aeronautics is loaded (GlandLifts is its one door)
                return dev.movingcastle.interstice.fluxbrain.gland.GlandBlock.createEntity(pos, state);
            }
            if (b.shape().equals("eye_ring")) {
                return new dev.movingcastle.interstice.fluxbrain.ring.EyeRingBlockEntity(pos, state);
            }
            if (b.shape().equals("fin")) {
                return new FinBlockEntity(pos, state);
            }
        }
        return new OrganBlockEntity(pos, state);
    }

    // ---- F6: the band the organ is tinted by (a heart and an eye ring read their own; the rest are told by the heart) ----
    private String tintBand = ShipBands.DEFAULT;
    private long tintStamp;
    private int tintPeriod = 24;
    @Nullable
    private UUID tintShip;

    /** The band this organ is drawn in: a ship's heart tells the organs on it; off a ship, and with no heart, {@code fed}. */
    public String tintBand() {
        return tintBand;
    }

    /** Game time the band began (beats count from it). */
    public long tintStamp() {
        return tintStamp;
    }

    /** Heartbeat period in ticks (for the flicker step; 24 until a heart tells it). */
    public int tintPeriod() {
        return tintPeriod;
    }

    /** Server: sets the band this organ is drawn in; a block update goes out only when it changes. */
    public void setTint(String band, long stamp, int period) {
        if (band.equals(tintBand) && stamp == tintStamp && period == tintPeriod) {
            return;
        }
        tintBand = band;
        tintStamp = stamp;
        tintPeriod = period;
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel && !(this instanceof HeartBlockEntity)) {
            UUID key = ShipLocator.shipId(level, worldPosition);
            if (key == null) {
                setTint(ShipBands.DEFAULT, 0L, 24);
            } else if (tintShip == null) {
                tintShip = key;
                FinIndex.joinOrgan(this, key);
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        leaveTint();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        leaveTint();
        super.setRemoved();
    }

    private void leaveTint() {
        if (tintShip != null) {
            UUID key = tintShip;
            tintShip = null;
            FinIndex.leaveOrgan(this, key);
        }
    }

    // ---- F8d: who placed this organ (kept for the Gut Vat only: "your vat", USER decisions.md:892) ----
    @Nullable
    private UUID placedBy;

    /** The player who placed this Gut Vat; null for any other organ and for a vat placed without a player. */
    @Nullable
    public UUID placedBy() {
        return placedBy;
    }

    public void setPlacedBy(@Nullable UUID owner) {
        placedBy = owner;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (placedBy != null) {
            tag.putUUID("placed_by", placedBy);
        }
        tag.putString("tint", tintBand);
        tag.putLong("tint_stamp", tintStamp);
        tag.putInt("tint_period", tintPeriod);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        placedBy = tag.hasUUID("placed_by") ? tag.getUUID("placed_by") : null;
        if (tag.contains("tint")) {
            tintBand = tag.getString("tint");
            tintStamp = tag.getLong("tint_stamp");
            tintPeriod = Math.max(1, tag.getInt("tint_period"));
        }
    }

    public String shapeId() {
        return ((OrganBlock) getBlockState().getBlock()).shape();
    }

    public String pose() {
        return clientPose != null ? clientPose : ((OrganBlock) getBlockState().getBlock()).defaultPose();
    }
}
