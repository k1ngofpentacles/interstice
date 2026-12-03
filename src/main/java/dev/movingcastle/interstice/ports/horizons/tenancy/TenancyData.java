// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.horizons.tenancy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * The Second Tenancy's record on a soul (H9-1): whether the player has joined, the rank (0 none, 1 Lodger, 2 Tenant, 3 Keyholder),
 * hint entries met, death causes met, the four branch conditionings and steps (order Prompt, Sound, Wrought, Ledger), the creed
 * lines met (bit 0 = line 1 ... bit 5 = line 6) and whether the death lapse has been learned. H9-1 writes only {@code joined},
 * {@code rank} and {@code creedLines}; the rest is stored for H9-2. Copied to the new body on death, synced to its own player.
 */
public record TenancyData(boolean joined, int rank, Set<ResourceLocation> hints, Set<String> deathCauses, List<Float> conditioning,
                          List<Integer> steps, int creedLines, boolean learnedDeathLapse, List<Long> lastTrained, List<Float> peak,
                          String keyholderDeath) {
    public static final int BRANCHES = 4;
    public static final int CREED_LINES = 6;
    public static final int ALL_CREED_LINES = (1 << CREED_LINES) - 1;

    public static final TenancyData EMPTY = new TenancyData(false, 0, Set.of(), Set.of(), List.of(), List.of(), 0, false);

    /** The H9-2a shape, without {@code keyholderDeath}. */
    public TenancyData(boolean joined, int rank, Set<ResourceLocation> hints, Set<String> deathCauses, List<Float> conditioning,
                       List<Integer> steps, int creedLines, boolean learnedDeathLapse, List<Long> lastTrained, List<Float> peak) {
        this(joined, rank, hints, deathCauses, conditioning, steps, creedLines, learnedDeathLapse, lastTrained, peak, "");
    }

    /** The H9-1 shape, without the H9-2a training stamps (no stamp: nothing decays). */
    public TenancyData(boolean joined, int rank, Set<ResourceLocation> hints, Set<String> deathCauses, List<Float> conditioning,
                       List<Integer> steps, int creedLines, boolean learnedDeathLapse) {
        this(joined, rank, hints, deathCauses, conditioning, steps, creedLines, learnedDeathLapse, List.of(), List.of());
    }

    public static final Codec<TenancyData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.optionalFieldOf("joined", false).forGetter(TenancyData::joined),
            Codec.INT.optionalFieldOf("rank", 0).forGetter(TenancyData::rank),
            ResourceLocation.CODEC.listOf().optionalFieldOf("hints", List.of()).forGetter(d -> List.copyOf(d.hints)),
            Codec.STRING.listOf().optionalFieldOf("deathCauses", List.of()).forGetter(d -> List.copyOf(d.deathCauses)),
            Codec.FLOAT.listOf().optionalFieldOf("conditioning", List.of()).forGetter(TenancyData::conditioning),
            Codec.INT.listOf().optionalFieldOf("steps", List.of()).forGetter(TenancyData::steps),
            Codec.INT.optionalFieldOf("creedLines", 0).forGetter(TenancyData::creedLines),
            Codec.BOOL.optionalFieldOf("learnedDeathLapse", false).forGetter(TenancyData::learnedDeathLapse),
            Codec.LONG.listOf().optionalFieldOf("lastTrained", List.of()).forGetter(TenancyData::lastTrained),
            Codec.FLOAT.listOf().optionalFieldOf("peak", List.of()).forGetter(TenancyData::peak),
            Codec.STRING.optionalFieldOf("keyholderDeath", "").forGetter(TenancyData::keyholderDeath))
            .apply(i, (j, r, h, c, cond, st, cl, l, lt, pk, kd) -> new TenancyData(j, r, new LinkedHashSet<>(h), new LinkedHashSet<>(c), cond,
                    st, cl, l, lt, pk, kd)));

    /** The whole record, for the owning player's client. */
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<ResourceLocation>> RLS = ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<String>> STRS = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<Float>> FLOATS = ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list());
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<Integer>> INTS = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list());
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<Long>> LONGS = ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list());

    public static final StreamCodec<RegistryFriendlyByteBuf, TenancyData> SYNC_CODEC = StreamCodec.of(
            (buf, d) -> {
                buf.writeBoolean(d.joined);
                buf.writeVarInt(d.rank);
                RLS.encode(buf, List.copyOf(d.hints));
                STRS.encode(buf, List.copyOf(d.deathCauses));
                FLOATS.encode(buf, d.conditioning);
                INTS.encode(buf, d.steps);
                buf.writeVarInt(d.creedLines);
                buf.writeBoolean(d.learnedDeathLapse);
                LONGS.encode(buf, d.lastTrained);
                FLOATS.encode(buf, d.peak);
                buf.writeUtf(d.keyholderDeath);
            },
            buf -> new TenancyData(buf.readBoolean(), buf.readVarInt(), new LinkedHashSet<>(RLS.decode(buf)),
                    new LinkedHashSet<>(STRS.decode(buf)), FLOATS.decode(buf), INTS.decode(buf), buf.readVarInt(), buf.readBoolean(),
                    LONGS.decode(buf), FLOATS.decode(buf), buf.readUtf()));

    public TenancyData {
        keyholderDeath = keyholderDeath == null ? "" : keyholderDeath;
        lastTrained = Collections.unmodifiableList(new ArrayList<>(lastTrained));
        peak = Collections.unmodifiableList(new ArrayList<>(peak));
        hints = Collections.unmodifiableSet(new LinkedHashSet<>(hints));
        deathCauses = Collections.unmodifiableSet(new LinkedHashSet<>(deathCauses));
        conditioning = Collections.unmodifiableList(new ArrayList<>(conditioning));
        steps = Collections.unmodifiableList(new ArrayList<>(steps));
    }

    public boolean isEmpty() {
        return !joined && rank == 0 && hints.isEmpty() && deathCauses.isEmpty() && conditioning.stream().allMatch(f -> f == 0f)
                && steps.stream().allMatch(s -> s == 0) && creedLines == 0 && !learnedDeathLapse
                && lastTrained.stream().allMatch(t -> t == 0L) && peak.stream().allMatch(p -> p == 0f) && keyholderDeath.isEmpty();
    }

    public boolean hasCreedLine(int line) {
        return line >= 1 && line <= CREED_LINES && (creedLines & (1 << (line - 1))) != 0;
    }

    public TenancyData withJoined(int newRank) {
        return new TenancyData(true, newRank, hints, deathCauses, conditioning, steps, creedLines, learnedDeathLapse, lastTrained, peak, keyholderDeath);
    }

    public TenancyData withRank(int newRank) {
        return new TenancyData(joined, newRank, hints, deathCauses, conditioning, steps, creedLines, learnedDeathLapse, lastTrained, peak, keyholderDeath);
    }

    public TenancyData withHintsAndConditioning(Set<ResourceLocation> newHints, List<Float> newConditioning) {
        return new TenancyData(joined, rank, newHints, deathCauses, newConditioning, steps, creedLines, learnedDeathLapse, lastTrained, peak, keyholderDeath);
    }

    public TenancyData withCreedLines(int bits) {
        return new TenancyData(joined, rank, hints, deathCauses, conditioning, steps, bits, learnedDeathLapse, lastTrained, peak, keyholderDeath);
    }

    /** The counters, their peaks and the game time of each branch's last training (order Prompt, Sound, Wrought, Ledger). */
    public TenancyData withTraining(List<Float> newConditioning, List<Float> newPeak, List<Long> newLastTrained) {
        return new TenancyData(joined, rank, hints, deathCauses, newConditioning, steps, creedLines, learnedDeathLapse, newLastTrained, newPeak, keyholderDeath);
    }

    /** The hint entries and death causes met (H9-2b). */
    public TenancyData withHistory(Set<ResourceLocation> newHints, Set<String> newCauses, String newKeyholderDeath) {
        return new TenancyData(joined, rank, newHints, newCauses, conditioning, steps, creedLines, learnedDeathLapse, lastTrained, peak, newKeyholderDeath);
    }
}
