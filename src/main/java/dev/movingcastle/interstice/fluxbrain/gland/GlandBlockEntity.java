package dev.movingcastle.interstice.fluxbrain.gland;

import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import dev.movingcastle.interstice.fluxbrain.OrganBlockEntity;
import dev.movingcastle.interstice.fluxbrain.body.ShipLocator;
import dev.movingcastle.interstice.fluxbrain.fin.FinGate;
import dev.movingcastle.interstice.fluxbrain.fin.FinIndex;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The Flux Gland's block entity (F4). One 1000 mB tank that takes only the source goo, fill only (the {@link #intake()} handler
 * refuses to drain). While the {@code active} state is set the block's ticker calls {@link #serverTick()}; once a second it
 * drinks {@link #DRINK_MB} mB if the ship may lift, and tells the subclass (Aeronautics' lift source) to run the balloon logic.
 * Without Aeronautics this class alone is used and the goo is only stored.
 */
public class GlandBlockEntity extends OrganBlockEntity {
    public static final int CAPACITY = 1000;
    /** PROVISIONAL(gland-goo-rate): goo drunk per second while the gland lifts the ship. */
    public static final int DRINK_MB = 10;
    private static final ResourceLocation GOO = ResourceLocation.fromNamespaceAndPath("thaumaturge", "flux_goo");

    private final FluidTank tank = new FluidTank(CAPACITY, s -> isGoo(s.getFluid())) {
        @Override
        protected void onContentsChanged() {
            changed();
        }
    };
    private final IFluidHandler intake = new Intake();
    /** Whether the gland lifts the ship now (synced in the update tag, not saved): draws the {@code puff} pose. */
    private boolean lifting;

    public GlandBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    /** The source goo of the host, by id; null when the host is absent. */
    @Nullable
    public static Fluid goo() {
        Fluid f = BuiltInRegistries.FLUID.get(GOO);
        return f == Fluids.EMPTY ? null : f;
    }

    private static boolean isGoo(Fluid f) {
        Fluid g = goo();
        return g != null && f == g;
    }

    public IFluidHandler intake() {
        return intake;
    }

    public int gooAmount() {
        return tank.getFluidAmount();
    }

    public boolean lifting() {
        return lifting;
    }

    public boolean active() {
        return getBlockState().getValue(GlandBlock.ACTIVE);
    }

    /** Test and tool hook: put goo in as a pipe would not (still through the tank's own filter). */
    public int fillForTest(int mb) {
        Fluid g = goo();
        return g == null ? 0 : tank.fill(new FluidStack(g, mb), IFluidHandler.FluidAction.EXECUTE);
    }

    // ---- active / idle ----

    private void changed() {
        setChanged();
        wake();
    }

    /** Server: turn {@code active} on when there is goo and the gland is on a ship. */
    public void wake() {
        if (level instanceof ServerLevel && !tank.isEmpty() && !active() && onShip()) {
            setActive(true);
        }
    }

    private boolean onShip() {
        return ShipLocator.shipId(level, worldPosition) != null;
    }

    private void setActive(boolean on) {
        BlockState st = getBlockState();
        if (st.getValue(GlandBlock.ACTIVE) != on) {
            level.setBlock(worldPosition, st.setValue(GlandBlock.ACTIVE, on), Block.UPDATE_ALL);
        }
    }

    /** The ship's heart, or null (not on a ship, or no heart on it). */
    @Nullable
    protected HeartBlockEntity heart() {
        UUID key = level == null ? null : ShipLocator.shipId(level, worldPosition);
        return key == null ? null : FinIndex.heartOf(key);
    }

    /** Goo in the tank, on a ship that has a Crimson Heart, and the heart's fin gate lets the ship lift. */
    public boolean canLift() {
        if (isRemoved() || tank.isEmpty()) {
            return false;
        }
        HeartBlockEntity h = heart();
        return h != null && FinGate.mayLift(h);
    }

    /** Called every tick while {@code active}; works once a second. */
    public void serverTick() {
        if (level == null || level.getGameTime() % 20 != 0) {
            return;
        }
        if (tank.isEmpty() || !onShip()) {
            stop();
            return;
        }
        boolean lift = canLift();
        if (lift) {
            tank.drain(DRINK_MB, IFluidHandler.FluidAction.EXECUTE);
            if (tank.isEmpty()) {
                lift = false;
            }
        }
        setLifting(lift);
        secondTick(lift);
        if (tank.isEmpty()) {
            stop();
        }
    }

    /** Hook for the Aeronautics subclass: the once-a-second balloon work. */
    protected void secondTick(boolean lifting) {
    }

    /** Hook: leave any balloon (the gland is going idle or away). */
    protected void leaveBalloon() {
    }

    private void stop() {
        leaveBalloon();
        setLifting(false);
        setActive(false);
    }

    private void setLifting(boolean v) {
        if (lifting != v) {
            lifting = v;
            // look: flux gas plume (look request)
            if (level != null && !level.isClientSide) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            }
        }
    }

    @Override
    public String pose() {
        return lifting ? "puff" : "idle";
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel s && !tank.isEmpty() && !active()) {
            s.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    @Override
    public void onChunkUnloaded() {
        leaveBalloon();
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        leaveBalloon();
        super.setRemoved();
    }

    // ---- save and sync ----

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.put("Goo", tank.writeToNBT(reg, new CompoundTag()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        if (tag.contains("Goo")) {
            tank.readFromNBT(reg, tag.getCompound("Goo"));
        }
        lifting = tag.getBoolean("Lifting");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag t = saveWithoutMetadata(reg);
        t.putBoolean("Lifting", lifting);
        return t;
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Fill only: a pipe may put goo in; nothing comes out. */
    private final class Intake implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public @NotNull FluidStack getFluidInTank(int t) {
            return tank.getFluid();
        }

        @Override
        public int getTankCapacity(int t) {
            return CAPACITY;
        }

        @Override
        public boolean isFluidValid(int t, @NotNull FluidStack s) {
            return isGoo(s.getFluid());
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return tank.fill(resource, action);
        }

        @Override
        public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.EMPTY;
        }

        @Override
        public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
            return FluidStack.EMPTY;
        }
    }
}
