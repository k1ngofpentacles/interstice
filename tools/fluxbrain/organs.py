# SPDX-License-Identifier: MIT
"""Interstice Fluxbrain F1a: the organ models, one definition each (the mod's own copy, the source from now on).

Origin: copied 2026-12-04 from docs/concepts/interstice_fluxbrain/gen/organs.py (the approved concept models, sheets a-d,
decisions.md:790; Fluxbrain concept round lq-385), then changed in three ways: the concept-sheet renderer (sketch, numpy)
is imported only when to_scene is called, strap() uses math instead of numpy, and the look judge's round-3 notes 1-4
(docs/consults/look-judge/2026-12-04-fluxbrain-concept-sheets-round3.md) are applied (marked JUDGE-N below).

Each organ is a list of parts (lengths in blocks, x width, y up, z length; boxes {at, size, material, tone 1-5}). A box
may carry "lit" (glowing). Our own shapes, art kit colours. Real anatomy each organ follows: the concept NOTES.md.
"""
import json
import math
import os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = HERE


def B(x, y, z, w, h, l, mat, tone=3, lit=False):
    b = {"at": [round(x, 4), round(y, 4), round(z, 4)], "size": [round(w, 4), round(h, 4), round(l, 4)],
         "material": mat, "tone": int(max(1, min(5, tone)))}
    if lit:
        b["lit"] = True
    return b


def disc(cx, y, cz, r, h, mat, tone=3, n=7, lit=False):
    """A round slab as n strips along x (a stepped circle in the x-z plane)."""
    out = []
    for j in range(n):
        z0 = -r + 2 * r * j / n
        zc = z0 + r / n
        half = math.sqrt(max(0.0, r * r - zc * zc))
        if half > 0.01:
            out.append(B(cx - half, y, cz + z0, 2 * half, h, 2 * r / n + 0.002, mat, tone, lit))
    return out


def blob(cx, cy, cz, rx, ry, rz, mat, tone=3, n=4, lit=False):
    """A rounded lump: stacked stepped discs (an ellipsoid in n layers)."""
    out = []
    for i in range(n):
        t = -1 + (2 * i + 1) / n
        f = math.sqrt(max(0.0, 1 - t * t))
        out += disc(cx, cy + t * ry - ry / n, cz, max(0.02, f * rx), 2 * ry / n, mat, tone, n=5, lit=lit)
    if rz != rx:
        for b in out:                                          # stretch along z
            b["at"][2] = round(cz + (b["at"][2] - cz) * rz / rx, 4)
            b["size"][2] = round(b["size"][2] * rz / rx, 4)
    return out


def lump(cx, cy, cz, rx, ry, rz, mat, tone=3, lit=False):
    """A rounded lump in three boxes (a cross of slabs): reads as a soft mass, not as stacked rings."""
    return [B(cx - rx, cy - 0.65 * ry, cz - 0.65 * rz, 2 * rx, 1.3 * ry, 1.3 * rz, mat, tone, lit),
            B(cx - 0.65 * rx, cy - ry, cz - 0.65 * rz, 1.3 * rx, 2 * ry, 1.3 * rz, mat, tone, lit),
            B(cx - 0.65 * rx, cy - 0.65 * ry, cz - rz, 1.3 * rx, 1.3 * ry, 2 * rz, mat, tone, lit)]


def P(name, boxes, pivot=(0, 0, 0), rot=(0, 0, 0)):
    return {"name": name, "pivot": [round(float(v), 4) for v in pivot], "rotation": [round(float(v), 3) for v in rot],
            "boxes": boxes}


def strap(name, p0, p1, normal, segs):
    """A strap lying on one face of a box-shaped body, from p0 up to p1 (both on that face), as one part.
    normal: '+x', '-x', '+z' or '-z', the face's outward side; segs: (u0, u1, wide, thick, material, tone) along it."""
    p0 = [float(v) for v in p0]
    d = [float(b) - a for a, b in zip(p0, p1)]
    L = math.sqrt(sum(v * v for v in d))
    d = [v / L for v in d]
    ry = math.degrees(math.asin(max(-1.0, min(1.0, -d[2]))))
    rz = math.degrees(math.atan2(d[1], d[0])) if normal[1] == "z" else 90.0
    boxes = []
    for sg in segs:
        (u0, u1, wide, thick, mat, tone), off = sg[:6], (sg[6] if len(sg) > 6 else 0.0)
        if normal[1] == "z":                     # width along local y, thickness along local z (the face's normal)
            z0 = 0.0 if normal[0] == "+" else -thick
            boxes.append(B(p0[0] + u0 * L, p0[1] - wide / 2 + off, p0[2] + z0, (u1 - u0) * L, wide, thick, mat, tone))
        else:                                    # turned 90 about z: local y points along -x, width along local z
            y0 = -thick if normal[0] == "+" else 0.0
            boxes.append(B(p0[0] + u0 * L, p0[1] + y0, p0[2] - wide / 2 + off, (u1 - u0) * L, thick, wide, mat, tone))
    return P(name, boxes, pivot=tuple(p0), rot=(0.0, ry, rz))


def to_scene(parts, at=(0, 0, 0), yaw=0.0, scale=1.0, tint=None):
    """Concept-kit parts -> a sketch Scene placed at `at`, turned by yaw (degrees about y, around the model origin).
    tint: optional {material: (material, tone shift)} swap, used for the state pictures.
    Concept-sheet use only: needs the concept tool path (sketch) and numpy, imported here."""
    import sys
    import numpy as np
    root = os.path.abspath(os.path.join(HERE, "..", "..", "..", ".."))
    sys.path.insert(0, os.path.join(root, "docs", "consults", "look-blockouts-2026-12-03", "gen"))
    sys.path.insert(0, os.path.join(root, "docs", "concepts", "fae", "gen"))
    from sketch import Scene, col, part
    s = Scene()
    place = part((0, 0, 0), (0, yaw, 0), at)
    if scale != 1.0:
        sc = np.eye(4)
        sc[:3, :3] *= scale
        place = place @ sc
    for p in parts:
        m = place @ part(p["pivot"], p["rotation"])
        for b in p["boxes"]:
            mat, tone = b["material"], b["tone"]
            if tint and mat in tint:
                mat, shift = tint[mat]
                tone = max(0, min(5, tone + shift))
            s.box(b["at"], b["size"], col(mat, tone), m, lit=b.get("lit", False), grain=0.04)
    return s


def write_kit(sheet, parts):
    """Write <id>.json beside the sheets for the concept kit (lit flags stripped)."""
    clean = []
    for p in parts:
        clean.append({**p, "boxes": [{k: v for k, v in b.items() if k != "lit"} for b in p["boxes"]]})
    sheet = dict(sheet, parts=clean)
    path = os.path.join(OUT, sheet["id"] + ".json")
    with open(path, "w", encoding="utf-8") as f:
        json.dump(sheet, f, indent=1)
    return path


# ------------------------------------------------------------------ the Crimson Heart (3 x 3 x 3)

HEART_LO, HEART_HI, HEART_TOP = 0.2, 2.8, 2.9    # the stone drum's faces and the top of its stone


def sac_vein_y(ax, ay, az, ra):
    """JUDGE-1 (round 3, note 1): the receiving sac's vein is an off-centre Y (a stem left of the middle forking into a
    long leaning arm and a short one), not a centred cross."""
    f = az + ra * 0.8
    sx = ax - 0.3 * ra
    return [B(sx, ay - ra * 0.9, f, 0.035, ra * 1.05, 0.03, "taint", 3),                  # the stem, from the foot
            B(sx - 0.1 * ra, ay + 0.15 * ra, f, 0.035, 0.45 * ra, 0.03, "taint", 3),       # the long arm, leaning left
            B(sx - 0.22 * ra, ay + 0.55 * ra, f, 0.035, 0.35 * ra, 0.03, "taint", 3),
            B(sx + 0.1 * ra, ay + 0.15 * ra, f, 0.035, 0.3 * ra, 0.03, "taint", 3)]       # the short arm


def crimson_heart(beat=0.0):
    """The Sanguine Levitator grown large (approved look, decisions.md:400-415), its faces as approved (sketch S1, :406,
    :408): warm black coursed stone, iron bands on the top and bottom edges, iron corner posts with gold studs, and in
    the middle of each face one block's width of the approved face: the crimson runner with two small iron ports low on
    either side, ruby lit. The top is the blood engine's iris (gold ring, eight slits), the face the user chose it for
    (:400). Muscle is laid on it: three bands of unequal width that wrap a corner each on the slant, thick in the middle,
    thinning to pale tendons rooted in the top band and the base, leaving the runners and ports bare; violet vessels
    in the grooves. A fish's single loop: a thin receiving sac (atrium) where the sinew duct returns, a thick ringed
    pear-shaped bulb where the blood leaves. beat 0 relaxed (sac full, bands thin, lights low) .. 1 beating (sac small,
    bands thicker, bulb swollen, ports and slits flaring). Origin: the block-space corner; the iris stands at y 2.98-3.04."""
    b = beat
    lo, hi, top = HEART_LO, HEART_HI, HEART_TOP
    w = hi - lo
    glow = 2 + int(round(3 * b))                                                  # ruby light: low at rest, flaring
    drum = [B(lo, 0.0, lo, w, top, w, "char", 2),                                 # warm black stone
            B(lo - 0.005, 0.97, lo - 0.005, w + 0.01, 0.03, w + 0.01, "char", 1),  # coursing (mortar lines)
            B(lo - 0.005, 1.93, lo - 0.005, w + 0.01, 0.03, w + 0.01, "char", 1),
            B(lo - 0.03, 0.0, lo - 0.03, w + 0.06, 0.2, w + 0.06, "wrought_iron", 2),          # iron band, bottom edge
            B(lo - 0.03, top - 0.2, lo - 0.03, w + 0.06, 0.2, w + 0.06, "wrought_iron", 2)]    # iron band, top edge
    for (x, z) in ((lo, lo), (hi, lo), (lo, hi), (hi, hi)):
        drum += [B(x - 0.06, 0.0, z - 0.06, 0.12, top, 0.12, "wrought_iron", 3),               # corner post
                 B(x - 0.08, top - 0.3, z - 0.08, 0.16, 0.12, 0.16, "gold", 3),                # gold studs
                 B(x - 0.08, 0.18, z - 0.08, 0.16, 0.12, 0.16, "gold", 3)]

    def face(f, u, y, du, dy, d, mat, tone, lit=False):
        if f == "+z":
            return B(lo + u, y, hi, du, dy, d, mat, tone, lit)
        if f == "-z":
            return B(lo + u, y, lo - d, du, dy, d, mat, tone, lit)
        if f == "+x":
            return B(hi, y, lo + u, d, dy, du, mat, tone, lit)
        return B(lo - d, y, lo + u, d, dy, du, mat, tone, lit)
    mid = w / 2
    for f in ("+z", "-z", "+x", "-x"):                                            # the approved face, one block wide
        drum.append(face(f, mid - 0.15, 0.2, 0.3, top - 0.4, 0.02, "blood", 2))   # the crimson runner
        for du in (-0.45, 0.25):                                                  # two small iron ports, low
            drum += [face(f, mid + du, 0.42, 0.2, 0.26, 0.04, "wrought_iron", 1),
                     face(f, mid + du + 0.06, 0.48, 0.08, 0.13, 0.05, "blood", glow, True)]
    # the top: the blood engine's iris, an iron plate, rivets in the corners, a gold ring, eight slits round a ruby eye
    ctr = 1.5
    plate = [B(lo, top, lo, w, 0.08, w, "wrought_iron", 2)]
    for (x, z) in ((lo + 0.22, lo + 0.22), (hi - 0.22, lo + 0.22), (lo + 0.22, hi - 0.22), (hi - 0.22, hi - 0.22)):
        plate.append(B(x - 0.07, top + 0.08, z - 0.07, 0.14, 0.03, 0.14, "wrought_iron", 4))
    plate += (disc(ctr, top + 0.08, ctr, 1.15, 0.05, "gold", 3, n=7) + disc(ctr, top + 0.1, ctr, 0.98, 0.04, "wrought_iron", 3, n=7)
              + disc(ctr, top + 0.12, ctr, 0.24, 0.03, "blood", glow, n=4, lit=True))
    slits = [P("slit%d" % k, [B(ctr + 0.3, top + 0.13, ctr - 0.04, 0.6, 0.02, 0.08, "blood", max(1, glow - 1), True)],
               pivot=(ctr, top, ctr), rot=(0, k * 45.0 + 22.5, 0)) for k in range(8)]
    # three muscle bands, each wrapping one corner on the slant: (width, corner height, face A start, corner, face B end)
    th = 0.08 + 0.12 * b
    c0, c1 = lo + 0.8, hi - 0.8                                                   # the middle column's edges
    bands = [(0.62, (c1 + 0.08, 0.22, hi), (hi, 1.35, hi), (hi, 2.68, c1 + 0.08), "+z", "+x"),
             (0.5, (lo, 0.22, c1 + 0.08), (lo, 1.05, hi), (c0 - 0.08, 2.68, hi), "-x", "+z"),
             (0.4, (hi, 0.22, c0 - 0.08), (hi, 1.6, lo), (c1 + 0.08, 2.68, lo), "+x", "-z")]
    muscle, knots = [], []
    for i, (wd, p0, pc, p1, fa, fb) in enumerate(bands):
        wd *= 1.0 + 0.15 * b
        st = th * 0.55                                                            # the ends split into strands
        muscle.append(strap("band%da" % i, p0, pc, fa, [(0.0, 0.3, wd * 0.22, st, "blood", 3, -wd * 0.3),
                                                         (0.0, 0.36, wd * 0.18, st, "blood", 3, wd * 0.28),
                                                         (0.22, 1.0, wd, th, "blood", 2)]))                 # belly
        muscle.append(strap("band%db" % i, pc, p1, fb, [(0.0, 0.78, wd, th, "blood", 2),
                                                         (0.64, 1.0, wd * 0.2, st, "blood", 3, -wd * 0.26),
                                                         (0.7, 1.0, wd * 0.22, st, "blood", 3, wd * 0.3)]))
        r = wd * 0.34 * (1.0 + 0.35 * b)                                          # the thick middle, round the corner
        knots += lump(pc[0], pc[1], pc[2], r, wd * 0.55, r, "blood", 2)
    vessels = [B(lo - 0.03, 0.3, lo + 0.3, 0.03, 2.3, 0.05, "taint", 3),             # in the grooves, the hull's violet
               B(lo + 0.3, 0.3, lo - 0.03, 0.05, 2.3, 0.03, "taint", 3),
               B(lo + 0.12, 0.25, hi, 0.05, 0.62, 0.03, "taint", 3),
               B(lo + 0.3, 1.2, lo - 0.03, 0.4, 0.04, 0.03, "taint", 3)]
    # the receiving sac (atrium) low on the +z face, left of the runner: pale, thin, veined; full at rest, small in
    # the beat; the sinew duct comes in to it from the -x side
    ra = 0.42 - 0.17 * b
    ax, ay, az = lo + 0.45, 0.6, hi + ra * 0.75
    flow = knots + (lump(ax, ay, az, ra, ra * 1.15, ra * 0.8, "flesh", 4)
                    + sac_vein_y(ax, ay, az, ra)                                                    # JUDGE-1: off-centre Y
                    + [B(-1.0, ay - 0.14, az - 0.14, ax - ra + 1.0, 0.28, 0.28, "flesh", 2)])      # the duct comes in
    # the sending bulb on the +x face below band 0: thick, pear-shaped, ringed; swollen in the beat
    rb = 0.36 + 0.1 * b
    flow += (lump(hi + rb * 0.9, 0.78, hi - 0.42, rb, rb * 1.05, rb, "blood", 2)
             + lump(hi + rb * 1.8 + 0.12, 0.84, hi - 0.42, rb * 0.55, rb * 0.6, rb * 0.55, "blood", 2)
             + [B(hi + rb * 0.7, 0.78 - rb * 1.1, hi - 0.42 - rb * 1.08, 0.06, rb * 2.2, rb * 2.16, "flesh", 1),   # rings
                B(hi + rb * 1.3, 0.78 - rb * 0.95, hi - 0.42 - rb * 0.92, 0.06, rb * 1.9, rb * 1.84, "flesh", 1),
                B(hi + rb * 2.3 + 0.1, 0.72, hi - 0.58, 0.45, 0.32, 0.32, "blood", 3 + int(b > 0.5), b > 0.5)])  # aorta
    return [P("drum", drum + vessels), P("top", plate)] + slits + muscle + [P("flow", flow)]


HEART_SHEET = {
    "id": "fluxbrain_crimson_heart", "name": "The Crimson Heart (the Sanguine Levitator grown large)", "kind": "prop",
    "pitch": "The approved Sanguine Levitator grown three blocks large: warm black coursed stone, iron bands on the top and "
             "bottom edges, gold studs at the corners, and on each face the approved crimson runner with two small iron "
             "ports glowing ruby low beside it. Its top is the blood engine's iris, a gold ring with eight slits a "
             "carcass can drip through. Three bands of red muscle wrap its corners on the slant, thickest at the corner, their "
             "ends split into strands; a "
             "thin sac takes the returning blood, a thick ringed bulb sends it out. It beats.",
    "setting": "Under the deck of the brain airship, aft in one side hall; its iris stands just proud of the deck.",
    "feature_tags": ["sanguine levitator", "heart", "warm black stone", "ruby ports", "iris", "muscle bands"],
    "source_tags": ["USER: Crimson Heart is the Sanguine Levitator grown large (decisions.md:400-415, :660; ledger R4)",
                    "USER: the blood engine kept mainly for its top face (decisions.md:400); stone and ports (:406, :408)",
                    "USER: blood is circulation, a visible loop with sinew-duct return (decisions.md:764)",
                    "DOC: single-loop fish circulation, one atrium taking the return (NOTES.md references)",
                    "JUDGE: muscle bands on the slant, tendon ends (look judge 2026-12-04, Heart page quotes unverified)"],
    "silhouette": {"size_blocks": [3, 3, 3], "read_features": ["banded black block with ruby ports on a crimson runner",
                                                               "a gold iris on top", "red muscle bands wrapping three corners"],
                   "wrong_feature": "it must not read as a plain machine: the muscle and the beat sell it as alive",
                   "far_read": "a black block with a gold iris, red straps round its corners, ruby light low on each face"},
    "palette": [{"material": "char", "role": "warm black stone"}, {"material": "wrought_iron", "role": "bands, posts, ports"},
                {"material": "gold", "role": "studs, iris ring"}, {"material": "blood", "role": "runner, ruby light, muscle"},
                {"material": "flesh", "role": "muscle stripes, sac"}, {"material": "bone", "role": "tendons"},
                {"material": "taint", "role": "vessels"}],
}


# ------------------------------------------------------------------ the Flux Gland (1 x 1.6 x 1)

def flux_gland(puff=1.0):
    """A fish's gas gland on its rete mirabile: a lumpy gland on a brass collar where the Create pipe joins, a bundle of
    fine red capillaries up one side, a bone vent on top breathing flux gas up the neck into the bladder."""
    base = (disc(0.5, 0.0, 0.5, 0.5, 0.12, "brass", 2, n=5) + disc(0.5, 0.12, 0.5, 0.42, 0.06, "brass", 3, n=5)
            + [B(-0.35, 0.02, 0.34, 0.45, 0.3, 0.32, "copper", 3), B(-0.42, -0.02, 0.3, 0.1, 0.38, 0.4, "copper", 2)])
    sw = 0.05 * puff                                                              # boiling: the lobes swell and flush
    fl = 1 if puff > 0.6 else 0
    # five lumps of unequal size, sagging over the collar's rim, no rings, no symmetry
    body = (lump(0.44, 0.4, 0.46, 0.34 + sw, 0.24 + sw, 0.32 + sw, "flesh", 2 + fl)        # the main lobe
            + lump(0.8, 0.27, 0.66, 0.2 + sw, 0.17, 0.19 + sw, "flesh", 3 + fl)            # hangs over the rim
            + lump(0.28, 0.68, 0.6, 0.23 + sw, 0.2 + sw, 0.21, "taint", 3)                 # the upper lobe, tainted
            + lump(0.68, 0.66, 0.32, 0.16 + sw, 0.15, 0.17, "flesh", 3 + fl)
            + lump(0.1, 0.24, 0.28, 0.13, 0.14, 0.12, "taint", 2))                         # small, drooping off the rim
    # the rete mirabile as one tight skein: red and violet strands touching, alternating (arteries and veins side by
    # side, blood flowing opposite ways), up from under the deck, turning in at one place, swollen where it enters
    skein = []
    widths = (0.07, 0.04, 0.06, 0.03, 0.055, 0.045)                               # six strands, none alike
    orders = ((0, 1, 2, 3, 4, 5), (2, 0, 4, 1, 5, 3), (1, 3, 0, 5, 2, 4))          # they cross twice on the way up
    levels = ((-0.3, 0.0), (0.0, 0.17), (0.17, 0.34))
    for k in range(6):
        m, t = ("blood", 2 + fl) if k % 2 == 0 else ("taint", 3 + fl)
        lt = bool(fl and k % 2 == 0)
        wk = widths[k]
        zk = 1.0 + 0.018 * ((2 * k) % 3)
        xs = [0.31 + orders[L].index(k) * 0.062 for L in range(3)]
        for L, (y0, y1) in enumerate(levels):
            skein.append(B(xs[L], y0, zk, wk, y1 - y0, wk, m, t, lt))
            if L < 2 and xs[L + 1] != xs[L]:
                xa, xb = sorted((xs[L], xs[L + 1]))
                skein.append(B(xa, y1 - 0.025, zk + 0.01 * (k % 2), xb - xa + wk, 0.05, wk, m, t, lt))
        yk = 0.53 + 0.012 * k                                                     # up the lump's front, over its top
        skein += [B(xs[2], 0.34, zk, wk, yk - 0.34, wk, m, t, lt), B(xs[2], yk - wk, 0.78, wk, wk, zk - 0.78 + wk, m, t, lt)]
    skein += lump(0.48, 0.41, 0.9, 0.22, 0.11, 0.08, "blood", 2)                  # swollen where it enters
    vent = [B(0.18, 0.82, 0.46, 0.24, 0.16, 0.24, "bone", 4),                     # a tall, ragged bone spout
            B(0.27, 0.98, 0.49, 0.17, 0.14, 0.17, "bone", 3),     # JUDGE-2: this step leans, shifted off the stack
            B(0.22, 1.1, 0.52, 0.12, 0.18, 0.12, "bone", 4),      # and the step above sits askew on it (not three even steps)
            B(0.2, 1.24, 0.5, 0.05, 0.1, 0.05, "bone", 3),                         # the ragged lip
            B(0.31, 1.26, 0.6, 0.05, 0.08, 0.04, "bone", 4),
            B(0.26, 1.27, 0.55, 0.07, 0.02, 0.07, "taint", 4)]                    # a violet mouth, no dark pupil
    gas = []                                                                      # thin twisting wisps, not cubes
    for w in range(2):
        for i in range(5):
            t = i / 4.0
            a = w * math.pi + i * 1.1
            r = 0.03 + 0.08 * t
            sz = 0.04 + 0.04 * t * puff
            gas.append(B(0.3 + r * math.cos(a) - sz / 2, 1.32 + 0.12 * i * (0.4 + puff), 0.58 + r * math.sin(a) - sz / 2,
                         sz, sz * 1.4, sz, "taint", 5 - (i % 2), True))
    return [P("collar", base), P("gland", body), P("rete", skein), P("vent", vent + gas)]


GLAND_SHEET = {
    "id": "fluxbrain_flux_gland", "name": "Flux Gland", "kind": "prop",
    "pitch": "A cluster of sagging flesh lobes on a brass collar where a Create pipe brings flux goo; one tight skein of red "
             "and violet vessels enters its side at one place, like a fish's rete mirabile; a bone vent on top breathes "
             "violet flux gas up into the bladder above from a tall ragged bone spout. Boiling, the lobes swell and flush and the skein brightens.",
    "setting": "On the deck at the outer wall of the brain airship's halls, under a gas neck that rises into a bladder.",
    "feature_tags": ["gas gland", "rete mirabile", "brass pipe collar", "flux gas"],
    "source_tags": ["USER: flux gas bladders for lift (decisions.md:759, card 4)",
                    "CODE: the gland is the lift source (BlockEntityLiftingGasProvider, gates G2)",
                    "DOC: the gas gland and rete mirabile of a fish's swim bladder (NOTES.md references)"],
    "silhouette": {"size_blocks": [1, 2, 1], "read_features": ["brass collar with a pipe joint", "lumpy flesh gland",
                                                               "vent breathing violet gas"],
                   "wrong_feature": "not a furnace: no fire, the gas boils out of flesh",
                   "far_read": "a pink lump under a violet wisp"},
    "palette": [{"material": "brass", "role": "collar"}, {"material": "copper", "role": "pipe joint"},
                {"material": "flesh", "role": "gland"}, {"material": "taint", "role": "gland, flux gas"},
                {"material": "blood", "role": "capillaries"}, {"material": "bone", "role": "vent"}],
}


# ------------------------------------------------------------------ the fin on an Aeronautics bearing

FIN_RAG = (0.93, 0.82, 0.97, 0.78, 0.9, 0.84)          # the trailing margin, ragged: where each web stops


def fin(spread=0.5, tilt=0.0, length=9.0, side=1, rays=7):
    """A grown fin: bony rays (lepidotrichia) with membrane between, from a muscular bud of hull flesh that half swallows
    a Create Aeronautics bearing. The fin lies in the x-z plane reaching aft (-x) and outward (+z for side 1, -z for -1).
    The leading ray is the longest and thickest, the rest shorten toward the trailing edge, so the outline is swept.
    spread 0 folded (every ray near straight aft) .. 1 fully spread; tilt turns the bearing (its axis is z, outward),
    lifting the trailing edge (+) or dropping it (-). The droop below level is the placement's (hullfit.fins)."""
    sd = 1 if side > 0 else -1
    if sd > 0:
        bearing = [B(0.0, 0.0, 0.0, 1.0, 1.0, 0.7, "stone", 3), B(0.1, 0.1, 0.7, 0.8, 0.8, 0.12, "seasoned_timber", 3),
                   B(0.36, 0.36, 0.82, 0.28, 0.28, 0.18, "brass", 3)]
    else:
        bearing = [B(0.0, 0.0, -0.7, 1.0, 1.0, 0.7, "stone", 3), B(0.1, 0.1, -0.82, 0.8, 0.8, 0.12, "seasoned_timber", 3),
                   B(0.36, 0.36, -1.0, 0.28, 0.28, 0.18, "brass", 3)]
    hub = (0.5, 0.5, sd * 1.0)
    bud = (lump(0.5, 0.5, sd * 0.6, 0.64, 0.62, 0.5, "flesh", 4)                 # a muscular bud of hull flesh
           + lump(0.05, 0.47, sd * 1.0, 0.36, 0.3, 0.24, "taint", 3))             # where the rays leave it, aft
    parts = [P("bearing", bearing), P("bud", bud)]
    a_lead, a_trail = 8.0 + 64.0 * spread, 3.0 + 9.0 * spread
    ang = [a_lead + (a_trail - a_lead) * i / (rays - 1) for i in range(rays)]
    lns = [length * (1.0 - 0.42 * i / (rays - 1)) for i in range(rays)]

    def yaw(a):
        return 180.0 + a if sd > 0 else 180.0 - a
    for i in range(rays):
        t = 0.24 if i == 0 else 0.15
        parts.append(P("ray%d" % i, [B(hub[0] + 0.2, hub[1] - t / 2, hub[2] - t / 2, lns[i] - 0.2, t, t, "bone", 4 if i == 0 else 3)],
                       pivot=hub, rot=(0, yaw(ang[i]), sd * tilt)))
    for i in range(rays - 1):
        gap = math.radians(max(0.5, ang[i] - ang[i + 1]))
        lm = min(lns[i], lns[i + 1])
        mem = []
        for (u0, u1, mat, tone) in ((0.1, 0.38, "taint", 2), (0.38, 0.72, "blood", 1), (0.72, FIN_RAG[i % 6], "flesh", 2)):
            wdt = max(0.05, lm * u1 * 2.0 * math.tan(gap / 2) * 1.05)
            mem.append(B(hub[0] + lm * u0, hub[1] - 0.05, hub[2] - wdt / 2, lm * (u1 - u0) + 0.02, 0.1, wdt, mat, tone))
        if i in (1, 3):                                                          # a vein or two
            mem.append(B(hub[0] + lm * 0.12, hub[1] - 0.06, hub[2] - 0.03, lm * 0.62, 0.12, 0.06, "taint", 3))
        parts.append(P("web%d" % i, mem, pivot=hub, rot=(0, yaw(0.5 * (ang[i] + ang[i + 1])), sd * tilt)))
    return parts


FIN_SHEET = {
    "id": "fluxbrain_fin", "name": "Grown fin on an Aeronautics bearing", "kind": "prop",
    "pitch": "A swept fin of bone rays, the leading ray longest and thickest, with membrane between that is violet at the "
             "root, dark blood red in the body and paler and ragged at the trailing edge, a vein or two in it. It grows "
             "from a muscular bud of hull flesh that half swallows a Create Aeronautics bearing; the bearing turns and "
             "the fin tilts with it. Folded along the flank when moored, half spread and near level in flight, spread and "
             "tilted to turn, hanging only when the ship is slack, tired or starving.",
    "setting": "On the brain airship's flanks at their widest line, in pairs: one pair on the 28, two on the 36, three on "
               "the 48 (every brain needs its fins, the larger more: user, 2026-12-04). About a fifth of the hull's length.",
    "feature_tags": ["fin rays", "membrane", "bearing", "muscular bud"],
    "source_tags": ["USER: lift and steering are grown parts (decisions.md:759); ledger R4: fins on Aeronautics bearings",
                    "USER: every brain needs its fins, the larger more (decisions.md:777)",
                    "USER: mechanisms work as they look (engineering rule, 2026-12-03)",
                    "DOC: ray-finned fish fins, bony rays with membrane; pectoral fins kept folded at rest, used for "
                    "turning (NOTES.md references)",
                    "GUESS: length about a fifth of the hull, swept outline (look judge's estimate, unsourced)"],
    "silhouette": {"size_blocks": [7, 1, 7], "read_features": ["swept fan of bone rays", "dark red membrane, violet root",
                                                               "a flesh bud over a bearing"],
                   "wrong_feature": "not a paper fan or a bat wing: a swept fish fin, fleshy at the root",
                   "far_read": "a dark red swept fin standing off the flank"},
    "palette": [{"material": "stone", "role": "bearing casing"}, {"material": "seasoned_timber", "role": "bearing plate"},
                {"material": "brass", "role": "hub"}, {"material": "flesh", "role": "bud, trailing margin"},
                {"material": "bone", "role": "rays"}, {"material": "blood", "role": "membrane"},
                {"material": "taint", "role": "membrane root, veins"}],
}


# ------------------------------------------------------------------ the eye ring (the viewing apparatus)

LID_FOLD = (0.05, 0.11, 0.03, 0.09, 0.0, 0.13, 0.04)    # JUDGE-3: how far each lid strip runs past the pane's circle


def eye_ring(iris=0.0, bell=False, pane="live", lids=0.0, lower=None, pin=0.0, grey=False):
    """The apparatus of round 3, facing -x (aft) here as +x... drawn facing +z for its own sheet: a brass ring on a
    pedestal, six iris leaves (iris 0 open .. 1 shut), the cog and crank at the side, the swarm bell's bracket on top
    (bell=True draws the stage-two bell). pane: 'live', 'still' (the panorama fallback) or 'dark'.
    Origin: the pedestal's foot corner; the ring's centre at (1.5, 2.6, 0.5)."""
    cx, cy, cz, R = 1.5, 2.6, 0.5, 1.45
    parts = []
    seg = 2 * math.pi * R / 12 + 0.1
    for i in range(12):
        parts.append(P("ring%d" % i, [B(cx - seg / 2, cy + R - 0.2, cz - 0.25, seg, 0.4, 0.5, "brass", 3 + (i % 2 == 0))],
                       pivot=(cx, cy, cz), rot=(0, 0, i * 30.0)))
    # the pane behind the leaves
    pb = []
    rp = R - 0.25
    n = 10
    for j in range(n):
        y0 = -rp + 2 * rp * j / n
        yc = y0 + rp / n
        half = math.sqrt(max(0.0, rp * rp - yc * yc))
        t = j / (n - 1)
        if pane == "dark":
            mat, tone, lit = "screen", 1, False
        elif pane == "swarm":                                                     # stage two: the ground from above
            mat, tone, lit = "crystal_terra", 2 + (j % 3 == 1), True
        elif t < 0.38:
            mat, tone, lit = ("crystal_terra" if pane == "live" else "parchment"), 2 + (j % 2), pane == "live"
        else:
            mat, tone, lit = ("glass" if pane == "live" else "parchment"), 3 + int(2 * (t - 0.38) / 0.62), pane == "live"
        # the bow eye's lids, closing, darken the picture from the top and the bottom (the pilot's window narrows)
        if grey and pane == "live":                                               # starving: the picture drained
            mat, tone = "stone", (2 if t < 0.38 else 4)
        rv = 0.5 * rp                                                             # the part the brass leaves open
        low = lids if lower is None else lower
        hh = 2 * rp / n + 0.01
        if (lids > 0.0 and yc > rv - 2 * rv * 0.62 * lids) or (low > 0.0 and yc < -rv + 2 * rv * 0.38 * low):
            mat, tone, lit = "flesh", 1, True                                   # the lid's skin over the lens
            # JUDGE-3 (round 3, note 3): the lid is not a clean disc; each strip runs past the pane's circle by its own
            # amount (the skin gathers into the brass) and a fold ridge lies along it, so the lid's edge follows folds
            ex = LID_FOLD[j % len(LID_FOLD)]
            pb.append(B(cx - half - ex, cy + y0, cz - 0.05, 2 * (half + ex), hh, 0.04, mat, tone, lit))
            pb.append(B(cx - half * 0.55 + 0.4 * ex, cy + y0 + hh * 0.35, cz - 0.08, half * (0.9 + 2.0 * ex), hh * 0.3, 0.03,
                        "flesh", 4 if j % 2 == 0 else 2, False))
            continue
        elif pin > 0.0:                                                           # the crash: a round pinpoint, dark round it
            rpin = rv * (1.0 - pin)
            hw = math.sqrt(max(0.0, rpin * rpin - yc * yc))
            if hw < 0.02:
                mat, tone, lit = "screen", 0, False
            else:
                pb += [B(cx - half, cy + y0, cz - 0.05, half - hw, hh, 0.04, "screen", 0, False),
                       B(cx + hw, cy + y0, cz - 0.05, half - hw, hh, 0.04, "screen", 0, False)]
                pb.append(B(cx - hw, cy + y0, cz - 0.05, 2 * hw, hh, 0.04, mat, tone, lit))
                continue
        pb.append(B(cx - half, cy + y0, cz - 0.05, 2 * half, hh, 0.04, mat, tone, lit))
    if pane == "swarm":                                                           # units below, a box drawn round some
        for (u, v, sel) in ((-0.5, 0.3, True), (-0.2, 0.45, True), (-0.35, 0.05, True), (0.5, -0.3, False),
                            (0.65, -0.1, False), (0.2, -0.6, False)):
            pb.append(B(cx + u - 0.06, cy + v - 0.06, cz - 0.02, 0.12, 0.12, 0.03, "blood" if not sel else "primordial", 5, True))
        for (x0, y0, w, h) in ((-0.75, -0.15, 0.8, 0.04), (-0.75, 0.65, 0.8, 0.04), (-0.75, -0.15, 0.04, 0.8),
                               (0.01, -0.15, 0.04, 0.84)):
            pb.append(B(cx + x0, cy + y0, cz - 0.01, w, h, 0.02, "glass", 5, True))
        pb.append(B(cx - 0.2, cy - 0.95, cz - 0.02, 0.5, 0.18, 0.03, "seasoned_timber", 2, True))   # a river
    parts.append(P("pane", pb))
    # six leaves: each a blade tangent to the ring, slid in toward the centre as the iris shuts
    for i in range(6):
        ang = i * 60.0 + 10.0
        inward = iris * (R - 0.3)
        blade = [B(cx - 0.55, cy + R - 0.55 - inward, cz + 0.06, 1.75, 0.6 + 0.25 * iris, 0.05, "brass", 2),
                 B(cx - 0.5, cy + R - 0.58 - inward, cz + 0.11, 1.6, 0.06, 0.03, "brass", 4)]
        parts.append(P("leaf%d" % i, blade, pivot=(cx, cy, cz), rot=(0, 0, ang + 25.0 * iris)))
    base = [B(cx - 0.35, 0.0, cz - 0.35, 0.7, cy - R + 0.1, 0.7, "brass", 2), B(cx - 0.6, 0.0, cz - 0.6, 1.2, 0.2, 1.2, "wrought_iron", 3),
            B(cx - 0.42, 0.0, cz + 0.36, 0.1, cy - R + 0.3, 0.12, "taint", 4, True),
            B(cx + 0.32, 0.0, cz + 0.36, 0.1, cy - R + 0.3, 0.12, "taint", 4, True)]
    # the cog and crank on the right of the ring
    gx = cx + R + 0.5
    base += [B(gx - 0.3, cy - 0.3, cz - 0.2, 0.6, 0.6, 0.4, "brass", 2), B(gx + 0.3, cy - 0.06, cz - 0.06, 0.45, 0.12, 0.12, "wrought_iron", 3),
             B(gx + 0.65, cy - 0.5, cz - 0.06, 0.12, 0.5, 0.12, "wrought_iron", 3), B(gx + 0.62, cy - 0.62, cz - 0.1, 0.18, 0.18, 0.3, "seasoned_timber", 3)]
    for k in range(8):
        a = k * math.pi / 4
        base.append(B(gx + 0.42 * math.cos(a) - 0.08, cy + 0.42 * math.sin(a) - 0.08, cz - 0.16, 0.16, 0.16, 0.32, "brass", 3))
    # the swarm bell's bracket on top of the ring (the bell itself is stage two)
    top = cy + R + 0.2
    base += [B(cx - 0.08, top - 0.1, cz - 0.08, 0.16, 1.1, 0.16, "brass", 3),                 # the post
             B(cx - 0.08, top + 0.95, cz - 0.08, 0.85, 0.12, 0.16, "brass", 3),                # the arm, reaching out
             B(cx + 0.58, top + 0.72, cz - 0.03, 0.06, 0.25, 0.06, "wrought_iron", 2)]          # the hook
    if bell:                                                                                   # the swarm bell, stage two
        base += [B(cx + 0.4, top + 0.28, cz - 0.21, 0.42, 0.46, 0.42, "gold", 3),
                 B(cx + 0.35, top + 0.2, cz - 0.26, 0.52, 0.1, 0.52, "gold", 2),
                 B(cx + 0.57, top + 0.1, cz - 0.04, 0.08, 0.12, 0.08, "gold", 4)]
    parts.append(P("base", base))
    return parts


# ---- F5: the eye ring's lid layers (drawn over the lid-free `open` pose, front side +z) ----
# Pane: radius RP = 1.2, so its height is 2.4. A lid layer `k` (1..12) covers k/24 of that height from its edge: k = 8 is a
# third (0.8), k = 12 half (one lid of the shut pair). Each strip is LID_STEP high; its skin runs past the pane circle by
# LID_FOLD (JUDGE-3 round 3 note 3) and a fold ridge lies along it. z (from the ring's centre plane): pane_grey -0.01..0.005,
# pin 0.005..0.02, lid skin 0.02..0.04, ridge 0.04..0.055 (the iris leaves start at 0.06).
RING_RP = 1.2
LID_STEP = 0.1
LID_UNITS = 24
# F6 (lane ruling): a lid's share is of the picture the pilot sees, the open aperture inside the iris leaves (radius
# 0.5 * (1.45 - 0.25) = 0.6, the `rv` of the F1a pane), not of the whole pane behind them. k/24 of the aperture's height
# (1.2): k = 8 is a third (0.4), k = 12 half (0.6, one lid of the shut pair). The skin still runs out to the pane's edge
# (behind the leaves) so no gap shows whatever the leaves hide.
APERTURE_R = 0.6


def _lid_boxes(side, k, cx=1.5, cy=2.6, cz=0.5):
    """Boxes of one lid covering k/24 of the aperture's height (k = 8 a third of it); side +1 top, -1 bottom."""
    out = []
    cover = RING_RP - APERTURE_R + min(k, LID_UNITS // 2) * (2 * APERTURE_R / LID_UNITS)   # from the pane's edge
    j = 0
    done = 0.0
    while done < cover - 1e-6:
        h = min(LID_STEP, cover - done)
        near = RING_RP - done - h            # the strip edge nearer the pane's centre
        far = RING_RP - done
        yc = (near + far) / 2
        half = math.sqrt(max(0.0, RING_RP * RING_RP - near * near)) if near > 0 else RING_RP
        half = max(half, math.sqrt(max(0.0, RING_RP * RING_RP - yc * yc)))
        ex = LID_FOLD[j % len(LID_FOLD)]
        y0 = cy + (near if side > 0 else -far)
        out.append(B(cx - half - ex, y0, cz + 0.02, 2 * (half + ex), h, 0.02, "flesh", 1, True))
        out.append(B(cx - half * 0.55 + 0.4 * ex, y0 + h * 0.35, cz + 0.04, half * (0.9 + 2.0 * ex), h * 0.3, 0.015,
                     "flesh", 4 if j % 2 == 0 else 2, False))
        done += h
        j += 1
    return out


def eye_ring_lid(side, k):
    """A lid layer alone: side +1 the upper lid, -1 the lower, k 1..12 (8 = a third of the pane)."""
    return [P("lid", _lid_boxes(side, k))]


def eye_ring_lid_shut():
    """Both lids fully closed over the pane (the crank)."""
    return [P("lid", _lid_boxes(1, 12) + _lid_boxes(-1, 12))]


PIN_HOLE = 0.1          # radius of the pinpoint at k = 8: its width is 0.2, about 1/12 of the pane's 2.4
PIN_STRIPS = 30


def eye_ring_pin(k, cx=1.5, cy=2.6, cz=0.5):
    """The picture closing to a round pinpoint, k = 1..8; the pane's circle shrinks to radius RP -> PIN_HOLE."""
    r = RING_RP - (RING_RP - PIN_HOLE) * k / 8.0
    step = 2 * RING_RP / PIN_STRIPS
    bs = []
    for j in range(PIN_STRIPS):
        y0 = -RING_RP + j * step
        yc = y0 + step / 2
        half = math.sqrt(max(0.0, RING_RP * RING_RP - yc * yc))
        hw = math.sqrt(r * r - yc * yc) if abs(yc) < r else 0.0
        if hw < 0.02:
            bs.append(B(cx - half, cy + y0, cz + 0.005, 2 * half, step, 0.015, "screen", 1, False))
        else:
            bs.append(B(cx - half, cy + y0, cz + 0.005, half - hw, step, 0.015, "screen", 1, False))
            bs.append(B(cx + hw, cy + y0, cz + 0.005, half - hw, step, 0.015, "screen", 1, False))
    return [P("pin", bs)]


def eye_ring_grey(cx=1.5, cy=2.6, cz=0.5):
    """The pane in the grey materials, drawn over the live pane (the starving band)."""
    bs = []
    n = 10
    for j in range(n):
        y0 = -RING_RP + 2 * RING_RP * j / n
        yc = y0 + RING_RP / n
        half = math.sqrt(max(0.0, RING_RP * RING_RP - yc * yc))
        t = j / (n - 1)
        bs.append(B(cx - half, cy + y0, cz - 0.01, 2 * half, 2 * RING_RP / n + 0.01, 0.015, "stone", 2 if t < 0.38 else 4, True))
    return [P("pane", bs)]


RING_SHEET = {
    "id": "fluxbrain_eye_ring", "name": "The eye ring: viewing apparatus with iris, crank and swarm bell slot", "kind": "prop",
    "pitch": "A brass ring on a pedestal fed by two glowing nerve cords. Six brass leaves close over its pane like a "
             "camera iris when the crank is turned. The pane shows what the dark lens at the bow sees. A bracket on top "
             "waits for the swarm bell.",
    "setting": "The bow end of the middle hall inside the brain airship, under the corpus callosum's arch, facing aft.",
    "feature_tags": ["iris", "brass ring", "crank", "bell bracket", "nerve cords"],
    "source_tags": ["USER: our own lens camera (decisions.md:756); window + swarm view (decisions.md:757)",
                    "USER: brain airship round 3 approved (decisions.md:659): the apparatus as drawn there",
                    "CODE: lens camera route through Veil's second-camera renderer (gates G8)"],
    "silhouette": {"size_blocks": [4, 5, 1], "read_features": ["a round brass ring with six leaves", "a crank and cog at the side",
                                                               "a bracket on top for a bell"],
                   "wrong_feature": "not a portal: the pane is a picture, and nothing passes through it",
                   "far_read": "a brass ring glowing with sky in a dark hall"},
    "palette": [{"material": "brass", "role": "ring, leaves, cog"}, {"material": "wrought_iron", "role": "crank, foot"},
                {"material": "taint", "role": "nerve feeds"}, {"material": "glass", "role": "pane sky"},
                {"material": "crystal_terra", "role": "pane land"}, {"material": "seasoned_timber", "role": "crank grip"},
                {"material": "gold", "role": "the bell (stage two)"}, {"material": "screen", "role": "dark pane"}],
}


# ------------------------------------------------------------------ the Gut Vat (3 x 3 x 3)

# the sac's seven segments along the J, (x, y, half x, half y, half z): empty (a J, slack, low in its straps, the hook
# sharp), then full (a pear, dome and body swollen against the cradle, the hook nearly straight)
VAT_EMPTY = [(0.78, 1.67, 0.42, 0.40, 0.42),          # the dome (fundus), the highest point
             (1.0, 1.3, 0.42, 0.36, 0.42),            # the body, upper
             (1.3, 1.03, 0.38, 0.3, 0.38),            # the body, lower
             (1.7, 0.85, 0.32, 0.24, 0.32),           # the bottom of the J
             (2.08, 0.9, 0.26, 0.22, 0.27),           # turning back up: the hook (antrum)
             (2.38, 1.09, 0.2, 0.18, 0.21),
             (2.6, 1.21, 0.14, 0.13, 0.15)]           # the pylorus, pointing at the duct, above the lowest point
VAT_FULL = [(0.85, 1.9, 0.62, 0.55, 0.62),
            (1.2, 1.5, 0.66, 0.55, 0.64),
            (1.6, 1.21, 0.58, 0.46, 0.56),
            (2.0, 1.05, 0.44, 0.36, 0.44),
            (2.35, 1.05, 0.32, 0.28, 0.33),
            (2.6, 1.13, 0.22, 0.2, 0.23),
            (2.78, 1.19, 0.14, 0.13, 0.15)]
VAT_Z = 1.1                                           # the sac's middle plane; the cradle runs z 0..2.2


def vat_segments(fill, wave=None):
    """The sac's segments for a fill (0 empty .. 1 full), with the squeeze (a pinched waist) at wave 0..1 travelling
    from the upper body to the hook. -> [(x, y, rx, ry, rz, pinch)]"""
    out = []
    at = None if wave is None else 1.0 + 4.0 * wave
    for i, (e, f) in enumerate(zip(VAT_EMPTY, VAT_FULL)):
        x, y, rx, ry, rz = (a + (b - a) * fill for a, b in zip(e, f))
        p = 0.0 if at is None else math.exp(-((i - at) / 0.55) ** 2)
        out.append((x, y, rx * (1 - 0.12 * p), ry * (1 - 0.5 * p), rz * (1 - 0.5 * p), p))
    return out


def gut_vat(fill=0.6, wave=None):
    """A stomach slung in a brass cradle on taint soil, laid along a J as a stomach is (empty it is somewhat J-shaped,
    partly full pear-shaped: Wikipedia, Stomach). The dome (fundus) is the highest point; the goo comes in by a tube on
    the dome's shoulder at a notch (the cardia), never at the top centre; meat drops through a flush puckered opening of
    sunk bone teeth, off centre in the dome; quickflesh leaves at the hook's end (the pylorus) sideways into the duct,
    above the lowest point. One long outer curve, one short inner one. The cradle is wider than tall and open on top;
    two sinew straps sling the sac from its long bars. A veined apron hangs from the long curve to the soil and roots
    leave its hem. fill 0 empty .. 1 full; wave 0..1 the squeeze, a pinched waist moving from the body to the hook."""
    seg = vat_segments(fill, wave)
    sac = []
    for (x, y, rx, ry, rz, p) in seg:
        sac += lump(x, y, VAT_Z, rx, ry, rz, "flesh", 4 if p > 0.5 else 3)
        if p > 0.5:                                                               # the waist: a paler band round it
            sac.append(B(x - 0.05, y - ry * 0.72, VAT_Z - rz * 1.02, 0.1, ry * 1.44, rz * 2.04, "flesh", 5))
    for i in (0, 1, 2, 3):                                                        # vessels along the long curve
        x, y, rx, ry, rz, p = seg[i]
        sac.append(B(x - 0.62 * rx, y - 0.5 * ry, VAT_Z + 0.97 * rz, 0.045, 0.9 * ry, 0.03, "taint", 3))
        if i in (1, 3):                                                           # a branch toward the inner curve
            sac.append(B(x - 0.62 * rx, y - 0.1 * ry, VAT_Z + 0.97 * rz, 0.7 * rx, 0.04, 0.03, "taint", 3))
    # the meat opening, flush in the dome and off centre toward the outer curve: sunk bone teeth round a dark pucker
    dx, dy, drx, dry, drz, _ = seg[0]
    mx, my, mz = dx - 0.18 * drx, dy + dry, VAT_Z - 0.1
    maw = [B(mx - 0.1, my - 0.02, mz - 0.1, 0.2, 0.03, 0.2, "char", 1)]
    for k in range(6):
        a = k * math.pi / 3 + 0.3
        maw.append(B(mx + 0.17 * math.cos(a) - 0.035, my - 0.015, mz + 0.17 * math.sin(a) - 0.035, 0.07, 0.035, 0.07, "bone", 4))
    for k in range(4):                                                            # pucker folds running out of it
        a = k * math.pi / 2 + 0.7
        maw.append(B(mx + 0.28 * math.cos(a) - 0.04, my - 0.01, mz + 0.28 * math.sin(a) - 0.04, 0.08, 0.025, 0.08, "flesh", 4))
    # the goo comes in by a tube meeting the dome's shoulder at a slant, a notch between them; a Create pipe joins above
    sx, sy = dx + 0.66 * drx, dy + 0.55 * dry
    inlet = P("inlet", [B(sx, sy - 0.12, VAT_Z - 0.12, 0.85, 0.24, 0.24, "flesh", 2),
                        B(sx + 0.82, sy - 0.15, VAT_Z - 0.15, 0.22, 0.3, 0.3, "copper", 2),
                        B(sx + 1.0, sy - 0.12, VAT_Z - 0.12, 0.3, 0.24, 0.24, "copper", 3)],
              pivot=(sx, sy, VAT_Z), rot=(0, 0, 32.0))
    notch = [B(sx - 0.14, sy - 0.2, VAT_Z - 0.1, 0.16, 0.14, 0.2, "flesh", 1)]
    # the outlet at the hook's end, sideways, a bone ring and the duct's stub turning down to the ground
    px, py, prx, pry, prz, _ = seg[-1]
    outlet = [B(px + prx, py - 0.15, VAT_Z - 0.15, 0.08, 0.3, 0.3, "bone", 3),
              B(px + prx + 0.08, py - 0.12, VAT_Z - 0.12, 3.4 - px - prx, 0.24, 0.24, "flesh", 2)]
    # the cradle: two long bars at half the sac's height on short legs, braced low at the ends, nothing over the dome
    cradle = []
    for (x, z) in ((0.0, 0.0), (2.88, 0.0), (0.0, 2.08), (2.88, 2.08)):
        cradle.append(B(x, 0.0, z, 0.12, 1.3, 0.12, "brass", 3))
    cradle += [B(0.0, 1.2, 0.0, 3.0, 0.12, 0.12, "brass", 2), B(0.0, 1.2, 2.08, 3.0, 0.12, 0.12, "brass", 2),
               B(0.0, 0.14, 0.12, 0.12, 0.1, 1.96, "brass", 2), B(2.88, 0.14, 0.12, 0.12, 0.1, 1.96, "brass", 2)]
    # two sinew straps slung from the long bars under the sac, so it sags between them
    straps = []
    for k, sxx in enumerate((0.95, 1.85)):
        near = min(seg, key=lambda s_: abs(s_[0] - sxx))
        yb = near[1] - near[3] - 0.05
        half = near[4] * 0.95
        straps += [strap("strap%da" % k, (sxx, yb, VAT_Z - half), (sxx, 1.24, 0.06), "-x", [(0.0, 1.0, 0.16, 0.05, "bone", 3)]),
                   strap("strap%db" % k, (sxx, yb, VAT_Z + half), (sxx, 1.24, 2.14), "-x", [(0.0, 1.0, 0.16, 0.05, "bone", 3)])]
        notch.append(B(sxx - 0.08, yb - 0.05, VAT_Z - half, 0.16, 0.06, 2 * half, "bone", 3))
    # the apron (the greater omentum): one thin veined sheet from the long curve only, its ragged hem on the soil
    apron = []
    for k, (x, hem) in enumerate(((0.98, 0.03), (1.22, 0.0), (1.46, 0.05), (1.7, 0.0), (1.94, 0.02))):
        near = min(seg[1:5], key=lambda s_: abs(s_[0] - x))
        top = near[1] - 0.85 * near[3]
        if k == 2:                                  # JUDGE-4 (round 3, note 4): one gap in the hem, open down to the soil
            apron.append(B(x - 0.12, top - 0.22, VAT_Z - 0.01, 0.24, 0.22, 0.02, "flesh", 4))   # only the apron's upper edge
            continue
        apron.append(B(x - 0.12, hem, VAT_Z - 0.01, 0.24, max(0.05, top - hem), 0.02, "flesh", 4))
        if k % 2 == 0:
            apron.append(B(x - 0.015, hem + 0.04, VAT_Z + 0.01, 0.03, max(0.05, top - hem - 0.08), 0.015, "taint", 3))
    # roots leave the hem and lie along the soil, thin, each forking once
    roots = []
    for k, (x, yaw_, L, t) in enumerate(((1.0, 80.0, 1.0, 0.06), (1.3, -95.0, 0.8, 0.045), (1.6, 65.0, 0.9, 0.05),
                                         (1.95, -70.0, 0.7, 0.04))):
        roots.append(P("root%d" % k, [B(x, 0.0, VAT_Z - t / 2, L, 0.04, t, "taint", 2)], pivot=(x, 0.0, VAT_Z),
                       rot=(0, yaw_, 0)))
        a = math.radians(yaw_)
        fx, fz = x + 0.55 * L * math.cos(a), VAT_Z - 0.55 * L * math.sin(a)
        roots.append(P("root%df" % k, [B(fx, 0.0, fz - t * 0.35, 0.5 * L, 0.03, t * 0.7, "taint", 2)], pivot=(fx, 0.0, fz),
                       rot=(0, yaw_ + (32.0 if k % 2 else -32.0), 0)))
    return ([P("sac", sac), P("maw", maw), inlet, P("notch", notch), P("outlet", outlet), P("cradle", cradle)] + straps
            + [P("apron", apron)] + roots)


VAT_SHEET = {
    "id": "fluxbrain_gut_vat", "name": "The Gut Vat", "kind": "prop",
    "pitch": "A stomach slung in a low brass cradle on taint soil: a J when empty, a pear when full. Flux goo comes in by "
             "a tube on the dome's shoulder, meat drops through a puckered opening of sunk bone teeth in the dome, a "
             "pinched waist travels down it while it digests, and quickflesh leaves sideways at the hook's end into a "
             "sinew duct. Two sinew straps sling it from the cradle's long bars, low at half its height; a thin veined "
             "apron hangs from its long curve to the soil and thin roots leave the hem along the ground, each forking once.",
    "setting": "On tainted ground in the player's pocket plane; it works only there (decisions.md:760, :762).",
    "feature_tags": ["stomach", "J shape", "slung sac", "peristaltic waist", "apron", "roots in taint"],
    "source_tags": ["USER: flesh only in your plane (decisions.md:760)", "USER: rooted in the wound (decisions.md:762)",
                    "CODE: plane chunks hold flux and taint (gates G7)",
                    "DOC: stomach J-shaped empty, pear-shaped part full; fundus a dome; the notch at the cardia; the "
                    "greater omentum hangs from the greater curvature; peristalsis (NOTES.md references)"],
    "silhouette": {"size_blocks": [3, 3, 3], "read_features": ["a pink J-shaped sac sagging in a sling",
                                                               "a low brass cradle open on top", "an apron with roots"],
                   "wrong_feature": "not a cauldron and not a figure in a cage: the vessel is the organ, hung by its weight",
                   "far_read": "a sagging pink bag slung in a low brass cradle on purple ground"},
    "palette": [{"material": "flesh", "role": "stomach, apron, squeeze"}, {"material": "taint", "role": "veins, roots"},
                {"material": "brass", "role": "cradle"}, {"material": "copper", "role": "goo pipe"},
                {"material": "bone", "role": "teeth, straps, outlet ring"}, {"material": "char", "role": "the dark of the maw"}],
}


# ------------------------------------------------------------------ sinew duct and nerve cord (a three-block run)

def conduits(rooted=True, bulge=0.5, spark=0.3):
    """Three blocks of sinew duct (goo and quickflesh, peristaltic bulge) beside three of nerve cord (signal, a travelling
    spark), lying along the ground; roots into taint when rooted, slack and grey when not."""
    tone = 3 if rooted else 2
    mat = "flesh" if rooted else "stone"
    hh = 0.42 if rooted else 0.28                                                               # slack: it sags flat
    duct = []
    for i in range(3):
        duct.append(B(i, 0.05 if rooted else 0.0, 0.2, 1.0, hh, 0.42 if rooted else 0.5, mat, tone))
        duct.append(B(i + 0.45, 0.02 if rooted else 0.0, 0.17, 0.1, hh + 0.06, 0.48 if rooted else 0.56, "bone", 4 if rooted else 2))
    if rooted:
        b = 3.0 * bulge
        duct.append(B(b - 0.3, 0.0, 0.14, 0.6, 0.55, 0.54, mat, tone + 1))                   # the bulge moving along
    cord = []
    for i in range(3):
        cord.append(B(i, 0.04 if rooted else 0.0, 1.2, 1.0, 0.16 if rooted else 0.1, 0.16, "taint" if rooted else "stone",
                      4 if rooted else 1, rooted))
        cord.append(B(i + 0.4, 0.02 if rooted else 0.0, 1.16, 0.2, 0.22 if rooted else 0.14, 0.24,
                      "taint" if rooted else "stone", 3 if rooted else 1))                     # node knot
    if rooted:
        cord.append(B(3.0 * spark - 0.12, 0.02, 1.14, 0.24, 0.22, 0.28, "primordial", 5, True))
    roots = []
    if rooted:
        for i in range(3):
            roots += [B(i + 0.2, -0.45, 0.35, 0.08, 0.5, 0.08, "taint", 2), B(i + 0.75, -0.4, 0.3, 0.08, 0.45, 0.08, "taint", 2),
                      B(i + 0.55, -0.35, 1.25, 0.06, 0.4, 0.06, "taint", 2)]
    return [P("duct", duct), P("cord", cord), P("roots", roots or [B(0, -0.01, 0.2, 0.01, 0.01, 0.01, "dust", 1)])]


CONDUIT_SHEET = {
    "id": "fluxbrain_conduits", "name": "Sinew duct and nerve cord", "kind": "prop",
    "pitch": "A muscular tube banded with tendon carries goo and quickflesh, a swelling rolling along it; beside it a thin "
             "violet nerve cord with knots carries signal as a travelling spark. Both lie along tainted ground with roots "
             "in it; off the taint they go grey and slack.",
    "setting": "Grown along the ground from organ to organ in a tainted base, or along the brain hull's inner walls.",
    "feature_tags": ["sinew duct", "tendon bands", "nerve cord", "roots"],
    "source_tags": ["USER: rooted in the wound: sinew ducts and nerve cords grow along the ground and pulse (decisions.md:762)",
                    "DOC: peristalsis; nerves carry signal (NOTES.md references)"],
    "silhouette": {"size_blocks": [3, 1, 2], "read_features": ["a banded pink tube", "a thin glowing violet cord",
                                                               "roots into the ground"],
                   "wrong_feature": "not pipes: no brass, no flanges; they are grown",
                   "far_read": "a pink line and a violet line on purple ground"},
    "palette": [{"material": "flesh", "role": "duct"}, {"material": "bone", "role": "tendon bands"},
                {"material": "taint", "role": "cord, roots"}, {"material": "primordial", "role": "signal spark"},
                {"material": "dust", "role": "withered"}],
}


# ------------------------------------------------------------------ quickflesh and the mending paste

def quickflesh_block():
    """Quickflesh: flux made into flesh in the Gut Vat. A block of dark pink flesh marbled with violet and red, with a
    wet sheen and a few faint flecks of light where the flux still shows."""
    base = [B(0.0, 0.0, 0.0, 1.0, 1.0, 1.0, "flesh", 3)]
    streaks = []
    for i, (y, z0, l, m, t) in enumerate(((0.2, 0.1, 0.55, "taint", 3), (0.45, 0.35, 0.6, "blood", 2),
                                          (0.7, 0.05, 0.4, "taint", 2), (0.82, 0.5, 0.45, "flesh", 1))):
        streaks.append(B(0.995, y, z0, 0.02, 0.07, l, m, t))                                # on the +x face
        streaks.append(B(z0, y - 0.05, 0.995, l, 0.07, 0.02, m, t))                          # on the +z face
    top = [B(0.15, 0.995, 0.2, 0.5, 0.02, 0.12, "flesh", 5), B(0.55, 0.995, 0.6, 0.3, 0.02, 0.1, "flesh", 5),
           B(0.3, 0.995, 0.45, 0.45, 0.02, 0.06, "taint", 3)]
    flecks = [B(0.996, 0.6, 0.72, 0.02, 0.06, 0.06, "primordial", 5, True),
              B(0.4, 0.3, 0.996, 0.06, 0.06, 0.02, "primordial", 5, True),
              B(0.7, 0.996, 0.25, 0.06, 0.02, 0.06, "primordial", 5, True)]
    return [P("block", base + streaks + top + flecks)]


QUICKFLESH_SHEET = {
    "id": "fluxbrain_quickflesh", "name": "Quickflesh", "kind": "prop",
    "pitch": "Flux made into flesh: a block of dark pink flesh marbled with violet and red veins, wet on top, with a few "
             "faint flecks of light where the flux still shows. It grows the ship's bladders, fins and lungs and makes the "
             "mending paste.",
    "setting": "Made in the Gut Vat in the player's pocket plane; carried out by sinew duct.",
    "feature_tags": ["flesh", "marbling", "flux flecks"],
    "source_tags": ["USER: flux into flesh only in your plane (decisions.md:760)",
                    "USER: a badly hurt hull is mended with quickflesh (decisions.md:764)"],
    "silhouette": {"size_blocks": [1, 1, 1], "read_features": ["dark pink block", "violet marbling", "faint lit flecks"],
                   "wrong_feature": "not raw meat or a vanilla mob drop: it carries the flux's violet",
                   "far_read": "a pink block with violet veins"},
    "palette": [{"material": "flesh", "role": "the flesh"}, {"material": "taint", "role": "marbling"},
                {"material": "blood", "role": "veins"}, {"material": "primordial", "role": "flux flecks"}],
}


def paste_pot():
    """The mending paste: quickflesh worked into a paste, kept in a squat clay pot with a brass band and a bone spatula."""
    pot = disc(0.5, 0.0, 0.5, 0.3, 0.08, "clay", 2, n=6) + disc(0.5, 0.08, 0.5, 0.36, 0.3, "clay", 3, n=7) \
        + disc(0.5, 0.38, 0.5, 0.31, 0.06, "clay", 2, n=6)
    band = disc(0.5, 0.2, 0.5, 0.375, 0.06, "brass", 3, n=7)
    paste = disc(0.5, 0.43, 0.5, 0.26, 0.04, "flesh", 4, n=6) + [B(0.42, 0.46, 0.44, 0.14, 0.04, 0.1, "flesh", 5),
                                                                  B(0.58, 0.465, 0.55, 0.04, 0.02, 0.04, "primordial", 5, True)]
    spatula = [B(0.55, 0.44, 0.47, 0.08, 0.42, 0.06, "bone", 4), B(0.52, 0.82, 0.44, 0.14, 0.18, 0.12, "bone", 3)]
    return [P("pot", pot + band), P("paste", paste), P("spatula", spatula, pivot=(0.59, 0.44, 0.5), rot=(0, 0, -24))]


PASTE_SHEET = {
    "id": "fluxbrain_paste_pot", "name": "Mending paste", "kind": "prop",
    "pitch": "Quickflesh worked into a pale pink paste, kept in a squat clay pot with a brass band; a bone spatula stands "
             "in it. Smeared into a wound in the brain hull, it fills the tear, crusts over and heals to a scar.",
    "setting": "Carried by the crew; used on the brain hull's wounds.",
    "feature_tags": ["clay pot", "brass band", "pink paste", "bone spatula"],
    "source_tags": ["USER: quickflesh mends a badly hurt hull (decisions.md:764)",
                    "LEDGER R6: quickflesh makes a mending paste (2026-12-04-fluxbrain.md)"],
    "silhouette": {"size_blocks": [1, 1, 1], "read_features": ["squat clay pot", "pink paste", "a spatula"],
                   "wrong_feature": "not a potion bottle: it is worked by hand",
                   "far_read": "a brown pot with pink inside"},
    "palette": [{"material": "clay", "role": "pot"}, {"material": "brass", "role": "band"},
                {"material": "flesh", "role": "paste"}, {"material": "bone", "role": "spatula"},
                {"material": "primordial", "role": "a fleck of flux"}],
}


# ------------------------------------------------------------------ the pilot's seat holding the Helm (gates G9)

def pilot_seat():
    """A grown seat facing +x (toward the ring): a bone frame like a pelvis, a flesh cushion, a spine and ribs for the
    back with membrane between. The Thaumic Aeronautics Helm (their block, drawn plain: a block of ours cannot be the
    helm, gates G9) stands in the seat's right arm (+z), gripped by bone fingers; nerve cords leave its faces and run
    down into the deck (its redstone output, made visible), toward the fins, lungs and thrusters."""
    frame = [B(0.0, 0.0, 0.0, 1.2, 0.5, 1.6, "bone", 3), B(0.1, 0.0, -0.1, 1.0, 0.25, 1.8, "bone", 2),   # pelvis, foot
             B(0.1, 0.5, 0.15, 1.0, 0.2, 1.3, "flesh", 3), B(0.85, 0.52, 0.2, 0.3, 0.16, 1.2, "flesh", 4)]  # cushion
    back = [B(0.0, 0.5, 0.7, 0.24, 2.0, 0.2, "bone", 4),                                            # the spine
            B(-0.05, 0.7, 0.2, 0.08, 1.6, 1.2, "flesh", 2)]                                       # membrane between ribs
    for i, y in enumerate((0.85, 1.25, 1.65, 2.05)):                                               # ribs
        w = 1.4 - 0.12 * i
        back.append(B(0.0, y, 0.8 - w / 2, 0.2, 0.1, w, "bone", 4))
        back.append(B(0.18, y - 0.02, 0.8 - w / 2 - 0.04, 0.18, 0.12, 0.12, "bone", 3))           # rib tips curl forward
        back.append(B(0.18, y - 0.02, 0.8 + w / 2 - 0.08, 0.18, 0.12, 0.12, "bone", 3))
    back.append(B(-0.02, 2.45, 0.45, 0.34, 0.32, 0.7, "bone", 3))                                  # the headrest
    arm = [B(0.25, 0.7, -0.05, 0.95, 0.2, 0.2, "bone", 3)]                                           # the left arm
    helm = [B(0.2, 0.25, 1.65, 1.0, 1.0, 1.0, "wrought_iron", 2), B(0.18, 1.2, 1.63, 1.04, 0.07, 1.04, "brass", 3),
            B(1.18, 0.5, 1.9, 0.04, 0.5, 0.5, "brass", 3)]                                         # the Helm, drawn plain
    for i in range(3):                                                                              # bone fingers grip it
        arm += [B(0.32 + i * 0.32, 1.25, 1.55, 0.1, 0.08, 0.62, "bone", 4),
                B(0.32 + i * 0.32, 0.85, 2.62, 0.1, 0.48, 0.08, "bone", 4)]
    cords = [B(0.6, -0.5, 2.65, 0.12, 0.85, 0.12, "taint", 4, True),                               # out of the far face
             B(1.2, 0.0, 2.05, 1.6, 0.1, 0.12, "taint", 4, True),                                  # out of the front face
             B(2.8, -0.5, 2.05, 0.12, 0.6, 0.12, "taint", 4, True),
             B(0.45, -0.5, 1.75, 0.12, 0.75, 0.12, "taint", 3, True)]                              # out of the bottom
    return [P("frame", frame), P("back", back), P("arm", arm), P("helm", helm), P("cords", cords)]


SEAT_SHEET = {
    "id": "fluxbrain_pilot_seat", "name": "The pilot's seat, holding the Thaumic Aeronautics Helm", "kind": "prop",
    "pitch": "A grown seat of bone and flesh: a pelvis for a base, a spine and ribs for a back with membrane between. In "
             "its right arm stands the Thaumic Aeronautics Helm, gripped by bone fingers; glowing nerve cords leave the "
             "Helm's faces and run down into the deck, carrying its signal to the fins, lungs and thrusters.",
    "setting": "The middle of the brain airship's hall, facing the eye ring under the corpus callosum.",
    "feature_tags": ["grown seat", "ribs", "helm block", "nerve cords"],
    "source_tags": ["CODE: a block of ours cannot be the helm; its output is redstone per face (gates G9)",
                    "USER: the master commands the fleet from the seat (decisions.md:758)",
                    "USER: mechanisms work as they look (engineering rule, 2026-12-03)"],
    "silhouette": {"size_blocks": [2, 3, 3], "read_features": ["a ribbed bone back", "an iron block in the right arm",
                                                               "glowing cords into the floor"],
                   "wrong_feature": "not a throne of skulls: a body's frame, plain and working",
                   "far_read": "a pale ribbed chair beside a dark block, violet lines to the floor"},
    "palette": [{"material": "bone", "role": "frame, ribs, fingers"}, {"material": "flesh", "role": "cushion, membrane"},
                {"material": "wrought_iron", "role": "the Helm (their block, drawn plain)"},
                {"material": "brass", "role": "Helm trim"}, {"material": "taint", "role": "nerve cords"}],
}


KITS = [(HEART_SHEET, crimson_heart), (GLAND_SHEET, flux_gland), (FIN_SHEET, fin), (RING_SHEET, eye_ring),
        (VAT_SHEET, gut_vat), (CONDUIT_SHEET, conduits), (SEAT_SHEET, pilot_seat), (QUICKFLESH_SHEET, quickflesh_block),
        (PASTE_SHEET, paste_pot)]


def write_kits():
    paths = []
    for sheet, fn in KITS:
        paths.append(write_kit(sheet, fn()))
    return paths


if __name__ == "__main__":
    for p in write_kits():
        print(p)
