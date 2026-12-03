package dev.movingcastle.interstice.ports.concilium.entity;

import dev.movingcastle.interstice.ports.concilium.registry.CEntities;
import com.leclowndu93150.thaumaturge.api.aspect.TTAspects;
import com.leclowndu93150.thaumaturge.content.taint.item.EssentiaCrystalFactory;
import dev.movingcastle.thaumicconcilium.entity.mob.CrimsonBulwark;
import dev.movingcastle.interstice.ports.concilium.entity.mob.Fae;
import dev.movingcastle.thaumicconcilium.registry.TCEntities;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * The fae cage cart (C4a part 2): a non-living entity that carries one caged {@link Fae} as its only passenger. A caravan is one
 * cage, one vanilla ravager that tows it, and two Crimson Bulwarks. Design note {@code docs/design/c4a-fae-cart-design.md}.
 * Idle cost: the tick returns at once unless a player is within 48 blocks (looked for at most every 20 ticks); a parked cart does
 * no work even then (it moves only when its ravager has moved).
 */
public class FaeCage extends Entity {
    /** PROVISIONAL(c4a-cage-health): hits the cage takes before it breaks. */
    public static final float CAGE_HEALTH = 20.0F;
    /** The tag a caravan's Bulwarks carry, naming their cage's UUID (read by the death listener). */
    public static final String GUARD_TAG_PREFIX = "fae_cage:";
    private static final double ACTIVE_RANGE = 48.0;
    private static final double GUARD_RANGE_SQR = 16.0 * 16.0;
    private static final double TOW_RANGE_SQR = 8.0 * 8.0;
    private static final double TOW_GAP = 2.5;

    private float health = CAGE_HEALTH;
    private UUID ravager;
    private UUID guardA;
    private UUID guardB;
    private boolean hadFae;
    private long nextPlayerCheck;
    private boolean playerNear;
    private long nextReflex;
    private Vec3 lastRavager;

    public FaeCage(EntityType<? extends FaeCage> type, Level level) {
        super(type, level);
    }

    /** 0 closed, 1 open (freed or the fae killed), 2 broken (smashed). Synced for the renderer. */
    private static final EntityDataAccessor<Byte> OPEN_STATE = SynchedEntityData.defineId(FaeCage.class, EntityDataSerializers.BYTE);
    /** PROVISIONAL(c4b-alarm): ticks an Alarm lasts after the last strike or escape. */
    public static final int ALARM_TICKS = 200;

    private CaptorState state = CaptorState.GUARD;
    private long alarmUntil;
    private UUID alarmQuarry;

    /** The entity id of this caravan's ravager, -1 when none (C4b look 4: the client cannot read entity tags). Written on change only. */
    private static final EntityDataAccessor<Integer> RAVAGER_ID = SynchedEntityData.defineId(FaeCage.class, EntityDataSerializers.INT);
    /** Client only: the id this cage last put in {@link CaravanRavagers}. */
    private int clientRavagerId = -1;

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OPEN_STATE, (byte) 0);
        builder.define(RAVAGER_ID, -1);
    }

    public int ravagerId() {
        return entityData.get(RAVAGER_ID);
    }

    /** Writes the ravager's id (its live entity, else -1) when it differs from the synced one. */
    private void syncRavager() {
        int want = ravagerEntity() instanceof Entity r && r.isAlive() ? r.getId() : -1;
        if (entityData.get(RAVAGER_ID) != want) {
            entityData.set(RAVAGER_ID, want);
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (RAVAGER_ID.equals(key) && level().isClientSide) {
            int now = entityData.get(RAVAGER_ID);
            CaravanRavagers.replace(level(), clientRavagerId, now);
            clientRavagerId = now;
        }
    }

    /** The client level drops this cage (unload, out of range, killed): its ravager leaves the set. {@code remove()} is not called there. */
    @Override
    public void onClientRemoval() {
        super.onClientRemoval();
        if (clientRavagerId >= 0) {
            CaravanRavagers.replace(level(), clientRavagerId, -1);
            clientRavagerId = -1;
        }
    }

    public int openState() {
        return entityData.get(OPEN_STATE);
    }

    private void setOpenState(int v) {
        entityData.set(OPEN_STATE, (byte) v);
    }

    public CaptorState state() {
        return state;
    }

    /** Sets the captor state (events only, no polling). Leaving ALARM forgets its quarry. */
    public void setState(CaptorState to) {
        if (to != state) {
            postA = null;   // Guard posts are fixed when a state begins (read lazily by the first escort that asks)
            postB = null;
        }
        state = to;
        if (to != CaptorState.ALARM) {
            alarmUntil = 0L;
            alarmQuarry = null;
            hunter = null;
        } else if (alarmUntil <= level().getGameTime()) {
            alarmUntil = level().getGameTime() + ALARM_TICKS;   // a direct ALARM gets its full span (triage c4b row 2)
        }
    }

    // ------------------------------------------------------------------------------------------------ escorts (C4b part 2)

    private static final double FLANK = 2.5;
    private Vec3 postA;
    private Vec3 postB;
    private UUID hunter;

    /** The cached "a player within 48" flag (refreshed at most every 20 ticks by the cage's own tick). */
    public boolean playerNear() {
        return playerNear;
    }

    private Vec3 flank(boolean a) {
        double yaw = getYRot() * Mth.DEG_TO_RAD;
        // guard A's side is +x when the cage faces +z (where spawnCaravan puts guard A); the cage faces its ravager, so A is on the
        // side seen as "right" by someone looking along the tow from the ravager's far end (forward is (-sin, cos))
        double rx = Math.cos(yaw);
        double rz = Math.sin(yaw);
        double s = a ? FLANK : -FLANK;   // guard A right, guard B left
        return new Vec3(getX() + rx * s, getY(), getZ() + rz * s);
    }

    /** The post of one of this caravan's Bulwarks: the live flank point in MARCH, fixed points in every other state. */
    public Vec3 post(Entity guard) {
        boolean a = guard.getUUID().equals(guardA);
        if (state == CaptorState.MARCH) {
            return flank(a);
        }
        if (postA == null) {
            postA = flank(true);
            postB = flank(false);
        }
        Vec3 fixed = a ? postA : postB;
        return new Vec3(fixed.x, getY(), fixed.z);   // fixed on the ground plane; the height follows the cage (it may still be settling)
    }

    /** The cause of the Alarm as a loaded entity, or null. */
    public Entity quarryEntity() {
        UUID q = alarmQuarry();
        return q == null || level().isClientSide ? null : ((ServerLevel) level()).getEntity(q);
    }

    /** The Alarm's hunter: the living Bulwark nearer the quarry (chosen once, kept until it dies or the Alarm ends); null outside Alarm. */
    public UUID hunter() {
        if (state != CaptorState.ALARM) {
            return null;
        }
        if (hunter != null && ((ServerLevel) level()).getEntity(hunter) instanceof LivingEntity h && h.isAlive()) {
            return hunter;
        }
        hunter = null;
        Entity q = quarryEntity();
        if (q == null) {
            return null;
        }
        double best = Double.MAX_VALUE;
        for (UUID id : new UUID[]{guardA, guardB}) {
            if (id != null && ((ServerLevel) level()).getEntity(id) instanceof LivingEntity g && g.isAlive()) {
                double d = g.distanceToSqr(q);
                if (d < best) {
                    best = d;
                    hunter = id;
                }
            }
        }
        return hunter;
    }

    /** The cause of the current Alarm: the striker's UUID (cage struck) or the fae's (smashed out); null outside Alarm. For part 2. */
    public UUID alarmQuarry() {
        return state == CaptorState.ALARM ? alarmQuarry : null;
    }

    public long alarmUntil() {
        return alarmUntil;
    }

    /** Raises (or restarts) Alarm for {@code quarry} when at least one Bulwark of the caravan lives. */
    private void raiseAlarm(UUID quarry) {
        if (!anyGuardAlive(null)) {
            return;
        }
        state = CaptorState.ALARM;
        alarmUntil = level().getGameTime() + ALARM_TICKS;
        alarmQuarry = quarry;
        escorts();
    }

    /** Whether a Bulwark other than {@code except} is loaded and alive (an unloaded one does not count). */
    private boolean anyGuardAlive(Entity except) {
        for (UUID id : new UUID[]{guardA, guardB}) {
            if (id != null && (except == null || !id.equals(except.getUUID()))
                    && ((ServerLevel) level()).getEntity(id) instanceof LivingEntity g && g.isAlive()) {
                return true;
            }
        }
        return false;
    }

    /** The state or its quarry changed: the escort goals read the cage every tick, so only the hunter pick is dropped when it is gone. */
    void escorts() {
        if (hunter != null && !(((ServerLevel) level()).getEntity(hunter) instanceof LivingEntity h && h.isAlive())) {
            hunter = null;
        }
    }

    // ------------------------------------------------------------------------------------------------ caravan

    /** Places a whole caravan at {@code pos}: ravager, the cage 2.5 blocks behind, two Bulwarks beside, the caged fae. All persistent. */
    public static FaeCage spawnCaravan(ServerLevel level, BlockPos pos) {
        Vec3 base = Vec3.atBottomCenterOf(pos);
        Mob rav = place(level, EntityType.RAVAGER.create(level), base.x, base.y, base.z);
        if (rav instanceof net.minecraft.world.entity.PathfinderMob walker) {
            CaravanLoopGoal.markAndAttach(walker, pos);   // its short walk out and back (part 3)
        }
        FaeCage cage = CEntities.FAE_CAGE.get().create(level);
        cage.moveTo(base.x, base.y, base.z - TOW_GAP, 0.0F, 0.0F);
        level.addFreshEntity(cage);
        cage.ravager = rav.getUUID();
        cage.lastRavager = rav.position();
        cage.syncRavager();
        rav.getPersistentData().putUUID(CaravanLoopGoal.TAG_CAGE, cage.getUUID());   // the loop goal and the gated targets find the cage by it
        CrimsonBulwark a = (CrimsonBulwark) place(level, TCEntities.CRIMSON_BULWARK.get().create(level), base.x + 2.5, base.y, base.z - 1.0);
        CrimsonBulwark b = (CrimsonBulwark) place(level, TCEntities.CRIMSON_BULWARK.get().create(level), base.x - 2.5, base.y, base.z - 1.0);
        a.addTag(GUARD_TAG_PREFIX + cage.getUUID());
        b.addTag(GUARD_TAG_PREFIX + cage.getUUID());
        CaravanEscortGoal.attach(a);   // tagged after joining, so the join listener missed them (a reload re-adds on join)
        CaravanEscortGoal.attach(b);
        cage.guardA = a.getUUID();
        cage.guardB = b.getUUID();
        Fae fae = CEntities.FAE.get().create(level);
        fae.moveTo(cage.getX(), cage.getY(), cage.getZ(), 0.0F, 0.0F);
        EventHooks.finalizeMobSpawn(fae, level, level.getCurrentDifficultyAt(cage.blockPosition()), MobSpawnType.NATURAL, null);
        fae.setPersistenceRequired();
        fae.setCaged(true);
        fae.startRiding(cage, true);
        level.addFreshEntity(fae);
        cage.hadFae = true;
        return cage;
    }

    private static Mob place(ServerLevel level, Mob mob, double x, double y, double z) {
        mob.moveTo(x, y, z, 0.0F, 0.0F);
        EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.NATURAL, null);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        return mob;
    }

    public Fae fae() {
        for (Entity e : getPassengers()) {
            if (e instanceof Fae f) {
                return f;
            }
        }
        return null;
    }

    /** The caravan's ravager, or null when it is gone or unloaded. */
    public Entity ravagerEntity() {
        return ravager == null || level().isClientSide ? null : ((ServerLevel) level()).getEntity(ravager);
    }

    /** The caravan's Bulwarks that are still loaded (alive or not). */
    public List<Entity> guardEntities() {
        List<Entity> out = new java.util.ArrayList<>();
        for (UUID id : new UUID[]{guardA, guardB}) {
            if (id != null && !level().isClientSide && ((ServerLevel) level()).getEntity(id) instanceof Entity g) {
                out.add(g);
            }
        }
        return out;
    }

    public float cageHealth() {
        return health;
    }

    /** Whether any living Bulwark of this caravan is within 16 blocks. */
    public boolean guardsNear() {
        return guardNear(guardA) || guardNear(guardB);
    }

    private boolean guardNear(UUID id) {
        return id != null && ((ServerLevel) level()).getEntity(id) instanceof LivingEntity g && g.isAlive() && g.distanceToSqr(this) <= GUARD_RANGE_SQR;
    }

    private boolean ravagerAlive() {
        return ravager != null && ((ServerLevel) level()).getEntity(ravager) instanceof LivingEntity r && r.isAlive();
    }

    // ------------------------------------------------------------------------------------------------ tick and tow

    // Client only: a plain Entity jumps to each position the server sends (every third tick), so the cart moved in bursts behind a
    // ravager that glides. Glide to the sent position over the ticks until the next one, as vanilla's boat and minecart do (lq-247).
    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private double lerpYRot;
    private double lerpXRot;

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYRot = yRot;
        lerpXRot = xRot;
        lerpSteps = steps;
    }

    @Override
    public double lerpTargetX() {
        return lerpSteps > 0 ? lerpX : getX();
    }

    @Override
    public double lerpTargetY() {
        return lerpSteps > 0 ? lerpY : getY();
    }

    @Override
    public double lerpTargetZ() {
        return lerpSteps > 0 ? lerpZ : getZ();
    }

    @Override
    public float lerpTargetXRot() {
        return lerpSteps > 0 ? (float) lerpXRot : getXRot();
    }

    @Override
    public float lerpTargetYRot() {
        return lerpSteps > 0 ? (float) lerpYRot : getYRot();
    }

    @Override
    public void tick() {
        if (level().isClientSide) {
            super.tick();
            if (lerpSteps > 0) {   // a parked cart: one compare
                lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYRot, lerpXRot);
                lerpSteps--;
            }
            return;
        }
        boolean faeGone = hadFae && getPassengers().isEmpty();
        if (faeGone && openState() == 0) {
            setOpenState(1);   // the fae was killed or left without a free or a smash: the cage stands open
        }
        long now = level().getGameTime();
        if (now >= nextPlayerCheck) {
            playerNear = level().hasNearbyAlivePlayer(getX(), getY(), getZ(), ACTIVE_RANGE);
            nextPlayerCheck = now + 20;
            syncRavager();   // a reloaded or discarded ravager: found or lost within a second (written on change only)
            if (faeGone && !ravagerAlive() && state != CaptorState.ALARM) {
                discard();   // an empty cage whose ravager is dead (or unloaded) has no captors left to serve (C4b; review: not
                             // while a charge in Alarm takes the ravager beyond tow range)
                return;
            }
        }
        if (!playerNear) {
            return;
        }
        if (state == CaptorState.ALARM && now >= alarmUntil) {
            setState(CaptorState.GUARD);   // the one compare that ends an Alarm
        }
        super.tick();
        tow();
    }

    /** Keeps the cage about 2.5 blocks behind its ravager, only on a tick when the ravager has moved; beyond 8 blocks it is parked. */
    private void tow() {
        Vec3 delta = Vec3.ZERO;
        if (ravager != null && ((ServerLevel) level()).getEntity(ravager) instanceof LivingEntity r && r.isAlive()
                && r.distanceToSqr(this) <= TOW_RANGE_SQR) {
            Vec3 rp = r.position();
            if (lastRavager == null || lastRavager.distanceToSqr(rp) > 1.0E-6) {
                double ax = getX() - rp.x;
                double az = getZ() - rp.z;
                double len = Math.sqrt(ax * ax + az * az);
                if (len < 1.0E-4) {
                    ax = Mth.sin(r.getYRot() * Mth.DEG_TO_RAD);
                    az = -Mth.cos(r.getYRot() * Mth.DEG_TO_RAD);
                    len = 1.0;
                }
                double wx = rp.x + ax / len * TOW_GAP;
                double wz = rp.z + az / len * TOW_GAP;
                delta = new Vec3(wx - getX(), 0.0, wz - getZ());
                setYRot((float) (Mth.atan2(rp.z - getZ(), rp.x - getX()) * Mth.RAD_TO_DEG) - 90.0F);
            }
            lastRavager = rp;
        }
        if (delta.lengthSqr() < 1.0E-8 && onGround()) {
            return;   // parked on the ground: nothing to do
        }
        double vy = (getDeltaMovement().y - 0.08) * 0.98;
        move(MoverType.SELF, new Vec3(delta.x, vy, delta.z));
        setDeltaMovement(0.0, onGround() ? 0.0 : vy, 0.0);
    }

    @Override
    public float maxUpStep() {
        return 1.0F;
    }

    // ------------------------------------------------------------------------------------------------ strike, free, smash

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || openState() != 0 || !(source.getEntity() instanceof Player attacker)) {
            return false;
        }
        Fae fae = fae();
        if (fae != null && hitsFaeThroughBars(source, fae)) {
            boolean hit = fae.hurt(source, amount);   // aimed at the fae: it can be hit through the bars (Kill)
            onStruck(attacker);   // still a strike on the cage for the captors (C4b review)
            return hit;
        }
        health -= amount;
        if (health <= 0.0F) {
            smash();
            return true;
        }
        long now = level().getGameTime();
        if (fae != null && now >= nextReflex && guardsNear()) {
            nextReflex = now + 20;
            fae.castMove("bolt", attacker);   // the reflex (USER F1); quiet once the guards are down
        }
        onStruck(attacker);
        return true;
    }

    private static boolean hitsFaeThroughBars(DamageSource source, Fae fae) {
        Entity direct = source.getDirectEntity();
        if (direct == null) {
            return false;
        }
        Vec3 from = direct instanceof LivingEntity le ? le.getEyePosition() : direct.position();
        Vec3 dir = direct instanceof LivingEntity le ? le.getViewVector(1.0F) : direct.getDeltaMovement().normalize();
        var box = fae.getBoundingBox().inflate(0.1);
        return box.contains(from) || box.clip(from, from.add(dir.scale(8.0))).isPresent();
    }

    /** Free: an empty hand on the cage with no living Bulwark of the caravan within 16 blocks. With guards near nothing happens. */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (level().isClientSide || openState() != 0 || !(player instanceof ServerPlayer sp) || hand != InteractionHand.MAIN_HAND
                || !player.getItemInHand(hand).isEmpty() || guardsNear()) {
            return InteractionResult.PASS;
        }
        Fae fae = fae();
        if (fae == null) {
            return InteractionResult.PASS;
        }
        boolean bold = ravagerAlive();
        Vec3 from = position();
        fae.stopRiding();
        fae.setBoldFree(bold);
        Fae.teach(sp);
        // its gift: one essentia crystal, as the death drop (PROVISIONAL(c4a-crystal): auram)
        spawnAtLocation(EssentiaCrystalFactory.of(level().registryAccess(), TTAspects.AURAM));
        onFaeFreed(sp, fae);
        setOpenState(1);   // kept, open (C4b)
        fae.beFreed(sp, true, from);
        return InteractionResult.SUCCESS;
    }

    /** The cage's health ran out: the fae flees at once and keeps its vis; no gift, no refund. The bars drop. */
    private void smash() {
        Fae fae = fae();
        Vec3 from = position();
        if (fae != null) {
            fae.stopRiding();
            fae.setBoldFree(false);
        }
        var state = Blocks.IRON_BARS.defaultBlockState();
        level().playSound(null, getX(), getY(), getZ(), state.getSoundType().getBreakSound(),
                net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
        ((ServerLevel) level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), getX(), getY() + 0.7, getZ(),
                16, 0.5, 0.5, 0.5, 0.1);
        spawnAtLocation(new ItemStack(Items.IRON_BARS, 2));
        setOpenState(2);   // kept, broken (C4b); a broken cage takes no more hits, so the bars and particles come once
        if (fae != null) {
            raiseAlarm(fae.getUUID());   // the fae escapes with guards alive: Alarm, its quarry is the fae
            fae.beFreed(null, false, from);
        }
    }

    // ------------------------------------------------------------------------------------------------ hooks for C4b (captor states)

    /** The cage was struck by a player: Alarm (restarted by every strike) when a Bulwark lives; the quarry is the striker. */
    public void onStruck(LivingEntity attacker) {
        raiseAlarm(attacker.getUUID());
    }

    /**
     * A player freed the fae. No state change: a free needs both Bulwarks dead, so the caravan is already in Rout or Guard (C4b).
     * A bold free (the ravager lived) goes on to the companion routing (C4c); it runs before {@code beFreed}, which picks the goal.
     */
    public void onFaeFreed(Player freer, Fae fae) {
        if (fae.isBoldFree() && freer instanceof ServerPlayer sp) {
            dev.movingcastle.interstice.ports.concilium.fae.FaeCompanion.onBoldFree(sp, fae);
        }
    }

    /** One of the caravan's Bulwarks died: when none other of the caravan lives, ROUT, if the ravager lives. */
    public void onGuardDied(Mob guard) {
        if (anyGuardAlive(guard)) {
            escorts();
            return;
        }
        if (ravagerAlive()) {
            setState(CaptorState.ROUT);
        }
        escorts();
    }
    public static final class GuardDeaths {
        private GuardDeaths() {
        }

        @SubscribeEvent
        public static void onDeath(LivingDeathEvent event) {
            LivingEntity dead = event.getEntity();
            if (dead.level().isClientSide || !(dead instanceof Mob mob) || dead.getTags().isEmpty()) {
                return;
            }
            for (String tag : dead.getTags()) {
                if (tag.startsWith(GUARD_TAG_PREFIX)) {
                    try {
                        if (((ServerLevel) dead.level()).getEntity(UUID.fromString(tag.substring(GUARD_TAG_PREFIX.length()))) instanceof FaeCage cage) {
                            cage.onGuardDied(mob);
                        }
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ entity plumbing

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean canBeCollidedWith() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    /**
     * A freed fae drops to the ground one block out on its freer's side (the nearest player within 8; behind the cart, away
     * from the ravager, when none), not onto the top of the tall cage box (the gibbet cart's box, look part 2). On the freer's
     * side its first ward does not fly into its own cage.
     */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        Player p = level().getNearestPlayer(this, 8.0);
        double dx;
        double dz;
        if (p != null && p.distanceToSqr(getX(), p.getY(), getZ()) > 1.0E-4) {
            dx = p.getX() - getX();
            dz = p.getZ() - getZ();
        } else {
            float yaw = getYRot() * Mth.DEG_TO_RAD;
            dx = Mth.sin(yaw);
            dz = -Mth.cos(yaw);
        }
        double len = Math.sqrt(dx * dx + dz * dz);
        return new Vec3(getX() + dx / len, getY(), getZ() + dz / len);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        health = tag.contains("Health") ? tag.getFloat("Health") : CAGE_HEALTH;
        ravager = tag.hasUUID("Ravager") ? tag.getUUID("Ravager") : null;
        guardA = tag.hasUUID("GuardA") ? tag.getUUID("GuardA") : null;
        guardB = tag.hasUUID("GuardB") ? tag.getUUID("GuardB") : null;
        hadFae = tag.getBoolean("HadFae");
        setOpenState(tag.getByte("OpenState"));
        try {
            state = tag.contains("State") ? CaptorState.valueOf(tag.getString("State")) : CaptorState.GUARD;
        } catch (IllegalArgumentException e) {
            state = CaptorState.GUARD;
        }
        alarmUntil = tag.getLong("AlarmUntil");
        alarmQuarry = tag.hasUUID("AlarmQuarry") ? tag.getUUID("AlarmQuarry") : null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putFloat("Health", health);
        if (ravager != null) {
            tag.putUUID("Ravager", ravager);
        }
        if (guardA != null) {
            tag.putUUID("GuardA", guardA);
        }
        if (guardB != null) {
            tag.putUUID("GuardB", guardB);
        }
        tag.putBoolean("HadFae", hadFae);
        tag.putByte("OpenState", (byte) openState());
        tag.putString("State", state.name());
        tag.putLong("AlarmUntil", alarmUntil);
        if (alarmQuarry != null) {
            tag.putUUID("AlarmQuarry", alarmQuarry);
        }
    }

    /** PROVISIONAL(c4a-qa-item): the creative-only item (no recipe) that places a caravan, for tests and QA. */
    public static class SpawnerItem extends Item {
        public SpawnerItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            if (context.getLevel() instanceof ServerLevel level) {
                spawnCaravan(level, context.getClickedPos().relative(context.getClickedFace()));
            }
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.interstice.fae_caravan_spawner.desc"));
        }
    }
}
