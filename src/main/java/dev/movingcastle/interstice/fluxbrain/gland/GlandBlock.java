package dev.movingcastle.interstice.fluxbrain.gland;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.movingcastle.interstice.fluxbrain.OrganBlock;
import dev.movingcastle.interstice.fluxbrain.OrganBlockEntity;
import dev.movingcastle.interstice.fluxbrain.FluxbrainRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

/**
 * The Flux Gland (F4). {@code active} is true from the moment goo is in the tank on a ship until the tank runs dry or it leaves
 * a ship; only then does {@link #getTicker} return a ticker, so an idle gland costs nothing. A bucket of goo fills it.
 */
public class GlandBlock extends OrganBlock {
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    public static final MapCodec<GlandBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            propertiesCodec(),
            com.mojang.serialization.Codec.STRING.fieldOf("shape").forGetter(OrganBlock::shape),
            com.mojang.serialization.Codec.STRING.fieldOf("pose").forGetter(OrganBlock::defaultPose))
            .apply(i, GlandBlock::new));

    public GlandBlock(Properties props, String shape, String defaultPose) {
        super(props, shape, defaultPose);
        registerDefaultState(defaultBlockState().setValue(ACTIVE, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(ACTIVE);
    }

    /** No ticker unless active. */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || !state.getValue(ACTIVE) || type != FluxbrainRegistry.ORGAN_BE.get()) {
            return null;
        }
        return (lvl, pos, st, be) -> {
            if (be instanceof GlandBlockEntity g) {
                g.serverTick();
            }
        };
    }

    /** A gland that loaded holding goo asks, one tick later, whether it is on a ship (nothing is changed during load). */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof GlandBlockEntity g) {
            g.wake();
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (stack.getCapability(Capabilities.FluidHandler.ITEM) == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        return FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection())
                ? ItemInteractionResult.SUCCESS : ItemInteractionResult.CONSUME;
    }

    public static OrganBlockEntity createEntity(BlockPos pos, BlockState state) {
        return net.neoforged.fml.ModList.get().isLoaded("aeronautics")
                ? dev.movingcastle.interstice.fluxbrain.gland.aero.GlandLifts.make(pos, state)
                : new GlandBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return createEntity(pos, state);
    }
}
