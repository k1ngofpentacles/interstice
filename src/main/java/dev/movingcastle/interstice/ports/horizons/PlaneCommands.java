// SPDX-License-Identifier: MIT
package dev.movingcastle.interstice.ports.horizons;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.movingcastle.thaumichorizons.planar.RiftBlockEntity;
import dev.movingcastle.thaumichorizons.planar.plane.PlaneConfig;
import dev.movingcastle.thaumichorizons.planar.plane.PlaneCreation;
import dev.movingcastle.thaumichorizons.planar.plane.PlaneData;
import dev.movingcastle.thaumichorizons.planar.plane.PlaneNames;
import dev.movingcastle.thaumichorizons.planar.plane.PlanePresets;
import dev.movingcastle.thaumichorizons.planar.plane.PlaneRecord;
import dev.movingcastle.thaumichorizons.planar.plane.PlaneTransfer;
import dev.movingcastle.thaumichorizons.registry.THPlanar;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Test scaffolding for the QA quests and the render harness (operator only): {@code /interstice plane list|enter <id>|preset <name>|visit <name>}.
 * A preset makes a plane from one of the recipes of the stub-generation previews (forge, storm, charnel, huge; the table is Horizons'
 * {@link PlanePresets}) with a creative rift two blocks in front of the caller as its origin, so the walk in and the exit both work;
 * {@code visit} also enters it. Moved from Horizons' {@code /thaumichorizons plane}.
 */
public final class PlaneCommands {
    private PlaneCommands() {
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("interstice").requires(s -> s.hasPermission(2)).then(Commands.literal("plane")
                .then(Commands.literal("list").executes(PlaneCommands::list))
                .then(Commands.literal("enter").then(Commands.argument("id", IntegerArgumentType.integer(1)).executes(c -> enter(c, IntegerArgumentType.getInteger(c, "id")))))
                .then(Commands.literal("preset").then(Commands.argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(PlanePresets.names(), b)).executes(c -> preset(c, false))))
                .then(Commands.literal("visit").then(Commands.argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(PlanePresets.names(), b)).executes(c -> preset(c, true))))));
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        PlaneData data = PlaneData.get(c.getSource().getServer());
        if (data.count() == 0) {
            c.getSource().sendSuccess(() -> Component.literal("No pocket planes yet."), false);
        }
        for (PlaneRecord r : data.all()) {
            c.getSource().sendSuccess(() -> Component.literal(r.id() + ": " + r.name() + " (radius " + r.radius() + ", colour " + Integer.toHexString(r.colour())
                    + ", effects " + r.effects() + ")"), false);
        }
        return data.count();
    }

    private static int enter(CommandContext<CommandSourceStack> c, int id) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        if (!PlaneTransfer.enter(player, id)) {
            c.getSource().sendFailure(Component.literal("Cannot enter plane " + id));
            return 0;
        }
        return 1;
    }

    private static int preset(CommandContext<CommandSourceStack> c, boolean visit) throws CommandSyntaxException {
        String name = StringArgumentType.getString(c, "name");
        Map<String, Integer> host = PlanePresets.preset(name);
        if (host == null) {
            c.getSource().sendFailure(Component.literal("Presets: " + PlanePresets.names()));
            return 0;
        }
        ServerPlayer player = c.getSource().getPlayerOrException();
        ServerLevel level = player.serverLevel();
        PlaneData data = PlaneData.get(c.getSource().getServer());
        BlockPos rift = player.blockPosition().relative(player.getDirection(), 2);
        PlaneRecord rec = PlaneCreation.build(data.nextId(), "QA " + name, level.random.nextLong(), host, List.of(new int[] {0x8040C0, 100}), PlaneConfig.radiusScale(),
                level.dimension().location().toString(), rift);
        data.put(rec);
        level.setBlock(rift, THPlanar.PLANAR_VORTEX_CREATIVE.get().defaultBlockState(), 3);
        if (level.getBlockEntity(rift) instanceof RiftBlockEntity be) {
            be.setPlaneId(rec.id());
            be.setCreatedDimension(true);
        }
        PlaneNames.sendAll(c.getSource().getServer());
        c.getSource().sendSuccess(() -> Component.literal("Plane " + rec.id() + " \"" + rec.name() + "\" made, radius " + rec.radius() + "; its rift stands two blocks ahead."),
                true);
        if (visit) {
            PlaneTransfer.enter(player, rec.id());
        }
        return rec.id();
    }
}
