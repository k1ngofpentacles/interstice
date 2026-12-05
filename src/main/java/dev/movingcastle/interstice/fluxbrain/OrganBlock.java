package dev.movingcastle.interstice.fluxbrain;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A Fluxbrain organ: a block that draws a shape from the data in {@code assets/<ns>/fluxbrain/shapes} through
 * {@code OrganRenderer}. The block entity does not tick. The shape's front (+z) faces {@code FACING}'s south
 * (yaw 0) turned to the state, so a placed organ faces the player.
 */
public class OrganBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final MapCodec<OrganBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            propertiesCodec(),
            com.mojang.serialization.Codec.STRING.fieldOf("shape").forGetter(OrganBlock::shape),
            com.mojang.serialization.Codec.STRING.fieldOf("pose").forGetter(OrganBlock::defaultPose))
            .apply(i, OrganBlock::new));

    private final String shape;
    private final String defaultPose;

    public OrganBlock(Properties props, String shape, String defaultPose) {
        super(props);
        this.shape = shape;
        this.defaultPose = defaultPose;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    /** The shape file (without extension) this block draws. */
    public String shape() {
        return shape;
    }

    /** The pose drawn until a client-side pose is set. */
    public String defaultPose() {
        return defaultPose;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    /**
     * PROVISIONAL(organ-collision): collision and outline are the block's own cube; the drawn shape is larger than the
     * block for several organs and is not collided.
     */
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return Shapes.block();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> b) {
        b.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    /** F5: an empty hand on the eye ring turns its crank (the lids and the picture shut or open together). */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        // F8d (USER decisions.md:883): sneak-use with an empty hand on the Crimson Heart runs the whole rite: the brain matches a
        // template, an offering of the player's own flesh activates it, the player is sent back to their vat or spawn, and the
        // brain appears above them in clear air. (F8b's form-only trigger is now the command `/interstice fluxbrain form`.)
        if (player.getMainHandItem().isEmpty() && player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof HeartBlockEntity heart) {
            if (level instanceof net.minecraft.server.level.ServerLevel sl && player instanceof net.minecraft.server.level.ServerPlayer sp) {
                dev.movingcastle.interstice.fluxbrain.shell.Rite.run(sl, heart, sp);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!player.getMainHandItem().isEmpty()
                || !(level.getBlockEntity(pos) instanceof dev.movingcastle.interstice.fluxbrain.ring.EyeRingBlockEntity ring)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            ring.crank();
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** F8c: a formed Crimson Heart that is broken unforms its brain (every FORMED shell block draws as a block again, the cuts and the index entry go). */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (level instanceof net.minecraft.server.level.ServerLevel sl && !state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof HeartBlockEntity heart && heart.isFormed()) {
            dev.movingcastle.interstice.fluxbrain.shell.ShellForming.unform(sl, heart);
        }
        // F8d: a removed Gut Vat clears its owner's record
        if (level instanceof net.minecraft.server.level.ServerLevel sl && !state.is(newState.getBlock()) && shape.equals("gut_vat")
                && level.getBlockEntity(pos) instanceof OrganBlockEntity be) {
            GutVats.removed(sl, pos, be.placedBy());
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** F8d: a Gut Vat records who placed it ({@link GutVats}). */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable net.minecraft.world.entity.LivingEntity placer,
                            net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (shape.equals("gut_vat") && level instanceof net.minecraft.server.level.ServerLevel sl
                && placer instanceof net.minecraft.server.level.ServerPlayer sp && level.getBlockEntity(pos) instanceof OrganBlockEntity be) {
            be.setPlacedBy(sp.getUUID());
            GutVats.placed(sl, pos, sp.getUUID());
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return OrganBlockEntity.create(pos, state);
    }

    // no getTicker: the organs do not tick (later parts hook in through events and data)
}
