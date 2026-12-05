# SPDX-License-Identifier: MIT
"""Interstice Fluxbrain F8a: the hull shell as one mesh per size (28, 36, 48), generated from the concept's own voxel shape.

    python mods/interstice/tools/fluxbrain/shell_mesh.py             # writes hull_<n>.bin/.json and the atlas
    python mods/interstice/tools/fluxbrain/shell_mesh.py --preview   # also writes docs/consults/interstice-fluxbrain-shots/f8a_shell_<n>_vs_concept.png

Plain `python` (not `-I`): needs numpy. A dev tool: its output is committed, it does not run in the build. Plan:
docs/design/interstice-fluxbrain-one-model-plan.md; USER decisions.md:881-887.

What it does
  1. F7b's block hull (hull_structures.build) gives the cells. The SHELL is every cell whose block is grey_matter,
     grey_matter_stained, taint_pustule or eye_lens and that has one of the six neighbours in the OUTSIDE air (air reached from
     the grid's edge through non-cell cells; the hall, the sacs and the shaft behind the deck are not outside).
  2. brain_hull.build(k=2) is sampled on the same grid (half-block voxels, the concept's resolution). Each block = 2x2x2
     sub-voxels. A sub-voxel belongs to the block that contains it; only those of shell blocks are kept.
     ALIGNMENT (PROVISIONAL(z-grid), lane call): brain_hull's own k=2 z axis is `arange(-17k, 17k+1)/k`, voxel centres on
     multiples of 0.5, so a sub-voxel straddles two blocks (the k=1 block hull centres its z voxels on integers). Here the z
     axis is shifted by a quarter block, `(arange(-nz*k-1, nz*k+1)+0.5)/k`, so sub-voxel centres sit at block centre +-0.25 on
     all three axes, exactly 2 per block per axis. Effect: the longitudinal fissure (|z| < 0.3 block) is one block wide, as in
     the block hull, where the concept's k=2 had it half a block wide. Nothing else of brain_hull is changed (swapped in
     source text at run time, like hull_structures.hull_module; the file is not edited).
  3. Faces: a face of a kept sub-voxel is emitted when the neighbour sub-voxel is in outside air, or in a shell block and
     empty. Not against white matter, deck, organs, hall air, or another solid shell sub-voxel. Coplanar faces of the same
     owner block are greedily merged (so a quad is at most one block face).
  4. Skin: grey_matter and grey_matter_stained take the block's CTM `repeat` variant (the 4x4 set, tiles 0-15 of
     optifine/ctm/fluxbrain/<name>/) chosen from the block's position in the structure; eye_lens its tile; taint_pustule its
     top tile (PROVISIONAL(pustule-look): the pustule's new look is open). A half-block face takes the matching quarter of the
     block's tile, so a block's four sub-faces show the tile whole. NOT baked: the stained_edge overlay fringe (needs a
     per-face neighbour test, left for F8b/F8c if wanted) and the animated glow.
     PROVISIONAL(skin-phase): the variant is chosen from structure-relative block coordinates; in game OptiFine's repeat uses
     world coordinates, so the 4x4 phase will differ by the structure's placement.

FILE FORMAT hull_<n>.bin (little endian), version 1
  header (44 bytes)
    char[4] "FBSM"; u16 version = 1; u16 size (28 | 36 | 48); u32 ownerCount; u32 quadCount; u8 dimX, dimY, dimZ, 0 (the
    structure's dimensions: fluxbrain_hull_<n>.nbt); f32 minX, minY, minZ, maxX, maxY, maxZ (bounds of the quads, blocks)
  owners, ownerCount x 4 bytes
    u8 x, y, z (block position in the structure; x = bow, y up, z starboard, as the .nbt); u8 flags: bit0 = the block has
    quads (0: a shell block with no solid sub-voxel, e.g. a pustule on the surface: it has nothing in the mesh, F8b leaves
    it as an ordinary block).
  quads, quadCount x 32 bytes
    4 vertices in counter-clockwise order seen from outside: top-left, bottom-left, bottom-right, top-right of the face's tile
    frame; each vertex u8 x, y, z (HALF blocks: divide by 2 for block units, relative to the structure origin, so 1 unit =
    one sub-voxel edge), u16 u, u16 v (atlas pixels x 64: divide by 64, then by the atlas size for 0..1)
    u16 owner (index into the owner list), u8 skin (see shell_atlas.json), u8 normal (0 +X, 1 -X, 2 +Y, 3 -Y, 4 +Z, 5 -Z)
  GPU: 4 vertices x 28 bytes (3 f32 position, 2 f32 uv, 4 bytes colour/normal) per quad, planned by the brief.
The atlas textures/block/fluxbrain/shell_atlas.png is 256 x 48: row 0 the 16 grey_matter variants, row 1 the 16 stained
variants (skin = column, 16 + column), row 2 eye_lens (skin 32) and taint_pustule_top (skin 33); 16 px tiles.
"""
import hashlib
import json
import os
import struct
import sys
import zlib

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import hull_structures as hs  # noqa: E402

ROOT, MODULE, GEN = hs.ROOT, hs.MODULE, hs.GEN
RES = os.path.join(MODULE, "src", "main", "resources", "assets", "interstice")
OUT = os.path.join(RES, "fluxbrain", "shell")
ATLAS = os.path.join(RES, "textures", "block", "fluxbrain", "shell_atlas.png")
CTM = os.path.join(RES, "optifine", "ctm", "fluxbrain")
HULL_TEX = os.path.join(RES, "textures", "block", "fluxbrain", "hull")
SHOTS = os.path.join(ROOT, "docs", "consults", "interstice-fluxbrain-shots")
sys.path.insert(0, os.path.join(ROOT, "tools", "art-style"))
from pngio import read_png  # noqa: E402

SHELL_BLOCKS = ("grey_matter", "grey_matter_stained", "taint_pustule", "eye_lens")
SIZES = hs.SIZES
K = 2
# PROVISIONAL(pustule-look): the pustule's new look is open; its current top tile skins every face of a pustule block.
PUSTULE_TILE = "taint_pustule_top"
SKIN_LENS, SKIN_PUSTULE = 32, 33
ATLAS_W, ATLAS_H = 256, 48
UV_SCALE = 64
VERSION = 1

# normal index -> ((u axis, sign), (v axis, sign)) of the face's tile frame seen from outside (v down)
NORMALS = [(0, +1), (0, -1), (1, +1), (1, -1), (2, +1), (2, -1)]
FRAME = {0: ((2, -1), (1, -1)), 1: ((2, +1), (1, -1)), 2: ((0, +1), (2, +1)), 3: ((0, +1), (2, -1)),
         4: ((0, +1), (1, -1)), 5: ((0, -1), (1, -1))}


# ------------------------------------------------------------------ the k = 2 voxels, aligned to the block grid

def hull_module_k2(size, aligned=True):
    """brain_hull.py run with LENGTH = size, the extents of hull_structures.hull_module, and (aligned) the z axis shifted a
    quarter block so that two sub-voxels sit in each block on every axis. aligned=False is brain_hull's own k = 2 grid."""
    path = os.path.join(GEN, "brain_hull.py")
    src = open(path, encoding="utf-8").read()
    f = size / hs.BASE
    import math
    nx, ny0, ny1, nz = (math.ceil(20 * f) + 2, math.ceil(19 * f) + 2, math.ceil(14 * f) + 2, math.ceil(17 * f) + 2)
    swaps = [("LENGTH = 36 ", "LENGTH = %d " % size),
             ("np.arange(-20 * k, 20 * k)", "np.arange(-%d * k, %d * k)" % (nx, nx)),
             ("np.arange(-19 * k, 14 * k)", "np.arange(-%d * k, %d * k)" % (ny0, ny1)),
             ("np.arange(-17 * k, 17 * k + 1)", ("(np.arange(-%d * k - 1, %d * k + 1) + 0.5)" % (nz, nz)) if aligned
              else "np.arange(-%d * k, %d * k + 1)" % (nz, nz))]
    import types
    if hs.WALL_BLOCKS.get(size) is not None:                      # F8a3: the same one-block wall as hull_structures.hull_module
        swaps.append(("WALL = 2 ", "WALL = %d " % hs.WALL_BLOCKS[size]))
    for a, b in swaps:
        if src.count(a) != 1:
            raise SystemExit("brain_hull.py changed: %r found %d times" % (a, src.count(a)))
        src = src.replace(a, b)
    mod = types.ModuleType("brain_hull_k2_%d_%s" % (size, aligned))
    mod.__file__ = path
    exec(compile(src, path, "exec"), mod.__dict__)
    return mod


def up(a):
    """a block-grid array -> the sub-voxel grid (each cell 2x2x2)."""
    return np.repeat(np.repeat(np.repeat(a, K, axis=0), K, axis=1), K, axis=2)


def shift(a, axis, d, fill):
    """b[i] = a[i + d] along `axis`, `fill` outside."""
    b = np.full(a.shape, fill, a.dtype)
    n = a.shape[axis]
    src = [slice(None)] * 3
    dst = [slice(None)] * 3
    if d > 0:
        src[axis], dst[axis] = slice(d, n), slice(0, n - d)
    else:
        src[axis], dst[axis] = slice(0, n + d), slice(-d, n)
    b[tuple(dst)] = a[tuple(src)]
    return b


def grow6(m):
    g = m.copy()
    for ax in range(3):
        g |= shift(m, ax, 1, False) | shift(m, ax, -1, False)
    return g


def state_name(state):
    return state.split("[")[0][len(hs.NS):]


# ------------------------------------------------------------------ one size

def compute(size, aligned=True):
    """-> dict with the block hull, the shell, the kept sub-voxels and the face quads (nothing written)."""
    gr, cells, notes = hs.build(size)
    shape = gr.shape
    names = np.full(shape, "", dtype=object)
    occ = np.zeros(shape, bool)
    for c, state in cells.items():
        if not gr.inside(c):
            raise SystemExit("a cell outside the grid: %s" % (c,))
        occ[c] = True
        names[c] = state_name(state)
    # outside air: flood from the grid's edge through non-cell cells
    pad = np.pad(~occ, 1, constant_values=True)
    outside = np.zeros(pad.shape, bool)
    outside[0] = outside[-1] = outside[:, 0] = outside[:, -1] = outside[:, :, 0] = outside[:, :, -1] = True
    outside &= pad
    while True:
        nxt = grow6(outside) & pad
        if (nxt == outside).all():
            break
        outside = nxt
    outside = outside[1:-1, 1:-1, 1:-1]
    is_shell_type = np.isin(names.astype(str), SHELL_BLOCKS) & occ
    shell = is_shell_type & grow6(outside)
    lo = [min(c[a] for c in cells) for a in range(3)]
    hi = [max(c[a] for c in cells) for a in range(3)]
    dims = [hi[a] - lo[a] + 1 for a in range(3)]

    g2 = hull_module_k2(size, aligned).build(k=K)
    solid2 = g2["solid"]
    if solid2.shape != tuple(2 * s for s in shape):
        raise SystemExit("k=2 grid %s is not twice the block grid %s" % (solid2.shape, shape))
    shell_up = up(shell)
    kept = solid2 & shell_up
    out_up = up(outside)
    # what the shell lacks: shell blocks with no solid sub-voxel, and solid sub-voxels that show to the outside but are not
    # in a shell block (the block hull is coarser than the concept there)
    per_block = kept.reshape(shape[0], K, shape[1], K, shape[2], K).sum(axis=(1, 3, 5))
    empty_shell = shell & (per_block == 0)
    dropped = solid2 & ~shell_up
    dropped_exposed = dropped & (grow6(out_up & ~solid2))
    # faces: neighbour in outside air, or in a shell block and empty
    vis = out_up | (shell_up & ~solid2)
    vis_pad = np.pad(vis, 1, constant_values=True)
    faces = {}
    for n, (ax, d) in enumerate(NORMALS):
        sl = [slice(1, -1)] * 3
        sl[ax] = slice(1 + d, vis_pad.shape[ax] - 1 + d)
        faces[n] = kept & vis_pad[tuple(sl)]
    # greedy quads per owner block
    owners = sorted(tuple(int(v) for v in c) for c in np.argwhere(shell))
    owner_ix = {c: i for i, c in enumerate(owners)}
    quads = []                                   # dicts: owner, skin, normal, verts [(x2, y2, z2, u, v)] (x,y,z half-blocks)
    atlas_rects = atlas_layout()
    has_quads = set()
    for n, (ax, d) in enumerate(NORMALS):
        (au, su), (av, sv) = FRAME[n]
        idx = np.argwhere(faces[n])
        groups = {}
        for s in idx:
            s = tuple(int(v) for v in s)
            b = (s[0] // K, s[1] // K, s[2] // K)
            loc = (s[0] % K, s[1] % K, s[2] % K)
            tu = loc[au] if su > 0 else K - 1 - loc[au]
            tv = loc[av] if sv > 0 else K - 1 - loc[av]
            groups.setdefault((b, loc[ax]), set()).add((tu, tv))
        for (b, layer), cellset in sorted(groups.items()):
            skin = skin_of(names[b], b, lo, n)
            for (tu0, tu1, tv0, tv1) in greedy(cellset):
                verts = []
                for (cu, cv) in ((0, 0), (0, 1), (1, 1), (1, 0)):
                    fu = tu1 if cu else tu0
                    fv = tv1 if cv else tv0
                    pos = [0, 0, 0]
                    pos[ax] = layer + (1 if d > 0 else 0)
                    pos[au] = fu if su > 0 else K - fu
                    pos[av] = fv if sv > 0 else K - fv
                    p = [K * (b[a] - lo[a]) + pos[a] for a in range(3)]
                    rx, ry = atlas_rects[skin]
                    verts.append((p[0], p[1], p[2], (rx * 16 + fu * 8) , (ry * 16 + fv * 8)))
                quads.append({"owner": owner_ix[b], "skin": skin, "normal": n, "verts": verts, "block": b})
                has_quads.add(b)
    return {"size": size, "gr": gr, "cells": cells, "names": names, "occ": occ, "outside": outside, "shell": shell, "lo": lo,
            "dims": dims, "solid2": solid2, "kept": kept, "dropped_exposed": dropped_exposed, "empty_shell": empty_shell,
            "dropped": dropped, "faces": faces, "owners": owners, "quads": quads, "has_quads": has_quads, "g2": g2}


def greedy(cellset):
    """Rectangles (tu0, tu1, tv0, tv1) covering a set of (tu, tv) cells of the K x K frame."""
    free = set(cellset)
    out = []
    for tv in range(K):
        for tu in range(K):
            if (tu, tv) not in free:
                continue
            w = 1
            while tu + w < K and (tu + w, tv) in free:
                w += 1
            h = 1
            while tv + h < K and all((tu + i, tv + h) in free for i in range(w)):
                h += 1
            for j in range(h):
                for i in range(w):
                    free.discard((tu + i, tv + j))
            out.append((tu, tu + w, tv, tv + h))
    return out


def skin_of(name, b, lo, n):
    """Atlas skin index of a block face: CTM repeat variant by structure position (see the header)."""
    if name == "eye_lens":
        return SKIN_LENS
    if name == "taint_pustule":
        return SKIN_PUSTULE
    p = [b[a] - lo[a] for a in range(3)]
    if n in (2, 3):
        col, row = p[0] % 4, p[2] % 4
    elif n in (0, 1):
        col, row = p[2] % 4, (-p[1]) % 4
    else:
        col, row = p[0] % 4, (-p[1]) % 4
    var = row * 4 + col
    return var if name == "grey_matter" else 16 + var


def atlas_layout():
    """skin -> (tile column, tile row) in 16 px tiles."""
    r = {}
    for v in range(16):
        r[v] = (v, 0)
        r[16 + v] = (v, 1)
    r[SKIN_LENS] = (0, 2)
    r[SKIN_PUSTULE] = (1, 2)
    return r


# ------------------------------------------------------------------ output

def png_bytes(rgba):
    rgba = np.ascontiguousarray(rgba, np.uint8)
    h, w = rgba.shape[:2]

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    raw = b"".join(b"\x00" + rgba[y].tobytes() for y in range(h))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def tile(path):
    w, h, px = read_png(open(path, "rb").read())
    if (w, h) != (16, 16):
        raise SystemExit("%s is %dx%d, not 16x16" % (path, w, h))
    return np.array(px, np.uint8).reshape(16, 16, 4)


def build_atlas():
    img = np.zeros((ATLAS_H, ATLAS_W, 4), np.uint8)
    rects = {}
    for v in range(16):
        for row, name in ((0, "grey_matter"), (1, "grey_matter_stained")):
            img[row * 16:row * 16 + 16, v * 16:v * 16 + 16] = tile(os.path.join(CTM, name, "%d.png" % v))
            rects["%d" % (row * 16 + v)] = {"name": "%s repeat %d" % (name, v), "x": v * 16, "y": row * 16, "w": 16, "h": 16}
    img[32:48, 0:16] = tile(os.path.join(HULL_TEX, "eye_lens.png"))
    img[32:48, 16:32] = tile(os.path.join(HULL_TEX, PUSTULE_TILE + ".png"))
    rects["32"] = {"name": "eye_lens", "x": 0, "y": 32, "w": 16, "h": 16}
    rects["33"] = {"name": PUSTULE_TILE + " (PROVISIONAL(pustule-look))", "x": 16, "y": 32, "w": 16, "h": 16}
    return img, rects


def mean_colours(img):
    out = {}
    for s, (cx, cy) in atlas_layout().items():
        t = img[cy * 16:cy * 16 + 16, cx * 16:cx * 16 + 16].astype(float)
        a = t[..., 3:4] / 255.0
        out[s] = (t[..., :3] * a).sum(axis=(0, 1)) / max(a.sum(), 1e-6)
    return out


def encode(res):
    quads, owners = res["quads"], res["owners"]
    size, dims = res["size"], res["dims"]
    allv = np.array([[v[0], v[1], v[2]] for q in quads for v in q["verts"]], float) / 2.0
    bmin, bmax = allv.min(axis=0), allv.max(axis=0)
    head = (b"FBSM" + struct.pack("<HHII", VERSION, size, len(owners), len(quads)) + bytes([dims[0], dims[1], dims[2], 0])
            + struct.pack("<6f", *bmin, *bmax))
    lo = res["lo"]
    body = bytearray()
    for (i, j, k) in owners:
        body += bytes([i - lo[0], j - lo[1], k - lo[2], 1 if (i, j, k) in res["has_quads"] else 0])
    for q in quads:
        for (x, y, z, u, v) in q["verts"]:
            body += struct.pack("<BBBHH", x, y, z, int(u * UV_SCALE), int(v * UV_SCALE))
        body += struct.pack("<HBB", q["owner"], q["skin"], q["normal"])
    return bytes(head) + bytes(body), bmin, bmax


def summary(res, data, bmin, bmax):
    shell, kept = res["shell"], res["kept"]
    nk = int(kept.sum())
    nde = int(res["dropped_exposed"].sum())
    nes = int(res["empty_shell"].sum())
    nq = len(res["quads"])
    s = {"size": res["size"], "shell_blocks": int(shell.sum()), "shell_blocks_without_solid_subvoxel": nes,
         "shell_blocks_without_solid_subvoxel_pct": round(100.0 * nes / max(1, int(shell.sum())), 2),
         "subvoxels_kept": nk, "solid_subvoxels_outside_shell_blocks": int(res["dropped"].sum()),
         "dropped_but_exposed_to_outside_air": nde, "dropped_exposed_pct_of_kept": round(100.0 * nde / max(1, nk), 2),
         "quads": nq, "bytes": len(data), "bytes_per_quad": 32, "gpu_bytes_at_28_per_vertex": nq * 4 * 28,
         "sha1": hashlib.sha1(data).hexdigest(), "dimensions": res["dims"],
         "bounds_blocks": {"min": [float(v) for v in bmin], "max": [float(v) for v in bmax]},
         "format": "FBSM v%d, see shell_mesh.py header" % VERSION}
    # F8b: the heart's block position in the template (structure coordinates, as the owners) and its FACING, and the number
    # of blocks of the six hull ids (the form check compares exactly those)
    lo = res["lo"]
    hearts = [(c, st) for c, st in res["cells"].items() if state_name(st) == "crimson_heart"]
    if len(hearts) != 1:
        raise SystemExit("expected one crimson_heart in the template, found %d" % len(hearts))
    hc, hst = hearts[0]
    facing = hst.split("facing=")[1].split("]")[0].split(",")[0]
    s["heart"] = {"pos": [hc[a] - lo[a] for a in range(3)], "facing": facing}
    hull_ids = ("grey_matter", "grey_matter_stained", "white_matter", "deck_plate", "eye_lens", "taint_pustule")
    s["hull_blocks"] = sum(1 for st in res["cells"].values() if state_name(st) in hull_ids)
    return s


def main():
    os.makedirs(OUT, exist_ok=True)
    atlas, rects = build_atlas()
    os.makedirs(os.path.dirname(ATLAS), exist_ok=True)
    with open(ATLAS, "wb") as fh:
        fh.write(png_bytes(atlas))
    with open(os.path.splitext(ATLAS)[0] + ".json", "w", encoding="utf-8") as fh:
        json.dump({"size": [ATLAS_W, ATLAS_H], "uv_scale": UV_SCALE, "tiles": rects}, fh, indent=1)
        fh.write("\n")
    preview = "--preview" in sys.argv
    for size in SIZES:
        res = compute(size)
        data, bmin, bmax = encode(res)
        with open(os.path.join(OUT, "hull_%d.bin" % size), "wb") as fh:
            fh.write(data)
        s = summary(res, data, bmin, bmax)
        with open(os.path.join(OUT, "hull_%d.json" % size), "w", encoding="utf-8") as fh:
            json.dump(s, fh, indent=1)
            fh.write("\n")
        print("size %d: shell blocks %d (no solid sub-voxel %d), sub-voxels kept %d, dropped exposed %d (%.2f%%), quads %d, "
              "bytes %d, GPU %d" % (size, s["shell_blocks"], s["shell_blocks_without_solid_subvoxel"], s["subvoxels_kept"],
                                    s["dropped_but_exposed_to_outside_air"], s["dropped_exposed_pct_of_kept"], s["quads"],
                                    s["bytes"], s["gpu_bytes_at_28_per_vertex"]))
        if preview:
            import shell_preview
            shell_preview.render_pair(res, atlas, os.path.join(SHOTS, "f8a_shell_%d_vs_concept.png" % size))


if __name__ == "__main__":
    main()
