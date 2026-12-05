# SPDX-License-Identifier: MIT
"""Interstice Fluxbrain: the hull block textures and their connected-texture sets (round 2).

    python -I mods/interstice/tools/fluxbrain/hull.py            # writes the textures and the Continuity sets
    python -I mods/interstice/tools/fluxbrain/hull.py --sheet    # also the preview sheet for the look judge

Round 2 follows the look judge's verdict docs/consults/look-judge/2026-12-04-fluxbrain-hull-textures-r1.md (with its
addendum) and two user rulings: taint is purple, never pink (decisions.md:824); the lens is one block or a 2x2 group.

Every plain 16x16 tile stands alone and tiles with itself (what players see without Continuity). The connected sets
are OptiFine CTM format, read by Continuity, under assets/interstice/optifine/ctm/fluxbrain/. Tile orders checked
against Continuity's own source (PepperCode1/Continuity, 2026-12-04):
  repeat      RepeatSpriteProvider: tile = width * row + column, row-major from the top-left; on a side face the column
              runs with the viewer's right and the row runs downward; on the top face north is up.
  horizontal  HorizontalSpriteProvider: 0 = joined right only (left end), 1 = both, 2 = joined left only, 3 = alone.
  ctm         CtmSpriteProvider.SPRITE_INDEX_MAP (47 tiles); the indices for "alone" and the 2x2 corners are computed
              from that map below (CTM_MAP), not typed.
  overlay     StandardOverlayQuadProcessor: drawn ON the block the file matches (matchTiles), when the neighbour on
              that side is a connectTiles block that does not connect; tile by the side(s) the neighbour is on:
              1 D, 7 R, 9 L, 15 U, 3 DR, 4 LD, 10 RU, 11 LU, 5 LDR, 6 LDU, 12 DRU, 13 LRU, 8 all four;
              corners (diagonal neighbour only): 0 D+R, 2 L+D, 14 R+U, 16 L+U. Overlay files are applied first and
              sit in _overlays/ so they sort first.

Colours come from the art kit ramps the organs use (palette.png): bone, taint, char, primordial, flesh. Ramps defined
here: CORTEX, the round-3 sheet's tan-pink cortex (judge section 6 asks for it in the organ palette; the palette is
written by tools/gen_fluxbrain.py from artkit.MATERIALS, so it needs MATERIALS['cortex'] there; this file takes it from
there when present); STAIN, cortex blended into the taint ramp's purple; PUS, the taint hue lightened toward violet,
never red; PLATE and CREAM, pale bone. Light from the top left. Our own drawing; standard library only.
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, '..', '..', '..', '..'))
sys.path.insert(0, os.path.join(ROOT, 'tools', 'art-style'))
from artkit import MATERIALS, ramp, tone, _noise  # noqa: E402
from pngio import write_png  # noqa: E402

ASSETS = os.path.join(ROOT, 'mods', 'interstice', 'src', 'main', 'resources', 'assets', 'interstice')
OUT = os.path.join(ASSETS, 'textures', 'block', 'fluxbrain', 'hull')
CTM = os.path.join(ASSETS, 'optifine', 'ctm', 'fluxbrain')
TEXID = 'interstice:block/fluxbrain/hull/'
SHEET = os.path.join(ROOT, 'docs', 'consults', 'interstice-fluxbrain-shots', 'hull_textures_r3b.png')
N = 16
LIGHT = (-0.62, -0.78)
CLEAR = (0, 0, 0, 0)


def mix(a, b, t):
    return tuple(round(a[i] * (1 - t) + b[i] * t) for i in range(3)) + (255,)


CORTEX = MATERIALS.get('cortex') or ramp('c8927e', shift=12, spread=0.8)
TAINT = MATERIALS['taint']
PRIM = MATERIALS['primordial']
FLESH = MATERIALS['flesh']
# The stain itself (round 3, judge r2 section 2 and :824): dark steps from cortex into the taint ramp, light steps
# into the lighter purple (PUS), so nothing in a stain turns past hue 300 toward rose.
STAIN = [mix(CORTEX[i], TAINT[max(1, min(3, i - 1))], 0.8) for i in range(4)]
PUS = ramp('a058c8', shift=10, spread=0.9, cool=282, warm=262)                           # lighter purple, no red turn
STAIN += [mix(STAIN[3], PUS[3], 0.5), mix(STAIN[3], PUS[4], 0.6)]
PUS_FLESH = [mix(PUS[i], CORTEX[i], 0.12) for i in range(6)]          # judge r2 option: less cortex, purple not orchid
CREAM = ramp('e2d6b8', shift=10, spread=0.55)                                             # white matter
PLATE = ramp('e2d8bc', shift=10, spread=0.5)                                              # grown cartilage deck plate
GLASS = [mix(tone('char', 0), TAINT[0], t) for t in (0.24, 0.34, 0.47, 0.6, 0.8)] + [mix(TAINT[0], TAINT[1], 0.4)]
GLINT = mix(PRIM[5], (214, 200, 255), 0.6)                                                # the sheet's #d6c8ff family


# ---------------------------------------------------------------- shared helpers
def vnoise(x, y, period, cell, seed):
    """Smooth value noise that wraps every `period` pixels."""
    g = max(1, period // cell)
    fx, fy = x / cell, y / cell
    ix, iy = math.floor(fx), math.floor(fy)
    tx, ty = fx - ix, fy - iy
    tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
    v = lambda i, j: _noise(i % g, j % g, seed)
    a = v(ix, iy) * (1 - tx) + v(ix + 1, iy) * tx
    b = v(ix, iy + 1) * (1 - tx) + v(ix + 1, iy + 1) * tx
    return a * (1 - ty) + b * ty


def mottle(x, y, period, seed, big=False):
    n = vnoise(x, y, period, 8, seed) * 0.55 + vnoise(x, y, period, 4, seed + 1) * 0.3 + vnoise(x, y, period, 2, seed + 2) * 0.15
    if big and period >= 32:
        n = n * 0.6 + vnoise(x, y, period, 16, seed + 3) * 0.4
    return n


def shaded(x, y, period, seed, big=False):
    """Lit-from-the-top-left mottle value, about -1.5..1.5."""
    h = lambda a, b: mottle(a % period, b % period, period, seed, big)
    gx = h(x + 1, y) - h(x - 1, y)
    gy = h(x, y + 1) - h(x, y - 1)
    v = -(gx * LIGHT[0] + gy * LIGHT[1]) * 4.0 + (h(x, y) - 0.5) * 2.4
    return v + (_noise(x % period, y % period, seed + 9) - 0.5) * 0.5


def raster(paths, period):
    pts = []
    for path in paths:
        for (x0, y0), (x1, y1) in zip(path, path[1:]):
            n = int(max(abs(x1 - x0), abs(y1 - y0)) * 2) + 1
            for k in range(n + 1):
                t = k / n
                p = (round(x0 + (x1 - x0) * t) % period, round(y0 + (y1 - y0) * t) % period)
                if p not in pts:
                    pts.append(p)
    return pts


def canvas_tiles(canvas, period, cols, rows):
    """Cut a period x period canvas into row-major 16x16 tiles (the repeat order)."""
    tiles = []
    for ty in range(rows):
        for tx in range(cols):
            tiles.append([canvas[(ty * N + y) * period + tx * N + x] for y in range(N) for x in range(N)])
    return tiles


# ---------------------------------------------------------------- grey matter (clean)
# Judge section 1: clean cortex, nine pixels in ten from three neighbouring cortex steps, no fold net, no stain; at
# most two thin broken vessels in a mid-dark step. The folds stay with the hull.
VESSEL = mix(CORTEX[1], TAINT[2], 0.35)


def tissue(r, v, x, y, seed, soft_top=False):
    """Soft tissue from a ramp: mostly steps 2, 2-3 and 3, a little 1 and 4, and single grain pixels a step off.
    soft_top: no step 4 and no light grain; the lightest band is only a third of the way from 3 to 4 (the plain
    cortex tile, where any light speck tiles into a dotted grid)."""
    i = 1 if v < -1.0 else 2 if v < -0.3 else 2.5 if v < 0.25 else 3 if v < 0.95 else 4
    g = _noise(x, y, seed + 21)
    if g > 0.95 and not soft_top:
        i = min(4, int(i) + 1)
    elif g < 0.04:
        i = max(1, math.ceil(i) - 1)
    if i == 4 and soft_top:
        return mix(r[3], r[4], 0.3)
    return mix(r[2], r[3], 0.5) if i == 2.5 else r[int(i)]


def cortex_canvas(period, seed, vessels, soft_top=False):
    px = []
    for y in range(period):
        for x in range(period):
            px.append(tissue(CORTEX, shaded(x, y, period, seed, big=True), x, y, seed, soft_top))
    for (x, y) in raster(vessels, period):
        if _noise(x, y, seed + 31) > 0.22:          # broken, not a drawn line
            px[y * period + x] = VESSEL
    return px


# one branching vessel tree across four by four blocks, broken in places, never edge to edge in one tile
GREY_VESSELS_64 = [[(6, 10), (13, 14), (19, 20), (24, 29), (31, 33), (37, 38), (44, 40), (52, 46)],
                   [(19, 20), (21, 14), (26, 9)], [(31, 33), (28, 40), (29, 47)],
                   [(44, 40), (47, 33), (46, 27)], [(37, 38), (40, 45), (39, 52)],
                   [(54, 58), (59, 61), (62, 68), (60, 73)], [(8, 50), (11, 55), (15, 57)],   # wraps at the foot
                   [(46, 27), (51, 22), (55, 23)]]


def grey_matter():
    return cortex_canvas(16, 3, [], soft_top=True)     # judge r2: mottle only; the vessels are the set's job


def grey_matter_set():
    return canvas_tiles(cortex_canvas(64, 5, GREY_VESSELS_64), 64, 4, 4)


# ---------------------------------------------------------------- grey matter (stained)
VEIN = TAINT[1]


def stained_canvas(period, seed, veins):
    px = []
    for y in range(period):
        for x in range(period):
            v = shaded(x, y, period, seed, big=True)
            blot = vnoise(x, y, period, 4, seed + 7) > 0.72   # a blotch: one step up the stain ramp, no cortex
            px.append(tissue(STAIN, v + (0.7 if blot else 0), x, y, seed))
    for (x, y) in raster(veins, period):
        if _noise(x, y, seed + 33) > 0.18:
            px[y * period + x] = VEIN if _noise(x, y, seed + 35) > 0.3 else TAINT[0]
    return px


STAIN_VEINS_16 = [[(2, 2), (4, 5), (4, 8), (7, 10), (8, 13)], [(4, 8), (1.5, 10)], [(11, 3), (13, 6), (12.5, 8)]]
STAIN_VEINS_64 = [[(4, 6), (10, 12), (12, 20), (18, 26), (21, 33), (28, 37), (33, 45)], [(12, 20), (6, 24)],
                  [(28, 37), (34, 32), (41, 30), (47, 24)], [(41, 30), (44, 37)], [(52, 44), (57, 50), (58, 58)],
                  [(36, 6), (40, 11), (39, 17)], [(18, 50), (22, 55), (20, 61)]]


def grey_matter_stained():
    return stained_canvas(16, 13, STAIN_VEINS_16)


def grey_matter_stained_set():
    return canvas_tiles(stained_canvas(64, 15, STAIN_VEINS_64), 64, 4, 4)


# the overlay a stained block throws onto a clean neighbour: the stain creeps 2-5 pixels in from the shared edge
SIDES = {  # tile: sides the stained neighbour is on (L, D, R, U) ; corner tiles: one corner each
    1: 'D', 7: 'R', 9: 'L', 15: 'U', 3: 'DR', 4: 'LD', 10: 'RU', 11: 'LU', 5: 'LDR', 6: 'LDU', 12: 'DRU', 13: 'LRU',
    8: 'LDRU'}
CORNERS = {0: (15, 15), 2: (0, 15), 14: (15, 0), 16: (0, 0)}


def reach(t, seed):
    """How far the stain creeps in at position t along an edge; wraps every 16, so stacked overlays meet."""
    return 1.6 + 3.4 * vnoise(t, 0, 16, 4, seed) + 0.8 * vnoise(t, 0, 16, 2, seed + 1)


def stain_depth(x, y, sides):
    """Negative inside the stain; the smallest margin over the given sides."""
    d = 9.0
    if 'L' in sides:
        d = min(d, x - reach(y, 71))
    if 'R' in sides:
        d = min(d, (15 - x) - reach(y, 73))
    if 'U' in sides:
        d = min(d, y - reach(x, 75))
    if 'D' in sides:
        d = min(d, (15 - y) - reach(x, 77))
    return d


def overlay_tiles():
    base = grey_matter_stained()
    tiles = []
    for k in range(17):
        px = []
        for y in range(N):
            for x in range(N):
                if k in CORNERS:
                    cx, cy = CORNERS[k]
                    d = math.hypot(x - cx, y - cy) - (2.6 + 1.4 * _noise(x // 2, y // 2, 79 + k))
                else:
                    d = stain_depth(x, y, SIDES[k])
                if d < -0.6:
                    c = base[y * N + x]
                elif d < 0.6:
                    c = STAIN[3 + (1 if _noise(x, y, 81) > 0.5 else 0)]   # fringe: stain ramp only (:824)
                elif d < 2.2 and _noise(x, y, 83 + k) > 0.84:
                    c = STAIN[3]                               # a few stray specks ahead of the front
                else:
                    c = CLEAR
                px.append(c)
        tiles.append(px)
    return tiles


# ---------------------------------------------------------------- white matter (unchanged from round 1)
def white_matter():
    px = []
    for y in range(N):
        for x in range(N):
            u = x + 1.3 * math.sin(2 * math.pi * y / N) + 0.6 * math.sin(2 * math.pi * (y * 2 + 3) / N)
            f = math.cos(2 * math.pi * u * 4 / N)
            g = ((_noise(x // 2, (y + x // 2) // 2, 17) - 0.5) * 1.5 + (_noise(x, y, 17) - 0.5) * 0.5) * 0.4
            v = 0.55 * f + g + (0.25 if _noise(x, y // 3, 19) > 0.8 else 0)
            i = 1 + (1 if v > -0.95 else 0) + (1 if v > -0.45 else 0) + (1 if v > 0.5 else 0) + (1 if v > 0.95 else 0)
            px.append(CREAM[i])
    for (x, y) in raster([[(9, -1), (11, 4), (10, 8), (13, 13), (12, 15)]], N):
        if _noise(x, y, 23) > 0.25:
            px[y * N + x] = mix(CREAM[2], FLESH[4], 0.5 if _noise(x, y, 29) > 0.4 else 0.35)
    return px


# ---------------------------------------------------------------- deck plate
# Judge section 3: one smooth pale plate per block, a soft seam on the top and left edges only, a light bevel, faint
# growth lines, no black lines, no brass. The 2x2 repeat makes one plate per two by two blocks.
def plate_canvas(period, seed):
    c = period / 2 - 0.5
    px = []
    for y in range(period):
        for x in range(period):
            if x == 0 or y == 0:
                i = 1 if _noise(x, y, seed) > 0.25 else 2            # the soft seam
                px.append(PLATE[i] if i == 2 else mix(PLATE[1], PLATE[2], 0.4))
                continue
            if x == 1 or y == 1:
                px.append(PLATE[4] if (x + y) % 5 else PLATE[3])     # lit bevel just past the seam
                continue
            if x == period - 1 or y == period - 1:
                px.append(PLATE[2])                                   # shaded bevel before the next seam
                continue
            r = math.hypot((x - c) * 1.0, (y - c) * 1.25)                # growth lines round the plate's middle
            ring = math.sin(r * 2 * math.pi / (period / 2.2) + vnoise(x, y, period, 4, seed) * 1.6)
            v = 0.3 * ring + (vnoise(x, y, period, 4, seed + 2) - 0.5) * 1.1 + (_noise(x, y, seed + 4) - 0.5) * 0.4
            v += -((x - c) * LIGHT[0] + (y - c) * LIGHT[1]) / period * 0.8
            i = 3
            if v < -0.55:
                px.append(mix(PLATE[3], PLATE[2], 0.55))
                continue
            if v > 0.62:
                i = 4
            g = _noise(x, y, seed + 6)                               # fine grain of the grown plate
            if g > 0.93:
                px.append(PLATE[5] if i == 4 else PLATE[4])
            elif g < 0.07:
                px.append(mix(PLATE[3], PLATE[2], 0.3))
            else:
                px.append(PLATE[i])
    return px


def deck_plate():
    return plate_canvas(16, 91)


def deck_plate_set():
    return canvas_tiles(plate_canvas(32, 93), 32, 2, 2)


def plate_side(left_seam, right_shade):
    """The plate's rim seen from the side: lit lip, level growth bands of uneven height that run straight through
    from block to block (no figure, judge r2 section 4), shaded underside."""
    dark, lite = mix(PLATE[3], PLATE[2], 0.45), mix(PLATE[3], PLATE[4], 0.35)
    rows = [PLATE[4], mix(PLATE[4], PLATE[3], 0.5), PLATE[3], PLATE[3], dark, PLATE[3], lite, PLATE[3], dark,
            PLATE[3], PLATE[3], lite, dark, PLATE[3], PLATE[2], PLATE[1]]
    px = []
    for y in range(N):
        for x in range(N):
            c = rows[y]
            g = _noise(x, y, 95)
            if 1 < y < 14 and g > 0.93:
                c = mix(c, PLATE[4], 0.4)                                # sparse grain, never a shape
            elif 1 < y < 14 and g < 0.06:
                c = mix(c, PLATE[2], 0.35)
            if left_seam and x == 0 and 0 < y < 15:
                c = mix(PLATE[1], PLATE[2], 0.4)
            elif left_seam and x == 1 and 0 < y < 14:
                c = PLATE[4]
            if right_shade and x == 15 and 0 < y < 15:
                c = PLATE[2]
            px.append(c)
    return px


def deck_plate_side():
    return plate_side(True, True)


def deck_plate_side_set():
    # 0 joined right only (left end), 1 joined both, 2 joined left only (right end), 3 alone
    return [plate_side(True, False), plate_side(False, False), plate_side(False, True), plate_side(True, True)]


# ---------------------------------------------------------------- eye lens
# User ruling decisions.md:830: the plain eye_lens.png (no Continuity) is the lone-block eye, the same drawing as the
# ctm set's tile 0. Inside the ctm set, dark glass fills every tile except the lone eye and the 2x2 quarters.
def eye_lens():
    return eye_drawing(16)


def eye_glass():
    px = []
    for y in range(N):
        for x in range(N):
            v = vnoise(x, y, 16, 8, 101) * 0.7 + vnoise(x, y, 16, 4, 102) * 0.3 + (_noise(x, y, 103) - 0.5) * 0.25
            v += -((x - 7.5) * LIGHT[0] + (y - 7.5) * LIGHT[1]) / 40
            px.append(GLASS[max(0, min(5, int(v * 6.5 - 0.8)))])
    return px


def eye_drawing(size):
    """A centred eye on a size x size face: lid flesh, a wet dark rim, the dark orb, a violet crescent, one glint."""
    s = size / 16
    c = size / 2 - 0.5
    r_orb, r_rim = 5.6 * s, 6.6 * s
    stain = grey_matter_stained()      # judge r2 section 5: the corners continue the stained grey round the lens
    px = []
    for y in range(size):
        for x in range(size):
            r = math.hypot(x - c, y - c)
            if r > r_rim:
                p = stain[(y % N) * N + x % N]
                px.append(mix(p, TAINT[1], 0.35) if r < r_rim + 1.1 * s else p)     # the lid puckers toward the rim
            elif r > r_orb:
                px.append(TAINT[0] if (x - c) + (y - c) > 0 else TAINT[1])
            else:
                k = r / r_orb
                g = GLASS[min(5, int(1 + k * k * 4.2))]
                if r < 2.4 * s:
                    g = GLASS[0]
                if 0.62 * r_orb < r < 0.9 * r_orb and (x - c) + (y - c) > 0.75 * r_orb:
                    g = mix(g, PRIM[2], 0.35)                          # the dim crescent of reflected sky
                px.append(g)
    # one glint, up and to the left of the middle
    gx, gy = c - 2.3 * s, c - 3.3 * s
    for (dx, dy, col) in ((0, 0, GLINT), (-1, 1, PRIM[4]), (0, 1, mix(PRIM[3], GLASS[3], 0.4)),
                          (1, 0, mix(PRIM[4], GLASS[3], 0.5)), (2, 2, mix(PRIM[4], GLASS[3], 0.6))):
        if size == 32 or (dx, dy) != (1, 0):
            for ox in range(int(s)):
                for oy in range(int(s)):
                    xx, yy = round(gx + dx * s) + ox, round(gy + dy * s) + oy
                    px[yy * size + xx] = col
    return px


def ctm_index_map():
    """The 47-tile ctm index for each neighbour set (Continuity's CtmSpriteProvider.SPRITE_INDEX_MAP)."""
    return [0, 3, 0, 3, 12, 5, 12, 15, 0, 3, 0, 3, 12, 5, 12, 15, 1, 2, 1, 2, 4, 7, 4, 29, 1, 2, 1, 2, 13, 31, 13, 14,
            0, 3, 0, 3, 12, 5, 12, 15, 0, 3, 0, 3, 12, 5, 12, 15, 1, 2, 1, 2, 4, 7, 4, 29, 1, 2, 1, 2, 13, 31, 13, 14,
            36, 17, 36, 17, 24, 19, 24, 43, 36, 17, 36, 17, 24, 19, 24, 43, 16, 18, 16, 18, 6, 46, 6, 21, 16, 18, 16,
            18, 28, 9, 28, 22, 36, 17, 36, 17, 24, 19, 24, 43, 36, 17, 36, 17, 24, 19, 24, 43, 37, 40, 37, 40, 30, 8,
            30, 34, 37, 40, 37, 40, 25, 23, 25, 45, 0, 3, 0, 3, 12, 5, 12, 15, 0, 3, 0, 3, 12, 5, 12, 15, 1, 2, 1, 2,
            4, 7, 4, 29, 1, 2, 1, 2, 13, 31, 13, 14, 0, 3, 0, 3, 12, 5, 12, 15, 0, 3, 0, 3, 12, 5, 12, 15, 1, 2, 1, 2,
            4, 7, 4, 29, 1, 2, 1, 2, 13, 31, 13, 14, 36, 39, 36, 39, 24, 41, 24, 27, 36, 39, 36, 39, 24, 41, 24, 27,
            16, 42, 16, 42, 6, 20, 6, 10, 16, 42, 16, 42, 28, 35, 28, 44, 36, 39, 36, 39, 24, 41, 24, 27, 37, 38, 37,
            38, 30, 11, 30, 32, 37, 38, 37, 38, 25, 33, 25, 26]


CTM_MAP = ctm_index_map()
# neighbour bits (CtmSpriteProvider): L 1, corner L+D 2, D 4, corner D+R 8, R 16, corner R+U 32, U 64, corner U+L 128


def ctm_bits(l, d, r, u, ld, dr, ru, ul):
    b = (1 if l else 0) | (4 if d else 0) | (16 if r else 0) | (64 if u else 0)
    b |= (2 if l and d and ld else 0) | (8 if d and r and dr else 0) | (32 if r and u and ru else 0)
    b |= (128 if u and l and ul else 0)
    return b


LENS_ALONE = CTM_MAP[0]
LENS_TL = CTM_MAP[ctm_bits(0, 1, 1, 0, 0, 1, 0, 0)]      # joined right and down: the eye's top-left quarter
LENS_TR = CTM_MAP[ctm_bits(1, 1, 0, 0, 1, 0, 0, 0)]
LENS_BL = CTM_MAP[ctm_bits(0, 0, 1, 1, 0, 0, 1, 0)]
LENS_BR = CTM_MAP[ctm_bits(1, 0, 0, 1, 0, 0, 0, 1)]


def eye_lens_set():
    plain = eye_glass()   # every tile but the lone eye and the 2x2 quarters
    tiles = [plain] * 47
    tiles[LENS_ALONE] = eye_lens()
    big = eye_drawing(32)
    for idx, (qx, qy) in ((LENS_TL, (0, 0)), (LENS_TR, (1, 0)), (LENS_BL, (0, 1)), (LENS_BR, (1, 1))):
        tiles[idx] = [big[(qy * N + y) * 32 + qx * N + x] for y in range(N) for x in range(N)]
    return tiles


# ---------------------------------------------------------------- taint pustule (top and side)
# Judge section 5 (corrected): the bulb on the top only, in a brighter, lighter purple along the taint hue; the sides
# purple flesh a step lighter than the stain, veins running up and fading before the edges.
def taint_pustule_top():
    c, rb = 7.5, 5.2
    px = []
    for y in range(N):
        for x in range(N):
            r = math.hypot(x - c, y - c)
            if r <= rb:
                nx, ny = (x - c) / rb, (y - c) / rb
                v = -(nx * LIGHT[0] + ny * LIGHT[1]) * 1.5 + (1 - r / rb) * 0.7 + (_noise(x, y, 111) - 0.5) * 0.3
                i = 3 + (1 if v > 0.35 else 0) + (1 if v > 1.15 else 0) - (1 if v < -0.55 else 0)
                px.append(PUS[i] if r < rb - 0.8 else PUS[max(2, i - 1)])
            elif r <= rb + 1.3:
                px.append(PUS[1] if (x - c) + (y - c) > -2 else PUS[2])     # the taut collar
            else:
                px.append(tissue(PUS_FLESH, shaded(x, y, 16, 113) * 0.8 + 0.2, x, y, 113))
    px[4 * N + 5] = GLINT
    px[5 * N + 5] = PUS[5]
    px[4 * N + 6] = PUS[5]
    return px


def taint_pustule_side():
    px = []
    for y in range(N):
        for x in range(N):
            px.append(tissue(PUS_FLESH, shaded(x, y, 16, 117) * 0.7 - (y - 7.5) * 0.04 + 0.2, x, y, 117))
    # the bulb's swelling shows as a lighter lip along the top
    for x in range(N):
        if 3 <= x <= 12:
            px[x] = PUS[4] if x < 8 else PUS[3]
            px[N + x] = PUS[3] if 4 <= x <= 11 else px[N + x]
    # veins run up toward the top and fade before every edge
    for path in ([(5, 14), (5, 12), (4, 10), (4.5, 8), (5.5, 6), (5.5, 4)], [(11, 13), (11.5, 11), (10.5, 9), (11, 6)]):
        for (x, y) in raster([path], N):
            if 1 <= x <= 14 and 3 <= y <= 13 and _noise(x, y, 119) > 0.2:
                px[y * N + x] = PUS_FLESH[1] if y > 7 else mix(PUS_FLESH[1], PUS_FLESH[2], 0.5)
    return px


# ---------------------------------------------------------------- writing
# Glow layers (user decision :828: the pustules glow without casting light). Same pixels as the base texture where
# they glow, transparent elsewhere; the lane picks how they render (full-bright overlay). Top: only the bulb inside
# its dark collar, never the flesh or the collar. Side: the two-row lip, nothing else.
PUS_TOP_C, PUS_TOP_RB = 7.5, 5.2


def taint_pustule_top_glow():
    base = taint_pustule_top()
    return [base[y * N + x] if math.hypot(x - PUS_TOP_C, y - PUS_TOP_C) <= PUS_TOP_RB else CLEAR
            for y in range(N) for x in range(N)]


def taint_pustule_side_glow():
    base = taint_pustule_side()
    return [base[y * N + x] if (y == 0 and 3 <= x <= 12) or (y == 1 and 4 <= x <= 11) else CLEAR
            for y in range(N) for x in range(N)]


PLAIN = [('grey_matter', grey_matter), ('grey_matter_stained', grey_matter_stained), ('white_matter', white_matter),
         ('deck_plate', deck_plate), ('deck_plate_side', deck_plate_side), ('eye_lens', eye_lens),
         ('taint_pustule_top', taint_pustule_top), ('taint_pustule_side', taint_pustule_side)]


def write_set(folder, name, tiles, props):
    d = os.path.join(CTM, folder)
    os.makedirs(d, exist_ok=True)
    for i, t in enumerate(tiles):
        write_png(os.path.join(d, f'{i}.png'), N, N, t)
    with open(os.path.join(d, name + '.properties'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('# Generated by mods/interstice/tools/fluxbrain/hull.py: edit the generator, not this file.\n')
        f.write(props.replace('$', TEXID) + '\n')
    return d


def main():
    tex = {}
    paths = []
    for name, fn in PLAIN:
        tex[name] = fn()
        p = os.path.join(OUT, name + '.png')
        write_png(p, N, N, tex[name])
        paths.append(p)
    sets = {
        'grey_matter': grey_matter_set(), 'grey_matter_stained': grey_matter_stained_set(),
        'stained_edge': overlay_tiles(), 'deck_plate': deck_plate_set(), 'deck_plate_side': deck_plate_side_set(),
        'eye_lens': eye_lens_set()}
    dirs = [
        write_set('grey_matter', 'grey_matter', sets['grey_matter'],
                  'method=repeat\nmatchTiles=$grey_matter\ntiles=0-15\nwidth=4\nheight=4'),
        write_set('grey_matter_stained', 'grey_matter_stained', sets['grey_matter_stained'],
                  'method=repeat\nmatchTiles=$grey_matter_stained\ntiles=0-15\nwidth=4\nheight=4'),
        write_set(os.path.join('_overlays', 'stained_edge'), 'stained_edge', sets['stained_edge'],
                  '# drawn on clean grey matter where a stained block is the neighbour\n'
                  'method=overlay\nmatchTiles=$grey_matter\nconnectTiles=$grey_matter_stained\ntiles=0-16'),
        write_set('deck_plate', 'deck_plate', sets['deck_plate'],
                  'method=repeat\nmatchTiles=$deck_plate\ntiles=0-3\nwidth=2\nheight=2'),
        write_set('deck_plate_side', 'deck_plate_side', sets['deck_plate_side'],
                  'method=horizontal\nmatchTiles=$deck_plate_side\ntiles=0-3'),
        write_set('eye_lens', 'eye_lens', sets['eye_lens'],
                  f'# {LENS_ALONE} a lone lens block (the 28 hull); {LENS_TL} {LENS_TR} {LENS_BL} {LENS_BR} the quarters of'
                  ' a 2x2 lens (36, 48)\nmethod=ctm\nmatchTiles=$eye_lens\ntiles=0-46')]
    for name, fn in (('taint_pustule_top_glow', taint_pustule_top_glow), ('taint_pustule_side_glow', taint_pustule_side_glow)):
        tex[name] = fn()
        p = os.path.join(OUT, name + '.png')
        write_png(p, N, N, tex[name])
        paths.append(p)
    for p in paths + dirs:
        print(p)
    if '--sheet' in sys.argv:
        print(sheet(tex, sets))
        print(glow_sheet(tex, sets))


GLOW_SHEET = os.path.join(os.path.dirname(SHEET), 'hull_textures_r3_glow.png')


def night(c):
    """Moonlit hull: about a sixth of the day's light, a little blue."""
    return (round(c[0] * 0.15), round(c[1] * 0.15), round(c[2] * 0.15 + 8), 255) if c[3] else c


def glow_sheet(tex, sets):
    """The connected hull patch at night with the glow layers at full brightness: pustules seen on a wall (side
    faces) and on the roof (top faces), each at x2 and at one pixel per block (x8)."""
    S, G = 2, 16
    mw, mh = 16 * N * S, 12 * N * S
    wid = G + (mw + G) * 2
    hei = G + mh + G + 96 + G
    out = [(0x2a, 0x2b, 0x30, 255)] * (wid * hei)
    for k, (pus, glow) in enumerate((('taint_pustule_side', 'taint_pustule_side_glow'),
                                      ('taint_pustule_top', 'taint_pustule_top_glow'))):
        faces = mock_faces(tex, sets, True, pus)
        dark = {p: [[night(c) for c in layer] for layer in layers] for p, layers in faces.items()}
        for by, row in enumerate(MOCK):
            for bx, ch in enumerate(row):
                if ch == 'p':
                    dark[(bx, by)].append(tex[glow])
        img, small = render_mock(dark)
        ox = G + k * (mw + G)
        blit_rect(out, wid, ox, G, img, 16 * N, 12 * N, S)
        blit_rect(out, wid, ox, G + mh + G, small, 16, 12, 8)
    write_png(GLOW_SHEET, wid, hei, out)
    return GLOW_SHEET


# ---------------------------------------------------------------- the preview sheet
def blit(out, wid, ox, oy, tile, scale, size=N):
    for y in range(size * scale):
        for x in range(size * scale):
            c = tile[(y // scale) * size + x // scale]
            if c[3]:
                out[(oy + y) * wid + ox + x] = c


# mock hull patch, 16 x 12 blocks: g clean grey, s stained, e lens, p pustule (side seen on a wall)
MOCK = ['gggggggggggggggg',
        'gsssgggggggggggg',
        'gsesggggggssssgg',
        'gsssggggggseesgg',
        'gggggggggsseesgg',
        'ggggsssgggssssgg',
        'gggsssssgggggggg',
        'ggsssssssggggggg',
        'gggsspssgggggpgg',
        'ggggsssggggggggg',
        'gggggsgggggggggg',
        'gggggggggggggggg']


def mock_faces(tex, sets, connected, pus='taint_pustule_side'):
    """The 16x16 tile(s) per block of MOCK, overlays included, as a list of layers."""
    H, W = len(MOCK), len(MOCK[0])
    at = lambda x, y: MOCK[y][x] if 0 <= x < W and 0 <= y < H else '#'
    faces = {}
    for by in range(H):
        for bx in range(W):
            k = at(bx, by)
            if not connected:
                base = {'g': tex['grey_matter'], 's': tex['grey_matter_stained'], 'e': tex['eye_lens'],
                        'p': tex[pus]}[k]
                faces[(bx, by)] = [base]
                continue
            if k == 'g':
                layers = [sets['grey_matter'][(by % 4) * 4 + bx % 4]]
                L, D, R, U = (at(bx - 1, by) == 's', at(bx, by + 1) == 's', at(bx + 1, by) == 's', at(bx, by - 1) == 's')
                same = lambda x, y: at(x, y) == 'g'
                diag = lambda dx, dy: at(bx + dx, by + dy) == 's'
                ov = sets['stained_edge']
                key = (L, D, R, U)
                full = {(1, 1, 1, 1): 8, (1, 1, 1, 0): 5, (1, 1, 0, 1): 6, (0, 1, 1, 1): 12, (1, 0, 1, 1): 13,
                        (1, 0, 0, 0): 9, (0, 1, 0, 0): 1, (0, 0, 1, 0): 7, (0, 0, 0, 1): 15,
                        (0, 1, 1, 0): 3, (1, 1, 0, 0): 4, (0, 0, 1, 1): 10, (1, 0, 0, 1): 11}
                kk = tuple(int(v) for v in key)
                if kk == (1, 0, 1, 0):
                    layers += [ov[9], ov[7]]
                elif kk == (0, 1, 0, 1):
                    layers += [ov[1], ov[15]]
                elif kk in full:
                    layers.append(ov[full[kk]])
                # corners where no side applies (the code's case 0 and the one- and two-side corner checks, simplified:
                # a diagonal stained block whose two shared sides are both clean grey)
                for (dx, dy, t, a, b) in ((1, 1, 0, 'D', 'R'), (-1, 1, 2, 'L', 'D'), (1, -1, 14, 'R', 'U'),
                                          (-1, -1, 16, 'L', 'U')):
                    sides = dict(zip('LDRU', key))
                    if diag(dx, dy) and not sides[a] and not sides[b] and (same(bx + dx, by) or same(bx, by + dy)):
                        layers.append(ov[t])
                faces[(bx, by)] = layers
            elif k == 's':
                faces[(bx, by)] = [sets['grey_matter_stained'][(by % 4) * 4 + bx % 4]]
            elif k == 'e':
                e = lambda dx, dy: at(bx + dx, by + dy) == 'e'
                b = ctm_bits(e(-1, 0), e(0, 1), e(1, 0), e(0, -1), e(-1, 1), e(1, 1), e(1, -1), e(-1, -1))
                faces[(bx, by)] = [sets['eye_lens'][CTM_MAP[b]]]
            else:
                faces[(bx, by)] = [tex[pus]]
    return faces


def render_mock(faces):
    H, W = len(MOCK), len(MOCK[0])
    img = [CLEAR] * (W * N * H * N)
    small = []
    for by in range(H):
        for bx in range(W):
            acc = [0, 0, 0]
            for y in range(N):
                for x in range(N):
                    c = CLEAR
                    for layer in faces[(bx, by)]:
                        if layer[y * N + x][3]:
                            c = layer[y * N + x]
                    img[(by * N + y) * W * N + bx * N + x] = c
                    for i in range(3):
                        acc[i] += c[i]
            small.append(tuple(round(a / 256) for a in acc) + (255,))
    return img, small


def sheet(tex, sets):
    S, G = 2, 16
    panel = 8 * N * S
    bg = (0x2a, 0x2b, 0x30, 255)
    W8 = G + (panel + G) * 8
    mockw, mockh = 16 * N * S, 12 * N * S
    hei = G + panel + G + mockh + G
    wid = max(W8, G + (mockw + G) * 2 + 128 + G + 128 + G)
    out = [bg] * (wid * hei)
    # row 1: each texture tiled 8x8, with its connected set where it has one
    def tile_for(name, bx, by):
        if name in ('grey_matter', 'grey_matter_stained'):
            return sets[name][(by % 4) * 4 + bx % 4]
        if name == 'deck_plate':
            return sets['deck_plate'][(by % 2) * 2 + bx % 2]
        if name == 'deck_plate_side':
            return sets['deck_plate_side'][0 if bx == 0 else 2 if bx == 7 else 1]
        return tex[name]
    for k, (name, _) in enumerate(PLAIN):
        ox = G + k * (panel + G)
        for by in range(8):
            for bx in range(8):
                blit(out, wid, ox + bx * N * S, G + by * N * S, tile_for(name, bx, by), S)
    # row 2: the mock patch, plain then connected; then each at one pixel per block (x8)
    oy = G + panel + G
    smalls = []
    for k, connected in enumerate((False, True)):
        img, small = render_mock(mock_faces(tex, sets, connected))
        smalls.append(small)
        ox = G + k * (mockw + G)
        blit_rect(out, wid, ox, oy, img, 16 * N, 12 * N, S)
    ox = G + 2 * (mockw + G)
    blit_rect(out, wid, ox, oy, smalls[0], 16, 12, 8)
    blit_rect(out, wid, ox, oy + 96 + G, smalls[1], 16, 12, 8)
    # the lone eye tile and the 2x2 eye, enlarged
    ox2 = ox + 128 + G
    blit(out, wid, ox2, oy, sets['eye_lens'][LENS_ALONE], 8)
    for (idx, qx, qy) in ((LENS_TL, 0, 0), (LENS_TR, 1, 0), (LENS_BL, 0, 1), (LENS_BR, 1, 1)):
        blit(out, wid, ox2 + qx * 64, oy + 128 + G + qy * 64, sets['eye_lens'][idx], 4)
    write_png(SHEET, wid, hei, out)
    return SHEET


def blit_rect(out, wid, ox, oy, img, w, h, scale):
    for y in range(h * scale):
        for x in range(w * scale):
            c = img[(y // scale) * w + x // scale]
            if c[3]:
                out[(oy + y) * wid + ox + x] = c


if __name__ == '__main__':
    main()
