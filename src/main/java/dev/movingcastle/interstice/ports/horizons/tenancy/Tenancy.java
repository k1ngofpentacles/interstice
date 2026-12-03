// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.horizons.tenancy;

import com.leclowndu93150.thaumaturge.api.capability.PlayerResearchAccess;
import com.leclowndu93150.thaumaturge.content.research.ResearchManager;
import dev.movingcastle.interstice.ports.horizons.network.TenancySyncPayload;
import dev.movingcastle.interstice.ports.horizons.HorizonsRegistry;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import com.leclowndu93150.thaumaturge.registry.TTSounds;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** The Second Tenancy's service (H9-1): reads and writes the soul record, joining, the creed. Nothing ticks. */
public final class Tenancy {
    /** The hub research: the notes found from a former tenant. */
    public static final ResourceLocation HUB = HorizonsRegistry.id("second_tenancy");
    /** Hidden entry granted by code when all six creed lines are met. */
    public static final ResourceLocation CREED_ENTRY = HorizonsRegistry.id("tenancy_creed");
    /** The rank a player holds at joining (1 Lodger; USER card H1, 2026-12-02, docs/design/horizons-h9-1-decisions.md). */
    public static final int RANK_AT_JOINING = 1;
    /** Creed lines the vat speaks at joining. */
    public static final int JOINING_LINES = 4;

    private Tenancy() {
    }

    public static TenancyData get(Player player) {
        return player.getData(HorizonsRegistry.TENANCY);
    }

    /** Stores the record and, when it changed, syncs it to that player only. */
    public static void set(ServerPlayer player, TenancyData data) {
        TenancyData old = get(player);
        if (old.equals(data)) {
            return;
        }
        player.setData(HorizonsRegistry.TENANCY, data);
        sync(player);
    }

    public static void sync(ServerPlayer player) {
        if (player instanceof FakePlayer || player.connection == null) {
            return;
        }
        PacketDistributor.sendToPlayer(player, new TenancySyncPayload(get(player)));
    }

    /** Joins the school at {@link #RANK_AT_JOINING}; false when already joined. */
    public static boolean join(ServerPlayer player) {
        TenancyData d = get(player);
        if (d.joined()) {
            return false;
        }
        set(player, d.withJoined(RANK_AT_JOINING));
        return true;
    }

    /** The rank a Signing for this player would seal: one above the held rank (a player not joined is offered the first Signing, rank 2). */
    public static int nextRank(Player player) {
        return Math.max(get(player).rank(), 1) + 1;
    }

    /** What the recipe still needs of the player, as the lang key tails {@code joined, research, hint, conditioning}, in that order. */
    public static List<String> missing(ServerPlayer player, SigningRecipe recipe) {
        TenancyData d = get(player);
        List<String> out = new ArrayList<>();
        if (!d.joined()) {
            out.add("joined");
        }
        if (!PlayerResearchAccess.of(player).hasCompleted(recipe.research())) {
            out.add("research");
        }
        if (!hintMet(d, recipe)) {
            out.add("hint");
        }
        if (!recipe.conditioning().test(Conditioning.readAll(player))) {
            out.add("conditioning");
        }
        return out;
    }

    /**
     * The hint requirement. Rank 2 (Tenant) reads the held hints, any one of the list. Rank 3 (Keyholder) reads only
     * {@code keyholderDeath}, the first qualifying death after Tenant (USER, 2026-12-02, docs/design/horizons-h9-2-decisions.md "Answers"):
     * its cause's hint must be on the recipe's list. A held hint does not count for rank 3.
     */
    static boolean hintMet(TenancyData d, SigningRecipe recipe) {
        if (recipe.hints().isEmpty()) {
            return true;
        }
        if (recipe.rank() >= 3) {
            ResourceLocation h = HINT_OF_CAUSE.get(d.keyholderDeath());
            return h != null && recipe.hints().contains(h);
        }
        return recipe.hints().stream().anyMatch(d.hints()::contains);
    }

    // ------------------------------------------------------------------ the hint entries (H9-2b)

    public static final ResourceLocation HINT_STRUCK_MID_DODGE = HorizonsRegistry.id("tenancy_hint_struck_mid_dodge");
    public static final ResourceLocation HINT_TAINTED_WARDED = HorizonsRegistry.id("tenancy_hint_tainted_warded");
    public static final ResourceLocation HINT_STAGGERED_BY_BOSS = HorizonsRegistry.id("tenancy_hint_staggered_by_boss");
    public static final ResourceLocation HINT_FULL_TUMOR = HorizonsRegistry.id("tenancy_hint_full_tumor");
    public static final ResourceLocation HINT_DIED_STAGGERED = HorizonsRegistry.id("tenancy_hint_died_staggered");
    public static final ResourceLocation HINT_DIED_TAINT = HorizonsRegistry.id("tenancy_hint_died_taint");
    public static final ResourceLocation HINT_DIED_ELDRITCH = HorizonsRegistry.id("tenancy_hint_died_eldritch");

    public static final String CAUSE_FULL_TUMOR = "full_tumor";
    public static final String CAUSE_STAGGERED = "staggered";
    public static final String CAUSE_TAINT = "taint";
    public static final String CAUSE_ELDRITCH = "eldritch";

    /** Death cause string to its hint entry. */
    public static final java.util.Map<String, ResourceLocation> HINT_OF_CAUSE = java.util.Map.of(
            CAUSE_FULL_TUMOR, HINT_FULL_TUMOR, CAUSE_STAGGERED, HINT_DIED_STAGGERED, CAUSE_TAINT, HINT_DIED_TAINT,
            CAUSE_ELDRITCH, HINT_DIED_ELDRITCH);

    /**
     * An encounter hint: joined members only, once per hint. Adds it to the record, completes the entry of the same id and plays the
     * heartbeat the first time (the pattern of Concilium's {@code CrimsonBulwark.teach}). False when nothing was taught.
     */
    public static boolean teach(ServerPlayer player, ResourceLocation hint) {
        return record(player, hint, null);
    }

    /**
     * A death hint: as {@link #teach}, plus the cause goes into {@code deathCauses}. At every qualifying death of a Tenant whose
     * {@code keyholderDeath} is empty, that is set to the cause, even when the cause's entry is already open.
     */
    public static boolean teachDeath(ServerPlayer player, String cause) {
        ResourceLocation hint = HINT_OF_CAUSE.get(cause);
        return hint != null && record(player, hint, cause);
    }

    private static boolean record(ServerPlayer player, ResourceLocation hint, String cause) {
        TenancyData d = get(player);
        if (!d.joined()) {
            return false;
        }
        boolean fresh = !d.hints().contains(hint);
        Set<ResourceLocation> hints = d.hints();
        Set<String> causes = d.deathCauses();
        String kd = d.keyholderDeath();
        if (fresh) {
            hints = new java.util.LinkedHashSet<>(hints);
            hints.add(hint);
        }
        if (cause != null) {
            if (!causes.contains(cause)) {
                causes = new java.util.LinkedHashSet<>(causes);
                causes.add(cause);
            }
            if (d.rank() == 2 && kd.isEmpty()) {
                kd = cause;
            }
        }
        set(player, d.withHistory(hints, causes, kd));
        if (fresh) {
            ResearchManager.complete(player, hint);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), TTSounds.HEARTBEAT.get(), SoundSource.PLAYERS,
                    1.0F, 1.0F);
        }
        return fresh;
    }

    /** TEST ONLY: sets the cause the Keyholder Signing reads. */
    public static void setKeyholderDeath(ServerPlayer player, String cause) {
        TenancyData d = get(player);
        set(player, d.withHistory(d.hints(), d.deathCauses(), cause));
    }

    /** Tells the player, in one system message, each requirement the Signing lacks. */
    public static void announceMissing(ServerPlayer player, List<String> missing) {
        MutableComponent msg = Component.empty();
        for (int i = 0; i < missing.size(); i++) {
            if (i > 0) {
                msg.append("\n");
            }
            msg.append(Component.translatable("message.interstice.signing.missing." + missing.get(i)));
        }
        player.sendSystemMessage(msg.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    /** A Signing completed: the rank is sealed and the player is told. */
    public static void seal(ServerPlayer player, int rank) {
        set(player, get(player).withRank(rank));
        player.sendSystemMessage(Component.translatable("message.interstice.signing.sealed." + rank)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }

    /**
     * TEST ONLY: sets the hint entries and the four branch conditionings on a player's record, so a GameTest can meet a Signing's
     * requirements before H9-2 (which fills them in play) exists. Not for play code.
     */
    public static void setHintsAndConditioning(ServerPlayer player, Set<ResourceLocation> hints, List<Float> conditioning) {
        set(player, get(player).withHintsAndConditioning(hints, conditioning));
    }

    /** Marks creed line 1..6 as met; the sixth bit completes the creed entry. */
    public static void meetCreedLine(ServerPlayer player, int line) {
        if (line < 1 || line > TenancyData.CREED_LINES) {
            return;
        }
        TenancyData d = get(player);
        int bits = d.creedLines() | (1 << (line - 1));
        if (bits != d.creedLines()) {
            set(player, d.withCreedLines(bits));
        }
        if (bits == TenancyData.ALL_CREED_LINES) {
            ResearchManager.complete(player, CREED_ENTRY);
        }
    }

    /**
     * The rebirth hook (called after the vat's infusions took hold): a player not yet joined, reborn with at least one self-infusion
     * and holding the hub research, joins and hears creed lines 1-4.
     */
    public static void onRebirth(ServerPlayer player, boolean carriesInfusion) {
        if (!carriesInfusion || get(player).joined() || !PlayerResearchAccess.of(player).hasCompleted(HUB)) {
            return;
        }
        if (!join(player)) {
            return;
        }
        for (int line = 1; line <= JOINING_LINES; line++) {
            player.sendSystemMessage(Component.translatable("message.interstice.tenancy.creed." + line)
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            meetCreedLine(player, line);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !get(player).isEmpty()) {
            sync(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !get(player).isEmpty()) {
            sync(player);
        }
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !get(player).isEmpty()) {
            sync(player);
        }
    }
}
