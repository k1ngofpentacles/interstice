package dev.movingcastle.interstice.fluxbrain.ring;

import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import dev.movingcastle.interstice.fluxbrain.OrganBlockEntity;
import dev.movingcastle.interstice.fluxbrain.body.ShipBands;
import dev.movingcastle.interstice.fluxbrain.body.ShipLocator;
import dev.movingcastle.interstice.fluxbrain.fin.FinIndex;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The eye ring's block entity (F5). It never ticks. {@code shut} is the crank (saved, synced). The ring follows its ship's
 * heart: on a ship it joins {@link FinIndex} (like a fin) and the heart tells it its band when it changes; off a ship or
 * with no heart it reads {@code fed}. What the client needs (band id, stamp, lid shares, grey) is sent in the update tag only,
 * so the client never needs the band data. The client easing state is {@link Lids}, owned by the renderer.
 */
public class EyeRingBlockEntity extends OrganBlockEntity {
    /** PROVISIONAL(crank-sound): vanilla iron trapdoor sounds until the sound round. */
    static final SoundEvent SOUND_SHUT = SoundEvents.IRON_TRAPDOOR_CLOSE;
    static final SoundEvent SOUND_OPEN = SoundEvents.IRON_TRAPDOOR_OPEN;

    /** Loaded rings on the server, for the test commands; no chunk scan. Server thread only. */
    private static final Set<EyeRingBlockEntity> LOADED = Collections.newSetFromMap(new IdentityHashMap<>());

    /** The client's eased lid state (floats stepped by {@code EyeRingClient}); never saved, never synced. */
    public static final class Lids {
        /** Eased lid steps in 24ths of the pane's height (0..12). */
        public float top;
        public float bottom;
        /** Eased pinpoint step 0..8. */
        public float pin;
        /** Eased crank 0..1. */
        public float shut;
        /** Game time (plus partial) of the last step; NaN before the first. */
        public double lastTime = Double.NaN;
    }

    private boolean shut;
    private String band = ShipBands.DEFAULT;
    private long stamp;
    private float lidTop;
    private float lidBottom;
    private boolean grey;
    /** Test hook: a band forced on this ring (not saved; the heart's pushes are ignored while set). */
    @Nullable
    private String forcedBand;
    @Nullable
    private UUID shipKey;
    public final Lids lids = new Lids();

    public EyeRingBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    public boolean shut() {
        return shut;
    }

    /** The band this ring reads (the heart's, or {@code fed}). */
    @Override
    public String tintBand() {
        return band;
    }

    @Override
    public long tintStamp() {
        return stamp;
    }

    public String band() {
        return band;
    }

    public long stamp() {
        return stamp;
    }

    /** Lid shares of the picture's height for the band (top, bottom) and the grey flag, as synced. */
    public float lidTop() {
        return lidTop;
    }

    public float lidBottom() {
        return lidBottom;
    }

    public boolean grey() {
        return grey;
    }

    @Nullable
    public UUID shipKey() {
        return shipKey;
    }

    /** Server: toggles the crank with a short sound; returns the new state. */
    public boolean crank() {
        shut = !shut;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            level.playSound(null, worldPosition, shut ? SOUND_SHUT : SOUND_OPEN, SoundSource.BLOCKS, 0.6F, 1.0F);
        }
        return shut;
    }

    /** Server: the heart (null: none) tells the ring its band. Ignored while a test band is forced. */
    public void follow(@Nullable HeartBlockEntity heart) {
        if (forcedBand != null) {
            return;
        }
        if (heart == null) {
            apply(ShipBands.DEFAULT, 0L);
        } else {
            apply(heart.band(), heart.stamp());
        }
    }

    /** Test and harness hook (op command): forces a band id; null returns to following the heart. */
    public void forceBand(@Nullable String id) {
        forcedBand = id;
        if (id != null) {
            apply(id, level != null ? level.getGameTime() : 0L);
        } else if (shipKey != null) {
            follow(FinIndex.heartOf(shipKey));
        } else {
            apply(ShipBands.DEFAULT, 0L);
        }
    }

    private void apply(String id, long at) {
        ShipBands.Band b = ShipBands.get(id);
        String bid = b.id();
        float t = (float) b.lidTop();
        float bo = (float) b.lidBottom();
        if (bid.equals(band) && at == stamp && t == lidTop && bo == lidBottom && b.grey() == grey) {
            return;
        }
        band = bid;
        stamp = at;
        lidTop = t;
        lidBottom = bo;
        grey = b.grey();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public void setLevel(net.minecraft.world.level.Level lvl) {
        super.setLevel(lvl);
        if (lvl instanceof ServerLevel) {
            LOADED.add(this);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel) {
            LOADED.add(this);
            UUID key = ShipLocator.shipId(level, worldPosition);
            if (key != null && shipKey == null) {
                shipKey = key;
                FinIndex.join(this, key);
            } else if (key == null) {
                follow(null);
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
        LOADED.remove(this);
        if (shipKey != null) {
            UUID key = shipKey;
            shipKey = null;
            FinIndex.leave(this, key);
        }
    }

    public static void clearLoaded() {
        LOADED.clear();
    }

    /** The nearest loaded ring of {@code level} within {@code range} blocks of a world position. */
    @Nullable
    public static EyeRingBlockEntity nearest(ServerLevel level, Vec3 world, double range) {
        EyeRingBlockEntity best = null;
        double bestD = range * range;
        for (EyeRingBlockEntity r : LOADED) {
            if (r.level != level) {
                continue;
            }
            double d = ShipLocator.toWorld(level, Vec3.atCenterOf(r.worldPosition)).distanceToSqr(world);
            if (d <= bestD) {
                bestD = d;
                best = r;
            }
        }
        return best;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putBoolean("shut", shut);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        shut = tag.getBoolean("shut");
        if (tag.contains("band")) {
            band = tag.getString("band");
            stamp = tag.getLong("stamp");
            lidTop = tag.getFloat("lid_top");
            lidBottom = tag.getFloat("lid_bottom");
            grey = tag.getBoolean("grey");
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag t = saveWithoutMetadata(reg);
        t.putString("band", band);
        t.putLong("stamp", stamp);
        t.putFloat("lid_top", lidTop);
        t.putFloat("lid_bottom", lidBottom);
        t.putBoolean("grey", grey);
        return t;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
