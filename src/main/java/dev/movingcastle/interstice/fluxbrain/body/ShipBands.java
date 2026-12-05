package dev.movingcastle.interstice.fluxbrain.body;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * The ship's state bands, read from {@code data/interstice/fluxbrain/bands.json} (a list; written by
 * {@code tools/gen_fluxbrain.py}). PROVISIONAL(body-home): where the band lives and how it is set is a chief call
 * (decisions.md:795). Lid shares are PROVISIONAL(lid-shares).
 */
public final class ShipBands extends SimpleJsonResourceReloadListener {
    public static final String DEFAULT = "fed";
    /** Used only when the data is not loaded (or lacks {@code fed}). */
    private static final Band FALLBACK = new Band(DEFAULT, false, 1.21, 0, 0, 0, false);
    private static volatile Map<String, Band> bands = Map.of(DEFAULT, FALLBACK);

    /** One band: {@code lids} are fractions of the picture (top, bottom, both sides together). */
    public record Band(String id, boolean far, double period36, double lidTop, double lidBottom, double lidSides,
                       boolean grey) {
    }

    public ShipBands() {
        super(new Gson(), "fluxbrain");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> in, ResourceManager rm, ProfilerFiller profiler) {
        Map<String, Band> out = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> e : in.entrySet()) {
            if (!e.getKey().getNamespace().equals("interstice") || !e.getKey().getPath().equals("bands")
                    || !e.getValue().isJsonArray()) {
                continue;
            }
            for (JsonElement el : e.getValue().getAsJsonArray()) {
                JsonObject o = el.getAsJsonObject();
                JsonObject l = o.getAsJsonObject("lids");
                Band b = new Band(o.get("id").getAsString(), o.get("far").getAsBoolean(), o.get("period_36").getAsDouble(),
                        l.get("top").getAsDouble(), l.get("bottom").getAsDouble(), l.get("sides").getAsDouble(),
                        o.get("grey").getAsBoolean());
                out.put(b.id(), b);
            }
        }
        if (!out.containsKey(DEFAULT)) {
            out.put(DEFAULT, FALLBACK);
        }
        bands = Collections.unmodifiableMap(out);
    }

    public static boolean has(String id) {
        return bands.containsKey(id);
    }

    /** The band of an id; an unknown id (an old save) reads as {@code fed}. */
    public static Band get(String id) {
        Band b = bands.get(id);
        return b != null ? b : bands.get(DEFAULT);
    }

    public static List<String> ids() {
        return List.copyOf(bands.keySet());
    }
}
