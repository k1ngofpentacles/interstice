package dev.movingcastle.interstice.ports.concilium.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.movingcastle.interstice.ports.concilium.client.FaeWardView;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * lq-247, client only: the one place vanilla makes a living thing's effect swirls is {@code LivingEntity.tickEffects}, and no event
 * surrounds it. The swirl is skipped when {@link FaeWardView#hides} says so: the local player, first person, a fae's ward. Everything
 * else passes through untouched. {@code require = 0}: if the call moves, the swirls simply stay.
 */
@Mixin(LivingEntity.class)
public abstract class OwnWardSwirlMixin {
    @WrapWithCondition(method = "tickEffects", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private boolean interstice$skipOwnWardSwirl(Level level, ParticleOptions particle, double x, double y, double z, double dx, double dy,
            double dz) {
        return !FaeWardView.hides((LivingEntity) (Object) this, particle);
    }
}
