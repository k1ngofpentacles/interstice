package dev.movingcastle.interstice.ports.concilium.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

/**
 * lq-247 (the user, 2026-12-03: "Hide it from your own view"): the swirls of a ward a fae cast on you are not drawn in your own
 * first-person view, where they crossed the middle of the screen. Other players, and you in third person, still see them.
 *
 * <p>The ward is the host's terra Imbue, which is vanilla Resistance; its swirls are the effect particles every living thing sheds
 * ({@code LivingEntity.tickEffects}). The server tells the warded player when a fae casts it ({@code network/FaeWardPayload}); from
 * then until that Resistance runs out, {@code mixin/OwnWardSwirlMixin} asks {@link #hides} before the local player sheds a swirl.
 * Nothing ticks: the state is two numbers, read only when a swirl is about to be made.
 */
public final class FaeWardView {
    /** Ticks a ward may take to arrive after the cast (the projectile's flight). */
    private static final long FLIGHT_GRACE = 60L;

    private static long hideUntil = Long.MIN_VALUE;

    private FaeWardView() {
    }

    /** A fae has cast its ward at the local player. */
    public static void mark() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            hideUntil = mc.level.getGameTime() + FLIGHT_GRACE;
        }
    }

    /** True when this swirl is the fae ward's on the local player and the view is first person: it is then not made. */
    public static boolean hides(LivingEntity shedder, ParticleOptions particle) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (shedder != player || player == null || hideUntil == Long.MIN_VALUE) {
            return false;
        }
        long now = player.level().getGameTime();
        if (now > hideUntil) {
            hideUntil = Long.MIN_VALUE;
            return false;
        }
        MobEffectInstance ward = player.getEffect(MobEffects.DAMAGE_RESISTANCE);
        if (ward != null && !ward.isInfiniteDuration()) {
            hideUntil = Math.max(hideUntil, now + ward.getDuration());   // the ward has landed: hide for as long as it lasts
        }
        if (!mc.options.getCameraType().isFirstPerson() || !(particle instanceof ColorParticleOption swirl)
                || swirl.getType() != ParticleTypes.ENTITY_EFFECT) {
            return false;
        }
        int rgb = MobEffects.DAMAGE_RESISTANCE.value().getColor();
        return Math.round(swirl.getRed() * 255.0F) == (rgb >> 16 & 0xFF) && Math.round(swirl.getGreen() * 255.0F) == (rgb >> 8 & 0xFF)
                && Math.round(swirl.getBlue() * 255.0F) == (rgb & 0xFF);
    }
}
