package dev.movingcastle.interstice.move;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.movingcastle.castlelib.physiology.Body;
import dev.movingcastle.castlelib.physiology.BodyBand;
import dev.movingcastle.castlelib.physiology.BodyBandPayload;
import dev.movingcastle.castlelib.physiology.BodyData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A0d dev/op command {@code /interstice body <fresh|worn|spent|crash>} (permission 2): puts the caller's real server body in
 * a band so {@link StepSlow} and the client (through Castle Lib's own band sync) both see it. Castle Lib has no setter, so
 * this uses only public API: {@code Body.settle} (values to now), the public {@code BodyData.CODEC} to read the saved fields
 * as NBT, edit a few, and decode a new {@code BodyData} that replaces the {@code Body.BODY} attachment, then
 * {@code Body.changed} (sync, due clock). Modifiers, alcohol and the rest are carried over untouched.
 *
 * <p>How long each band holds (no hold flag is needed; none of these relies on a pause of recovery):
 * fresh until about 20 awake hours pass (awake_since is reset); worn while fatigue (0.65, only sleep clears it) keeps the
 * reserve cap at 0.675 (under the 0.7 line) for good; spent while glycogen (0) keeps the cap at (0.4 + 0.6 g) x 0.5 under
 * 0.35, that is until glycogen refills past 0.5 (starving: about 12000 game ticks; fed: much quicker), or sleep; crash for
 * 3 minutes (3600 server ticks, the longest crash), then the body falls to spent.
 */
public final class BodyCommand {
    /** Server ticks the dev crash lasts: Castle Lib's longest crash (CRASH_MAX_TICKS, 3 min). */
    private static final long CRASH_TICKS = 3 * 60 * 20;
    public static final String[] NAMES = {"fresh", "worn", "spent", "crash"};

    private BodyCommand() {
    }

    public static void init() {
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, e -> {
            var band = Commands.argument("band", StringArgumentType.word())
                    .suggests((c, b) -> SharedSuggestionProvider.suggest(NAMES, b))
                    .executes(c -> run(c.getSource(), StringArgumentType.getString(c, "band")));
            e.getDispatcher().register(Commands.literal("interstice").requires(s -> s.hasPermission(2))
                    .then(Commands.literal("body").then(band)));
        });
    }

    private static int run(CommandSourceStack src, String name) {
        ServerPlayer p = src.getPlayer();
        int band = bandOf(name);
        if (p == null || band < 0) {
            src.sendFailure(Component.literal("usage: /interstice body <fresh|worn|spent|crash>, as a player"));
            return 0;
        }
        if (!set(p, band)) {
            src.sendFailure(Component.literal("physiology does not apply to this player (off in the Castle Lib config?)"));
            return 0;
        }
        int now = BodyBand.band(Body.read(p).band());
        src.sendSuccess(() -> Component.literal("body set to " + name + " (reads band " + now + ")"), true);
        return 1;
    }

    /** Castle Lib band index of a name (fresh 0, worn 1, spent 2, crash 4), -1 when unknown. */
    public static int bandOf(String name) {
        return switch (name) {
            case "fresh" -> BodyBand.FRESH;
            case "worn" -> BodyBand.WORN;
            case "spent" -> BodyBand.SPENT;
            case "crash" -> BodyBand.CRASH;
            default -> -1;
        };
    }

    /** Lands the player's body in {@code band} (FRESH, WORN, SPENT or CRASH). False when physiology does not apply. */
    public static boolean set(ServerPlayer p, int band) {
        if (dev.movingcastle.castlelib.physiology.Physiology.applies(p) == false) return false;
        Body.settle(p);
        Tag enc = BodyData.CODEC.encodeStart(NbtOps.INSTANCE, p.getData(Body.BODY)).getOrThrow();
        CompoundTag t = (CompoundTag) enc;
        long game = p.server.overworld().getGameTime();
        // no fight, no armed episode, no adrenaline, nothing left of an earlier crash: the band comes from the fields below
        t.remove("episode");
        t.putDouble("adrenaline", 0.0);
        t.putLong("combat_until", 0L);
        t.putLong("crash_until", 0L);
        switch (band) {
            case BodyBand.WORN -> {
                t.putDouble("reserve", 0.5);
                t.putDouble("glycogen", 1.0);
                t.putDouble("fatigue", 0.65);
                t.putLong("awake_since", game);
            }
            case BodyBand.SPENT, BodyBand.CRASH -> {
                t.putDouble("reserve", 0.0);
                t.putDouble("glycogen", 0.0);
                t.putDouble("fatigue", 1.0);
                t.putLong("awake_since", game);
                if (band == BodyBand.CRASH) t.putLong("crash_until", p.server.getTickCount() + CRASH_TICKS);
            }
            default -> {
                t.putDouble("reserve", 1.0);
                t.putDouble("glycogen", 1.0);
                t.putDouble("fatigue", 0.0);
                t.putDouble("strain", 0.0);
                t.putLong("awake_since", game);
            }
        }
        BodyData nd = BodyData.CODEC.parse(NbtOps.INSTANCE, t).getOrThrow();
        p.setData(Body.BODY, nd);
        Body.changed(p);
        // the replaced attachment has no "last band sent": send the band at once so a client on another band follows
        if (p.connection != null) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new BodyBandPayload(p.getId(), Body.read(p).band()));
        }
        return true;
    }
}
