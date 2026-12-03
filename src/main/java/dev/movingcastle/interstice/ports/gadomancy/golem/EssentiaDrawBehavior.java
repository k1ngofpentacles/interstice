// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy.golem;

import com.leclowndu93150.thaumaturge.api.golems.GolemDispatch;
import com.leclowndu93150.thaumaturge.api.golems.IGolemAPI;
import com.leclowndu93150.thaumaturge.api.golems.seals.ISealBehavior;
import com.leclowndu93150.thaumaturge.api.golems.seals.ISealEntity;
import com.leclowndu93150.thaumaturge.api.golems.tasks.Task;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * Essentia Draw seal (original: the Alchemy golem core's gather, {@code AIEssentiaGather}, sited by the golem's home). Every 20 ticks,
 * while the sealed spot holds essentia, it posts a short task at the sealed block (the host's Empty seal does the same for items). A
 * golem with empty hands that carries nothing, or carries the same aspect with room left, takes {@code min(available, room)}.
 * The sources are in {@link EssentiaSpots#findSource}.
 *
 * <p>Original timings: the golem waited a second after finding a source. The host's {@code Task} has no delay field, so the scan
 * period (20 ticks) is the only pause; see the notes.
 */
public final class EssentiaDrawBehavior implements ISealBehavior {
    private static final int STAGGER = 41;
    private static final int SCAN_PERIOD = 20;
    private static final int TASK_LIFESPAN = 5;
    private int ticks = System.identityHashCode(this) % STAGGER;

    @Override
    public void tick(ServerLevel level, ISealEntity seal) {
        if (this.ticks++ % SCAN_PERIOD != 0) {
            return;
        }
        if (EssentiaSpots.findSource(level, seal.pos(), null) != null) {
            Task task = Task.atBlock(seal.pos(), seal.pos().pos());
            task.setPriority(seal.priority());
            task.setLife(TASK_LIFESPAN);
            GolemDispatch.postTask(level, task);
        }
    }

    @Override
    public boolean canPerform(ISealEntity seal, IGolemAPI golem, Task task) {
        if (!handsEmpty(golem)) {
            return false;
        }
        CarriedEssentia carried = CarriedEssentia.get(golem.asEntity());
        if (carried != null && carried.amount() >= EssentiaCarry.limit(golem)) {
            return false;
        }
        return EssentiaSpots.findSource(golem.level(), seal.pos(), carried == null ? null : carried.aspect()) != null;
    }

    @Override
    public boolean completeTask(ServerLevel level, ISealEntity seal, IGolemAPI golem, Task task) {
        task.end();
        if (!handsEmpty(golem)) {
            return true;
        }
        CarriedEssentia carried = CarriedEssentia.get(golem.asEntity());
        int room = EssentiaCarry.limit(golem) - (carried == null ? 0 : carried.amount());
        if (room <= 0) {
            return true;
        }
        EssentiaSpots.Source source = EssentiaSpots.findSource(level, seal.pos(), carried == null ? null : carried.aspect());
        if (source == null) {
            return true;
        }
        int taken = source.take().applyAsInt(Math.min(source.amount(), room));
        if (taken > 0) {
            CarriedEssentia.set(golem.asEntity(), source.key(), (carried == null ? 0 : carried.amount()) + taken);
            handlingSound(golem, 1.0F);
            golem.animateSwing();
        }
        return true;
    }

    /** Both hands (the second only with the hauler trait) hold nothing. */
    static boolean handsEmpty(IGolemAPI golem) {
        for (ItemStack held : golem.hands().contents()) {
            if (!held.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** The host's handling sound (the item pickup pop, quiet, wobbled pitch); the original used a water splash. */
    static void handlingSound(IGolemAPI golem, float octave) {
        RandomSource random = golem.level().getRandom();
        golem.asEntity().playSound(SoundEvents.ITEM_PICKUP, 0.125F, ((random.nextFloat() - random.nextFloat()) * 0.7F + 1.0F) * octave);
    }
}
