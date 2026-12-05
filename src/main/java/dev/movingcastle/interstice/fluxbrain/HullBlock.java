package dev.movingcastle.interstice.fluxbrain;

import com.mojang.serialization.MapCodec;
import dev.movingcastle.interstice.fluxbrain.shell.ShellForming;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * F8b: a shell block of the hull (grey matter, stained grey matter, eye lens, taint pustule). Identical to a plain full
 * cube (same collision, shape, occlusion, mass and Sable properties) except for the {@link #FORMED} state, set once when the
 * brain forms (docs/design/interstice-fluxbrain-one-model-plan.md point 3). A formed block's blockstate model is empty:
 * the Crimson Heart's renderer draws the hull mesh instead. {@code white_matter} and {@code deck_plate} stay plain blocks.
 */
public class HullBlock extends Block {
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");
    public static final MapCodec<HullBlock> CODEC = simpleCodec(HullBlock::new);

    public HullBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FORMED, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    /**
     * F8c: a FORMED shell block that is replaced by anything else (player, explosion, piston, code) cuts its hole in the mesh.
     * The block's own hooks are used (not the NeoForge block events): they fire for every {@code setBlock}, including the ones
     * that skip the break event (explosions, pistons, commands), and cost nothing for an unformed block. A state change of the
     * same block (forming, unforming) is not a removal.
     */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (level instanceof ServerLevel sl && !state.is(newState.getBlock()) && state.getValue(FORMED)) {
            ShellForming.cut(sl, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** F8c: a shell block placed where a formed brain has a hole closes it: placed FORMED, the bit cleared. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (level instanceof ServerLevel sl && !oldState.is(state.getBlock())) {
            ShellForming.regrow(sl, pos, state);
        }
        super.onPlace(state, level, pos, oldState, movedByPiston);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FORMED);
    }
}
