package dev.movingcastle.interstice.fluxbrain.fin;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.movingcastle.interstice.fluxbrain.FluxbrainRegistry;
import dev.movingcastle.interstice.fluxbrain.OrganBlock;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/**
 * The grown fin. {@code grown=false} is a stump: left by an explosion (or, with Sable, a hard ship collision), drawn as the
 * bud only, counted as missing. A player breaking the block removes it (the fin is gone, drops the item). Quickflesh on a
 * stump uses one, schedules one block tick and the fin is grown again {@link FinTuning#regrowTicks()} ticks later: no
 * ticking block entity. PROVISIONAL(fin-regrow).
 */
public class FinBlock extends OrganBlock {
    public static final BooleanProperty GROWN = BooleanProperty.create("grown");
    /**
     * F7c: which side of the ship the fin is on. The shape sweeps aft only for its +z (starboard) side, so a port fin is the
     * shape mirrored across its own x (the sweep) by the renderer; {@code facing} then only turns it outward. The item and a
     * hand-placed fin are starboard.
     */
    public static final net.minecraft.world.level.block.state.properties.EnumProperty<Side> SIDE =
            net.minecraft.world.level.block.state.properties.EnumProperty.create("side", Side.class);

    public enum Side implements net.minecraft.util.StringRepresentable {
        STARBOARD("starboard"), PORT("port");

        private final String id;

        Side(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public static final MapCodec<FinBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            propertiesCodec(),
            com.mojang.serialization.Codec.STRING.fieldOf("shape").forGetter(OrganBlock::shape),
            com.mojang.serialization.Codec.STRING.fieldOf("pose").forGetter(OrganBlock::defaultPose))
            .apply(i, FinBlock::new));

    public FinBlock(Properties props, String shape, String defaultPose) {
        super(props, shape, defaultPose);
        registerDefaultState(defaultBlockState().setValue(GROWN, true).setValue(SIDE, Side.STARBOARD));
    }

    /** The Sable-aware subclass only when Sable is loaded (its class names a Sable interface). */
    public static FinBlock create(Properties props, String shape, String pose) {
        return ModList.get().isLoaded("sable") ? SableFins.make(props, shape, pose) : new FinBlock(props, shape, pose);
    }

    @Override
    protected MapCodec<? extends net.minecraft.world.level.block.BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(GROWN, SIDE);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FinBlockEntity(pos, state);
    }

    /** An explosion turns a grown fin into a stump (no drop); a stump is left as it is. */
    @Override
    protected void onExplosionHit(BlockState state, Level level, BlockPos pos, Explosion explosion,
                                  BiConsumer<ItemStack, BlockPos> drops) {
        if (explosion.getBlockInteraction() == Explosion.BlockInteraction.TRIGGER_BLOCK) {
            return;
        }
        wither(level, pos, state);
    }

    /** Grown to stump; the block entity stays. Server side. Returns whether anything changed. */
    public static boolean wither(Level level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof FinBlock) || !state.getValue(GROWN)) {
            return false;
        }
        level.setBlock(pos, state.setValue(GROWN, false), Block.UPDATE_ALL);
        return true;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(GROWN) || !stack.is(FluxbrainRegistry.item("quickflesh"))) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level instanceof ServerLevel server) {
            if (server.getBlockTicks().hasScheduledTick(pos, this)) {
                return ItemInteractionResult.CONSUME;   // already regrowing
            }
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            server.scheduleTick(pos, this, FinTuning.get().regrowTicks());
            server.playSound(null, pos, SoundEvents.SLIME_SQUISH, SoundSource.BLOCKS, 0.8F, 0.8F);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(GROWN)) {
            level.setBlock(pos, state.setValue(GROWN, true), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.SLIME_BLOCK_PLACE, SoundSource.BLOCKS, 0.8F, 1.1F);
        }
    }
}
