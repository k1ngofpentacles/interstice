package dev.movingcastle.interstice.fluxbrain;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.movingcastle.interstice.fluxbrain.fin.FinIndex;
import dev.movingcastle.interstice.fluxbrain.ring.EyeRingBlockEntity;
import dev.movingcastle.interstice.fluxbrain.fin.FinTuning;
import dev.movingcastle.interstice.fluxbrain.body.HeartShipBody;
import dev.movingcastle.interstice.fluxbrain.body.ShipBands;
import dev.movingcastle.interstice.fluxbrain.body.ShipLocator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Server wiring for the ship's band (F2): the bands data listener, the loaded-heart set cleanup, and
 * {@code /interstice fluxbrain band [<band>]} (op level 2). PROVISIONAL(body-home).
 */
final class FluxbrainEvents {
    /** How far from the caller the command looks for a heart, in world blocks. */
    static final double RANGE = 64.0;

    private FluxbrainEvents() {
    }

    static void init() {
        dev.movingcastle.interstice.fluxbrain.shell.Scar.init();
        NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, e -> e.addListener(new ShipBands()));
        NeoForge.EVENT_BUS.addListener(AddReloadListenerEvent.class, e -> e.addListener(new FinTuning.Loader()));
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, e -> {
            HeartBlockEntity.clearLoaded();
            EyeRingBlockEntity.clearLoaded();
            FinIndex.clear();
            dev.movingcastle.interstice.fluxbrain.shell.FormedIndex.clearServer();
        });
        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, e -> e.getDispatcher().register(
                Commands.literal("interstice").requires(s -> s.hasPermission(2)).then(Commands.literal("fluxbrain")
                        .then(Commands.literal("band")
                                .executes(c -> show(c.getSource()))
                                .then(Commands.argument("band", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(ShipBands.ids(), b))
                                        .executes(c -> set(c.getSource(), StringArgumentType.getString(c, "band")))))
                        // F5: the harness and tests turn the nearest eye ring's crank, or force a band on it
                        .then(Commands.literal("crank").executes(c -> crank(c.getSource())))
                        // F8b: forms or unforms the nearest heart's shell (the trigger's twin, for tests and the harness)
                        .then(Commands.literal("form").executes(c -> form(c.getSource(), true)))
                        .then(Commands.literal("unform").executes(c -> form(c.getSource(), false)))
                        // F8d: runs the whole activation rite on the nearest heart for the caller or the named player
                        .then(Commands.literal("rite")
                                .executes(c -> rite(c.getSource(), c.getSource().getPlayerOrException()))
                                .then(Commands.argument("player", net.minecraft.commands.arguments.EntityArgument.player())
                                        .executes(c -> rite(c.getSource(),
                                                net.minecraft.commands.arguments.EntityArgument.getPlayer(c, "player")))))
                        // F7d: the harness and tests fill every gland near the nearest heart with goo (the full tank)
                        .then(Commands.literal("goo").executes(c -> goo(c.getSource())))
                        // F7f: pins the nearest heart's ship in place for filming and tests, or lets it go
                        .then(Commands.literal("hold")
                                .then(Commands.literal("on").executes(c -> hold(c.getSource(), true)))
                                .then(Commands.literal("above").then(Commands.argument("y", com.mojang.brigadier.arguments.DoubleArgumentType.doubleArg())
                                        .executes(c -> {
                                            HeartBlockEntity h = nearest(c.getSource());
                                            if (h == null) {
                                                return 0;
                                            }
                                            h.holdWhenAbove(com.mojang.brigadier.arguments.DoubleArgumentType.getDouble(c, "y"));
                                            return 1;
                                        })))
                                .then(Commands.literal("off").executes(c -> hold(c.getSource(), false))))
                        .then(Commands.literal("ringband").then(Commands.argument("band", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        java.util.stream.Stream.concat(ShipBands.ids().stream(), java.util.stream.Stream.of("follow")), b))
                                .executes(c -> ringBand(c.getSource(), StringArgumentType.getString(c, "band"))))))));
    }

    private static EyeRingBlockEntity nearestRing(CommandSourceStack src) {
        Vec3 world = ShipLocator.toWorld(src.getLevel(), src.getPosition());
        EyeRingBlockEntity r = EyeRingBlockEntity.nearest(src.getLevel(), world, RANGE);
        if (r == null) {
            src.sendFailure(Component.literal("no Eye Ring within " + (int) RANGE + " blocks"));
        }
        return r;
    }

    private static int crank(CommandSourceStack src) {
        EyeRingBlockEntity r = nearestRing(src);
        if (r == null) {
            return 0;
        }
        boolean shut = r.crank();
        src.sendSuccess(() -> Component.literal("eye ring at " + r.getBlockPos().toShortString() + (shut ? " shut" : " open")), true);
        return 1;
    }

    /** Test and harness hook: a band forced on the nearest ring ({@code follow} lets it read its heart again). */
    private static int ringBand(CommandSourceStack src, String band) {
        boolean follow = band.equals("follow");
        if (!follow && !ShipBands.has(band)) {
            src.sendFailure(Component.literal("unknown band " + band));
            return 0;
        }
        EyeRingBlockEntity r = nearestRing(src);
        if (r == null) {
            return 0;
        }
        r.forceBand(follow ? null : band);
        src.sendSuccess(() -> Component.literal("eye ring at " + r.getBlockPos().toShortString() + " reads " + r.band()), true);
        return 1;
    }

    private static HeartBlockEntity nearest(CommandSourceStack src) {
        Vec3 world = ShipLocator.toWorld(src.getLevel(), src.getPosition());
        HeartBlockEntity h = HeartBlockEntity.nearest(src.getLevel(), world, RANGE);
        if (h == null) {
            src.sendFailure(Component.literal("no Crimson Heart within " + (int) RANGE + " blocks"));
        }
        return h;
    }

    /** Test and harness hook: fills the glands within 32 blocks of the nearest heart (in the heart's own space, so a ship's plot too). */
    private static int goo(CommandSourceStack src) {
        HeartBlockEntity h = nearest(src);
        if (h == null) {
            return 0;
        }
        net.minecraft.world.level.Level level = h.getLevel();
        var gland = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("interstice", "flux_gland"));
        int n = 0;
        int mb = 0;
        for (net.minecraft.core.BlockPos p : net.minecraft.core.BlockPos.betweenClosed(h.getBlockPos().offset(-32, -32, -32),
                h.getBlockPos().offset(32, 32, 32))) {
            if (level.getBlockState(p).is(gland) && level.getBlockEntity(p) instanceof dev.movingcastle.interstice.fluxbrain.gland.GlandBlockEntity g) {
                mb += g.fillForTest(1000);
                n++;
            }
        }
        final int glands = n, filled = mb;
        src.sendSuccess(() -> Component.literal(glands + " glands filled with " + filled + " mB of goo"), true);
        return glands;
    }

    private static int form(CommandSourceStack src, boolean on) {
        HeartBlockEntity h = nearest(src);
        if (h == null) {
            return 0;
        }
        if (!on) {
            int n = dev.movingcastle.interstice.fluxbrain.shell.ShellForming.unform(src.getLevel(), h);
            src.sendSuccess(() -> Component.literal("heart at " + h.getBlockPos().toShortString() + " unformed, " + n + " blocks"), true);
            return 1;
        }
        var out = dev.movingcastle.interstice.fluxbrain.shell.ShellForming.form(src.getLevel(), h);
        if (!out.formed()) {
            src.sendFailure(Component.literal("the shell " + out.check().describe()));
            return 0;
        }
        src.sendSuccess(() -> Component.literal(out.already() ? "already formed" : "heart at " + h.getBlockPos().toShortString()
                + " formed: " + out.check().describe() + ", " + out.blocksSet() + " blocks in " + String.format("%.1f", out.millis()) + " ms"), true);
        return 1;
    }

    private static int rite(CommandSourceStack src, net.minecraft.server.level.ServerPlayer player) {
        HeartBlockEntity h = nearest(src);
        if (h == null) {
            return 0;
        }
        var r = dev.movingcastle.interstice.fluxbrain.shell.Rite.run(src.getLevel(), h, player);
        if (!r.done()) {
            src.sendFailure(Component.translatable(r.key()));
            return 0;
        }
        src.sendSuccess(() -> Component.literal("rite done for " + player.getGameProfile().getName() + ": " + r.blocks() + " blocks, assembled "
                + r.assembled() + ", " + String.format("%.0f", r.millis()) + " ms"), true);
        return 1;
    }

    private static int hold(CommandSourceStack src, boolean on) {
        HeartBlockEntity h = nearest(src);
        if (h == null) {
            return 0;
        }
        boolean held = h.holdShip(on);
        if (on && !held) {
            src.sendFailure(Component.literal("the heart at " + h.getBlockPos().toShortString() + " is not on a ship (or Sable is absent)"));
            return 0;
        }
        src.sendSuccess(() -> Component.literal("ship of the heart at " + h.getBlockPos().toShortString() + (held ? " held" : " released")), true);
        return 1;
    }

    private static int show(CommandSourceStack src) {
        HeartBlockEntity h = nearest(src);
        if (h == null) {
            return 0;
        }
        src.sendSuccess(() -> Component.literal("heart at " + h.getBlockPos().toShortString() + ": band " + h.band()
                + ", size " + h.size() + ", period " + h.periodTicks() + " ticks"), false);
        return 1;
    }

    private static int set(CommandSourceStack src, String band) {
        if (!ShipBands.has(band)) {
            src.sendFailure(Component.literal("unknown band " + band + " (" + String.join(", ", ShipBands.ids()) + ")"));
            return 0;
        }
        HeartBlockEntity h = nearest(src);
        if (h == null) {
            return 0;
        }
        HeartShipBody.INSTANCE.setBand(src.getLevel(), h.getBlockPos(), band);
        src.sendSuccess(() -> Component.literal("heart at " + h.getBlockPos().toShortString() + " set to " + band), true);
        return 1;
    }
}
