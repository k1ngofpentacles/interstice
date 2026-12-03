// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy.registry;

import com.leclowndu93150.thaumaturge.api.golems.seals.SealType;
import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.gadomancy.golem.EssentiaDrawBehavior;
import dev.movingcastle.interstice.ports.gadomancy.golem.EssentiaFillBehavior;
import dev.movingcastle.interstice.ports.gadomancy.golem.EssentiaSpots;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * G3-E1: golem seals on the host's seal registry ({@code thaumaturge:seal}) under our namespace (the pattern of Concilium's
 * {@code TCSeals}). The pair stands in for the original's one Alchemy golem core: Draw is the golem's home, Fill is the golem bell's
 * marker (decisions Q1 a, Q5 a). No filter slot (the original core had none: jar labels choose the aspect) and no required or
 * forbidden traits (any golem, as the original). The default in-world icon is {@code textures/item/seal_<path>.png}.
 *
 * <p>The host's {@code SealPlacements.CONTAINER} accepts only blocks with an item handler, so these use their own placement rules
 * ({@link EssentiaSpots#givesEssentia} and {@link EssentiaSpots#acceptsEssentia}).
 */
public final class GSeals {
    public static final DeferredRegister<SealType> SEALS = DeferredRegister.create(SealType.REGISTRY_KEY, Interstice.MODID);

    public static final DeferredHolder<SealType, SealType> ESSENTIA_DRAW = SEALS.register("essentia_draw",
            () -> SealType.builder(EssentiaDrawBehavior::new)
                    .placement((level, pos, face) -> EssentiaSpots.givesEssentia(level, pos, face))
                    .placer(GItems.SEAL_ESSENTIA_DRAW)
                    .build());

    public static final DeferredHolder<SealType, SealType> ESSENTIA_FILL = SEALS.register("essentia_fill",
            () -> SealType.builder(EssentiaFillBehavior::new)
                    .placement((level, pos, face) -> EssentiaSpots.acceptsEssentia(level, pos, face))
                    .placer(GItems.SEAL_ESSENTIA_FILL)
                    .build());

    private GSeals() {
    }
}
