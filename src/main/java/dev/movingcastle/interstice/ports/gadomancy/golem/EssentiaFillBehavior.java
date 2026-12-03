// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy.golem;

import com.leclowndu93150.thaumaturge.api.golems.GolemDispatch;
import com.leclowndu93150.thaumaturge.api.golems.IGolemAPI;
import com.leclowndu93150.thaumaturge.api.golems.seals.ISealBehavior;
import com.leclowndu93150.thaumaturge.api.golems.seals.ISealEntity;
import com.leclowndu93150.thaumaturge.api.golems.tasks.Task;
import com.leclowndu93150.thaumaturge.content.golem.tasks.TaskBoard;
import net.minecraft.server.level.ServerLevel;

/**
 * Essentia Fill seal (original: the Alchemy golem core's marker, {@code AIEssentiaGoto} and {@code AIEssentiaEmpty}). Like the host's
 * Fill seal it keeps one standing task on the board, offered to any golem for which {@link #canPerform} holds: one that carries
 * essentia which something here accepts. A sealed jar brings in every jar connected to it ({@link EssentiaSpots#planDelivery}); any
 * other sealed block must be a conduit that receives on the sealed face and pulls the carried aspect. One delivery per task.
 */
public final class EssentiaFillBehavior implements ISealBehavior {
    private static final int STAGGER = 47;
    private static final int SCAN_PERIOD = 20;
    private int ticks = System.identityHashCode(this) % STAGGER;
    private int pendingTask = Integer.MIN_VALUE;

    @Override
    public void tick(ServerLevel level, ISealEntity seal) {
        if (this.ticks++ % SCAN_PERIOD == 0) {
            Task pending = TaskBoard.of(level).find(this.pendingTask);
            if (pending == null || pending.isClaimed() || pending.isEnded() || pending.isCompleted()) {
                this.offerWork(level, seal);
            }
        }
    }

    private void offerWork(ServerLevel level, ISealEntity seal) {
        Task task = Task.atBlock(seal.pos(), seal.pos().pos());
        task.setPriority(seal.priority());
        GolemDispatch.postTask(level, task);
        this.pendingTask = task.id();
    }

    @Override
    public void onTaskStarted(ServerLevel level, ISealEntity seal, IGolemAPI golem, Task task) {
        if (!seal.isStoppedByRedstone(level)) {
            this.offerWork(level, seal);
        }
    }

    @Override
    public boolean canPerform(ISealEntity seal, IGolemAPI golem, Task task) {
        CarriedEssentia carried = CarriedEssentia.get(golem.asEntity());
        return carried != null && EssentiaSpots.planDelivery(golem.level(), seal.pos(), carried.aspect()) != null;
    }

    @Override
    public boolean completeTask(ServerLevel level, ISealEntity seal, IGolemAPI golem, Task task) {
        CarriedEssentia carried = CarriedEssentia.get(golem.asEntity());
        if (carried != null) {
            EssentiaSpots.Delivery delivery = EssentiaSpots.planDelivery(level, seal.pos(), carried.aspect());
            if (delivery != null) {
                int given = delivery.insert().applyAsInt(carried.amount());
                if (given > 0) {
                    CarriedEssentia.set(golem.asEntity(), carried.aspect(), carried.amount() - given);
                    EssentiaDrawBehavior.handlingSound(golem, 1.0F);
                    golem.grantRankExperience(1);
                    golem.animateSwing();
                }
            }
        }
        task.end();
        return true;
    }
}
