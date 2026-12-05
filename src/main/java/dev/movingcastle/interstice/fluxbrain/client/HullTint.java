package dev.movingcastle.interstice.fluxbrain.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.movingcastle.interstice.fluxbrain.FluxbrainRegistry;
import dev.movingcastle.interstice.fluxbrain.HullBands;
import dev.movingcastle.interstice.fluxbrain.body.ShipLocator;
import java.io.IOException;
import java.io.Reader;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * F7a: the hull blocks' tint by the ship's band. The model faces carry {@code tintindex 0}; this {@link BlockColor} is
 * white (no tint work) unless the block is on a ship whose heart is in a band other than {@code fed} ({@link HullBands}).
 * The multiplier is {@code BandTints.colour(band, group, base) / base} per channel, so the texture lands near the table's
 * colour; it is cached per block and band. Runs on the chunk-mesh threads, once per tinted face per section compile, never
 * per frame; a band change asks the ship's sections to re-mesh ({@link SableHull#remesh}).
 */
public final class HullTint implements BlockColor {
    private static final int WHITE = 0xFFFFFF;

    /** One block's group and base colour (from {@code fluxbrain/hull_blocks.json}), and its multiplier per band. */
    private record Spec(String group, int base, Map<String, Integer> byBand) {
    }

    private static volatile Map<Block, Spec> specs = Map.of();

    static void register(net.neoforged.bus.api.IEventBus bus) {
        bus.addListener(RegisterColorHandlersEvent.Block.class, e -> {
            HullTint c = new HullTint();
            for (var h : FluxbrainRegistry.HULL) {
                if (h.id().equals("grey_matter") || h.id().equals("grey_matter_stained") || h.id().equals("white_matter")) {
                    e.register(c, h.block().get());
                }
            }
        });
        bus.addListener(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent.class,
                e -> e.registerReloadListener(new Loader()));
        HullBands.onChange = id -> Minecraft.getInstance().execute(() -> {
            if (ModList.get().isLoaded("sable")) {
                SableHull.remesh(id);
            }
        });
    }

    @Override
    public int getColor(BlockState state, BlockAndTintGetter level, BlockPos pos, int index) {
        if (index != 0 || pos == null || !HullBands.any()) {
            return WHITE;
        }
        var mc = Minecraft.getInstance().level;
        if (mc == null) {
            return WHITE;
        }
        UUID ship = ShipLocator.shipId(mc, pos);
        String band = HullBands.band(ship);
        if (band == null) {
            return WHITE;
        }
        Spec s = specs.get(state.getBlock());
        if (s == null) {
            return WHITE;
        }
        return s.byBand.computeIfAbsent(band, b -> {
            int to = BandTints.colour(b, s.group, s.base);
            int r = mult(to >> 16 & 255, s.base >> 16 & 255);
            int g = mult(to >> 8 & 255, s.base >> 8 & 255);
            int bl = mult(to & 255, s.base & 255);
            return (r << 16) | (g << 8) | bl;
        });
    }

    // A BlockColor only multiplies the texture, so a channel can darken but never rise above the texture's own colour:
    // the cap at 255 means bands that LIGHTEN the hull (cold toward cream, surge's brain/lining) do not show on hull blocks.
    // USER decisions.md:861: accepted for lq-426 (a cold ship reads by its plumes and organs, whose white palette cell can
    // lighten); a frost/rime look on the hull belongs to lq-335.
    private static int mult(int to, int base) {
        return Math.min(255, Math.round(to * 255F / Math.max(1, base)));
    }

    /** The multiplier a block gets in a band (for tests and the harness). */
    public static int colourOf(Block block, String band) {
        Spec s = specs.get(block);
        if (s == null) {
            return WHITE;
        }
        int to = BandTints.colour(band, s.group, s.base);
        return (mult(to >> 16 & 255, s.base >> 16 & 255) << 16) | (mult(to >> 8 & 255, s.base >> 8 & 255) << 8)
                | mult(to & 255, s.base & 255);
    }

    private static final class Loader extends SimplePreparableReloadListener<JsonObject> {
        private static final ResourceLocation FILE =
                ResourceLocation.fromNamespaceAndPath("interstice", "fluxbrain/hull_blocks.json");

        @Override
        protected JsonObject prepare(ResourceManager rm, ProfilerFiller p) {
            try (Reader r = rm.openAsReader(FILE)) {
                return JsonParser.parseReader(r).getAsJsonObject();
            } catch (IOException | RuntimeException e) {
                return new JsonObject();
            }
        }

        @Override
        protected void apply(JsonObject root, ResourceManager rm, ProfilerFiller p) {
            Map<Block, Spec> out = new IdentityHashMap<>();
            for (var e : root.entrySet()) {
                var o = e.getValue().getAsJsonObject();
                var c = o.getAsJsonArray("base");
                int base = (c.get(0).getAsInt() << 16) | (c.get(1).getAsInt() << 8) | c.get(2).getAsInt();
                var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                        .get(ResourceLocation.fromNamespaceAndPath("interstice", e.getKey()));
                out.put(block, new Spec(o.get("group").getAsString(), base, new ConcurrentHashMap<>()));
            }
            specs = out;
        }
    }
}
