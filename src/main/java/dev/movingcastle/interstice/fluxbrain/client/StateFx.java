package dev.movingcastle.interstice.fluxbrain.client;

import com.google.gson.JsonObject;
import dev.movingcastle.interstice.fluxbrain.HeartBlockEntity;
import dev.movingcastle.interstice.fluxbrain.HeartWatch;
import dev.movingcastle.interstice.fluxbrain.OrganBlock;
import dev.movingcastle.interstice.fluxbrain.body.ShipLocator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * F6: the effects that make a state read from afar, spawned by the client itself (no packets) for the hearts in
 * {@link HeartWatch} (bands that are far-reading and not fed). Numbers are {@code state_fx.json}, all
 * PROVISIONAL(state-particles); the vents PROVISIONAL(breath-vents). Particle: vanilla {@code DUST} (a coloured, scalable
 * sprite, scale at most 4) given an initial velocity, emitted with {@code ClientLevel.addAlwaysVisibleParticle} (the
 * always-visible flag of LevelRenderer.addParticle, ClientLevel.java:718) so it shows past the normal particle distance.
 * Nothing runs when no heart is in a far band.
 */
public final class StateFx {
    /** One band's effect: a cached dust option and its numbers. */
    public static final class Cfg {
        final DustParticleOptions dust;
        final boolean airborneOnly;
        final Map<String, Double> n = new HashMap<>();

        Cfg(JsonObject o) {
            var c = o.getAsJsonArray("colour");
            dust = new DustParticleOptions(new Vector3f(c.get(0).getAsFloat() / 255F, c.get(1).getAsFloat() / 255F,
                    c.get(2).getAsFloat() / 255F), Math.min(4F, o.get("scale").getAsFloat()));
            airborneOnly = o.has("airborne_only") && o.get("airborne_only").getAsBoolean();
            for (var e : o.entrySet()) {
                if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
                    n.put(e.getKey(), e.getValue().getAsDouble());
                }
            }
            if (o.has("vents")) {
                for (var e : o.getAsJsonObject("vents").entrySet()) {
                    n.put("vent_" + e.getKey(), e.getValue().getAsDouble());
                }
            }
        }

        double d(String k) {
            Double v = n.get(k);
            return v == null ? 0.0 : v;
        }
    }

    public record Fx(Map<String, Cfg> bands) {
    }

    static final Fx EMPTY = new Fx(Map.of());
    private static volatile Fx current = EMPTY;

    /** Per-heart client state: the last beat seen and the last world position (for the ship's motion). */
    private static final class Track {
        long lastBeat = Long.MIN_VALUE;
        String band = "";
        double lx;
        double ly;
        double lz;
        boolean have;
        double vx;
        double vy;
        double vz;
    }

    private static final Map<HeartBlockEntity, Track> TRACKS = new IdentityHashMap<>();

    private StateFx() {
    }

    static Fx parse(JsonObject root) {
        Map<String, Cfg> out = new HashMap<>();
        for (var e : root.getAsJsonObject("bands").entrySet()) {
            out.put(e.getKey(), new Cfg(e.getValue().getAsJsonObject()));
        }
        return new Fx(out);
    }

    static void set(Fx fx) {
        current = fx;
        HeartWatch.far = b -> current.bands().containsKey(b);
        HeartWatch.clear();
        TRACKS.clear();
    }

    /** Called once a client tick. */
    public static void tick() {
        var hearts = HeartWatch.hearts();
        if (hearts.isEmpty()) {
            if (!TRACKS.isEmpty()) {
                TRACKS.clear();
            }
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel lvl = mc.level;
        if (lvl == null || mc.isPaused()) {
            return;
        }
        for (HeartBlockEntity h : hearts) {
            if (h.isRemoved() || h.getLevel() != lvl) {
                continue;
            }
            Cfg cfg = current.bands().get(h.band());
            if (cfg == null) {
                continue;
            }
            Track tr = TRACKS.computeIfAbsent(h, k -> new Track());
            emit(lvl, h, cfg, tr);
        }
    }

    private static int count(RandomSource r, double perSecond) {
        double x = perSecond / 20.0;
        int n = (int) x;
        return r.nextDouble() < x - n ? n + 1 : n;
    }

    private static Vec3 axis(ClientLevel lvl, Vec3 c, Vec3 w, double dx, double dy, double dz) {
        return ShipLocator.toWorld(lvl, c.add(dx, dy, dz)).subtract(w);
    }

    private static void emit(ClientLevel lvl, HeartBlockEntity h, Cfg cfg, Track tr) {
        String band = h.band();
        if (cfg.airborneOnly && !h.airborne()) {
            tr.have = false;
            return;
        }
        RandomSource r = lvl.random;
        double len = h.size();
        Vec3 c = Vec3.atCenterOf(h.getBlockPos());
        Vec3 w = ShipLocator.toWorld(lvl, c);
        Direction f = h.getBlockState().getValue(OrganBlock.FACING);
        Direction rt = f.getClockWise();
        Vec3 fwd = axis(lvl, c, w, f.getStepX(), 0, f.getStepZ());
        Vec3 right = axis(lvl, c, w, rt.getStepX(), 0, rt.getStepZ());
        Vec3 up = axis(lvl, c, w, 0, 1, 0);
        if (tr.have) {
            tr.vx = w.x - tr.lx;
            tr.vy = w.y - tr.ly;
            tr.vz = w.z - tr.lz;
        }
        tr.lx = w.x;
        tr.ly = w.y;
        tr.lz = w.z;
        tr.have = true;
        long period = Math.max(1, h.periodTicks());
        long beat = Math.floorDiv(lvl.getGameTime() - h.stamp(), period);
        if (!band.equals(tr.band)) {
            tr.band = band;
            tr.lastBeat = Long.MIN_VALUE;   // a new band starts its own beat count
        }
        boolean newBeat = beat != tr.lastBeat;
        tr.lastBeat = beat;
        switch (band) {
            case "bleeding" -> {
                // drops falling from the starboard flank, a trail laid behind the ship's motion
                for (int i = count(r, cfg.d("drops_per_s")); i > 0; i--) {
                    Vec3 p = w.add(right.scale(len * 0.12)).add(fwd.scale((r.nextDouble() - 0.5) * 0.3 * len))
                            .add(up.scale(-0.05 * len));
                    lvl.addAlwaysVisibleParticle(cfg.dust, true, p.x, p.y, p.z, 0.0, cfg.d("drop_fall"), 0.0);
                }
                double sp = Math.sqrt(tr.vx * tr.vx + tr.vy * tr.vy + tr.vz * tr.vz);
                Vec3 back = sp > 0.02 ? new Vec3(-tr.vx / sp, -tr.vy / sp, -tr.vz / sp) : fwd.scale(-1.0);
                for (int i = count(r, cfg.d("trail_per_s")); i > 0; i--) {
                    double a = (0.1 + r.nextDouble() * cfg.d("trail_length_per_size")) * len * 0.5;
                    Vec3 p = w.add(back.scale(a)).add(right.scale((r.nextDouble() - 0.5) * 0.15 * len))
                            .add(up.scale((r.nextDouble() - 0.5) * 0.1 * len));
                    lvl.addAlwaysVisibleParticle(cfg.dust, true, p.x, p.y, p.z, 0.0, -0.3, 0.0);
                }
            }
            case "cold" -> {
                if (newBeat && Math.floorMod(beat, (long) cfg.d("every_beats")) == 0) {
                    double rise = cfg.d("rise_per_size") * len * 0.5;
                    for (int side = -1; side <= 1; side += 2) {
                        Vec3 v = w.add(fwd.scale(-cfg.d("vent_aft") * len)).add(right.scale(side * cfg.d("vent_beam") * len))
                                .add(up.scale(cfg.d("vent_up") * len));
                        for (int i = (int) cfg.d("puffs_per_vent"); i > 0; i--) {
                            double s = 0.6 + 0.4 * r.nextDouble();
                            lvl.addAlwaysVisibleParticle(cfg.dust, true, v.x + (r.nextDouble() - 0.5) * 1.5,
                                    v.y + r.nextDouble() * 1.5, v.z + (r.nextDouble() - 0.5) * 1.5,
                                    (r.nextDouble() - 0.5) * 0.6, rise * s, (r.nextDouble() - 0.5) * 0.6);
                        }
                    }
                }
            }
            case "surge" -> {
                if (newBeat) {
                    burst(lvl, cfg, w.add(up.scale(3.4)),   // above the heart's drum (about 3 blocks tall), not inside it
                          (int) cfg.d("per_beat"), cfg.d("speed"));
                }
            }
            case "crash" -> {
                long skip = (long) cfg.d("skip_every");
                if (newBeat && Math.floorMod(beat, skip) != skip - 1) {
                    burst(lvl, cfg, w.add(up.scale(3.4)),   // above the heart's drum (about 3 blocks tall), not inside it
                          (int) cfg.d("per_beat"), cfg.d("speed"));
                }
            }
            case "starving" -> {
                double sp = cfg.d("spread_per_size") * len;
                for (int i = count(r, cfg.d("motes_per_s")); i > 0; i--) {
                    lvl.addAlwaysVisibleParticle(cfg.dust, true, w.x + (r.nextDouble() - 0.5) * 2 * sp, w.y + r.nextDouble() * sp * 0.6,
                            w.z + (r.nextDouble() - 0.5) * 2 * sp, 0.0, cfg.d("fall"), 0.0);
                }
            }
            default -> {
            }
        }
    }

    private static void burst(ClientLevel lvl, Cfg cfg, Vec3 p, int n, double speed) {
        RandomSource r = lvl.random;
        for (int i = 0; i < n; i++) {
            lvl.addAlwaysVisibleParticle(cfg.dust, true, p.x + (r.nextDouble() - 0.5), p.y + (r.nextDouble() - 0.5),
                    p.z + (r.nextDouble() - 0.5), (r.nextDouble() - 0.5) * 2 * speed, r.nextDouble() * speed,
                    (r.nextDouble() - 0.5) * 2 * speed);
        }
    }
}
