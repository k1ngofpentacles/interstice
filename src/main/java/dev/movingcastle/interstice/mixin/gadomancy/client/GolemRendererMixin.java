// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.mixin.gadomancy.client;

import com.leclowndu93150.thaumaturge.client.golem.GolemRenderState;
import com.leclowndu93150.thaumaturge.client.golem.GolemRenderer;
import com.leclowndu93150.thaumaturge.content.golem.EntityThaumaturgeGolem;
import dev.movingcastle.interstice.ports.gadomancy.GadomancyState;
import dev.movingcastle.interstice.ports.gadomancy.client.GolemCarryRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * G3-E1 look: a golem carrying essentia holds its jar. The host raises a golem's arms and draws the held item only from its render
 * state's {@code holdingItem} / {@code heldItem}, which its private {@code build} fills from the main hand alone; no event or API
 * reaches that state. So when the main hand is empty and the golem carries essentia, the state is given the filled jar: the host's
 * own model takes its carry pose (arms up, walk-with-item animation) and the host draws the jar in the hands.
 *
 * <p>Optional ({@code interstice.gadomancy.client.mixins.json}: not required, {@code defaultRequire} 0): if a host update moves the target,
 * {@link GolemCarryRenderer} falls back to drawing the jar in front of the golem itself.
 */
@Mixin(value = GolemRenderer.class, remap = false)
public abstract class GolemRendererMixin {
    @Inject(method = "build", at = @At("RETURN"), remap = false)
    private static void gadomancy$carriedJar(EntityThaumaturgeGolem entity, float partialTick, int light,
            CallbackInfoReturnable<GolemRenderState> cir) {
        if (!GadomancyState.loaded) {
            return; // Gadomancy absent: touch nothing
        }
        GolemCarryRenderer.hostDraws = true;
        GolemRenderState state = cir.getReturnValue();
        if (state == null || state.holdingItem) {
            return;
        }
        ItemStack jar = GolemCarryRenderer.jarOf(entity);
        if (!jar.isEmpty()) {
            state.holdingItem = true;
            state.heldItem = jar;
            state.heldItemIsBlock = true;
        }
    }
}
