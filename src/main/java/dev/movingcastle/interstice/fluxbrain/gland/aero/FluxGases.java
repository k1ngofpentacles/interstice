package dev.movingcastle.interstice.fluxbrain.gland.aero;

import dev.eriksonn.aeronautics.content.blocks.hot_air.lifting_gas.LiftingGasType;
import dev.eriksonn.aeronautics.index.AeroRegistries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registers {@code interstice:flux} in Aeronautics' registry {@code aeronautics:lifting_gas_type}
 * (AeroRegistries.java:24 Keys.LIFTING_GAS_TYPE; the registry is created by Aeronautics through Veil's RegistrationProvider.get,
 * AeroRegistries.java:11,17, which is a NeoForge registry, so a plain DeferredRegister on that key reaches it).
 * Called only when Aeronautics is loaded (FluxbrainRegistry.init), so Aeronautics classes are never loaded without it.
 */
public final class FluxGases {
    private static final DeferredRegister<LiftingGasType> GASES =
            DeferredRegister.create(AeroRegistries.Keys.LIFTING_GAS_TYPE, "interstice");
    public static final DeferredHolder<LiftingGasType, FluxGas> FLUX = GASES.register("flux", FluxGas::new);

    private FluxGases() {
    }

    public static void init(IEventBus modBus) {
        GASES.register(modBus);
    }
}
