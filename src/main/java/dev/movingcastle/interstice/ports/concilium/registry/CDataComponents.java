package dev.movingcastle.interstice.ports.concilium.registry;

import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.concilium.fae.TallyKnot;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Tally Knot's data component, moved from Thaumic Concilium's {@code TCDataComponents} (split, 2026-12-03). */
public final class CDataComponents {
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Interstice.MODID);

    /** C4c: a Tally Knot's (or Cut Thread's) owner, serial and clocks. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TallyKnot.Knot>> KNOT =
            COMPONENTS.registerComponentType("knot", b -> b.persistent(TallyKnot.Knot.CODEC)
                    .networkSynchronized(TallyKnot.Knot.STREAM_CODEC));

    private CDataComponents() {
    }
}
