// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy.golem;

import com.leclowndu93150.thaumaturge.api.aspect.Aspects;
import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.api.aspect.IAspectContainer;
import com.leclowndu93150.thaumaturge.api.essentia.EssentiaAccess;
import com.leclowndu93150.thaumaturge.api.essentia.IEssentiaConduit;
import com.leclowndu93150.thaumaturge.api.golems.seals.SealPos;
import com.leclowndu93150.thaumaturge.content.essentia.jar.AbstractBlockEntityJar;
import com.leclowndu93150.thaumaturge.content.essentia.jar.BlockEntityJarVoid;
import com.leclowndu93150.thaumaturge.content.essentia.smeltery.BlockEntityAlembic;
import dev.movingcastle.gadomancy.jar.GadoJarEntity;
import dev.movingcastle.gadomancy.jar.JarKind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import javax.annotation.Nullable;

/**
 * What the Essentia Draw and Essentia Fill seals may take from and give to (decision Q4 a: Thaumcraft 4's behaviour, re-implemented).
 *
 * <p><b>Draw</b> (Thaumcraft 4's behaviour, re-implemented: its {@code AIEssentiaGather}): the sealed block when it is a jar or any conduit that releases on the sealed
 * face (reservoirs, tubes' ends); then the alembic stack: of the alembics from five above down to the sealed block (gaps allowed), the fullest.
 * <b>Fill</b> (Thaumcraft 4's behaviour, re-implemented: its {@code GolemHelper.findJarWithRoom}): a sealed jar brings in every jar connected to it (six-way flood fill,
 * capped at {@link #JAR_CAP}), and the target is chosen by Thaumcraft 4's tier order, re-implemented; a sealed block that is not a jar is a conduit that
 * receives on the sealed face and pulls the carried aspect.
 *
 * <p>Nothing here ticks: the seals ask these questions on their 20-tick scan and when a golem picks the task.
 */
public final class EssentiaSpots {
    /** Original {@code getConnectedJars} had no cap (recursion); a flood fill past this many jars stops (brief). */
    public static final int JAR_CAP = 64;
    /** Alembics above the sealed block the Draw seal reads (original: the whole stack up to 5). */
    public static final int ALEMBIC_REACH = 5;
    /** Original: a void jar's distance counted as if it were this much farther (its own golem range squared, 16 x 16). */
    private static final double VOID_PENALTY = 256.0;

    private EssentiaSpots() {
    }

    // ---------------------------------------------------------------- Draw

    /** One source holding essentia; {@link #take} removes up to the asked amount and returns what it removed (all or nothing). */
    public record Source(ResourceKey<IAspect> key, Holder<IAspect> aspect, int amount, IntUnaryOperator take) {
    }

    /**
     * The first source at the sealed spot that holds essentia (of {@code want}, when given), or null. The sealed block first, then
     * the alembics above it, top first.
     */
    @Nullable
    public static Source findSource(Level level, SealPos at, @Nullable ResourceKey<IAspect> want) {
        if (!(level.getBlockEntity(at.pos()) instanceof BlockEntityAlembic)) {
            Source here = sourceAt(level, at.pos(), at.face(), want);
            if (here != null) {
                return here;
            }
        }
        // Original AIEssentiaGather: every alembic from 5 above down to the sealed block itself, gaps allowed; the fullest one
        // that matches wins, a tie keeps the higher one.
        Source best = null;
        for (int i = ALEMBIC_REACH; i >= 0; i--) {
            BlockPos p = at.pos().above(i);
            if (level.getBlockEntity(p) instanceof BlockEntityAlembic) {
                Source s = sourceAt(level, p, Direction.UP, want);
                if (s != null && (best == null || s.amount() > best.amount())) {
                    best = s;
                }
            }
        }
        return best;
    }

    @Nullable
    private static Source sourceAt(Level level, BlockPos pos, Direction face, @Nullable ResourceKey<IAspect> want) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof AbstractBlockEntityJar jar) {
            return single(level, jar.aspectKey(), jar.amount(), want, (IAspectContainer) jar);
        }
        if (be instanceof BlockEntityAlembic alembic) {
            return single(level, alembic.aspectKey(), alembic.amount(), want, alembic);
        }
        IEssentiaConduit conduit = EssentiaAccess.conduit(level, pos, face);
        if (conduit == null || !conduit.releasesOn(face)) {
            return null;
        }
        Holder<IAspect> held = conduit.heldAspect(face);
        int amount = conduit.heldAmount(face);
        if (held == null || amount <= 0 || held.unwrapKey().isEmpty()) {
            return null;
        }
        ResourceKey<IAspect> key = held.unwrapKey().get();
        if (want != null && !want.equals(key)) {
            return null;
        }
        return new Source(key, held, amount, n -> conduit.extract(held, n, face, false));
    }

    @Nullable
    private static Source single(Level level, @Nullable ResourceKey<IAspect> key, int amount, @Nullable ResourceKey<IAspect> want,
                                 IAspectContainer container) {
        if (key == null || amount <= 0 || (want != null && !want.equals(key))) {
            return null;
        }
        Holder<IAspect> holder = Aspects.resolve(level, key);
        if (holder == null) {
            return null;
        }
        return new Source(key, holder, amount, n -> container.drain(holder, n) ? n : 0);
    }

    // ---------------------------------------------------------------- Fill

    /** A place to deliver to; {@link #insert} gives the carried essentia and returns how much was accepted. */
    public record Delivery(BlockPos pos, IntUnaryOperator insert) {
    }

    /** The face of a jar its lid is on: up for a host jar, the face away from the wall for a sticky or mirrored one (G3-1). */
    public static Direction lid(AbstractBlockEntityJar jar) {
        return jar instanceof GadoJarEntity g ? g.top() : Direction.UP;
    }

    public static boolean isVoid(AbstractBlockEntityJar jar) {
        return jar instanceof BlockEntityJarVoid || (jar instanceof GadoJarEntity g && g.kind() == JarKind.VOID);
    }

    /** Whether a seal of the Fill kind may sit here: a jar, or a block with a conduit that receives on the sealed face. */
    public static boolean acceptsEssentia(Level level, BlockPos pos, Direction face) {
        if (level.getBlockEntity(pos) instanceof AbstractBlockEntityJar) {
            return true;
        }
        IEssentiaConduit conduit = EssentiaAccess.conduit(level, pos, face);
        return conduit != null && conduit.receivesOn(face);
    }

    /** Whether a seal of the Draw kind may sit here: a source at the sealed face, or one with alembics above it. */
    public static boolean givesEssentia(Level level, BlockPos pos, Direction face) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof AbstractBlockEntityJar || be instanceof BlockEntityAlembic) {
            return true;
        }
        IEssentiaConduit conduit = EssentiaAccess.conduit(level, pos, face);
        if (conduit != null && conduit.releasesOn(face)) {
            return true;
        }
        for (int i = 1; i <= ALEMBIC_REACH; i++) {
            if (level.getBlockEntity(pos.above(i)) instanceof BlockEntityAlembic) {
                return true;
            }
        }
        return false;
    }

    /**
     * Where a golem carrying {@code key} would deliver at this Fill seal, or null when nothing here takes it. A sealed jar plus every
     * jar connected to it, picked by Thaumcraft 4's tier order, re-implemented (nearest to the sealed block within a tier, void jars as if farther).
     */
    @Nullable
    public static Delivery planDelivery(Level level, SealPos at, ResourceKey<IAspect> key) {
        Holder<IAspect> aspect = Aspects.resolve(level, key);
        if (aspect == null) {
            return null;
        }
        if (level.getBlockEntity(at.pos()) instanceof AbstractBlockEntityJar) {
            AbstractBlockEntityJar best = bestJar(level, at.pos(), key, aspect);
            if (best == null) {
                return null;
            }
            return new Delivery(best.getBlockPos(), n -> n - best.fill(aspect, n));
        }
        IEssentiaConduit conduit = EssentiaAccess.conduit(level, at.pos(), at.face());
        if (conduit == null || !conduit.receivesOn(at.face()) || !conduit.pull(at.face()).accepts(aspect)) {
            return null;
        }
        if (conduit.insert(aspect, 1, at.face(), true) <= 0) {
            return null;
        }
        return new Delivery(at.pos(), n -> conduit.insert(aspect, n, at.face(), false));
    }

    /** The jars connected to the one at {@code start} (itself included), by a six-way flood fill capped at {@link #JAR_CAP}. */
    public static List<AbstractBlockEntityJar> connectedJars(Level level, BlockPos start) {
        Map<BlockPos, AbstractBlockEntityJar> found = new LinkedHashMap<>();
        List<BlockPos> open = new ArrayList<>();
        open.add(start);
        while (!open.isEmpty() && found.size() < JAR_CAP) {
            BlockPos p = open.remove(open.size() - 1);
            if (found.containsKey(p) || !(level.getBlockEntity(p) instanceof AbstractBlockEntityJar jar)) {
                continue;
            }
            found.put(p.immutable(), jar);
            for (Direction d : Direction.values()) {
                open.add(p.relative(d));
            }
        }
        return new ArrayList<>(found.values());
    }

    /** Thaumcraft 4's seven tiers, re-implemented (the first tier with a candidate wins), then the nearest to the sealed block in that tier. */
    @Nullable
    static AbstractBlockEntityJar bestJar(Level level, BlockPos sealed, ResourceKey<IAspect> key, Holder<IAspect> aspect) {
        List<AbstractBlockEntityJar> candidates = new ArrayList<>();
        for (AbstractBlockEntityJar jar : connectedJars(level, sealed)) {
            if (jar.roomFor(aspect, lid(jar)) > 0) {
                candidates.add(jar);
            }
        }
        int bestTier = Integer.MAX_VALUE;
        AbstractBlockEntityJar best = null;
        double bestDist = Double.MAX_VALUE;
        for (AbstractBlockEntityJar jar : candidates) {
            int tier = tier(jar, key);
            if (tier == 0) {
                continue;
            }
            double d = jar.getBlockPos().distSqr(sealed) + (isVoid(jar) ? VOID_PENALTY : 0.0);
            if (tier < bestTier || (tier == bestTier && d < bestDist)) {
                bestTier = tier;
                bestDist = d;
                best = jar;
            }
        }
        return best;
    }

    /**
     * Original {@code findJarWithRoom} order, 1 first; 0 = not a candidate. 1 labelled, matching, partly full; 2 labelled, empty;
     * 3 labelled void, full, matching; 4 unlabelled, matching, partly full; 5 unlabelled, empty, not void; 6 unlabelled void holding
     * the aspect; 7 unlabelled void, empty.
     */
    static int tier(AbstractBlockEntityJar jar, ResourceKey<IAspect> key) {
        boolean labelled = jar.aspectFilterKey() != null;
        boolean voidJar = isVoid(jar);
        boolean holdsKey = jar.aspectKey() != null && jar.aspectKey().equals(key);
        boolean empty = jar.aspectKey() == null || jar.amount() == 0;
        boolean partly = holdsKey && jar.amount() > 0 && jar.amount() < jar.capacity();
        boolean full = jar.amount() >= jar.capacity();
        if (labelled) {
            if (partly) {
                return 1;
            }
            if (empty) {
                return 2;
            }
            return voidJar && full && holdsKey ? 3 : 0;
        }
        if (partly) {
            return 4;
        }
        if (empty && !voidJar) {
            return 5;
        }
        if (voidJar && holdsKey) {
            return 6;
        }
        return voidJar && empty ? 7 : 0;
    }
}
