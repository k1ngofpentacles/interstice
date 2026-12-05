# SPDX-License-Identifier: MIT
"""Interstice Fluxbrain F7b: the hull structures (28, 36 and 48 blocks long) with the organs placed.

    python mods/interstice/tools/fluxbrain/hull_structures.py            # writes the three .nbt files and the three .json notes
    python mods/interstice/tools/fluxbrain/hull_structures.py --dump 36  # an ASCII cut of one size, nothing written

Plain `python` (not `-I`): needs numpy. A dev tool: its output is committed, it does not run in the build.

Sources (approved round 3, read-only, put on sys.path rather than copied):
  docs/consults/look-blockouts-2026-12-03/gen/brain_hull.py   the hull's voxel shape (real anatomy, `build(k)`)
  docs/concepts/interstice_fluxbrain/gen/hullfit.py            where the organs sit in the 36 hull (constants only)
`brain_hull.build` draws a 36 block hull on a fixed grid. Here its source is read, `LENGTH` and the three grid extents are
replaced for the size asked, and it is run as it is (one block per voxel, k = 1): the shape is not redrawn. Wall (2) and deck
(top at y = -1) stay in blocks at every size, as `LENGTH` scales only the brain.

Hull coordinates in blocks as brain_hull.py: x toward the bow, y up, z to starboard. The structure keeps them: structure x =
east = the bow, z south = starboard, so a heart facing east has its starboard on the south side (HeartBlockEntity.sideOf).

Voxel class -> block (brain_hull's palette keys):
  brain, brain2, groove, stem          -> interstice:grey_matter           (cortex skin, folds, brain stem)
  tbrain, tbrain2, tgroove, vein       -> interstice:grey_matter_stained   (the taint patches)
  white, inner, inner2                 -> interstice:white_matter          (core, and the hall's wet lining)
  deck, deck2                          -> interstice:deck_plate            (full block)
  pustule, node                        -> interstice:taint_pustule         (round 3's sparse spots)
plus round 3's taint growths on the top (`taint_extras`, seed 5): the lit ones become a taint_pustule on the surface; its
unlit stubs and hanging tendrils have no block and are not placed.

Everything the brief lists as a provisional value is a named constant below: PROVISIONAL(heart-aft), PROVISIONAL(breath-vents),
PROVISIONAL(heart-well), PROVISIONAL(gland-columns), PROVISIONAL(lens-offset), PROVISIONAL(sac-skin).
"""
import json
import math
import os
import sys
import types

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", "..", "..", ".."))
MODULE = os.path.join(ROOT, "mods", "interstice")
GEN = os.path.join(ROOT, "docs", "consults", "look-blockouts-2026-12-03", "gen")
HULLFIT = os.path.join(ROOT, "docs", "concepts", "interstice_fluxbrain", "gen")
OUT = os.path.join(MODULE, "src", "main", "resources", "data", "interstice", "structure")
NOTES = os.path.join(MODULE, "tools", "fluxbrain", "hull_structures")
sys.path.insert(0, GEN)
sys.path.insert(0, HULLFIT)
sys.path.insert(0, os.path.join(ROOT, "tools", "structures"))
import hullfit as hf  # noqa: E402  (constants only: GLANDS, HEART_AT, FIN_SPOTS, SAC_Y, DECK, erode)
import nbt  # noqa: E402

NS = "interstice:"
SIZES = (28, 36, 48)
BASE = 36.0                                   # the size hullfit's coordinates are drawn at; others scale by size / BASE

CLASS_TO_BLOCK = {
    "brain": "grey_matter", "brain2": "grey_matter", "groove": "grey_matter", "stem": "grey_matter",
    "tbrain": "grey_matter_stained", "tbrain2": "grey_matter_stained", "tgroove": "grey_matter_stained",
    "vein": "grey_matter_stained",
    "white": "white_matter", "inner": "white_matter", "inner2": "white_matter",
    "deck": "deck_plate", "deck2": "deck_plate",
    "pustule": "taint_pustule", "node": "taint_pustule",
}

# PROVISIONAL(heart-aft): the heart under the port hall's deck, aft (hullfit.HEART_AT, scaled).
# PROVISIONAL(heart-well): the cells over the heart block, up to the hall, are left open (a well in the deck) so the heart can
#   be reached and is not buried; hullfit has its rim "just proud of the deck" and the carcass hook over a grate.
# PROVISIONAL(breath-vents): two vents on the hull's back: no block exists for them (F1 made none); nothing placed.
BREATH_VENT_BLOCK = None
# PROVISIONAL(gland-columns): the four glands of hullfit.GLANDS (x, |z|) on both sides, snapped to the nearest column that has
#   deck under it, open air up to the sac and the sac's interior above; searched within this many blocks.
GLAND_SEARCH = 4
# PROVISIONAL(sac-skin): at one block per voxel the concept's sac skin (one voxel in from the hall's air, 0.33 block at k = 3)
#   would leave a whole block of air between skin and wall; the skin here is the outermost layer of the upper hall's air.
# PROVISIONAL(hull-lift): the bladders fill the whole upper hall (decisions.md:839, "bigger sacs"), not only hullfit's strip above
#   SAC_Y. SAC_CLEAR = blocks of walking headroom kept over the deck (the walkways and the heart well stay clear below the sac);
#   SAC_MID = half width of the midline strip kept clear (the pilot hall and the eye ring's sight line); SAC_X = the sac's reach
#   fore and aft, in blocks at 36 (scaled by size / 36; hullfit's own bound was 12.6, 15 reaches the hall's ends).
SAC_CLEAR = 2.0
SAC_MID = 1.4
SAC_X = 15.0
# PROVISIONAL(hull-trim): F7g. Per size, (fore, aft) reach of the sacs in blocks at 36 (scaled by size / 36 like SAC_X): the lift centre
#   (the sacs' air cells averaged, ServerBalloon.java:140-151) is moved over the mass centre by cutting the sac short at one end.
#   Sizes not listed use SAC_X at both ends.
SAC_REACH = {28: (8.0, 11.0), 36: (10.0, 14.0), 48: (9.0, 15.0)}       # F8a2 re-trim for the half-block hull (48 changed); F8a3: 28 for the one-block wall
# PROVISIONAL(lens-offset): a 2x2 lens cannot sit on the midline of a grid with a voxel on z = 0: it takes z = 0 and +1.
LENS_Z = {1: (0,), 2: (0, 1)}
LENS_ROWS = {1: (1,), 2: (1, 2)}               # voxel rows above the deck's top: round 3's eye centre is DECK + 2.55 = y 1.55

# F8a3 (USER decision, docs/showcase/decisions.md:926 "Thinner 28 wall"): the 28's shell wall is one block (cortex only, no white
#   matter behind it); brain_hull's WALL = 2 is kept for the 36 and 48. Sizes not listed keep brain_hull's own wall.
WALL_BLOCKS = {28: 1}
FACING_OUT = {1: "south", -1: "north"}


# ------------------------------------------------------------------ the hull, from brain_hull.py as it is

def hull_module(size):
    """brain_hull.py run with LENGTH = size and the voxel grid widened by size / 36 (the three np.arange extents)."""
    path = os.path.join(GEN, "brain_hull.py")
    src = open(path, encoding="utf-8").read()
    f = size / BASE
    nx, ny0, ny1, nz = (math.ceil(20 * f) + 2, math.ceil(19 * f) + 2, math.ceil(14 * f) + 2, math.ceil(17 * f) + 2)
    # F8a2 PROVISIONAL(z-grid): the z axis is shifted a quarter block so that, at k = 2, two sub-voxel centres sit at block centre
    #   +-0.25 on every axis (x and y already do); brain_hull's own z axis has a voxel centred on z = 0 and straddles two blocks.
    swaps = [("LENGTH = 36 ", "LENGTH = %d " % size),
             ("np.arange(-20 * k, 20 * k)", "np.arange(-%d * k, %d * k)" % (nx, nx)),
             ("np.arange(-19 * k, 14 * k)", "np.arange(-%d * k, %d * k)" % (ny0, ny1)),
             ("np.arange(-17 * k, 17 * k + 1)", "(np.arange(-%d * k - 1, %d * k + 1) + 0.5)" % (nz, nz))]
    wall = WALL_BLOCKS.get(size)
    if wall is not None:                                           # F8a3: the 28's one-block wall (decisions.md:926)
        swaps.append(("WALL = 2 ", "WALL = %d " % wall))
    for a, b in swaps:
        if src.count(a) != 1:
            raise SystemExit("brain_hull.py changed: %r found %d times" % (a, src.count(a)))
        src = src.replace(a, b)
    mod = types.ModuleType("brain_hull_%d" % size)
    mod.__file__ = path
    exec(compile(src, path, "exec"), mod.__dict__)
    return mod


BLOCK_NAMES = ("grey_matter", "grey_matter_stained", "taint_pustule", "deck_plate", "white_matter")
# the class a block takes the palette key of, and the tie order (F8a2: the outer class wins a tie: cortex, pustule, deck, white)
BLOCK_CLASS = {"grey_matter": "brain", "grey_matter_stained": "tbrain", "taint_pustule": "pustule", "deck_plate": "deck",
               "white_matter": "white"}
TIE_ORDER = {"grey_matter": 5, "grey_matter_stained": 4, "taint_pustule": 3, "deck_plate": 2, "white_matter": 1}


def reduce_blocks(g2, size):
    """F8a2: brain_hull's k = 2 voxels (the concept's half-block grid, z aligned) -> one cell per block, 2x2x2 sub-voxels each.
    A block is solid if ANY sub-voxel is; its class is the block type most of its solid sub-voxels have, ties to the outer
    class (TIE_ORDER). A hall block (hollow) is only a block with no solid sub-voxel and at least one hollow sub-voxel.
    Returns a dict shaped like brain_hull.build(k=1): key, keys, X, Y, Z (block centres), solid, hollow, patch, grey."""
    f = size / BASE
    nx, ny0, ny1, nz = (math.ceil(20 * f) + 2, math.ceil(19 * f) + 2, math.ceil(14 * f) + 2, math.ceil(17 * f) + 2)
    keys = g2["keys"]
    sol2 = g2["solid"]
    shp = tuple(s // 2 for s in sol2.shape)
    if tuple(2 * s for s in shp) != sol2.shape or shp != (2 * nx, ny0 + ny1, 2 * nz + 1):
        raise SystemExit("k=2 grid %s is not twice the block grid" % (sol2.shape,))
    name_of = np.full(len(keys), -1, np.int16)
    for ci, kn in enumerate(keys):
        b = CLASS_TO_BLOCK.get(kn)
        if b is not None:
            name_of[ci] = BLOCK_NAMES.index(b)
    nm2 = np.where(sol2, name_of[np.clip(g2["key"], 0, None)], -1)
    if (nm2[sol2] < 0).any():
        raise SystemExit("a solid sub-voxel with no block class")
    def blk(a):
        return a.reshape(shp[0], 2, shp[1], 2, shp[2], 2)
    counts = np.stack([(blk(nm2 == n)).sum(axis=(1, 3, 5)) for n in range(len(BLOCK_NAMES))], axis=-1).astype(float)
    solid = counts.sum(axis=-1) > 0
    score = counts + 0.01 * np.array([TIE_ORDER[n] for n in BLOCK_NAMES])
    pick = score.argmax(axis=-1)
    key = np.full(shp, -1, np.int16)
    for n, name in enumerate(BLOCK_NAMES):
        key[solid & (pick == n)] = keys.index(BLOCK_CLASS[name])
    hollow = blk(g2["hollow"]).any(axis=(1, 3, 5)) & ~solid
    patch = blk(g2["patch"] & sol2).sum(axis=(1, 3, 5)) * 2 >= np.maximum(1, blk(sol2).sum(axis=(1, 3, 5)))
    grey = solid & np.isin(pick, (0, 1))
    xs = np.arange(-nx, nx) + 0.5
    ys = np.arange(-ny0, ny1) + 0.5
    zs = np.arange(-nz, nz + 1) * 1.0
    X, Y, Z = np.meshgrid(xs, ys, zs, indexing="ij")
    return dict(key=key, keys=keys, X=X, Y=Y, Z=Z, solid=solid, hollow=hollow, patch=patch, grey=grey)


def cortex_lining(g2):
    """F8a3: with a one-block wall, brain_hull's wet lining (white `inner`, laid on the voxels next to the hall) would cover the
    whole cortex layer but its outermost sub-voxel row, and surface blocks would then be classed white. The wall is cortex only
    (no white matter behind it), so the lining sub-voxels inside the cortex depth are cortex (stained on a taint patch)."""
    keys = g2["keys"]
    ki = {k: i for i, k in enumerate(keys)}
    key = g2["key"].copy()
    lin = g2["grey"] & np.isin(key, (ki["inner"], ki["inner2"]))
    key[lin] = np.where(g2["patch"][lin], ki["tbrain"], ki["brain"])
    out = dict(g2)
    out["key"] = key
    return out


class Grid:
    """One size's voxels with index helpers: cells are (i, j, k) = (x, y, z) indices into the brain_hull arrays."""

    def __init__(self, size):
        self.size = size
        self.f = size / BASE
        self.bh = hull_module(size)
        self.g2 = self.bh.build(k=2)
        if size in WALL_BLOCKS:
            self.g2 = cortex_lining(self.g2)
        self.g = reduce_blocks(self.g2, size)
        g = self.g
        self.key, self.keys = g["key"], g["keys"]
        self.X, self.Y, self.Z = g["X"][:, 0, 0], g["Y"][0, :, 0], g["Z"][0, 0, :]
        self.solid, self.hollow = g["solid"], g["hollow"]
        self.shape = self.key.shape
        for axis, edge in ((0, self.solid.any(axis=(1, 2))), (1, self.solid.any(axis=(0, 2))), (2, self.solid.any(axis=(0, 1)))):
            if edge[0] or edge[-1]:
                raise SystemExit("the grid clips the %d hull on axis %d" % (size, axis))

    def ix(self, x):
        return int(math.floor(x - self.X[0] + 0.5))

    def iy(self, y):
        return int(math.floor(y - self.Y[0] + 0.5))

    def iz(self, z):
        return int(math.floor(z - self.Z[0] + 0.5))

    def inside(self, c):
        return all(0 <= c[a] < self.shape[a] for a in range(3))


# ------------------------------------------------------------------ the pieces

def flood(mask, seed):
    """6-connected component of `mask` holding `seed` (a boolean array)."""
    out = np.zeros(mask.shape, bool)
    if not mask[seed]:
        return out
    stack = [seed]
    out[seed] = True
    while stack:
        i, j, k = stack.pop()
        for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            n = (i + d[0], j + d[1], k + d[2])
            if all(0 <= n[a] < mask.shape[a] for a in range(3)) and mask[n] and not out[n]:
                out[n] = True
                stack.append(n)
    return out


def landmarks(gr):
    """brain_airship_r3.landmarks: the aft face of the partition under the callosum, and the nose (frontmost solid on the bow)."""
    g = gr.g
    X, Y, Z, sol = g["X"], g["Y"], g["Z"], gr.solid
    mid = sol & (np.abs(Z) < 0.6) & (Y > hf.DECK) & (Y < hf.DECK + 2.5) & (X > 0)
    face = float(X[mid].min()) - 0.5
    front = sol & (np.abs(Z) < 2.5) & (np.abs(Y) < 1.0)
    nose = float(X[front].max())
    return face, nose


def taint_growths(gr):
    """The lit taint growths of brain_airship_r3.taint_extras (same seed, same draws): the surface voxel each stands on.
    Returns the cells above those voxels that were drawn lit."""
    g = gr.g
    rng = np.random.default_rng(5)
    sol, Y = gr.solid, g["Y"]
    up = sol & ~np.roll(sol, -1, axis=1) & g["patch"] & (Y > 3) & g["grey"]
    idx = np.argwhere(up)
    out = []
    for i in rng.choice(len(idx), size=min(70, len(idx)), replace=False):
        a = idx[i]
        rng.uniform(0.3, 0.75)
        rng.uniform(0.2, 0.6)
        lit = rng.random() < 0.3
        if not lit:
            rng.random()
        else:
            out.append((int(a[0]), int(a[1]) + 1, int(a[2])))
    return out


def build(size):
    gr = Grid(size)
    f = gr.f
    g = gr.g
    cells = {}                      # (i, j, k) -> state string
    notes = {"size": size, "organs": {}, "not_placed": [], "calls": []}

    # 1. the hull, class by class
    for ci, name in enumerate(gr.keys):
        blk = CLASS_TO_BLOCK.get(name)
        if blk is None:
            continue
        for c in np.argwhere(gr.key == ci):
            cells[tuple(int(v) for v in c)] = NS + blk
    for c in taint_growths(gr):
        if gr.inside(c) and tuple(c) not in cells:
            cells[c] = NS + "taint_pustule"

    face, nose = landmarks(gr)
    air = lambda c: gr.inside(c) and c not in cells                       # noqa: E731
    hall = lambda c: gr.inside(c) and bool(gr.hollow[c])                   # noqa: E731

    def deck_under(i, k):
        """The hall cell on the deck at column (i, k): y = -0.5, with a deck plate under it, else None."""
        j = gr.iy(-0.5)
        if hall((i, j, k)) and cells.get((i, j - 1, k)) == NS + "deck_plate":
            return j
        return None

    # 2. the bladder sacs over the glands (gates G2: lift counts enclosed air; Aeronautics' balloon is bounded by airtight blocks,
    #    #aeronautics:envelope, which interstice:bladder_membrane is in). Two sacs, one a side, in the upper hall (hullfit.bladders).
    X, Y, Z = g["X"], g["Y"], g["Z"]
    fore, aft = SAC_REACH.get(size, (SAC_X, SAC_X))                         # PROVISIONAL(hull-trim): the reach per end, see SAC_REACH
    region = gr.hollow & (Y > hf.DECK + SAC_CLEAR) & (np.abs(Z) > SAC_MID) & (X < fore * f) & (X > -aft * f)
    interior = hf.erode(region)
    j_floor = int(np.argmax(region.any(axis=(0, 2))))                       # the lowest layer of the sac region
    glands = []
    for sx in (-1, 1):
        pass
    want = []
    for (gx, gz) in hf.GLANDS:
        for sz in (-1, 1):
            want.append((gx * f, sz * gz * f, sz))
    taken = []
    keep_skin = np.zeros(region.shape, bool)
    for (wx, wz, sz) in want:
        best = None
        for di in range(-GLAND_SEARCH, GLAND_SEARCH + 1):
            for dk in range(-GLAND_SEARCH, GLAND_SEARCH + 1):
                i, k = gr.ix(wx) + di, gr.iz(wz) + dk
                if (i, k) in taken or any(abs(i - a) < 4 and abs(k - b) < 4 for a, b in taken):
                    continue
                j = deck_under(i, k)
                if j is None or not interior[i, j_floor + 1, k] or not region[i, j_floor, k]:
                    continue
                if not all(air((i, jj, k)) or hall((i, jj, k)) for jj in range(j + 1, j_floor)):
                    continue
                if not all(gr.hollow[i, jj, k] for jj in range(j, j_floor)):
                    continue
                if (k > gr.iz(0)) != (sz > 0):
                    continue
                d = (i - gr.ix(wx)) ** 2 + (k - gr.iz(wz)) ** 2
                if best is None or d < best[0]:
                    best = (d, i, j, k)
        if best is None:
            notes["not_placed"].append("a gland near x %.1f z %.1f: no column with deck, open air and a sac above within %d" % (wx, wz, GLAND_SEARCH))
            continue
        taken.append((best[1], best[3]))
        glands.append((best[1], best[2], best[3], sz))
    seeds = [(i, j_floor + 1, k) for (i, j, k, sz) in glands]
    sacs = np.zeros(region.shape, bool)
    for s in seeds:
        sacs |= flood(region, s)
    skin = sacs & ~(hf.erode(region) & sacs)
    for c in np.argwhere(skin):
        cells[tuple(int(v) for v in c)] = NS + "bladder_membrane"
    for (i, j, k, sz) in glands:
        cells.pop((i, j_floor, k), None)                                     # the mouth
        for jj in range(j + 1, j_floor + 1):                                 # the neck: a tube round the column
            for di in (-1, 0, 1):
                for dk in (-1, 0, 1):
                    if (di, dk) != (0, 0):
                        cells[(i + di, jj, k + dk)] = NS + "bladder_membrane"
            if jj < j_floor:
                cells.pop((i, jj, k), None)
        cells[(i, j, k)] = NS + "flux_gland[facing=%s]" % FACING_OUT[sz]
    air_cells = [tuple(int(v) for v in c) for c in np.argwhere(sacs & ~skin)]  # the balloons' air (capacity cells)
    for (i, j, k, sz) in glands:
        air_cells += [(i, jj, k) for jj in range(j + 1, j_floor + 1) if (i, jj, k) not in cells]
    notes["sac_air"] = sorted(set(air_cells))
    notes["organs"]["flux_gland"] = [cell_tag(gr, (i, j, k)) for (i, j, k, sz) in glands]
    notes["sac_cells"] = int(skin.sum())
    notes["sac_air_cells"] = int((sacs & ~skin).sum())

    # 3. the heart, under the port hall's deck, aft; the well over it up to the hall
    hxw, hyw, hzw = (hf.HEART_AT[0] + 1.5) * f, hf.HEART_AT[1] * f, (hf.HEART_AT[2] + 1.5) * f
    hi, hj, hk = gr.ix(hxw), gr.iy(hyw - 0.0 + 0.5 * 0), gr.iz(hzw)
    hj = gr.iy(math.floor(hyw) + 0.5)
    placed = None
    for r in range(0, 5):
        for di in range(-r, r + 1):
            for dk in range(-r, r + 1):
                i, k = hi + di, hk + dk
                j = deck_under(i, k)
                if j is not None and (i, j - 2, k) in cells and k < gr.iz(0) - 1:
                    placed = (i, j - 2, k)
                    break
            if placed:
                break
        if placed:
            break
    if placed is None:
        raise SystemExit("no place for the heart at %d" % size)
    (i, j, k) = placed
    cells[(i, j, k)] = NS + "crimson_heart[facing=east]"
    jj = j + 1
    carved = 0
    while not hall((i, jj, k)):
        if cells.pop((i, jj, k), None) is not None:
            carved += 1
        jj += 1
    notes["organs"]["crimson_heart"] = [cell_tag(gr, placed)]
    notes["heart_well_cells"] = carved

    # 4. the eye ring and the pilot's seat, in the hall on the midline, facing each other
    rx, sx_ = face - 0.55, face - 4.6
    for name, x, facing in (("eye_ring", rx, "west"), ("pilot_seat", sx_, "south")):
        i, k = gr.ix(x), gr.iz(0)
        j = deck_under(i, k)
        if j is None:
            for d in (1, -1, 2, -2):
                j = deck_under(i + d, k)
                if j is not None:
                    i += d
                    break
        if j is None:
            raise SystemExit("no deck under the %s at %d" % (name, size))
        cells[(i, j, k)] = NS + "%s[facing=%s]" % (name, facing)
        notes["organs"][name] = [cell_tag(gr, (i, j, k))]

    # 5. the fins: at hullfit.FIN_SPOTS[size] scaled, on the outermost wall of each side, facing out, grown
    fins = []
    for (fx, fy, _k) in hf.FIN_SPOTS[size]:
        i, j = gr.ix(fx * f), gr.iy(math.floor(fy * f) + 0.5)
        for sd in (-1, 1):
            col = [k for k in range(gr.shape[2]) if (i, j, k) in cells and sd * (gr.Z[k]) > 0]
            if not col:
                raise SystemExit("no wall for a fin at %s" % ((i, j),))
            k = (max(col) if sd > 0 else min(col)) + sd
            if (i, j, k) in cells:
                raise SystemExit("fin cell taken %s" % ((i, j, k),))
            cells[(i, j, k)] = NS + "fin[facing=%s,grown=true,side=%s]" % (FACING_OUT[sd], "starboard" if sd > 0 else "port")
            fins.append((i, j, k))
    notes["organs"]["fin"] = [cell_tag(gr, c) for c in fins]

    # 6. the bow eye: a lens in a ring of stained grey, in the notch between the frontal poles
    n_lens = 1 if size == 28 else 2
    xl = gr.ix(nose)
    zs = [gr.iz(z) for z in LENS_Z[n_lens]]
    js = [gr.iy(hf.DECK + 0.5) + r for r in LENS_ROWS[n_lens]]
    lens = {(xl, j, k) for j in js for k in zs}
    ring = set()
    for (x, j, k) in lens:
        for dj in (-1, 0, 1):
            for dk in (-1, 0, 1):
                c = (x, j + dj, k + dk)
                if c not in lens:
                    ring.add(c)
    for c in ring:
        cells[c] = NS + "grey_matter_stained"
    for c in lens:
        cells[c] = NS + "eye_lens"
    for (x, j, k) in lens | ring:                                           # fill behind the face until the hull is met
        for back in range(1, 7):
            c = (x - back, j, k)
            if c in cells:
                break
            cells[c] = NS + "grey_matter_stained"
    notes["organs"]["eye_lens"] = [cell_tag(gr, c) for c in sorted(lens)]

    notes["not_placed"] += [
        "breath vents (PROVISIONAL(breath-vents)): no block exists for them; hullfit draws two spiracles on the occipital flanks (lungs() at 48 only)",
        "sinew ducts and the blood loop (hullfit.blood_loop): drawn as box runs along the deck edge, not as placed blocks; sinew_duct is a drawn organ with no placement in hullfit",
        "gas necks as a block: none; the neck is a tube of bladder_membrane round each gland's column (their colour is the membrane's: flesh 4)",
        "goo tank and pipes, gullet port, water port and grate, carcass hook, skin plates, lungs, thrusters, the hatch rungs: Create parts or concept dressing, no Interstice block",
        "taint tendrils and unlit growth stubs of round 3's taint_extras: no block",
    ]
    return gr, cells, notes


def cell_tag(gr, c):
    """A cell as hull coordinates (blocks, centre of the voxel)."""
    return [float(gr.X[c[0]]), float(gr.Y[c[1]]), float(gr.Z[c[2]])]


# ------------------------------------------------------------------ output

def write(size, gr, cells, notes):
    lo = [min(c[a] for c in cells) for a in range(3)]
    hi = [max(c[a] for c in cells) for a in range(3)]
    dims = [hi[a] - lo[a] + 1 for a in range(3)]
    blocks = {tuple(c[a] - lo[a] for a in range(3)): state for c, state in cells.items()}
    os.makedirs(OUT, exist_ok=True)
    nbt.write(os.path.join(OUT, "fluxbrain_hull_%d.nbt" % size), nbt.structure(dims, blocks))
    counts = {}
    for state in cells.values():
        name = state.split("[")[0][len(NS):]
        counts[name] = counts.get(name, 0) + 1
    organs = {}
    for name, pts in notes["organs"].items():
        organs[name] = []
        for p in pts:
            c = (gr.ix(p[0]), gr.iy(p[1]), gr.iz(p[2]))
            organs[name].append({"hull": p, "structure": [c[a] - lo[a] for a in range(3)]})
    info = {"size": size, "dimensions": dims, "origin_hull_cell": [float(gr.X[lo[0]]), float(gr.Y[lo[1]]), float(gr.Z[lo[2]])],
            "blocks": len(cells), "counts": dict(sorted(counts.items())), "organs": organs,
            "sac_cells": notes["sac_cells"], "sac_air_cells": notes["sac_air_cells"], "heart_well_cells": notes["heart_well_cells"],
            "not_placed": notes["not_placed"], "within_48_cube": max(dims) <= 48}
    with open(os.path.join(OUT, "..", "..", "..", "..", "..", "..", "tools", "fluxbrain", "fluxbrain_hull_%d.json" % size),
              "w", encoding="utf-8") as fh:
        json.dump(info, fh, indent=1)
        fh.write("\n")
    print("size %d: %s blocks %d, within 48: %s, glands %d, fins %d" % (
        size, dims, len(cells), max(dims) <= 48, counts.get("flux_gland", 0), counts.get("fin", 0)))
    return info


def centres(gr, cells, notes):
    """F7g: (mass centre, lift centre, mass, capacity) in hull blocks. Mass as Sable's MassTracker.java:74-78 (sum of block masses,
    centre weighted by them; blocks outside gen_fluxbrain.HULL_MASSES are 1.0). Lift centre as ServerBalloon.java:140-151: the mean
    of the balloon's air cells' centres (every cell of the balloon, filled or not); the two sacs of a side are one balloon each, and
    each balloon's lift is proportional to its filled share, so the ship's lift centre is the mean over all air cells weighted by
    nothing (both sides fill alike: capacity-limited or output-limited, equal per side by symmetry)."""
    sys.path.insert(0, os.path.join(MODULE, "tools"))
    from gen_fluxbrain import HULL_MASSES
    m = np.zeros(3)
    tot = 0.0
    for c, state in cells.items():
        w = HULL_MASSES.get(state.split("[")[0][len(NS):], 1.0)
        m += w * np.array([gr.X[c[0]], gr.Y[c[1]], gr.Z[c[2]]])
        tot += w
    air = notes["sac_air"]
    lc = np.mean([[gr.X[c[0]], gr.Y[c[1]], gr.Z[c[2]]] for c in air], axis=0)
    return m / tot, lc, tot, len(air)


def report(size):
    gr, cells, notes = build(size)
    mc, lc, mass, cap = centres(gr, cells, notes)
    print("size %d reach %s: mass %.1f centre x %.3f y %.3f z %.3f | lift cells %d centre x %.3f y %.3f z %.3f | dx %+.3f dz %+.3f" % (
        size, SAC_REACH.get(size, (SAC_X, SAC_X)), mass, mc[0], mc[1], mc[2], cap, lc[0], lc[1], lc[2], lc[0] - mc[0], lc[2] - mc[2]))
    return lc[0] - mc[0], lc[2] - mc[2]


def dump(size):
    gr, cells, notes = build(size)
    lo = [min(c[a] for c in cells) for a in range(3)]
    hi = [max(c[a] for c in cells) for a in range(3)]
    sym = {"grey_matter": "g", "grey_matter_stained": "t", "white_matter": "w", "deck_plate": "D", "eye_lens": "E",
           "taint_pustule": "P", "bladder_membrane": "m", "flux_gland": "G", "crimson_heart": "H", "fin": "F",
           "eye_ring": "R", "pilot_seat": "S"}
    for k in range(lo[2], hi[2] + 1, 1):
        if abs(gr.Z[k]) not in (0, 2, 5, 10, 11, 12) and abs(gr.Z[k]) not in (0.0,):
            continue
        print("z", gr.Z[k])
        for j in range(hi[1], lo[1] - 1, -1):
            row = "".join(sym.get(cells.get((i, j, k), "").split("[")[0][len(NS):], ".") for i in range(lo[0], hi[0] + 1))
            print("%5.1f %s" % (gr.Y[j], row))


def main():
    if len(sys.argv) > 2 and sys.argv[1] == "--dump":
        dump(int(sys.argv[2]))
        return
    if len(sys.argv) > 1 and sys.argv[1] == "--centres":
        for size in SIZES:
            report(size)
        return
    for size in SIZES:
        gr, cells, notes = build(size)
        write(size, gr, cells, notes)
        report(size)


if __name__ == "__main__":
    main()
