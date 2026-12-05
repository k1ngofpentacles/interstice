package dev.movingcastle.interstice.fluxbrain.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.movingcastle.interstice.Interstice;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads {@code assets/<ns>/fluxbrain/shapes/*.json} and the palette ({@code textures/block/fluxbrain/palette.json}, next to
 * the atlas it describes) and bakes every pose once into a flat quad array. Nothing is computed per frame beyond the pose
 * pick. Runs in the reload's prepare step (no GL).
 */
public final class OrganShapes extends SimplePreparableReloadListener<OrganShapes.Loaded> {
    private static final Logger LOGGER = LoggerFactory.getLogger("interstice");
    static final ResourceLocation PALETTE =
            ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "textures/block/fluxbrain/palette.json");
    static final ResourceLocation TINTS =
            ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "fluxbrain/band_tints.json");
    static final ResourceLocation FX =
            ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "fluxbrain/state_fx.json");
    /** Floats per baked quad: 4 vertices of x y z u v, a normal, a lit flag, F6: a tint group and the base colour (0xRRGGBB). */
    public static final int QUAD = 4 * 5 + 3 + 1 + 2;

    /** What one reload prepares: the shapes, the tint table, the white cell's texture box, the far-reading effects. */
    public record Loaded(Map<String, Shape> shapes, BandTints.Table tints, float[] whiteUv, StateFx.Fx fx) {
    }

    private static volatile float[] whiteUv = {0, 0, 0, 0};

    /** The palette's plain white cell (u0 v0 u1 v1): tinted quads are drawn on it with the tint as vertex colour. */
    static float[] whiteUv() {
        return whiteUv;
    }

    /** A baked shape: bounds (minX minY minZ maxX maxY maxZ, shape space), origin, quads per pose name. */
    public record Shape(float[] bounds, float[] origin, Map<String, float[]> poses) {
    }

    private static volatile Map<String, Shape> shapes = Map.of();

    public static Shape get(String id) {
        return shapes.get(id);
    }

    @Override
    protected Loaded prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<String, Shape> out = new HashMap<>();
        BandTints.Table tints = new BandTints.Table();
        StateFx.Fx fx = StateFx.EMPTY;
        float[] white = {0, 0, 0, 0};
        try {
            try (Reader r = manager.openAsReader(TINTS)) {
                tints = BandTints.parse(JsonParser.parseReader(r).getAsJsonObject());
            } catch (Exception ex) {
                LOGGER.warn("[interstice] band tints not loaded: {}", ex.toString());
            }
            try (Reader r = manager.openAsReader(FX)) {
                fx = StateFx.parse(JsonParser.parseReader(r).getAsJsonObject());
            } catch (Exception ex) {
                LOGGER.warn("[interstice] state effects not loaded: {}", ex.toString());
            }
            Map<String, float[]> cells = new HashMap<>();
            Map<String, Integer> rgbs = new HashMap<>();
            float[] size = new float[2];
            try (Reader r = manager.openAsReader(PALETTE)) {
                JsonObject p = JsonParser.parseReader(r).getAsJsonObject();
                JsonArray sz = p.getAsJsonArray("size");
                size[0] = sz.get(0).getAsFloat();
                size[1] = sz.get(1).getAsFloat();
                float cell = p.get("cell").getAsFloat();
                for (var e : p.getAsJsonObject("cells").entrySet()) {
                    JsonObject c = e.getValue().getAsJsonObject();
                    float u = c.get("u").getAsFloat(), v = c.get("v").getAsFloat();
                    // inset half a texel so filtering never reaches the next cell
                    cells.put(e.getKey(), new float[] {(u + 0.5F) / size[0], (v + 0.5F) / size[1],
                            (u + cell - 0.5F) / size[0], (v + cell - 0.5F) / size[1]});
                    if (c.has("rgb")) {
                        JsonArray rg = c.getAsJsonArray("rgb");
                        rgbs.put(e.getKey(), (rg.get(0).getAsInt() << 16) | (rg.get(1).getAsInt() << 8) | rg.get(2).getAsInt());
                    }
                }
            }
            float[] w = cells.get("tint:white");
            if (w != null) {
                white = w;
            }
            for (Map.Entry<ResourceLocation, Resource> e : manager.listResources("fluxbrain/shapes", rl -> rl.getPath().endsWith(".json")).entrySet()) {
                String path = e.getKey().getPath();
                String id = path.substring(path.lastIndexOf('/') + 1, path.length() - 5);
                try (Reader r = e.getValue().openAsReader()) {
                    out.put(id, bake(JsonParser.parseReader(r).getAsJsonObject(), cells, rgbs, tints));
                } catch (Exception ex) {
                    LOGGER.warn("[interstice] organ shape {} not loaded: {}", e.getKey(), ex.toString());
                }
            }
        } catch (Exception ex) {
            LOGGER.warn("[interstice] organ palette not loaded: {}", ex.toString());
        }
        return new Loaded(out, tints, white, fx);
    }

    @Override
    protected void apply(Loaded prepared, ResourceManager manager, ProfilerFiller profiler) {
        shapes = prepared.shapes();
        whiteUv = prepared.whiteUv();
        BandTints.set(prepared.tints());
        StateFx.set(prepared.fx());
    }

    private static float[] arr(JsonArray a) {
        float[] f = new float[a.size()];
        for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsFloat();
        return f;
    }

    static Shape bake(JsonObject root, Map<String, float[]> cells, Map<String, Integer> rgbs, BandTints.Table tints) {
        float[] bounds = arr(root.getAsJsonArray("bounds"));
        float[] origin = arr(root.getAsJsonArray("origin"));
        Map<String, float[]> poses = new HashMap<>();
        for (var pe : root.getAsJsonObject("poses").entrySet()) {
            float[] buf = new float[256 * QUAD];
            int n = 0;
            for (JsonElement pel : pe.getValue().getAsJsonObject().getAsJsonArray("parts")) {
                JsonObject part = pel.getAsJsonObject();
                float[] pivot = arr(part.getAsJsonArray("pivot"));
                double[][] m = matrix(arr(part.getAsJsonArray("rotation")));
                for (JsonElement bel : part.getAsJsonArray("boxes")) {
                    JsonObject b = bel.getAsJsonObject();
                    float[] a = arr(b.getAsJsonArray("from")), z = arr(b.getAsJsonArray("to"));
                    String mat = b.get("material").getAsString();
                    String key = mat + ":" + b.get("tone").getAsInt();
                    float[] uv = cells.get(key);
                    if (uv == null) uv = new float[] {0, 0, 0, 0};
                    float lit = b.get("lit").getAsBoolean() ? 1F : 0F;
                    float grp = tints.group(mat, lit > 0.5F);
                    float base = rgbs.getOrDefault(key, 0x808080);
                    if ((n + 6) * QUAD > buf.length) buf = java.util.Arrays.copyOf(buf, buf.length * 2);
                    for (int f = 0; f < 6; f++) n = face(buf, n, f, a, z, pivot, m, uv, lit, grp, base);
                }
            }
            poses.put(pe.getKey(), java.util.Arrays.copyOf(buf, n * QUAD));
        }
        return new Shape(bounds, origin, poses);
    }

    /** R = Rz * Ry * Rx (degrees), the order the generator documents. */
    private static double[][] matrix(float[] rot) {
        double rx = Math.toRadians(rot[0]), ry = Math.toRadians(rot[1]), rz = Math.toRadians(rot[2]);
        double cx = Math.cos(rx), sx = Math.sin(rx), cy = Math.cos(ry), sy = Math.sin(ry), cz = Math.cos(rz), sz = Math.sin(rz);
        double[][] rxm = {{1, 0, 0}, {0, cx, -sx}, {0, sx, cx}};
        double[][] rym = {{cy, 0, sy}, {0, 1, 0}, {-sy, 0, cy}};
        double[][] rzm = {{cz, -sz, 0}, {sz, cz, 0}, {0, 0, 1}};
        return mul(rzm, mul(rym, rxm));
    }

    private static double[][] mul(double[][] p, double[][] q) {
        double[][] r = new double[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) r[i][j] += p[i][k] * q[k][j];
        return r;
    }

    // per face: normal, then four corners as (x?, y?, z?) picks: 0 = from, 1 = to.
    // Counter-clockwise seen from outside ((v1-v0) x (v2-v0) along the normal), or back-face culling hides the face.
    private static final int[][] NORMAL = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    private static final int[][][] CORNER = {
            {{0, 0, 1}, {0, 0, 0}, {1, 0, 0}, {1, 0, 1}},
            {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}},
            {{0, 0, 0}, {0, 1, 0}, {1, 1, 0}, {1, 0, 0}},
            {{1, 0, 1}, {1, 1, 1}, {0, 1, 1}, {0, 0, 1}},
            {{0, 0, 1}, {0, 1, 1}, {0, 1, 0}, {0, 0, 0}},
            {{1, 0, 0}, {1, 1, 0}, {1, 1, 1}, {1, 0, 1}}};
    private static final int[][] UV = {{0, 1}, {0, 0}, {1, 0}, {1, 1}};

    private static int face(float[] buf, int n, int f, float[] a, float[] z, float[] pivot, double[][] m, float[] uv, float lit,
                            float grp, float base) {
        int o = n * QUAD;
        for (int c = 0; c < 4; c++) {
            int[] k = CORNER[f][c];
            double x = (k[0] == 0 ? a[0] : z[0]) - pivot[0], y = (k[1] == 0 ? a[1] : z[1]) - pivot[1], zz = (k[2] == 0 ? a[2] : z[2]) - pivot[2];
            buf[o++] = (float) (m[0][0] * x + m[0][1] * y + m[0][2] * zz + pivot[0]);
            buf[o++] = (float) (m[1][0] * x + m[1][1] * y + m[1][2] * zz + pivot[1]);
            buf[o++] = (float) (m[2][0] * x + m[2][1] * y + m[2][2] * zz + pivot[2]);
            buf[o++] = UV[c][0] == 0 ? uv[0] : uv[2];
            buf[o++] = UV[c][1] == 0 ? uv[1] : uv[3];
        }
        int[] nm = NORMAL[f];
        buf[o++] = (float) (m[0][0] * nm[0] + m[0][1] * nm[1] + m[0][2] * nm[2]);
        buf[o++] = (float) (m[1][0] * nm[0] + m[1][1] * nm[1] + m[1][2] * nm[2]);
        buf[o++] = (float) (m[2][0] * nm[0] + m[2][1] * nm[1] + m[2][2] * nm[2]);
        buf[o++] = lit;
        buf[o++] = grp;
        buf[o] = base;
        return n + 1;
    }
}
