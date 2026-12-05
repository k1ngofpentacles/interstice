package dev.movingcastle.interstice.client;

import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.client.anim.StepBodyEase;
import dev.movingcastle.interstice.client.anim.StepPose;
import dev.movingcastle.interstice.client.anim.StepTracker;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/** Client-only setup, reached from {@code Interstice} behind a dist check. */
public final class IntersticeClient {
    private IntersticeClient() {
    }

    public static void init() {
        StepTracker.init();
        StepBodyEase.init();
        StepPose.register();
        // the step-up keys load with the resources at startup and again on every resource reload
        ModList.get().getModContainerById(Interstice.MODID).ifPresent(c -> {
            var bus = c.getEventBus();
            if (bus != null) bus.addListener(RegisterClientReloadListenersEvent.class,
                    e -> e.registerReloadListener(new StepPose()));
            if (bus != null) dev.movingcastle.interstice.fluxbrain.client.FluxbrainClient.init(bus);
        });
    }
}
