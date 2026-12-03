package dev.movingcastle.interstice.mixin.client;

import dev.movingcastle.interstice.client.anim.StepTracker;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A0 first-person eye ease: after {@code Camera.setup} (Camera.java:47) lowers the eye by the part of a step the view has
 * not yet shown. One map lookup per frame when no step is active.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private Vec3 position;

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Inject(method = "setup", at = @At("TAIL"))
    private void interstice$stepEase(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick,
                                     CallbackInfo ci) {
        if (detached || entity != Minecraft.getInstance().player) return;
        double off = StepTracker.cameraOffset((net.minecraft.world.entity.LivingEntity) entity, partialTick);
        if (off != 0.0) setPosition(new Vec3(position.x, position.y + off, position.z));
    }
}
