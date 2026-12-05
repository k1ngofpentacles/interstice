package dev.movingcastle.interstice.fluxbrain.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.movingcastle.interstice.fluxbrain.OrganBlockEntity;
import java.util.HashMap;
import java.util.Map;

/**
 * F6: the one tint table, from {@code assets/interstice/fluxbrain/band_tints.json} (written by {@code tools/gen_fluxbrain.py}
 * from sheet (d)). Per band and palette group (vein, brain, node, lining) a colour moves a share of the way toward a target;
 * the organ renderer asks per quad, F7's hull blocks ask {@link #colour}. Nothing is allocated per frame: the per-draw state
 * is two statics set by {@link #begin} and cleared by {@link #end} (render thread only).
 */
public final class BandTints {
    public static final int NONE = 0;
    public static final int VEIN = 1;
    public static final int BRAIN = 2;
    public static final int NODE = 3;
    public static final int LINING = 4;
    static final String[] NAMES = {"", "vein", "brain", "node", "lining"};
    /** Result flags of {@link Entry#resolve}: draw the quad at full bright / unlit; the low 24 bits are the colour. */
    public static final int FORCE_LIT = 1 << 24;
    public static final int FORCE_DARK = 1 << 25;

    private static final int N_LIT = 0;
    private static final int N_DIM = 1;
    private static final int N_OFF = 2;
    private static final int N_BRIGHT = 3;
    private static final int N_FLICKER = 4;

    /** One band's tint: per group a target and a share, plus the node state. */
    public static final class Entry {
        final int[] to = new int[5];
        final float[] t = new float[5];
        boolean veinLit;
        int nodeKind = N_LIT;
        public float pupil = 0.4F;
        public float sag;
        boolean identity;

        /**
         * The quad's colour for {@code group} given its palette colour {@code base} (0xRRGGBB): the colour with
         * {@link #FORCE_LIT} / {@link #FORCE_DARK} flags, or -1 for "draw it as built". {@code hash} identifies the node and
         * {@code step} the quarter beat, for the crash's flicker.
         */
        public int resolve(int group, int base, int hash, long step) {
            float tt = t[group];
            if (group == NODE) {
                switch (nodeKind) {
                    case N_LIT:
                        return -1;
                    case N_OFF:
                        return mix(base, to[group], tt) | FORCE_DARK;
                    case N_FLICKER:
                        return flicker(hash, step) ? -1 : (mix(base, to[group], tt) | FORCE_DARK);
                    default:
                        return mix(base, to[group], tt);
                }
            }
            boolean lit = group == VEIN && veinLit;
            if (tt <= 0F && !lit) {
                return -1;
            }
            int c = tt <= 0F ? base : mix(base, to[group], tt);
            return lit ? (c | FORCE_LIT) : c;
        }
    }

    /** The parsed table: bands, and which group a (material, lit) pair belongs to. */
    public static final class Table {
        final Map<String, Entry> bands = new HashMap<>();
        // material -> {group when unlit, group when lit}
        final Map<String, int[]> groups = new HashMap<>();

        public int group(String material, boolean lit) {
            int[] g = groups.get(material);
            return g == null ? NONE : g[lit ? 1 : 0];
        }
    }

    private static volatile Table table = new Table();
    private static Entry active;
    private static long step;

    private BandTints() {
    }

    public static void set(Table t) {
        table = t;
    }

    public static Table table() {
        return table;
    }

    static Table parse(JsonObject root) {
        Table out = new Table();
        for (int g = 1; g <= 4; g++) {
            JsonObject d = root.getAsJsonObject("groups").getAsJsonObject(NAMES[g]);
            JsonElement litEl = d.get("lit");
            for (JsonElement m : d.getAsJsonArray("materials")) {
                int[] cur = out.groups.computeIfAbsent(m.getAsString(), k -> new int[2]);
                if (litEl == null || litEl.isJsonNull()) {
                    cur[0] = g;
                    cur[1] = g;
                } else {
                    cur[litEl.getAsBoolean() ? 1 : 0] = g;
                }
            }
        }
        for (var be : root.getAsJsonObject("bands").entrySet()) {
            JsonObject b = be.getValue().getAsJsonObject();
            Entry e = new Entry();
            for (int g = 1; g <= 4; g++) {
                JsonObject d = b.has(NAMES[g]) ? b.getAsJsonObject(NAMES[g]) : null;
                if (d == null) {
                    continue;
                }
                JsonArray c = d.getAsJsonArray("to");
                e.to[g] = (c.get(0).getAsInt() << 16) | (c.get(1).getAsInt() << 8) | c.get(2).getAsInt();
                e.t[g] = d.get("t").getAsFloat();
                if (g == VEIN && d.has("lit")) {
                    e.veinLit = d.get("lit").getAsBoolean();
                }
                if (g == NODE) {
                    e.nodeKind = switch (d.get("state").getAsString()) {
                        case "dim" -> N_DIM;
                        case "off" -> N_OFF;
                        case "bright" -> N_BRIGHT;
                        case "flicker" -> N_FLICKER;
                        default -> N_LIT;
                    };
                }
            }
            if (b.has("pupil")) {
                e.pupil = b.get("pupil").getAsFloat();
            }
            if (b.has("sag")) {
                e.sag = b.get("sag").getAsFloat();
            }
            e.identity = e.nodeKind == N_LIT && !e.veinLit && e.t[VEIN] <= 0F && e.t[BRAIN] <= 0F && e.t[LINING] <= 0F;
            out.bands.put(be.getKey(), e);
        }
        return out;
    }

    /** The band's entry, or null when the band is unknown. */
    public static Entry entry(String band) {
        return table.bands.get(band);
    }

    /**
     * The colour (0xRRGGBB) of a palette colour {@code baseRgb} in the {@code group} ("vein", "brain", "node", "lining") of
     * a band; the base itself for an unknown band or group. For F7's hull blocks, which read the same table.
     */
    public static int colour(String band, String group, int baseRgb) {
        Entry e = entry(band);
        int g = indexOf(group);
        if (e == null || g == NONE) {
            return baseRgb;
        }
        float tt = e.t[g];
        return tt <= 0F ? baseRgb : mix(baseRgb, e.to[g], tt);
    }

    static int indexOf(String group) {
        for (int g = 1; g <= 4; g++) {
            if (NAMES[g].equals(group)) {
                return g;
            }
        }
        return NONE;
    }

    /** Linear move of {@code a} toward {@code b} by {@code t}, per channel (0xRRGGBB). */
    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1F - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1F - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1F - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    // ---- per-draw state ----

    /** Sets the tint of the organ about to be drawn (null for a band that changes nothing). Pair with {@link #end}. */
    static void begin(OrganBlockEntity be, float partial) {
        Entry e = be.getLevel() == null ? null : table.bands.get(be.tintBand());
        if (e == null || e.identity) {
            active = null;
            return;
        }
        active = e;
        double quarter = Math.max(1, be.tintPeriod()) / 4.0;
        step = (long) Math.floor((be.getLevel().getGameTime() - be.tintStamp() + (double) partial) / quarter);
    }

    static void end() {
        active = null;
    }

    static Entry active() {
        return active;
    }

    static long step() {
        return step;
    }

    private static boolean flicker(int hash, long step) {
        int h = hash ^ (int) (step * 0x9E3779B1L);
        h ^= h >>> 15;
        h *= 0x2c1b3c6d;
        h ^= h >>> 12;
        return (h & 1) == 0;
    }

    /** A hash of a quad's first corner at half-block resolution: the quads of one small node agree. */
    static int quadHash(float[] q, int i) {
        int x = (int) Math.floor(q[i] * 2F);
        int y = (int) Math.floor(q[i + 1] * 2F);
        int z = (int) Math.floor(q[i + 2] * 2F);
        return (x * 73856093) ^ (y * 19349663) ^ (z * 83492791);
    }
}
