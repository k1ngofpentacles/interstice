// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy;

/**
 * One flag with no dependencies, so the golem renderer mixin can ask whether Gadomancy's content is registered without touching a
 * Gadomancy, attachment or golem class. Set by {@link GadomancyContent#init}, which Ports calls only when Gadomancy is loaded.
 */
public final class GadomancyState {
    public static volatile boolean loaded;

    private GadomancyState() {
    }
}
