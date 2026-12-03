// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.horizons.tenancy;

import com.leclowndu93150.thaumaturge.api.damagesource.TTDamageTypes;
import dev.movingcastle.castlelib.combat.dodge.DodgeEvent;
import dev.movingcastle.castlelib.combat.poise.StaggerEvent;
import dev.movingcastle.castlelib.combat.stagger.StaggerGates;
import dev.movingcastle.castlelib.physiology.PhysiologyTuning;
import dev.movingcastle.castlelib.physiology.Respike;
import dev.movingcastle.castlelib.physiology.ThreatSet;
import dev.movingcastle.thaumichorizons.item.SuicideInjectionItem;
import dev.movingcastle.thaumichorizons.self.SelfConfig;
import dev.movingcastle.thaumichorizons.self.SelfData;
import dev.movingcastle.thaumichorizons.self.SelfInfusions;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * The triggers of the seven hint entries (H9-2b). Event-fed, server side, joined members only; nothing ticks. Each hint is taught once
 * ({@link Tenancy#teach}, {@link Tenancy#teachDeath}). The one piece of transient state is the struck-mid-dodge count.
 */
public final class Hints {
    /** A hit this soon after a dodge began counts as struck mid-dodge. */
    public static final int MID_DODGE_TICKS = 10;
    /** Hits of that kind in one fight that teach the hint. */
    public static final int MID_DODGE_HITS = 3;

    private static final class Dodging {
        long lastDodge = Long.MIN_VALUE;
        int count;
        long lastCounted = Long.MIN_VALUE;
        boolean seen;
    }

    /** Per player, transient, never saved; dropped at logout. */
    private static final Map<UUID, Dodging> DODGING = new HashMap<>();

    private Hints() {
    }

    private static boolean member(Entity e) {
        return e instanceof ServerPlayer p && Tenancy.get(p).joined();
    }

    // ------------------------------------------------------------------ struck mid-dodge

    @SubscribeEvent
    public static void onDodge(DodgeEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && member(player) && !Tenancy.get(player).hints().contains(Tenancy.HINT_STRUCK_MID_DODGE)) {
            DODGING.computeIfAbsent(player.getUUID(), k -> new Dodging()).lastDodge = player.level().getGameTime();
        }
    }

    /** A hit that lands (not negated, so this event exists) from a qualified threat within {@link #MID_DODGE_TICKS} of a dodge. */
    @SubscribeEvent
    public static void onHit(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getNewDamage() <= 0f) {
            return;
        }
        Dodging d = DODGING.get(player.getUUID());
        Entity attacker = event.getSource().getEntity();
        if (d == null || attacker == null || !member(player) || !Respike.qualified(player, attacker)) {
            return;
        }
        long now = player.level().getGameTime();
        if (d.lastDodge == Long.MIN_VALUE || now - d.lastDodge > MID_DODGE_TICKS || now < d.lastDodge) {
            return;
        }
        // one fight: the count starts again once the fight flag has dropped, or after a quiet gap
        boolean quietGap = d.lastCounted != Long.MIN_VALUE && now - d.lastCounted > PhysiologyTuning.FIGHT_TICKS;
        if (ThreatSet.inFight(player.getUUID()) && !quietGap) {
            d.seen = true;
        } else if (d.seen || quietGap) {
            d.seen = false;
            d.count = 0;
        }
        d.lastCounted = now;
        d.lastDodge = Long.MIN_VALUE;   // one dodge counts once
        if (++d.count >= MID_DODGE_HITS) {
            DODGING.remove(player.getUUID());
            Tenancy.teach(player, Tenancy.HINT_STRUCK_MID_DODGE);
        }
    }

    // ------------------------------------------------------------------ tainted while warded

    /** A taint hit the Silverwood Heart turned away (it cancels in {@code SelfInfusions.onHurt}; this reads the cancel after it). */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onIncoming(LivingIncomingDamageEvent event) {
        if (event.isCanceled() && event.getEntity() instanceof ServerPlayer player && event.getSource().is(TTDamageTypes.TAINT)
                && member(player) && SelfInfusions.has(player, SelfInfusions.SILVER)) {
            Tenancy.teach(player, Tenancy.HINT_TAINTED_WARDED);
        }
    }

    /** A taint effect landing on a player who has the Heart seated. */
    @SubscribeEvent
    public static void onEffect(MobEffectEvent.Added event) {
        if (event.getEntity() instanceof ServerPlayer player && SelfInfusions.isTaintEffect(event.getEffectInstance().getEffect())
                && member(player) && SelfInfusions.has(player, SelfInfusions.SILVER)) {
            Tenancy.teach(player, Tenancy.HINT_TAINTED_WARDED);
        }
    }

    // ------------------------------------------------------------------ staggered by a boss

    /** Tests set this to make one entity type count as a boss (Castle Lib's boss tag ships empty); null = the tag only. */
    public static volatile net.minecraft.world.entity.EntityType<?> testBoss;

    /**
     * Castle Lib's boss tag, or the common {@code c:bosses} tag that NeoForge and most boss mods fill (Castle Lib's ships empty,
     * so without the common tag no boss would ever teach this hint).
     */
    private static boolean isBoss(net.minecraft.world.entity.EntityType<?> type) {
        return type.is(Respike.BOSS) || type.is(net.neoforged.neoforge.common.Tags.EntityTypes.BOSSES) || type == testBoss;
    }

    @SubscribeEvent
    public static void onStagger(StaggerEvent event) {
        if (event.getTarget() instanceof ServerPlayer player && event.getAttacker() != null && isBoss(event.getAttacker().getType())
                && member(player)) {
            Tenancy.teach(player, Tenancy.HINT_STAGGERED_BY_BOSS);
        }
    }

    // ------------------------------------------------------------------ deaths

    /** The player whose death event is in flight and who was staggered when it began (set at HIGHEST, read and cleared at NORMAL). */
    private static volatile UUID staggeredAtDeath;

    /**
     * Castle Lib's {@code Poise.onDeath} (NORMAL) drops the stagger, and its order against our NORMAL handler is not fixed, so the
     * stagger is read first, at HIGHEST, before anything has run.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void beforeDeath(LivingDeathEvent event) {
        staggeredAtDeath = event.getEntity() instanceof ServerPlayer p && StaggerGates.isStaggered(p) ? p.getUUID() : null;
    }

    /**
     * Death hints, read from the damage source on the event. NORMAL: after {@code SoulDeath} (HIGH, may cancel the death) and before
     * {@code SelfInfusions.onDeath} (LOW, which empties the tumor).
     */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        boolean wasStaggered = player.getUUID().equals(staggeredAtDeath);
        staggeredAtDeath = null;
        if (event.isCanceled() || !member(player)) {
            return;
        }
        DamageSource source = event.getSource();
        if (fullTumor(player, source)) {
            Tenancy.teachDeath(player, Tenancy.CAUSE_FULL_TUMOR);
        }
        Entity attacker = source.getEntity();
        if (attacker != null && wasStaggered && Respike.qualified(player, attacker)) {
            Tenancy.teachDeath(player, Tenancy.CAUSE_STAGGERED);
        }
        if (source.is(TTDamageTypes.TAINT) || source.is(TTDamageTypes.DISSOLVE)) {
            Tenancy.teachDeath(player, Tenancy.CAUSE_TAINT);
        }
        if (source.is(TTDamageTypes.TENTACLE) || source.is(TTDamageTypes.ELDRITCH_SPELL)) {
            Tenancy.teachDeath(player, Tenancy.CAUSE_ELDRITCH);
        }
    }

    /** The tumor holds its capacity, and the death is not a fall, {@code /kill}, the void or Horizons' own suicide injection. */
    static boolean fullTumor(ServerPlayer player, DamageSource source) {
        if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)
                || source.is(SuicideInjectionItem.SUICIDE)) {
            return false;
        }
        int capacity = SelfConfig.tumorCapacity();
        SelfData s = SelfInfusions.data(player);
        return capacity > 0 && s.tumorWarp() + s.tumorWarpTemp() + s.tumorWarpPermanent() >= capacity;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        DODGING.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        DODGING.clear();
    }

    /** Test hook: forgets the dodge counts. */
    public static void clearDodging() {
        DODGING.clear();
    }
}
