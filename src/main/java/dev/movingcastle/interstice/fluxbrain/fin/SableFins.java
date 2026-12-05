package dev.movingcastle.interstice.fluxbrain.fin;

import dev.ryanhcode.sable.api.block.BlockWithSubLevelCollisionCallback;
import dev.ryanhcode.sable.api.physics.callback.BlockSubLevelCollisionCallback;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;

/**
 * The only Sable-naming class of the fin. Reached only when {@code isLoaded("sable")} (through {@link FinBlock#create}).
 * Hook: {@code BlockWithSubLevelCollisionCallback.sable$getCallback()} (api/block/BlockWithSubLevelCollisionCallback.java,
 * the same route Sable's fragile blocks use, physics/callback/FragileBlockCallback.java:35-47). A hit at or above
 * {@link FinTuning#collisionVelocity()} leaves a stump. PROVISIONAL(fin-collision).
 */
final class SableFins {
    private SableFins() {
    }

    static FinBlock make(net.minecraft.world.level.block.state.BlockBehaviour.Properties props, String shape, String pose) {
        return new Collidable(props, shape, pose);
    }

    private static final class Collidable extends FinBlock implements BlockWithSubLevelCollisionCallback {
        Collidable(Properties props, String shape, String pose) {
            super(props, shape, pose);
        }

        @Override
        public BlockSubLevelCollisionCallback sable$getCallback() {
            return Collidable::onCollision;
        }

        private static BlockSubLevelCollisionCallback.CollisionResult onCollision(BlockPos pos, BlockPos other, Vector3d hit,
                                                                                  double impact) {
            if (impact >= FinTuning.get().collisionVelocity()) {
                SubLevelPhysicsSystem system = SubLevelPhysicsSystem.getCurrentlySteppingSystem();
                if (system != null) {
                    ServerLevel level = system.getLevel();
                    BlockState state = level.getBlockState(pos);
                    FinBlock.wither(level, pos, state);
                }
            }
            return BlockSubLevelCollisionCallback.CollisionResult.NONE;
        }
    }
}
