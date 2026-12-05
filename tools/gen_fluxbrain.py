# SPDX-License-Identifier: MIT
"""Interstice Fluxbrain F1a: the organ shapes as mod data.

Run from the module root:  python -I tools/gen_fluxbrain.py

Writes, from tools/fluxbrain/organs.py (the approved concept models, with the look judge's round-3 notes 1-4 applied):
  src/main/resources/assets/interstice/fluxbrain/shapes/<id>.json
      {"bounds": [minx,miny,minz,maxx,maxy,maxz], "origin": [x,y,z],
       "poses": {"<pose>": {"parts": [{"name", "pivot", "rotation", "boxes": [{"from","to","material","tone","lit"}]}]}}}
      Block units, x width, y up, z length. A part turns by "rotation" (degrees, x then y then z, i.e. R = Rz*Ry*Rx)
      about "pivot". "bounds" holds every box of every pose after the turns. "origin" is the point of the shape that
      sits at the bottom-centre of the organ's anchor block (for a multi-block organ, the bottom-centre of its footprint).
      A fin pose also carries "tilt_deg" and "droop_deg" (the placement's droop below level; hullfit.FIN_POSES).
  src/main/resources/assets/interstice/textures/block/fluxbrain/palette.png and palette.json
      one 16x16 cell per (material, tone) used; palette.json maps "<material>:<tone>" to its cell (u, v in pixels).
"""
import json
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
MODULE = os.path.abspath(os.path.join(HERE, ".."))
ROOT = os.path.abspath(os.path.join(MODULE, "..", ".."))
sys.path.insert(0, os.path.join(HERE, "fluxbrain"))
sys.path.insert(0, os.path.join(ROOT, "tools", "art-style"))
import organs as O  # noqa: E402
import states as S  # noqa: E402
import colours  # noqa: E402
import artkit  # noqa: E402
import pngio  # noqa: E402

ASSETS = os.path.join(MODULE, "src", "main", "resources", "assets", "interstice")
SHAPES = os.path.join(ASSETS, "fluxbrain", "shapes")
TEX = os.path.join(ASSETS, "textures", "block", "fluxbrain")
MAX_BOXES = 160
TINT_WHITE = "tint:white"
CELL = 16
COLS = 8

# PROVISIONAL(fin-pose): (spread, droop below level, tilt of the trailing edge) in degrees, from NOTES.md "Lane calls"
# and hullfit.FIN_POSES (moored 75 folded, cruising 24 down, turning out 14 / in 32, hanging 46 slack).
FIN_POSE_ANGLES = {"moored": (0.0, 75.0, 0.0), "cruising": (0.75, 24.0, 6.0), "turn_out": (0.95, 14.0, 24.0),
                   "turn_in": (0.3, 32.0, -14.0), "hanging": (0.08, 46.0, -8.0)}


def bladder_membrane():
    """A plain one-block cube of the bladder sac's material (hullfit.bladders: flesh tone 4)."""
    return [O.P("membrane", [O.B(0.0, 0.0, 0.0, 1.0, 1.0, 1.0, "flesh", 4)])]


def fin_pose(name):
    spread, droop, tilt = FIN_POSE_ANGLES[name]
    return {"parts": O.fin(spread=spread, tilt=tilt, side=1), "tilt_deg": tilt, "droop_deg": droop}


def fin_stump():
    """F3: a fin destroyed in flight leaves its bud only (the rays, membrane and bearing left out)."""
    return {"parts": [p for p in O.fin(spread=0.0, tilt=0.0, side=1) if p["name"] == "bud"], "tilt_deg": 0.0, "droop_deg": 0.0}


def eye_ring_poses():
    """F5: the lid-free `open` base, the F1a looks, and the layers the renderer draws on top of `open`:
    lid_top_<k> / lid_bottom_<k> (k 1..12: k/24 of the pane's height, so 8 is a third), lid_shut, pin_<k> (1..8), pane_grey."""
    poses = {"open": O.eye_ring(), "tired": O.eye_ring(lids=0.5, lower=0.0),
             "starving": O.eye_ring(lids=0.5, lower=0.5, grey=True), "crash": O.eye_ring(pin=0.8),
             "shut": O.eye_ring(iris=1.0)}
    for k in range(1, 13):
        poses["lid_top_%d" % k] = O.eye_ring_lid(1, k)
        poses["lid_bottom_%d" % k] = O.eye_ring_lid(-1, k)
    poses["lid_shut"] = O.eye_ring_lid_shut()
    for k in range(1, 9):
        poses["pin_%d" % k] = O.eye_ring_pin(k)
    poses["pane_grey"] = O.eye_ring_grey()
    return poses


# id -> (origin, {pose: parts or pose dict})
ORGANS = {
    "crimson_heart": ((1.5, 0.0, 1.5), lambda: {"rest": O.crimson_heart(0.0), "beat": O.crimson_heart(1.0)}),
    "flux_gland": ((0.5, 0.0, 0.5), lambda: {"idle": O.flux_gland(0.0), "puff": O.flux_gland(1.0)}),
    "fin": ((0.5, 0.0, 0.5), lambda: dict({n: fin_pose(n) for n in FIN_POSE_ANGLES}, stump=fin_stump())),
    "eye_ring": ((1.5, 0.0, 0.5), lambda: eye_ring_poses()),
    "gut_vat": ((1.5, 0.0, 1.1), lambda: {"empty": O.gut_vat(0.0), "full": O.gut_vat(1.0)}),
    "conduits": ((1.5, 0.0, 0.75), lambda: {"rooted": O.conduits(True, 0.5, 0.3), "withered": O.conduits(False)}),
    "pilot_seat": ((0.6, 0.0, 0.8), lambda: {"default": O.pilot_seat()}),
    "quickflesh": ((0.5, 0.0, 0.5), lambda: {"default": O.quickflesh_block()}),
    "paste_pot": ((0.5, 0.0, 0.5), lambda: {"default": O.paste_pot()}),
    "bladder_membrane": ((0.5, 0.0, 0.5), lambda: {"default": bladder_membrane()}),
}


def rot_matrix(rx, ry, rz):
    a, b, c = (math.radians(v) for v in (rx, ry, rz))
    ca, sa, cb, sb, cc, sc = math.cos(a), math.sin(a), math.cos(b), math.sin(b), math.cos(c), math.sin(c)
    mx = [[1, 0, 0], [0, ca, -sa], [0, sa, ca]]
    my = [[cb, 0, sb], [0, 1, 0], [-sb, 0, cb]]
    mz = [[cc, -sc, 0], [sc, cc, 0], [0, 0, 1]]

    def mul(p, q):
        return [[sum(p[i][k] * q[k][j] for k in range(3)) for j in range(3)] for i in range(3)]
    return mul(mz, mul(my, mx))


def part_bounds(p):
    """Axis box of a part's boxes after its turn about its pivot."""
    m = rot_matrix(*p["rotation"])
    pv = p["pivot"]
    lo, hi = [1e9] * 3, [-1e9] * 3
    for b in p["boxes"]:
        for ix in (0, 1):
            for iy in (0, 1):
                for iz in (0, 1):
                    c = [(b["to"] if i else b["from"])[k] for k, i in enumerate((ix, iy, iz))]
                    d = [c[k] - pv[k] for k in range(3)]
                    q = [pv[r] + sum(m[r][k] * d[k] for k in range(3)) for r in range(3)]
                    for r in range(3):
                        lo[r], hi[r] = min(lo[r], q[r]), max(hi[r], q[r])
    return lo, hi


def convert_part(p):
    boxes = []
    for b in p["boxes"]:
        out = {"from": [round(v, 4) for v in b["at"]],
               "to": [round(b["at"][k] + b["size"][k], 4) for k in range(3)],
               "material": b["material"], "tone": b["tone"], "lit": bool(b.get("lit", False))}
        boxes.append(out)
    return {"name": p["name"], "pivot": p["pivot"], "rotation": p["rotation"], "boxes": boxes}


def build_shape(oid):
    origin, make = ORGANS[oid]
    poses, lo, hi, used = {}, [1e9] * 3, [-1e9] * 3, {}
    for name, val in make().items():
        extra = {}
        if isinstance(val, dict):
            extra = {k: v for k, v in val.items() if k != "parts"}
            val = val["parts"]
        parts = [convert_part(p) for p in val]
        poses[name] = dict(parts=parts, **extra)
        for p in parts:
            plo, phi = part_bounds(p)
            for r in range(3):
                lo[r], hi[r] = min(lo[r], plo[r]), max(hi[r], phi[r])
            for b in p["boxes"]:
                key = "%s:%d" % (b["material"], b["tone"])
                used.setdefault(key, set()).add(b["lit"])
    n = {k: sum(len(p["boxes"]) for p in v["parts"]) for k, v in poses.items()}
    if max(n.values()) > MAX_BOXES:
        sys.exit("%s: %s boxes, limit %d" % (oid, n, MAX_BOXES))
    pad = 0.0005
    shape = {"bounds": [round(v - pad, 4) for v in lo] + [round(v + pad, 4) for v in hi],
             "origin": list(origin), "poses": poses}
    return shape, used, n


def write_palette(used):
    # F6: the plain white cell tinted groups are drawn with when a band moves their colour (vertex colour does the rest)
    used = dict(used)
    used[TINT_WHITE] = {False}
    # the cortex ramp (artkit MATERIALS['cortex']) gets its own cells even before an organ uses it, so the organs and
    # the hull draw it from one place (look judge, hull textures r1 section 6)
    if "cortex" in artkit.MATERIALS:
        for t in range(1, 6):
            used.setdefault("cortex:%d" % t, {False})
    keys = sorted(used)
    rows = (len(keys) + COLS - 1) // COLS
    wid, hei = COLS * CELL, rows * CELL
    px = [(0, 0, 0, 0)] * (wid * hei)
    cells = {}
    for i, key in enumerate(keys):
        mat, tone = key.split(":")
        # taint tones 4-5 come from the hull's pustule ramp (fluxbrain/colours.py), so organs and hull read one purple
        base = (255, 255, 255, 255) if key == TINT_WHITE else colours.tone(mat, int(tone))
        u, v = (i % COLS) * CELL, (i // COLS) * CELL
        # "rgb": the cell's base colour before the noise (F6: the renderer's tint moves it)
        cells[key] = {"u": u, "v": v, "lit": True in used[key], "unlit": False in used[key],
                      "rgb": [int(base[0]), int(base[1]), int(base[2])]}
        for y in range(CELL):
            for x in range(CELL):
                # light noise: two-pixel clusters plus a little per pixel, so a face is not one flat colour
                nz = (artkit._noise(x // 2, y // 2, i + 11) - 0.5) * 0.7 + (artkit._noise(x, y, i + 53) - 0.5) * 0.3
                d = 0.0 if key == TINT_WHITE else nz * 26.0
                px[(v + y) * wid + u + x] = tuple(max(0, min(255, int(round(base[c] + d)))) for c in range(3)) + (255,)
    os.makedirs(TEX, exist_ok=True)
    pngio.write_png(os.path.join(TEX, "palette.png"), wid, hei, px)
    # F1b: the two plain cubes use their palette cell as a 16x16 block texture (no new art)
    for name, key in CUBE_CELLS.items():
        c = cells[key]
        cut = [px[(c["v"] + y) * wid + c["u"] + x] for y in range(CELL) for x in range(CELL)]
        pngio.write_png(os.path.join(ASSETS, "textures", "block", name + ".png"), CELL, CELL, cut)
    lit_materials = sorted({k.split(":")[0] for k in keys if used[k] == {True}})
    with open(os.path.join(TEX, "palette.json"), "w", encoding="utf-8") as f:
        json.dump({"cell": CELL, "size": [wid, hei], "cells": cells, "lit_cells": [k for k in keys if cells[k]["lit"]],
                   "always_lit_materials": lit_materials}, f, indent=1)
    return len(keys)


# F1b: block id -> (display name, texture cell for the two plain cubes). The shape each block draws is in
# fluxbrain/FluxbrainRegistry.java (sinew_duct draws the shape "conduits").
BLOCK_NAMES = {
    "crimson_heart": "Crimson Heart", "flux_gland": "Flux Gland", "fin": "Grown Fin", "eye_ring": "Eye Ring",
    "gut_vat": "Gut Vat", "sinew_duct": "Sinew Duct", "pilot_seat": "Pilot's Seat", "quickflesh": "Quickflesh",
    "paste_pot": "Mending Paste", "bladder_membrane": "Bladder Membrane"}
CUBE_CELLS = {"quickflesh": "flesh:3", "bladder_membrane": "flesh:4"}
DATA = os.path.join(MODULE, "src", "main", "resources", "data")
TAB_NAME = "Interstice: Fluxbrain"


def dump(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def write_block_data():
    """F1b: blockstates, models, loot tables, tags and lang keys for the ten organ blocks."""
    ns = "interstice"
    dump(os.path.join(ASSETS, "models", "block", "organ_particle.json"),
         {"textures": {"particle": ns + ":block/quickflesh"}})
    for bid in BLOCK_NAMES:
        if bid in CUBE_CELLS:
            dump(os.path.join(ASSETS, "blockstates", bid + ".json"), {"variants": {"": {"model": ns + ":block/" + bid}}})
            dump(os.path.join(ASSETS, "models", "block", bid + ".json"),
                 {"parent": "minecraft:block/cube_all", "textures": {"all": ns + ":block/" + bid}})
            dump(os.path.join(ASSETS, "models", "item", bid + ".json"), {"parent": ns + ":block/" + bid})
        else:
            dump(os.path.join(ASSETS, "blockstates", bid + ".json"),
                 {"variants": {"": {"model": ns + ":block/organ_particle"}}})
            # drawn by OrganRenderer's item renderer; display transforms copied from minecraft:block/block
            dump(os.path.join(ASSETS, "models", "item", bid + ".json"), {
                "parent": "minecraft:builtin/entity",
                "display": {
                    "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
                    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
                    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
                    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
                    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
                    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]}}})
        conds = [{"condition": "minecraft:survives_explosion"}]
        if bid == "fin":
            # PROVISIONAL(stump-drop): a stump (grown=false) drops nothing, or breaking a blasted stump would yield a whole fin
            conds.append({"condition": "minecraft:block_state_property", "block": ns + ":fin",
                          "properties": {"grown": "true"}})
        dump(os.path.join(DATA, ns, "loot_table", "blocks", bid + ".json"), {
            "type": "minecraft:block", "random_sequence": ns + ":blocks/" + bid,
            "pools": [{"rolls": 1.0, "bonus_rolls": 0.0, "conditions": conds,
                       "entries": [{"type": "minecraft:item", "name": ns + ":" + bid}]}]})
    dump(os.path.join(DATA, "minecraft", "tags", "block", "mineable", "hoe.json"),
         {"replace": False, "values": [ns + ":" + b for b in BLOCK_NAMES]})
    # G2: lift reads airtight, which includes envelope; harmless when Aeronautics is absent
    dump(os.path.join(DATA, "aeronautics", "tags", "block", "envelope.json"),
         {"replace": False, "values": [ns + ":bladder_membrane"]})
    # lang: shared file, update only our keys
    lang_path = os.path.join(ASSETS, "lang", "en_us.json")
    with open(lang_path, encoding="utf-8") as f:
        cur = json.load(f)
    for bid, name in BLOCK_NAMES.items():
        cur["block.%s.%s" % (ns, bid)] = name
    cur["itemGroup.%s.fluxbrain" % ns] = TAB_NAME
    with open(lang_path, "w", encoding="utf-8") as f:
        json.dump(cur, f, indent=2, ensure_ascii=False)
        f.write("\n")


# F7a: the hull blocks. id -> (display name, tint group or None). Textures: assets/.../fluxbrain/hull (the look worker's,
# tools/fluxbrain/hull.py). PROVISIONAL(hull-tint-groups): the clean greys and the white matter are F6's `lining` group ("the
# hall's inner lining (F7's blocks)", states.py:11), the stained grey is `vein` (taint); the brief said brain/vein.
HULL = {"grey_matter": ("Grey Matter", "lining"), "grey_matter_stained": ("Stained Grey Matter", "vein"),
        "white_matter": ("White Matter", "lining"), "deck_plate": ("Deck Plate", None), "eye_lens": ("Eye Lens", None),
        "taint_pustule": ("Taint Pustule", None)}
HULL_TEX = "interstice:block/fluxbrain/hull/"
SHELL_BLOCKS = ("grey_matter", "grey_matter_stained", "eye_lens", "taint_pustule")   # F8b: the blocks with a `formed` state
FULL = {"from": [0, 0, 0], "to": [16, 16, 16]}
DIRS = ("down", "up", "north", "south", "west", "east")


def _faces(tex_of, tint=None, extra=None):
    out = {}
    for d in DIRS:
        f = {"uv": [0, 0, 16, 16], "texture": "#" + tex_of(d), "cullface": d}
        if tint is not None:
            f["tintindex"] = tint
        out[d] = f
    return out


def hull_model(bid):
    """The block model of a hull block (vanilla elements; the pustule carries a second, glowing element)."""
    t = HULL[bid][1]
    tint = 0 if t else None
    if bid == "deck_plate":
        return {"textures": {"top": HULL_TEX + "deck_plate", "side": HULL_TEX + "deck_plate_side",
                             "particle": HULL_TEX + "deck_plate_side"},
                "elements": [dict(FULL, faces=_faces(lambda d: "top" if d in ("up", "down") else "side"))]}
    if bid == "taint_pustule":
        glow = {"from": [-0.01] * 3, "to": [16.01] * 3, "shade": False,
                # the glow layer is drawn at full light and takes no shade: NeoForge ExtraFaceData (block_light, sky_light,
                # ambient_occlusion), baked by FaceBakery.java:63-67, kept by IVertexConsumerExtension.applyBakedLighting
                "neoforge_data": {"block_light": 15, "sky_light": 15, "ambient_occlusion": False},
                "faces": {d: {"uv": [0, 0, 16, 16], "texture": "#top_glow" if d == "up" else "#side_glow", "cullface": d}
                          for d in DIRS if d != "down"}}
        return {"render_type": "minecraft:cutout",
                "textures": {"top": HULL_TEX + "taint_pustule_top", "side": HULL_TEX + "taint_pustule_side",
                             "top_glow": HULL_TEX + "taint_pustule_top_glow", "side_glow": HULL_TEX + "taint_pustule_side_glow",
                             "particle": HULL_TEX + "taint_pustule_side"},
                "elements": [dict(FULL, faces=_faces(lambda d: "top" if d == "up" else "side")), glow]}
    return {"textures": {"all": HULL_TEX + bid, "particle": HULL_TEX + bid},
            "elements": [dict(FULL, faces=_faces(lambda d: "all", tint))]}


def hull_base_rgb(bid):
    """Mean colour of a hull texture's opaque pixels: the base the band tint is worked out against."""
    with open(os.path.join(TEX, "hull", bid + ".png"), "rb") as f:
        w, h, px = pngio.read_png(f.read())
    op = [p for p in px if p[3] > 0]
    return [int(round(sum(p[k] for p in op) / len(op))) for k in range(3)]


def write_hull_data():
    """F7a: blockstates, models, item models, loot, hoe tag, lang and the tint spec of the six hull blocks."""
    ns = "interstice"
    spec = {}
    # F8b: the four shell blocks carry the `formed` state; a formed one draws the one shared empty model (the heart's renderer
    # draws the hull mesh instead). white_matter and deck_plate stay stateless.
    dump(os.path.join(ASSETS, "models", "block", "fluxbrain", "formed_empty.json"),
         {"textures": {"particle": HULL_TEX + "grey_matter"}})
    for bid, (name, group) in HULL.items():
        if bid in SHELL_BLOCKS:
            dump(os.path.join(ASSETS, "blockstates", bid + ".json"), {"variants": {
                "formed=false": {"model": ns + ":block/" + bid},
                "formed=true": {"model": ns + ":block/fluxbrain/formed_empty"}}})
        else:
            dump(os.path.join(ASSETS, "blockstates", bid + ".json"), {"variants": {"": {"model": ns + ":block/" + bid}}})
        # parent minecraft:block/block carries the display transforms the item model inherits
        dump(os.path.join(ASSETS, "models", "block", bid + ".json"), dict({"parent": "minecraft:block/block"}, **hull_model(bid)))
        dump(os.path.join(ASSETS, "models", "item", bid + ".json"), {"parent": ns + ":block/" + bid})
        dump(os.path.join(DATA, ns, "loot_table", "blocks", bid + ".json"), {
            "type": "minecraft:block", "random_sequence": ns + ":blocks/" + bid,
            "pools": [{"rolls": 1.0, "bonus_rolls": 0.0, "conditions": [{"condition": "minecraft:survives_explosion"}],
                       "entries": [{"type": "minecraft:item", "name": ns + ":" + bid}]}]})
        if group:
            spec[bid] = {"group": group, "base": hull_base_rgb(bid)}
    dump(os.path.join(DATA, "minecraft", "tags", "block", "mineable", "hoe.json"),
         {"replace": False, "values": [ns + ":" + b for b in list(BLOCK_NAMES) + list(HULL)]})
    dump(os.path.join(ASSETS, "fluxbrain", "hull_blocks.json"), spec)
    lang_path = os.path.join(ASSETS, "lang", "en_us.json")
    with open(lang_path, encoding="utf-8") as f:
        cur = json.load(f)
    for bid, (name, _g) in HULL.items():
        cur["block.%s.%s" % (ns, bid)] = name
    with open(lang_path, "w", encoding="utf-8") as f:
        json.dump(cur, f, indent=2, ensure_ascii=False)
        f.write("\n")
    return len(HULL)


# F2: the ship's state bands. PROVISIONAL(body-home): chief call, decisions.md:795.
# Periods: NOTES.md "Lane calls" (GUESS). far: USER decisions.md:793. Lids: USER decisions.md:792, values
# PROVISIONAL(lid-shares); top + bottom + sides (both sides together) is at most 1/3 of the picture.
BAND_PERIOD_36 = {"fed": 1.21, "hungry": 1.35, "starving": 1.35, "bleeding": 0.8, "cold": 1.45, "surge": 0.7,
                  "crash": 1.4, "tired": 1.5, "overfed": 1.1}
BAND_FAR = ("starving", "bleeding", "surge", "crash", "cold")
# "Starving from both sides" (NOTES, the user's answers) means both lids, upper and lower (judge round 2: "Starving: both
# lids"), not the picture's left and right; sides stay 0 for every band.
BAND_LIDS = {"tired": (0.333, 0.0, 0.0), "starving": (0.1665, 0.1665, 0.0), "crash": (0.1665, 0.1665, 0.0)}
BAND_GREY = ("starving",)
LID_MAX = 0.333


def write_bands():
    out = []
    for bid, p in BAND_PERIOD_36.items():
        top, bottom, sides = BAND_LIDS.get(bid, (0.0, 0.0, 0.0))
        assert top + bottom + sides <= LID_MAX + 1e-9, bid
        out.append({"id": bid, "far": bid in BAND_FAR, "period_36": p,
                    "lids": {"top": top, "bottom": bottom, "sides": sides}, "grey": bid in BAND_GREY})
    dump(os.path.join(DATA, "interstice", "fluxbrain", "bands.json"), out)
    return len(out)


# F3: the fins. Pairs per size: user decisions.md:777 (1 on the 28, 2 on the 36, 3 on the 48). Every other number is a
# first guess (brief interstice-fluxbrain-f3-fins) and tunable here without code.
FIN_PAIRS = {"28": 1, "36": 2, "48": 3}
FIN_TUNING = {
    # PROVISIONAL(fin-loss-turn): the yaw part of the angular velocity is scaled toward (1 - cut * missing) of itself per
    # second, never below the floor.
    "turn_cut_per_missing": 0.35, "turn_floor": 0.3,
    # PROVISIONAL(fin-loss-pull): constant yaw acceleration (rad/s^2, times the yaw inertia) and sideways force (times
    # mass * gravity), per net missing fin, toward the side that lost it.
    "pull_torque_per_missing": 0.04, "pull_force_per_missing": 0.02,
    # PROVISIONAL(fin-regrow): ticks from quickflesh on a stump to a grown fin.
    "regrow_ticks": 600,
    # PROVISIONAL(fin-airborne): airborne when risen this many blocks over rest height; down again after standing still
    # (speed under still_speed blocks/s for still_ticks ticks) within ground_slack blocks of the ground.
    "rise_blocks": 1.0, "still_speed": 0.05, "still_ticks": 100, "ground_slack": 1.5,
    # PROVISIONAL(fin-pose): rad/s of yaw rate above which the fins show a turn.
    "turn_threshold": 0.1,
    # PROVISIONAL(fin-collision): impact speed (blocks/s) from which Sable ship collision leaves a stump.
    "collision_velocity": 8.0,
}


# PROVISIONAL(hull-lift): Sable mass of the hull's flesh blocks (default 1.0; decisions.md:839: "lighter flesh, about 0.4").
# Sable reads data/<ns>/physics_block_properties/*.json: PhysicsBlockPropertiesDefinitionLoader.java:34,41 (the folder),
# PhysicsBlockPropertiesDefinition.java:24-34 (selector, optional priority, properties; mass = sable:mass,
# PhysicsBlockPropertyTypes.java:20). Without Sable the folder is never read, so no condition is needed. Organs keep the default.
# F7e (decisions.md:857, docs/design/interstice-fluxbrain-hull-mass.md section 3): the flat 0.4 is withdrawn; masses follow brain tissue
# density in g/cm3 (Makris et al. 2008 Table 1; Sable mass is roughly density). Organs keep the default 1.0.
HULL_MASSES = {
    "grey_matter": 1.03, "grey_matter_stained": 1.03, "white_matter": 1.03,
    "deck_plate": 1.10,          # cartilage proxy (ear/nasal rows, 1,100 kg/m3)
    "eye_lens": 1.03, "taint_pustule": 1.01,   # CSF-like fluid
    "bladder_membrane": 0.25,    # Sable's super_light class: a skin round gas
}


def write_physics():
    for bid, mass in HULL_MASSES.items():
        dump(os.path.join(DATA, "interstice", "physics_block_properties", bid + ".json"),
             {"selector": "interstice:" + bid, "properties": {"sable:mass": mass}})
    # the Flux Gas lifting gas name (Java: FluxGas, registered only with Aeronautics)
    lang_path = os.path.join(ASSETS, "lang", "en_us.json")
    with open(lang_path, encoding="utf-8") as f:
        cur = json.load(f)
    cur["interstice.lifting_gas.flux"] = "Flux Gas"
    with open(lang_path, "w", encoding="utf-8") as f:
        json.dump(cur, f, indent=2, ensure_ascii=False)
        f.write("\n")
    return len(HULL_MASSES)


def write_fins():
    dump(os.path.join(DATA, "interstice", "fluxbrain", "fins.json"), dict(FIN_TUNING, pairs=FIN_PAIRS))
    return len(FIN_TUNING) + 1


def write_states():
    """F6: the tint table and the far-reading effects. Under assets (the client's resource manager reads no data packs)."""
    t = S.band_tints()
    dump(os.path.join(ASSETS, "fluxbrain", "band_tints.json"), t)
    dump(os.path.join(ASSETS, "fluxbrain", "state_fx.json"), S.state_fx())
    return len(t["bands"])


RITE_LANG = {
    "interstice.fluxbrain.rite.no_template": "The shell is not whole: %s",
    "interstice.fluxbrain.rite.no_room": "There is no clear air within %s blocks above that place for a hull of this size. Nothing was taken.",
    "interstice.fluxbrain.rite.ship_other_dimension": "A brain that already flies cannot be carried to another dimension. Nothing was taken.",
    "interstice.fluxbrain.rite.not_loaded": "The brain's blocks are not all loaded. Nothing was taken.",
    "interstice.fluxbrain.rite.done": "The flesh is given. The brain rises above %s.",
    "interstice.fluxbrain.rite.copy_failed": "The rite broke after the offering; the brain was put back where it stood.",
    "interstice.fluxbrain.rite.scar_ended": "The scar of the offering has closed.",
    "interstice.fluxbrain.rite.where.vat": "your vat",
    "interstice.fluxbrain.rite.where.respawn": "your resting place",
    "interstice.fluxbrain.rite.where.spawn": "the world's spawn",
}


def write_rite_lang():
    """F8d: the rite's messages (lang keys, `interstice.fluxbrain.rite.*`)."""
    lang_path = os.path.join(ASSETS, "lang", "en_us.json")
    with open(lang_path, encoding="utf-8") as f:
        cur = json.load(f)
    cur.update(RITE_LANG)
    with open(lang_path, "w", encoding="utf-8") as f:
        json.dump(cur, f, indent=2, ensure_ascii=False)
        f.write("\n")
    return len(RITE_LANG)


def main():
    os.makedirs(SHAPES, exist_ok=True)
    used_all = {}
    for oid in ORGANS:
        shape, used, n = build_shape(oid)
        with open(os.path.join(SHAPES, oid + ".json"), "w", encoding="utf-8") as f:
            json.dump(shape, f, indent=1)
        for k, v in used.items():
            used_all.setdefault(k, set()).update(v)
        print(oid, "boxes per pose:", n, "bounds:", shape["bounds"])
    print("palette cells:", write_palette(used_all))
    write_block_data()
    print("bands:", write_bands())
    print("fin tuning keys:", write_fins())
    print("tinted bands:", write_states())
    print("hull blocks:", write_hull_data())
    print("hull mass files:", write_physics())
    print("rite lang keys:", write_rite_lang())


if __name__ == "__main__":
    main()
