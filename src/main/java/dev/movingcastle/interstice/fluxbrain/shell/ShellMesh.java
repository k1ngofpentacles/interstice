package dev.movingcastle.interstice.fluxbrain.shell;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;

/**
 * F8b: one hull size's shell mesh, read from {@code assets/interstice/fluxbrain/shell/hull_<n>.bin} (the FBSM v1 format, see
 * {@code tools/fluxbrain/shell_mesh.py}) and {@code hull_<n>.json} (the heart's position and facing in the template). Common
 * side: the server uses the owner list, the client the quads. Immutable once read.
 */
public final class ShellMesh {
    public static final int[] SIZES = {28, 36, 48};
    private static final int HEADER = 44;
    private static final int QUAD_BYTES = 32;
    private static final ConcurrentHashMap<Integer, ShellMesh> SERVER = new ConcurrentHashMap<>();

    public final int size;
    /** The template's dimensions (x = bow, y up, z starboard). */
    public final int dimX;
    public final int dimY;
    public final int dimZ;
    /** Bounds of the quads in block units, template coordinates: minX, minY, minZ, maxX, maxY, maxZ. */
    public final float[] bounds;
    public final int ownerCount;
    public final int quadCount;
    /** The heart's block position in the template and the facing it has there. */
    public final int heartX;
    public final int heartY;
    public final int heartZ;
    public final Direction heartFacing;
    /** Number of blocks of the six hull ids in the template (what the form check compares). */
    public final int hullBlocks;
    private final ByteBuffer data;

    private ShellMesh(ByteBuffer data, JsonObject json) {
        this.data = data;
        if (data.limit() < HEADER || data.getInt(0) != 0x4D534246) {   // "FBSM" little endian
            throw new IllegalArgumentException("not an FBSM file");
        }
        int version = data.getShort(4) & 0xFFFF;
        if (version != 1) {
            throw new IllegalArgumentException("FBSM version " + version);
        }
        size = data.getShort(6) & 0xFFFF;
        ownerCount = data.getInt(8);
        quadCount = data.getInt(12);
        dimX = data.get(16) & 0xFF;
        dimY = data.get(17) & 0xFF;
        dimZ = data.get(18) & 0xFF;
        bounds = new float[6];
        for (int i = 0; i < 6; i++) {
            bounds[i] = data.getFloat(20 + 4 * i);
        }
        if (data.limit() != HEADER + 4 * ownerCount + QUAD_BYTES * quadCount) {
            throw new IllegalArgumentException("FBSM length " + data.limit() + " does not match its counts");
        }
        var heart = json.getAsJsonObject("heart");
        var pos = heart.getAsJsonArray("pos");
        heartX = pos.get(0).getAsInt();
        heartY = pos.get(1).getAsInt();
        heartZ = pos.get(2).getAsInt();
        heartFacing = Direction.byName(heart.get("facing").getAsString());
        if (heartFacing == null || heartFacing.getAxis().isVertical()) {
            throw new IllegalArgumentException("heart facing " + heart.get("facing"));
        }
        hullBlocks = json.get("hull_blocks").getAsInt();
    }

    /** Parses a file pair (any source: the jar for the server, the resource manager for the client). */
    public static ShellMesh parse(byte[] bin, String json) {
        ByteBuffer b = ByteBuffer.wrap(bin.clone()).order(ByteOrder.LITTLE_ENDIAN);
        return new ShellMesh(b, JsonParser.parseString(json).getAsJsonObject());
    }

    /** The mesh of a size read from the mod's own jar, cached (server side and tests). */
    public static ShellMesh of(int size) {
        return SERVER.computeIfAbsent(size, s -> {
            String base = "/assets/interstice/fluxbrain/shell/hull_" + s;
            try {
                return parse(read(base + ".bin"), new String(read(base + ".json"), StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new IllegalStateException("shell mesh " + s + ": " + e, e);
            }
        });
    }

    private static byte[] read(String path) throws IOException {
        try (InputStream in = ShellMesh.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("missing " + path);
            }
            return in.readAllBytes();
        }
    }

    // ---- owners: u8 x, y, z, flags ----

    public int ownerX(int i) {
        return data.get(HEADER + 4 * i) & 0xFF;
    }

    public int ownerY(int i) {
        return data.get(HEADER + 4 * i + 1) & 0xFF;
    }

    public int ownerZ(int i) {
        return data.get(HEADER + 4 * i + 2) & 0xFF;
    }

    /** Flag bit0: the block has quads in the mesh (flag 0 blocks stay drawn as ordinary blocks). */
    public boolean ownerDrawn(int i) {
        return (data.get(HEADER + 4 * i + 3) & 1) != 0;
    }

    // ---- quads: 4 x (u8 x, y, z, u16 u, v) then u16 owner, u8 skin, u8 normal ----

    private int quadBase(int q) {
        return HEADER + 4 * ownerCount + QUAD_BYTES * q;
    }

    /** A vertex coordinate in half blocks (0 x, 1 y, 2 z). */
    public int vertexPos(int q, int v, int axis) {
        return data.get(quadBase(q) + 7 * v + axis) & 0xFF;
    }

    /** The u (0) or v (1) of a vertex in atlas pixels x 64. */
    public int vertexUv(int q, int v, int which) {
        return data.getShort(quadBase(q) + 7 * v + 3 + 2 * which) & 0xFFFF;
    }

    public int quadOwner(int q) {
        return data.getShort(quadBase(q) + 28) & 0xFFFF;
    }

    public int quadSkin(int q) {
        return data.get(quadBase(q) + 30) & 0xFF;
    }

    /** 0 +X, 1 -X, 2 +Y, 3 -Y, 4 +Z, 5 -Z (template axes). */
    public int quadNormal(int q) {
        return data.get(quadBase(q) + 31) & 0xFF;
    }

    /** F8c: the quads a buffer keeps when {@code cuts} (owner bits) are cut out: exactly the quads of uncut owners. */
    public boolean quadKept(int q, java.util.BitSet cuts) {
        return !cuts.get(quadOwner(q));
    }

    public int keptQuads(java.util.BitSet cuts) {
        int n = 0;
        for (int q = 0; q < quadCount; q++) {
            if (quadKept(q, cuts)) {
                n++;
            }
        }
        return n;
    }

    private volatile int[] ownerGrid;

    /** The owner index at a template block position, or -1 (F8c). Built once on first use, dim x dim x dim ints at most. */
    public int ownerAt(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= dimX || y >= dimY || z >= dimZ) {
            return -1;
        }
        int[] g = ownerGrid;
        if (g == null) {
            g = new int[dimX * dimY * dimZ];
            java.util.Arrays.fill(g, -1);
            for (int i = 0; i < ownerCount; i++) {
                int ox = ownerX(i), oy = ownerY(i), oz = ownerZ(i);
                if (ox < dimX && oy < dimY && oz < dimZ) {
                    g[(ox * dimY + oy) * dimZ + oz] = i;
                }
            }
            ownerGrid = g;
        }
        return g[(x * dimY + y) * dimZ + z];
    }

    /** Number of owners with the drawn flag. */
    public int drawnOwners() {
        int n = 0;
        for (int i = 0; i < ownerCount; i++) {
            if (ownerDrawn(i)) {
                n++;
            }
        }
        return n;
    }

    // ---- placement: a template block position to the world, from the heart ----

    /** The template point (x, z) turned {@code r} clockwise quarter turns about block (0, 0) (StructureTemplate's integer rule). */
    public static int rotX(int x, int z, int r) {
        return switch (r & 3) {
            case 0 -> x;
            case 1 -> -z;
            case 2 -> -x;
            default -> z;
        };
    }

    public static int rotZ(int x, int z, int r) {
        return switch (r & 3) {
            case 0 -> z;
            case 1 -> x;
            case 2 -> -z;
            default -> -x;
        };
    }

    /** Clockwise quarter turns that carry the template's heart facing to {@code facing}. */
    public int rotationFor(Direction facing) {
        Direction d = heartFacing;
        for (int r = 0; r < 4; r++) {
            if (d == facing) {
                return r;
            }
            d = d.getClockWise();
        }
        throw new IllegalArgumentException("not a horizontal facing: " + facing);
    }
}
