package dev.movingcastle.interstice.ports.concilium.registry;

import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.ports.concilium.effect.BleedEffect;
import dev.movingcastle.interstice.ports.concilium.effect.StunnedEffect;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The dagger's mob effects, moved from Thaumic Concilium's {@code TCEffects} (split, 2026-12-03). */
public final class CEffects {
    public static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Interstice.MODID);

    /** Amplifier = counters - 1 (0..2). See {@link dev.movingcastle.interstice.ports.concilium.effect.Bleeding}. */
    public static final DeferredHolder<MobEffect, MobEffect> BLEED = EFFECTS.register("bleed", BleedEffect::new);
    public static final DeferredHolder<MobEffect, MobEffect> STUNNED = EFFECTS.register("stunned", StunnedEffect::new);

    private CEffects() {
    }
}
