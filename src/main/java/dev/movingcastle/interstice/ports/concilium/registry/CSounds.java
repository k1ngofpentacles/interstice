package dev.movingcastle.interstice.ports.concilium.registry;

import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.concilium.ConciliumContent;
import dev.movingcastle.interstice.ports.concilium.fae.KnotCue;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Tally Knot's four cue sounds, moved from Thaumic Concilium's {@code TCSounds} (split, 2026-12-03). */
public final class CSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, Interstice.MODID);

    /** C4c part 4: the Tally Knot's four cue sounds (generated, quiet, about one second each). */
    public static final DeferredHolder<SoundEvent, SoundEvent> KNOT_ANSWER = register("knot_answer");
    public static final DeferredHolder<SoundEvent, SoundEvent> KNOT_THIN = register("knot_thin");
    public static final DeferredHolder<SoundEvent, SoundEvent> KNOT_CULT = register("knot_cult");
    public static final DeferredHolder<SoundEvent, SoundEvent> KNOT_EMPTY = register("knot_empty");

    /** The sound a Tally Knot cue makes. */
    public static SoundEvent knotSound(KnotCue cue) {
        return switch (cue) {
            case ANSWER -> KNOT_ANSWER.get();
            case THIN -> KNOT_THIN.get();
            case CULT -> KNOT_CULT.get();
            case EMPTY -> KNOT_EMPTY.get();
        };
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(ConciliumContent.id(name)));
    }

    private CSounds() {
    }
}
