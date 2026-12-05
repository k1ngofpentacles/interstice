package dev.movingcastle.interstice.fluxbrain.gland.aero;

import dev.eriksonn.aeronautics.content.blocks.hot_air.lifting_gas.LiftingGasType;
import net.minecraft.network.chat.Component;

/**
 * Flux Gas, Interstice's own Create Aeronautics lifting gas (decisions.md:857). Filling and emptying time and responsiveness are
 * hot air's (DefaultLiftingGas.java: 180, 180, 5.0, 0.05); only the strength differs, set so a hull's filled halls lift it.
 * Reached only through {@link FluxGases}, which is registered only when Aeronautics is loaded.
 */
public final class FluxGas implements LiftingGasType {
    /**
     * PROVISIONAL(hull-lift): lift per gas cell (hot air: 1.5). Tuned so the 28 hull with its halls filled lifts about 1.2 of its
     * mass; the 36 and 48 reach about 1.2 by fewer filled cells (FluxGlandLift.OUTPUT).
     */
    public static final double STRENGTH = 9.0;

    @Override
    public Component getName() {
        return Component.translatable("interstice.lifting_gas.flux");
    }

    @Override
    public double getFillingTime() {
        return 180.0;
    }

    @Override
    public double getEmptyingTime() {
        return 180.0;
    }

    @Override
    public double getLiftStrength() {
        return STRENGTH;
    }

    @Override
    public double getResponsivenessAdjustmentFactor() {
        return 5.0;
    }

    @Override
    public double getResponsivenessAdjustmentRange() {
        return 0.05;
    }
}
