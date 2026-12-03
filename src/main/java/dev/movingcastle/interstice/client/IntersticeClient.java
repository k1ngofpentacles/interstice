package dev.movingcastle.interstice.client;

/** Client-only setup, reached from {@code Interstice} behind a dist check. */
public final class IntersticeClient {
    private IntersticeClient() {
    }

    public static void init() {
        dev.movingcastle.interstice.client.anim.StepTracker.init();
    }
}
