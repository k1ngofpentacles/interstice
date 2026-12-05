package dev.movingcastle.interstice.fluxbrain;

import dev.movingcastle.interstice.fluxbrain.body.ShipBands;
import dev.movingcastle.interstice.fluxbrain.fin.FinBlockEntity;
import dev.movingcastle.interstice.fluxbrain.fin.FinIndex;
import dev.movingcastle.interstice.fluxbrain.fin.FinTuning;
import java.util.UUID;
import net.minecraft.core.Direction;
import dev.movingcastle.interstice.fluxbrain.body.ShipLocator;
import dev.movingcastle.interstice.fluxbrain.body.SizeClass;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The Crimson Heart's block entity: the ship's state band, kept on the heart so it travels with the ship and follows
 * the heart's piece when a ship splits. Saved in NBT, sent in the update tag; a change calls {@code setChanged} and
 * {@code sendBlockUpdated}; nothing ticks. PROVISIONAL(body-home): the band's home is a chief call (decisions.md:795).
 * PROVISIONAL(size-from-length): the size comes from the ship's longest side. PROVISIONAL(size-recompute-on-load): the
 * size is recomputed on load (Sable's assembly listener would load Sable classes on the block; see the F2 notes).
 */
public class HeartBlockEntity extends OrganBlockEntity {
    /** Loaded hearts on the server (added on load, removed on unload or remove); no chunk scan. Server thread only. */
    private static final Set<HeartBlockEntity> LOADED = Collections.newSetFromMap(new IdentityHashMap<>());

    private String band = ShipBands.DEFAULT;
    private long stamp;
    private int size = SizeClass.S28.size;
    /** Client copy of the period, sent in the update tag (the client has no band data). */
    private int syncedPeriod = SizeClass.periodTicks(ShipBands.get(ShipBands.DEFAULT), SizeClass.S28);

    // ---- F3: the fins (event-driven counts, a small ship-state machine run by the Sable actor only on a ship) ----
    @Nullable
    private UUID shipKey;
    private int missingPort;
    private int missingStar;
    private boolean airborne;
    // server-only ship state
    private boolean sizeChecked;
    private double restY = Double.NaN;
    private double lastX = Double.NaN;
    private double lastY;
    private double lastZ;
    private int stillTicks;
    private int poseClock;
    private double yawRate;

    public HeartBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    public int missingPort() {
        return missingPort;
    }

    public int missingStarboard() {
        return missingStar;
    }

    public boolean airborne() {
        return airborne;
    }

    /**
     * F7f test and filming hook: pins the heart's ship in place at its current pose ({@code on}) or lets it go. Only a heart
     * on a ship under Sable can (the {@code HeartShipActor} overrides this); returns whether the ship is held afterwards.
     */
    public boolean holdShip(boolean on) {
        return false;
    }

    /** F7f filming hook: pins the ship the first tick its world height reaches {@code y} (no-op off a ship). */
    public void holdWhenAbove(double y) {
    }

    /** Every fin grown, or already airborne: the ship may lift (see {@code FinGate}). */
    public boolean mayLift() {
        return airborne || missingPort + missingStar == 0;
    }

    /** Which side of the bow a block lies on: -1 port (left), 1 starboard (right), 0 on the centre line. */
    public int sideOf(BlockPos p) {
        Direction right = getBlockState().getValue(OrganBlock.FACING).getClockWise();
        int d = (p.getX() - worldPosition.getX()) * right.getStepX() + (p.getZ() - worldPosition.getZ()) * right.getStepZ();
        return Integer.signum(d);
    }

    /** Recounts the missing fins per side from the ship's fin index (event-driven; a land heart has none). */
    public void recount() {
        if (shipKey == null) {
            return;
        }
        int gp = 0;
        int gs = 0;
        for (FinBlockEntity f : FinIndex.finsOf(shipKey)) {
            if (!f.grown()) {
                continue;
            }
            int s = sideOf(f.getBlockPos());
            if (s < 0) {
                gp++;
            } else if (s > 0) {
                gs++;
            }
        }
        int req = FinTuning.get().pairs(SizeClass.of(size));
        setMissing(FinTuning.missing(req, gp), FinTuning.missing(req, gs));
    }

    private void setMissing(int port, int star) {
        if (port != missingPort || star != missingStar) {
            missingPort = port;
            missingStar = star;
            changed();
        }
    }

    /** The pose names for the port and starboard fins from the ship's state. */
    public String[] poses() {
        String band = this.band;
        FinTuning t = FinTuning.get();
        if (band.equals("starving") || band.equals("tired")) {
            return new String[] {"hanging", "hanging"};
        }
        if (!airborne) {
            return new String[] {"moored", "moored"};
        }
        if (yawRate > t.turnThreshold()) {   // turning left: the starboard (outer) fin spreads out
            return new String[] {"turn_in", "turn_out"};
        }
        if (yawRate < -t.turnThreshold()) {
            return new String[] {"turn_out", "turn_in"};
        }
        return new String[] {"cruising", "cruising"};
    }

    /** Sends the poses to the fins that changed (a fin sends an update only when its pose changes). */
    public void pushPoses() {
        if (shipKey == null) {
            return;
        }
        String[] p = poses();
        for (FinBlockEntity f : FinIndex.finsOf(shipKey)) {
            f.setSyncedPose(sideOf(f.getBlockPos()) > 0 ? p[1] : p[0]);
        }
    }

    /** F5: tells the ship's eye rings the band (a ring sends an update only when it changes). */
    public void pushRings() {
        if (shipKey == null) {
            return;
        }
        for (var r : FinIndex.ringsOf(shipKey)) {
            r.follow(this);
        }
    }

    /** F6: tells the ship's other organs the band they are tinted by (each sends an update only when it changes). */
    public void pushTints() {
        if (shipKey == null) {
            return;
        }
        int period = periodTicks();
        for (OrganBlockEntity o : FinIndex.organsOf(shipKey)) {
            o.setTint(band, stamp, period);
        }
    }

    @Override
    public String tintBand() {
        return band;
    }

    @Override
    public long tintStamp() {
        return stamp;
    }

    @Override
    public int tintPeriod() {
        return periodTicks();
    }

    /** Ship yaw rate (rad/s about the ship's own up axis, positive turns left); set from the physics step. */
    public void noteYawRate(double rate) {
        yawRate = rate;
    }

    /**
     * The per-tick ship state, fed by the Sable actor (only while the heart is on a ship): closes the on-load size gap on the
     * first run, tracks the rest height, decides {@code airborne} and pushes the fin poses once a second.
     * {@code (wx, wy, wz)} is the ship's world position, {@code halfHeight} half its plot height in blocks.
     */
    public void shipTick(double wx, double wy, double wz, double halfHeight) {
        if (level == null || level.isClientSide) {
            return;
        }
        FinTuning t = FinTuning.get();
        if (!sizeChecked) {
            sizeChecked = true;
            refreshSize();
            recount();
        }
        double speed = Double.isNaN(lastX) ? 0.0 : Math.sqrt((wx - lastX) * (wx - lastX) + (wy - lastY) * (wy - lastY)
                + (wz - lastZ) * (wz - lastZ)) * 20.0;
        lastX = wx;
        lastY = wy;
        lastZ = wz;
        boolean still = speed < t.stillSpeed();
        stillTicks = still ? stillTicks + 1 : 0;
        if (!airborne) {
            if (Double.isNaN(restY) || still || wy < restY) {
                restY = wy;
            }
            if (missingPort + missingStar == 0 && wy > restY + t.riseBlocks()) {
                setAirborne(true);
            }
        } else if (stillTicks >= t.stillTicks() && nearGround(wx, wy, wz, halfHeight, t)) {
            setAirborne(false);
            restY = wy;
        }
        if (++poseClock >= 20) {
            poseClock = 0;
            pushPoses();
        }
    }

    private boolean nearGround(double wx, double wy, double wz, double halfHeight, FinTuning t) {
        int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (int) Math.floor(wx), (int) Math.floor(wz));
        return wy - ground <= halfHeight + t.groundSlack();
    }

    private void setAirborne(boolean v) {
        if (airborne != v) {
            airborne = v;
            changed();
            pushPoses();
        }
    }

    /** The id of the ship this heart joined (null on land). */
    @Nullable
    public UUID shipKeyForTest() {
        return shipKey;
    }

    /** Test hook: sets the flight flag directly. */
    public void forceAirborne(boolean v) {
        setAirborne(v);
    }

    public String band() {
        return band;
    }

    public long stamp() {
        return stamp;
    }

    public int size() {
        return size;
    }

    // ---- F8b: the formed shell (the brain's master record; the shell blocks carry HullBlock.FORMED too) ----
    private boolean formed;
    private int formedSize;
    private int formedRot;

    /** The hull shell has been formed into one model (saved, and sent in the update tag so a joining client draws it). */
    public boolean isFormed() {
        return formed;
    }

    /** The template size (28, 36, 48) the shell formed as; 0 when not formed. */
    public int formedSize() {
        return formedSize;
    }

    /** Clockwise quarter turns from the template to the placed shell. */
    public int formedRotation() {
        return formedRot;
    }

    /** Records the forming (the caller has set the shell blocks' states); saves and syncs. */
    public void setFormed(boolean on, int size, int rotation) {
        if (formed == on && formedSize == size && formedRot == rotation) {
            return;
        }
        formed = on;
        formedSize = on ? size : 0;
        formedRot = on ? rotation & 3 : 0;
        if (!on) {
            cuts.clear();
        }
        syncIndex();
        changed();
    }

    // ---- F8c: the cut set (owner indexes of formed shell blocks that were removed; the mesh draws holes there) ----
    private final java.util.BitSet cuts = new java.util.BitSet();
    /** Client: bumped whenever an update tag changes the cut set, so the renderer knows to rebuild. */
    private int cutVersion;

    public boolean isCut(int owner) {
        return cuts.get(owner);
    }

    public int cutCount() {
        return cuts.cardinality();
    }

    /** A copy of the cut set (the renderer's snapshot, the tests). */
    public java.util.BitSet cutsCopy() {
        return (java.util.BitSet) cuts.clone();
    }

    public int cutVersion() {
        return cutVersion;
    }

    /** Server: sets or clears one owner's bit; saves and syncs on a change. */
    public void setCut(int owner, boolean cut) {
        if (cuts.get(owner) == cut) {
            return;
        }
        cuts.set(owner, cut);
        changed();
    }

    /** Puts a formed heart in the server's index, takes an unformed one out (server levels only: the client needs no index). */
    private void syncIndex() {
        if (level instanceof ServerLevel) {
            if (formed) {
                dev.movingcastle.interstice.fluxbrain.shell.FormedIndex.put(level, worldPosition, formedSize, formedRot);
            } else {
                dev.movingcastle.interstice.fluxbrain.shell.FormedIndex.remove(level, worldPosition);
            }
        }
    }

    public int periodTicks() {
        if (level != null && level.isClientSide) {
            return syncedPeriod;
        }
        return SizeClass.periodTicks(ShipBands.get(band), SizeClass.of(size));
    }

    /** Sets the band (an id the data knows; the caller checks), stamps the game time, saves and syncs. */
    public void setBand(String id) {
        if (!ShipBands.has(id) || id.equals(band)) {
            return;
        }
        band = id;
        stamp = level != null ? level.getGameTime() : 0L;
        changed();
        pushRings();
        pushTints();
    }

    /** Recomputes the size from the ship holding the heart (28 off a ship). Server side. */
    public void refreshSize() {
        if (level == null || level.isClientSide) {
            return;
        }
        int s = SizeClass.nearest(ShipLocator.longestSide(level, worldPosition)).size;
        if (s != size) {
            size = s;
            changed();
            recount();
        }
    }

    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    /** The heart joins the loaded set as soon as it has a server level (NeoForge calls onLoad only on the next level tick). */
    @Override
    public void setLevel(net.minecraft.world.level.Level lvl) {
        super.setLevel(lvl);
        if (lvl instanceof ServerLevel) {
            LOADED.add(this);
            syncIndex();
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && level.isClientSide) {
            HeartWatch.note(this);
            HullBands.note(this);
        }
        if (level instanceof ServerLevel) {
            LOADED.add(this);
            refreshSize();
            UUID key = ShipLocator.shipId(level, worldPosition);
            if (key != null && shipKey == null) {
                shipKey = key;
                FinIndex.join(this, key);
            }
        }
    }

    @Override
    public void onChunkUnloaded() {
        LOADED.remove(this);
        HeartWatch.forget(this);
        HullBands.forget(this);
        leaveShip();
        dropIndex();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        LOADED.remove(this);
        HeartWatch.forget(this);
        HullBands.forget(this);
        leaveShip();
        dropIndex();
        super.setRemoved();
    }

    /** Set by the client's shell renderer (F8c): frees the heart's per-brain buffer when it unloads. Common code never names the client class. */
    public static volatile java.util.function.Consumer<HeartBlockEntity> onClientForget = h -> { };

    private void dropIndex() {
        if (level instanceof ServerLevel) {
            dev.movingcastle.interstice.fluxbrain.shell.FormedIndex.remove(level, worldPosition);
        } else if (level != null && level.isClientSide) {
            onClientForget.accept(this);
        }
    }

    private void leaveShip() {
        if (shipKey != null) {
            UUID key = shipKey;
            shipKey = null;
            FinIndex.leave(this, key);
        }
    }

    public static void clearLoaded() {
        LOADED.clear();
    }

    /** The nearest loaded heart of {@code level} within {@code range} blocks of a world position (ship hearts by their world position). */
    @Nullable
    public static HeartBlockEntity nearest(ServerLevel level, Vec3 world, double range) {
        HeartBlockEntity best = null;
        double bestD = range * range;
        for (HeartBlockEntity h : LOADED) {
            if (h.level != level) {
                continue;
            }
            Vec3 w = ShipLocator.toWorld(level, Vec3.atCenterOf(h.worldPosition));
            double d = w.distanceToSqr(world);
            if (d <= bestD) {
                bestD = d;
                best = h;
            }
        }
        return best;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.putString("band", band);
        tag.putLong("stamp", stamp);
        tag.putInt("size", size);
        tag.putBoolean("airborne", airborne);
        tag.putInt("missing_port", missingPort);
        tag.putInt("missing_starboard", missingStar);
        if (formed) {
            tag.putBoolean("formed", true);
            tag.putInt("formed_size", formedSize);
            tag.putInt("formed_rot", formedRot);
            if (!cuts.isEmpty()) {
                tag.putLongArray("cuts", cuts.toLongArray());   // F8c: owner bits, at most 6,157 bits = 97 longs
            }
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        // an id the data does not know (an old save) reads as fed
        band = ShipBands.has(tag.getString("band")) ? tag.getString("band") : ShipBands.DEFAULT;
        stamp = tag.getLong("stamp");
        size = SizeClass.of(tag.contains("size") ? tag.getInt("size") : SizeClass.S28.size).size;
        airborne = tag.getBoolean("airborne");
        missingPort = tag.getInt("missing_port");
        missingStar = tag.getInt("missing_starboard");
        formed = tag.getBoolean("formed") && java.util.Arrays.binarySearch(dev.movingcastle.interstice.fluxbrain.shell.ShellMesh.SIZES,
                tag.getInt("formed_size")) >= 0;
        formedSize = formed ? tag.getInt("formed_size") : 0;
        formedRot = formed ? tag.getInt("formed_rot") & 3 : 0;
        java.util.BitSet read = formed && tag.contains("cuts") ? java.util.BitSet.valueOf(tag.getLongArray("cuts")) : new java.util.BitSet();
        if (!read.equals(cuts)) {
            cuts.clear();
            cuts.or(read);
            cutVersion++;
        }
        syncIndex();
        if (tag.contains("period")) {
            syncedPeriod = tag.getInt("period");
        }
        if (level != null && level.isClientSide) {
            HeartWatch.note(this);   // F6: the client's small set of hearts that may read from afar
            HullBands.note(this);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag t = saveWithoutMetadata(reg);
        t.putInt("period", periodTicks());
        return t;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
