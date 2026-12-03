// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.gadomancy.client;

import net.neoforged.neoforge.common.NeoForge;

/** Client-only setup of the Gadomancy port content, reached from {@code GadomancyContent.init} behind a dist check. */
public final class GadomancyClient {
    private GadomancyClient() {
    }

    public static void init() {
        // The golem carry renderer's fallback pass; it draws nothing once the golem renderer mixin takes the jar.
        NeoForge.EVENT_BUS.addListener(GolemCarryRenderer::onRender);
    }
}
