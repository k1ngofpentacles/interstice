package dev.movingcastle.interstice.fluxbrain.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.movingcastle.interstice.Interstice;
import dev.movingcastle.interstice.fluxbrain.FluxbrainRegistry;
import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import dev.movingcastle.interstice.fluxbrain.shell.ShellMesh;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.BitSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * F8b: draws a formed brain's hull shell as one mesh. Called from {@link OrganRenderer} for a formed Crimson Heart: the
 * heart's block entity renderer, so it follows a Sable sub-level's pose like the organs do.
 * <ul>
 *   <li>Each size's {@link ShellMesh} is read once by a client reload listener (the jar's own files, resource packs may replace
 *   them). A {@link VertexBuffer} is built lazily per (size, rotation) the first time a heart needs it and uploaded once: vertices
 *   are position, atlas uv and a colour that carries the vanilla face shade of the face's WORLD direction (up 1.0, down 0.5,
 *   east/west 0.6, north/south 0.8; the rotation matters only for that) and the band tint.</li>
 *   <li>One draw call per formed brain: the {@code position_tex_color} shader, the mesh's own atlas, the brightness in the
 *   shader colour. A band change re-bakes the colours of that buffer once (rare, a few ms; it is not per frame).</li>
 * </ul>
 * Damage cut-out is F8c: until then a broken formed block leaves a hole the mesh does not show.
 */
public final class ShellRenderer {
    private static final Logger LOG = LoggerFactory.getLogger("interstice");
    public static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "textures/block/fluxbrain/shell_atlas.png");
    private static final float ATLAS_W = 256F, ATLAS_H = 48F, UV_SCALE = 64F;
    /** The atlas skin indices (shell_atlas.json): 0-15 grey_matter, 16-31 grey_matter_stained, 32 eye_lens, 33 taint_pustule. */
    private static final int SKIN_STAINED_FROM = 16, SKIN_LENS = 32;
    /** PROVISIONAL(shell-light): the sky brightness the hull is lit by, read just above the hull, and the heart's block light. */
    private static final int SKY_PROBE_ABOVE = 1;

    private static volatile Map<Integer, ShellMesh> meshes = Map.of();
    /** index = sizeIndex * 4 + rotation; render thread only. */
    private static final Buffer[] BUFFERS = new Buffer[ShellMesh.SIZES.length * 4];

    private static final class Buffer {
        /** Null: every quad of a per-brain buffer is cut (nothing to draw). */
        final VertexBuffer vb;
        final String band;
        /** The heart's cut version the buffer was built for (-1 for the shared buffers). */
        final int version;

        Buffer(VertexBuffer vb, String band, int version) {
            this.vb = vb;
            this.band = band;
            this.version = version;
        }

        void free() {
            if (vb != null) {
                vb.close();
            }
        }
    }

    // ---- F8c: per-brain buffers while a brain has holes ----

    /** Rebuilds of one brain start at most this far apart: a burst of breaks (an explosion) is one rebuild, not one per block. PROVISIONAL(cut-coalesce) */
    private static final long COALESCE_NANOS = 100_000_000L;

    /** Vertex data built off the render thread; closed after the upload. */
    private record Built(ByteBufferBuilder bytes, MeshData mesh, int quads, double millis) {
        void close() {
            if (mesh != null) {
                mesh.close();
            }
            bytes.close();
        }
    }

    private static final class Brain {
        Buffer current;
        CompletableFuture<Built> pending;
        int pendingVersion;
        String pendingBand;
        long lastStart;
        int failedVersion = -1;
        String failedBand = "";
        int size;
        int cuts;
    }

    /** Render thread only. */
    private static final Map<HeartBlockEntity, Brain> BRAINS = new IdentityHashMap<>();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "interstice-shell-rebuild");
        t.setDaemon(true);
        return t;
    });

    private ShellRenderer() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener(new Loader()));
        HeartBlockEntity.onClientForget = ShellRenderer::forget;
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> clearBrains());
    }

    /** A heart unloaded or was removed on the client (any thread that unloads chunks is the render thread's tick): frees its buffer. */
    public static void forget(HeartBlockEntity h) {
        Brain b = BRAINS.remove(h);
        if (b != null) {
            freeBrain(b);
        }
    }

    private static void clearBrains() {
        for (Brain b : BRAINS.values()) {
            freeBrain(b);
        }
        BRAINS.clear();
    }

    private static void freeBrain(Brain b) {
        if (b.current != null) {
            b.current.free();
        }
        if (b.pending != null) {
            CompletableFuture<Built> p = b.pending;
            p.whenComplete((built, err) -> {
                if (built != null) {
                    built.close();   // never uploaded: release the off-heap vertex data (any thread, no GL)
                }
            });
        }
    }

    /** The number of per-brain buffers alive (tests of the client side cannot run headless; this is for a debug read). */
    public static int brainBuffers() {
        return BRAINS.size();
    }

    /** The mesh of a size the client has read (null before the first reload or when a file is missing). */
    public static ShellMesh mesh(int size) {
        return meshes.get(size);
    }

    // ---- bounds ----

    /** The mesh's box turned and moved to the heart, in the heart's own coordinates (plot coordinates on a ship). */
    public static AABB bounds(HeartBlockEntity h) {
        ShellMesh m = mesh(h.formedSize());
        BlockPos hp = h.getBlockPos();
        if (m == null) {
            return new AABB(hp);
        }
        int rot = h.formedRotation();
        double dx = -ShellMesh.rotX(m.heartX, m.heartZ, rot), dy = -m.heartY, dz = -ShellMesh.rotZ(m.heartX, m.heartZ, rot);
        double minX = 1e9, minY = 1e9, minZ = 1e9, maxX = -1e9, maxY = -1e9, maxZ = -1e9;
        for (int i = 0; i < 8; i++) {
            double px = m.bounds[(i & 1) == 0 ? 0 : 3], py = m.bounds[(i & 2) == 0 ? 1 : 4], pz = m.bounds[(i & 4) == 0 ? 2 : 5];
            double qx = px - 0.5, qz = pz - 0.5;   // the integer rotation turns blocks about block (0, 0)'s centre
            double rx = switch (rot & 3) { case 0 -> qx; case 1 -> -qz; case 2 -> -qx; default -> qz; };
            double rz = switch (rot & 3) { case 0 -> qz; case 1 -> qx; case 2 -> -qz; default -> -qx; };
            double wx = hp.getX() + dx + 0.5 + rx, wy = hp.getY() + dy + py, wz = hp.getZ() + dz + 0.5 + rz;
            minX = Math.min(minX, wx);
            maxX = Math.max(maxX, wx);
            minY = Math.min(minY, wy);
            maxY = Math.max(maxY, wy);
            minZ = Math.min(minZ, wz);
            maxZ = Math.max(maxZ, wz);
        }
        return new AABB(minX - 1, minY - 1, minZ - 1, maxX + 1, maxY + 1, maxZ + 1);
    }

    /**
     * How far from the camera a formed heart still draws: the hull's longest side plus the chunks the player sees. At 12 chunks
     * and the 48 hull that is 12 x 16 + 48 = 240 blocks.
     */
    public static int viewDistance(HeartBlockEntity h) {
        ShellMesh m = mesh(h.formedSize());
        int length = m == null ? 48 : Math.max(m.dimX, Math.max(m.dimY, m.dimZ));
        return Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 + length;
    }

    // ---- drawing ----

    public static void draw(HeartBlockEntity h, PoseStack pose, int heartLight) {
        ShellMesh m = mesh(h.formedSize());
        var level = Minecraft.getInstance().level;
        if (m == null || level == null) {
            return;
        }
        int rot = h.formedRotation() & 3;
        Buffer buf = null;
        if (h.cutCount() > 0) {
            buf = brainBuffer(h, m, rot);   // F8c: holes: the brain's own buffer (the old one, or the shared one, until the new one is ready)
        } else {
            forget(h);
        }
        if (buf == null) {
            buf = buffer(m, rot, h.band());
        }
        if (buf == null || buf.vb == null) {
            return;
        }
        float bright = brightness(h, m, rot, heartLight);
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
        mv.translate(-ShellMesh.rotX(m.heartX, m.heartZ, rot) + 0.5F, -m.heartY, -ShellMesh.rotZ(m.heartX, m.heartZ, rot) + 0.5F);
        mv.rotateY((float) Math.toRadians(-90.0 * rot));
        mv.translate(-0.5F, 0F, -0.5F);
        RenderSystem.setShaderTexture(0, ATLAS);
        RenderSystem.setShaderColor(bright, bright, bright, 1F);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        buf.vb.bind();
        buf.vb.drawWithShader(mv, RenderSystem.getProjectionMatrix(), GameRenderer.getPositionTexColorShader());
        VertexBuffer.unbind();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
    }

    /**
     * PROVISIONAL(shell-light): one light for the whole mesh. Block light is the heart's packed light (the hall inside the hull);
     * sky light is read in the heart's own level one block above the hull's top, so a hull in a cave is dark and one in the open is
     * bright (with the day and night factor); the mesh is not shadowed part by part. The vanilla lightmap's curve is used on both.
     */
    private static float brightness(HeartBlockEntity h, ShellMesh m, int rot, int heartLight) {
        var level = Minecraft.getInstance().level;
        int block = LightTexture.block(heartLight);
        BlockPos top = h.getBlockPos().above(Math.max(0, Mth.ceil(m.bounds[4]) - m.heartY) + SKY_PROBE_ABOVE);
        int sky = level.hasChunkAt(top) ? level.getBrightness(LightLayer.SKY, top) : LightTexture.sky(heartLight);
        float skyScale = 0.05F + 0.95F * level.getSkyDarken(1.0F);
        float b = LightTexture.getBrightness(level.dimensionType(), block);
        float s = LightTexture.getBrightness(level.dimensionType(), sky) * skyScale;
        return Mth.clamp(Math.max(b, s), 0.04F, 1F);
    }

    private static Buffer buffer(ShellMesh m, int rot, String band) {
        int ix = sizeIndex(m.size) * 4 + rot;
        Buffer b = BUFFERS[ix];
        if (b != null && b.band.equals(band)) {
            return b;
        }
        if (b != null) {
            b.free();
            BUFFERS[ix] = null;
        }
        try {
            Built built = build(m, rot, tints(band), new BitSet());
            BUFFERS[ix] = new Buffer(upload(built), band, -1);
        } catch (RuntimeException e) {
            LOG.warn("shell mesh {} could not be uploaded: {}", m.size, e.toString());
        }
        return BUFFERS[ix];
    }

    private static int sizeIndex(int size) {
        for (int i = 0; i < ShellMesh.SIZES.length; i++) {
            if (ShellMesh.SIZES[i] == size) {
                return i;
            }
        }
        throw new IllegalArgumentException("size " + size);
    }

    /** The colour multiplier of a skin in a band: grey the lining group, stained the vein group, lens and pustule none (decisions.md:861, :886). */
    private static int tintOf(int skin, String band) {
        if (band.equals("fed") || skin >= SKIN_LENS) {
            return 0xFFFFFF;
        }
        return HullTint.colourOf(FluxbrainRegistry.HULL.stream().filter(h -> h.id().equals(skin >= SKIN_STAINED_FROM ? "grey_matter_stained" : "grey_matter"))
                .findFirst().orElseThrow().block().get(), band);
    }

    /** The vanilla face shade of a template normal after {@code rot} clockwise quarter turns. */
    static float shade(int normal, int rot) {
        return switch (normal) {
            case 2 -> 1.0F;
            case 3 -> 0.5F;
            default -> {
                int c = switch (normal) { case 0 -> 0; case 4 -> 1; case 1 -> 2; default -> 3; };   // east, south, west, north
                yield ((c + rot) & 1) == 0 ? 0.6F : 0.8F;
            }
        };
    }

    /** The colour multiplier of every atlas skin in a band (render thread: reads the block registry). */
    private static int[] tints(String band) {
        int[] tint = new int[34];
        for (int s = 0; s < tint.length; s++) {
            tint[s] = tintOf(s, band);
        }
        return tint;
    }

    /**
     * Builds vertex data for the quads of the owners not in {@code cuts}. Pure CPU and off-heap memory, no GL: it runs on the
     * render thread for a shared buffer and on the worker for a brain with holes. The caller owns the result.
     */
    private static Built build(ShellMesh m, int rot, int[] tint, BitSet cuts) {
        long t0 = System.nanoTime();
        int kept = m.keptQuads(cuts);
        ByteBufferBuilder bytes = new ByteBufferBuilder(Math.max(256, kept * 4 * 24));
        try {
            BufferBuilder b = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int q = 0; q < m.quadCount; q++) {
                if (!m.quadKept(q, cuts)) {
                    continue;
                }
                float shade = shade(m.quadNormal(q), rot);
                int t = tint[Math.min(m.quadSkin(q), tint.length - 1)];
                int r = Math.round(shade * (t >> 16 & 255)), g = Math.round(shade * (t >> 8 & 255)), bl = Math.round(shade * (t & 255));
                for (int v = 0; v < 4; v++) {
                    b.addVertex(m.vertexPos(q, v, 0) * 0.5F, m.vertexPos(q, v, 1) * 0.5F, m.vertexPos(q, v, 2) * 0.5F)
                            .setUv(m.vertexUv(q, v, 0) / UV_SCALE / ATLAS_W, m.vertexUv(q, v, 1) / UV_SCALE / ATLAS_H)
                            .setColor(r, g, bl, 255);
                }
            }
            MeshData mesh = b.build();   // null when every quad is cut
            return new Built(bytes, mesh, kept, (System.nanoTime() - t0) / 1e6);
        } catch (RuntimeException e) {
            bytes.close();
            throw e;
        }
    }

    /** Render thread: uploads built data and releases it. A null vertex buffer means nothing to draw. */
    private static VertexBuffer upload(Built built) {
        try {
            if (built.mesh() == null) {
                return null;
            }
            VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
            try {
                vb.bind();
                vb.upload(built.mesh());
                VertexBuffer.unbind();
            } catch (RuntimeException e) {
                vb.close();
                throw e;
            }
            return vb;
        } finally {
            built.close();   // upload() already closed the mesh; MeshData.close is idempotent
        }
    }

    /**
     * F8c: the buffer of a brain with holes. Returns the one built for the heart's current cuts and band; while a newer one is
     * being built (on the worker) the older one is returned, or null (the caller then draws the shared, uncut one). A rebuild
     * starts only if none is running and the last started at least {@link #COALESCE_NANOS} ago.
     */
    private static Buffer brainBuffer(HeartBlockEntity h, ShellMesh m, int rot) {
        Brain br = BRAINS.computeIfAbsent(h, k -> new Brain());
        if (br.pending != null && br.pending.isDone()) {
            CompletableFuture<Built> p = br.pending;
            br.pending = null;
            try {
                Built built = p.join();
                VertexBuffer vb = upload(built);
                if (br.current != null) {
                    br.current.free();
                }
                br.current = new Buffer(vb, br.pendingBand, br.pendingVersion);
                LOG.warn("REPORT f8c rebuild {} {} {} {}", m.size, br.cuts, built.quads(), String.format("%.1f", built.millis()));
            } catch (RuntimeException e) {
                LOG.warn("shell mesh {} with holes could not be built: {}", m.size, e.toString());
                br.failedVersion = br.pendingVersion;
                br.failedBand = br.pendingBand;
            }
        }
        int version = h.cutVersion();
        String band = h.band();
        boolean stale = br.current == null || br.current.version != version || !br.current.band.equals(band);
        boolean failed = br.failedVersion == version && br.failedBand.equals(band);
        long now = System.nanoTime();
        if (stale && !failed && br.pending == null && now - br.lastStart >= COALESCE_NANOS) {
            BitSet cuts = h.cutsCopy();
            int[] tint = tints(band);
            br.lastStart = now;
            br.pendingVersion = version;
            br.pendingBand = band;
            br.size = m.size;
            br.cuts = cuts.cardinality();
            br.pending = CompletableFuture.supplyAsync(() -> build(m, rot, tint, cuts), WORKER);
        }
        return br.current;
    }

    // ---- loading ----

    private static final class Loader extends SimplePreparableReloadListener<Map<Integer, ShellMesh>> {
        @Override
        protected Map<Integer, ShellMesh> prepare(ResourceManager rm, ProfilerFiller p) {
            Map<Integer, ShellMesh> out = new HashMap<>();
            for (int size : ShellMesh.SIZES) {
                ResourceLocation bin = ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "fluxbrain/shell/hull_" + size + ".bin");
                ResourceLocation json = ResourceLocation.fromNamespaceAndPath(Interstice.MODID, "fluxbrain/shell/hull_" + size + ".json");
                try (InputStream a = rm.open(bin); InputStream b = rm.open(json)) {
                    out.put(size, ShellMesh.parse(a.readAllBytes(), new String(b.readAllBytes(), StandardCharsets.UTF_8)));
                } catch (IOException | RuntimeException e) {
                    LOG.warn("shell mesh {} not loaded: {}", size, e.toString());
                }
            }
            return out;
        }

        @Override
        protected void apply(Map<Integer, ShellMesh> read, ResourceManager rm, ProfilerFiller p) {
            for (int i = 0; i < BUFFERS.length; i++) {
                if (BUFFERS[i] != null) {
                    BUFFERS[i].free();
                    BUFFERS[i] = null;
                }
            }
            clearBrains();
            meshes = Map.copyOf(read);
        }
    }
}
