package dev.movingcastle.interstice.ports.concilium.item;

import com.leclowndu93150.thaumaturge.registry.TTMobEffects;
import dev.movingcastle.interstice.ports.concilium.ConciliumContent;
import dev.movingcastle.interstice.ports.concilium.effect.Bleeding;
import dev.movingcastle.interstice.ports.concilium.integration.neovitae.NeoVitaeCut;
import dev.movingcastle.interstice.ports.concilium.registry.CEffects;
import dev.movingcastle.thaumicconcilium.api.DaggerHooks;
import dev.movingcastle.thaumicconcilium.item.CrimsonDagger;
import dev.movingcastle.thaumicconcilium.network.DaggerFxPayload;
import dev.movingcastle.thaumicconcilium.spell.ServerTasks;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/**
 * The Crimson Dagger's mechanics, moved from Thaumic Concilium's {@code CrimsonDagger} (split, 2026-12-03) and reaching the item
 * through {@link DaggerHooks}. User design 2026-11-21.
 *
 * <ul>
 *   <li><b>Right-click, held:</b> the raise. After {@link CrimsonDagger#RAISE_TICKS} it is raised; while it stays raised and the player has
 *       Thaumaturge's Death Gaze, crimson cultists within {@link #GAZE_RANGE} blocks in line of sight are stunned (tag
 *       {@link #STUN_TARGETS}) or slowed (tag {@link #SLOW_TARGETS}); bosses are in neither. The gaze's wither is untouched.</li>
 *   <li><b>Left-click after the raise</b> (Minecraft swallows attacks while an item is in use, so the raise is released
 *       first): the stab applies Bleed for {@link #STAB_WINDOW_TICKS} after the release (see {@link Bleeding}).</li>
 *   <li><b>Sneak + right-click:</b> the self-cut, LP into the nearest Ara Vitae (Neo Vitae only, {@link NeoVitaeCut}).</li>
 *   <li>With Neo Vitae loaded the stab and bleed use {@code neovitae:sacrifice} damage (PROVISIONAL(R7)).</li>
 * </ul>
 */
public final class DaggerMechanics implements DaggerHooks.Mechanics {
    /** PROVISIONAL: ticks after releasing a completed raise in which a stab applies Bleed. */
    public static final int STAB_WINDOW_TICKS = 60;
    /** PROVISIONAL: when false every stab bleeds. */
    public static final boolean STAB_REQUIRES_RAISE = true;
    /** User decision: the gaze's reach for the stun. */
    public static final double GAZE_RANGE = 8.0;
    /** Ticks between gaze scans while raised. */
    public static final int GAZE_INTERVAL = 5;
    /** How long each scan's stun or slow lasts (three scans' worth, so one missed scan does not free them). */
    public static final int GAZE_EFFECT_TICKS = 15;
    /** Slowness II for the Paladins, Rangers and captains. */
    public static final int SLOW_AMPLIFIER = 1;
    public static final int USE_DURATION = 72000;
    /**
     * Decision D9-b: true = a left click while raised stabs at once (the client polls the attack key and sends a
     * {@code DaggerStabPayload}); the trunk's release-then-stab path ({@link #STAB_WINDOW_TICKS}) works either way.
     * false = the trunk's D9-a behaviour only.
     */
    public static final boolean STAB_WHILE_RAISED = true;

    private static final String CUT_PAID_KEY = "interstice_dagger_cut_paid";
    private static final String SPENT_KEY = "interstice_dagger_spent";
    private static final String PRIMED_KEY = "interstice_dagger_primed_until";

    /** Rank and file: Thaumaturge Knight and Cleric, our Archer. */
    public static final TagKey<EntityType<?>> STUN_TARGETS = TagKey.create(Registries.ENTITY_TYPE, ConciliumContent.id("dagger_stun"));
    /** Paladins, Rangers and captains. */
    public static final TagKey<EntityType<?>> SLOW_TARGETS = TagKey.create(Registries.ENTITY_TYPE, ConciliumContent.id("dagger_slow"));

    // ---------------------------------------------------------------- raise and gaze
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide() && player instanceof ServerPlayer sp) {
                CrimsonDagger.fx(sp, DaggerFxPayload.CUT, hand == InteractionHand.MAIN_HAND);
                if (!ModList.get().isLoaded("neovitae")) {
                    sp.displayClientMessage(Component.translatable("message.interstice.dagger_no_vitae"), true);
                } else if (NeoVitaeCut.inReach(sp)) {
                    // The cooldown starts with the motion; the health and the LP change hands when the blade meets the palm.
                    player.getCooldowns().addCooldown(stack.getItem(), NeoVitaeCut.COOLDOWN_TICKS);
                    cutAtMark(sp);
                }
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
        player.startUsingItem(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            sp.getPersistentData().putInt(SPENT_KEY, 0);
            CrimsonDagger.fx(sp, DaggerFxPayload.RAISE, hand == InteractionHand.MAIN_HAND);
        }
        return InteractionResultHolder.consume(stack);
    }

    /**
     * The self-cut is paid {@link CrimsonDagger#CUT_MARK_TICK} ticks after it starts, when the animation's blade meets the palm (one
     * queued task, {@link ServerTasks}; nothing ticks while no cut is under way). Dropped if the player died, left, or put
     * the dagger away in between. Only called with Neo Vitae loaded.
     */
    private static void cutAtMark(ServerPlayer player) {
        long due = player.level().getGameTime() + CrimsonDagger.CUT_MARK_TICK;
        ServerTasks.add(() -> {
            if (player.isRemoved() || !player.isAlive()) {
                return false;
            }
            long now = player.level().getGameTime();
            if (now < due) {
                return true;
            }
            if ((player.getMainHandItem().getItem() instanceof CrimsonDagger || player.getOffhandItem().getItem() instanceof CrimsonDagger)
                    && NeoVitaeCut.cut(player)) {
                player.getPersistentData().putLong(CUT_PAID_KEY, now);
            }
            return false;
        });
    }

    /** The game time at which this player's last self-cut was paid into an altar; 0 when none was (kept for tests). */
    public static long cutPaidAt(LivingEntity entity) {
        return entity.getPersistentData().getLong(CUT_PAID_KEY);
    }

    /** Ticks of the current raise, with a spent charge (see {@link #stab}) taken off. */
    private static int charged(LivingEntity entity, int usedTicks) {
        return usedTicks - entity.getPersistentData().getInt(SPENT_KEY);
    }

    /** True when the player is raised right now (a completed raise, not spent). */
    public static boolean raised(LivingEntity entity, int usedTicks) {
        return charged(entity, usedTicks) >= CrimsonDagger.RAISE_TICKS;
    }

    /**
     * The stab while raised ({@link #STAB_WHILE_RAISED}, sent by the client when the attack key goes down): hits what the
     * player is looking at within reach, bleeds it, and spends the charge ({@link CrimsonDagger#STAB_SPENDS_CHARGE}). Returns false when
     * the player is not raised. A stab at empty air still plays and still spends the charge.
     */
    public static boolean stab(ServerPlayer player, int usedTicks) {
        if (!STAB_WHILE_RAISED || !raised(player, usedTicks)) {
            return false;
        }
        Entity target = lookTarget(player);
        if (target != null) {
            // The raise is complete, so this hit bleeds: the window is open for this tick only.
            player.getPersistentData().putLong(PRIMED_KEY, player.level().getGameTime());
            player.attack(target);
            player.getPersistentData().putLong(PRIMED_KEY, -1L);
        } else {
            player.resetAttackStrengthTicker();
        }
        if (CrimsonDagger.STAB_SPENDS_CHARGE) {
            // The arm recovers for STAB_TICKS, then the raise starts again from nothing.
            player.getPersistentData().putInt(SPENT_KEY, usedTicks + CrimsonDagger.STAB_TICKS);
        }
        CrimsonDagger.fx(player, DaggerFxPayload.STAB, player.getUsedItemHand() == InteractionHand.MAIN_HAND);
        return true;
    }

    /** The server's handling of a {@code DaggerStabPayload}. */
    public static void stabFromClient(ServerPlayer player) {
        if (player.isUsingItem() && player.getUseItem().getItem() instanceof CrimsonDagger) {
            stab(player, player.getTicksUsingItem());
        }
    }

    private static Entity lookTarget(ServerPlayer player) {
        double reach = player.entityInteractionRange();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(reach));
        double block = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                .getLocation().distanceToSqr(eye);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end,
                player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1.0),
                e -> !e.isSpectator() && e.isPickable() && e.isAttackable(), reach * reach);
        return hit != null && hit.getLocation().distanceToSqr(eye) <= block ? hit.getEntity() : null;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPEAR;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (level.isClientSide() || !(entity instanceof ServerPlayer player)) {
            return;
        }
        int elapsed = charged(player, USE_DURATION - remaining);
        if (elapsed == CrimsonDagger.RAISE_TICKS) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.6F, 1.6F);
        }
        if (elapsed >= CrimsonDagger.RAISE_TICKS && (elapsed - CrimsonDagger.RAISE_TICKS) % GAZE_INTERVAL == 0) {
            gaze(player);
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (!level.isClientSide()) {
            if (raised(entity, USE_DURATION - remaining)) {
                entity.getPersistentData().putLong(PRIMED_KEY, level.getGameTime() + STAB_WINDOW_TICKS);
            }
            entity.getPersistentData().putInt(SPENT_KEY, 0);
            if (entity instanceof ServerPlayer player) {
                CrimsonDagger.fx(player, DaggerFxPayload.END, entity.getUsedItemHand() == InteractionHand.MAIN_HAND);
            }
        }
    }

    /**
     * One gaze scan: with Death Gaze, stun or slow the crimson cultists in reach and in sight. Returns how many it touched.
     * Runs every {@link #GAZE_INTERVAL} ticks only while the dagger is raised.
     */
    public static int gaze(ServerPlayer player) {
        if (!player.hasEffect(TTMobEffects.DEATH_GAZE)) {
            return 0;
        }
        ServerLevel level = player.serverLevel();
        double reach = GAZE_RANGE * GAZE_RANGE;
        int touched = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(GAZE_RANGE),
                e -> e != player && e.isAlive() && (e.getType().is(STUN_TARGETS) || e.getType().is(SLOW_TARGETS)))) {
            if (target.distanceToSqr(player) > reach || !player.hasLineOfSight(target)) {
                continue;
            }
            if (target.getType().is(STUN_TARGETS)) {
                target.addEffect(new MobEffectInstance(CEffects.STUNNED, GAZE_EFFECT_TICKS, 0, false, true, true));
            } else {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, GAZE_EFFECT_TICKS, SLOW_AMPLIFIER, false, true, true));
            }
            touched++;
        }
        return touched;
    }

    // ---------------------------------------------------------------- the stab
    public static boolean primed(LivingEntity entity) {
        return entity.getPersistentData().getLong(PRIMED_KEY) >= entity.level().getGameTime();
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof ServerPlayer player && (!STAB_REQUIRES_RAISE || primed(player))) {
            Bleeding.apply(target, player);
        }
        return true;
    }

    /**
     * With Neo Vitae loaded the hit is its own (PROVISIONAL(R7)): the attack is taken over (return true) and dealt as
     * {@code neovitae:sacrifice} damage: attack damage scaled by the cooldown as vanilla does, a little knockback, no sweep or
     * critical. Without it the vanilla attack runs and {@link #hurtEnemy} adds the bleed.
     */
    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity target) {
        if (!ModList.get().isLoaded("neovitae")) {
            return false;
        }
        if (player.level() instanceof ServerLevel level && target instanceof LivingEntity living && living.isAttackable()
                && !living.skipAttackInteraction(player)) {
            float scale = player.getAttackStrengthScale(0.5F);
            float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * (0.2F + scale * scale * 0.8F);
            DamageSource source = Bleeding.source(level, player);
            if (living.hurt(source, damage)) {
                living.knockback(0.4F * scale, Mth.sin(player.getYRot() * Mth.DEG_TO_RAD), -Mth.cos(player.getYRot() * Mth.DEG_TO_RAD));
                this.hurtEnemy(stack, living, player);
            }
        }
        player.resetAttackStrengthTicker();
        return true;
    }

    @Override
    public boolean bleeding() {
        return Bleeding.damaging();
    }
}
