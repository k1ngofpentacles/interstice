package dev.movingcastle.interstice.ports.concilium.item;

import dev.movingcastle.interstice.ports.concilium.registry.CEffects;
import dev.movingcastle.thaumicconcilium.item.CrimsonDagger;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * The stun's teeth, moved from Thaumic Concilium's {@code DaggerEvents} (split, 2026-12-03; the Crimson Blood drop stays there).
 * Stun: a stunned creature's damage is cancelled, so arrows and spells it still looses do nothing. Registered from
 * {@code ConciliumContent.init}. Also the dagger's tooltip, which was the item's own {@code appendHoverText}.
 */
public final class DaggerEvents {
    private DaggerEvents() {
    }

    /**
     * A stunned mob cannot take a target. Clearing it in the effect tick alone is not enough: the target goals run later
     * in the same tick and set it again, so a stunned archer still aimed (the pack test caught it).
     */
    @SubscribeEvent
    public static void onChangeTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() != null && event.getEntity().hasEffect(CEffects.STUNNED)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker.hasEffect(CEffects.STUNNED)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().getItem() instanceof CrimsonDagger) {
            event.getToolTip().add(Component.translatable("interstice.tooltip.crimson_dagger").withStyle(ChatFormatting.DARK_RED));
        }
    }
}
