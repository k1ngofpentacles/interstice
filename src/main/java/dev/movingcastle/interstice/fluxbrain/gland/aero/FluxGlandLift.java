package dev.movingcastle.interstice.fluxbrain.gland.aero;

import dev.eriksonn.aeronautics.config.AeroConfig;
import dev.eriksonn.aeronautics.content.blocks.hot_air.BlockEntityLiftingGasProvider;
import dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.Balloon;
import dev.eriksonn.aeronautics.content.blocks.hot_air.lifting_gas.LiftingGasType;
import dev.movingcastle.interstice.fluxbrain.gland.GlandBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The Flux Gland as a lift source for Create Aeronautics (F4): hot air from the gland's spout up into the sealed bladder.
 * Reached only through {@link GlandLifts}, which {@code GlandBlock} calls only when Aeronautics is loaded. Follows the Hot Air
 * Burner (HotAirBurnerBlockEntity.java:252-289: raycast up, DEFAULT_GAS, balloon logic on the burner's lazy tick) and the
 * Essentia Burner (EssentiaBurnerBlockEntity.java:144-154).
 */
public class FluxGlandLift extends GlandBlockEntity implements BlockEntityLiftingGasProvider {
    /**
     * PROVISIONAL(gland-output): hot-air volume the gland adds while it lifts (was 400, the Hot Air Burner's scale, config max 500).
     * PROVISIONAL(hull-lift): raised to 1900 so that the two glands of one 48 sac (8330 cells over two balloons) can fill it; a balloon
     * takes min(capacity, sum of its glands), so the smaller hulls and a hand-built balloon are capped by their own volume.
     */
    public static final double OUTPUT = 1900.0;
    /**
     * PROVISIONAL(hull-lift): F7e per-size gland output (decisions.md:857, analysis section 4): the 28 stays capacity-limited
     * (OUTPUT), the 36 and 48 fill fewer cells (a balloon takes the sum of its two glands) so every hull lifts about 1.2 of its mass.
     */
    public static final double OUTPUT_36 = 420.0;
    public static final double OUTPUT_48 = 820.0;

    private Balloon balloon;
    @Nullable
    private BlockPos castPosition;
    private boolean chunkUnloaded;

    public FluxGlandLift(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    protected void secondTick(boolean lifting) {
        if (lifting) {
            tickBalloonLogic();
        }
    }

    @Override
    protected void leaveBalloon() {
        if (level != null && !level.isClientSide) {
            removeFromBalloon();
        }
    }

    @Override
    public void onChunkUnloaded() {
        chunkUnloaded = true;   // before removeFromBalloon reads isChunkUnloaded()
        super.onChunkUnloaded();
    }

    @Override
    public Balloon getBalloon() {
        return balloon;
    }

    @Override
    public void setBalloon(Balloon balloon) {
        this.balloon = balloon;
    }

    @Nullable
    @Override
    public BlockPos getCastPosition() {
        return castPosition;
    }

    @Override
    public void doRaycast() {
        BlockPos pos = getBlockPos();
        int range = AeroConfig.server().blocks.hotAirBurnerMaxRange.get();
        castPosition = getRaycastedPosition(level, Vec3.upFromBottomCenterOf(pos, 1.0), Vec3.upFromBottomCenterOf(pos, 1.0 + range));
    }

    @Override
    public double getGasOutput() {
        var h = heart();
        int size = h == null ? 0 : h.size();
        return size == 36 ? OUTPUT_36 : size == 48 ? OUTPUT_48 : OUTPUT;
    }

    @Override
    public LiftingGasType getLiftingGasType() {
        return FluxGases.FLUX.get();
    }

    @Override
    public boolean canOutputGas() {
        return canLift();
    }

    @Override
    public double getClientPredictedVolume() {
        return 0.0;
    }

    @Override
    public boolean isChunkUnloaded() {
        return chunkUnloaded;
    }

    @Override
    public BlockPos getBlockPos() {
        return super.getBlockPos();
    }

    @Override
    public Level getLevel() {
        return super.getLevel();
    }
}
