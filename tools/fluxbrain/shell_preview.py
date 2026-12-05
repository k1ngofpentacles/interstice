# SPDX-License-Identifier: MIT
"""F8a preview: the shell mesh of one size beside the approved concept (brain_hull's own k = 2 build) at the same view.
Called by `shell_mesh.py --preview`. The concept kit's Scene draws boxes only, so every quad is a 0.02 block plate on its
plane, flat-coloured with the mean colour of its tile; the right half is brain_hull.scene() on brain_hull's unshifted k = 2
grid (the concept as drawn, whole hull). Left: the mesh. Same camera, same scale (the concept sheet's three-quarter view:
yaw -38, pitch 20)."""
import os
import sys

import numpy as np

import shell_mesh as sm

sys.path.insert(0, os.path.join(sm.ROOT, "docs", "concepts", "fae", "gen"))
from sketch import Scene, render, rot  # noqa: E402

YAW, PITCH = -38.0, 20.0
W, H = 560, 440
SKY = (31, 28, 38)


def on(img, bg):
    a = img[..., 3:4].astype(np.float64) / 255
    out = np.empty(img.shape, np.uint8)
    out[..., :3] = (img[..., :3] * a + np.array(bg) * (1 - a)).round()
    out[..., 3] = 255
    return out


def mesh_scene(res, atlas):
    cols = sm.mean_colours(atlas)
    view = rot(PITCH, 0, 0) @ rot(0, YAW, 0)
    sc = Scene()
    for q in res["quads"]:
        ax, d = sm.NORMALS[q["normal"]]
        nv = np.zeros(3)
        nv[ax] = d
        if (view @ nv)[2] <= 0:
            continue
        v = np.array([[p[0], p[1], p[2]] for p in q["verts"]], float) / 2.0
        lo, hi = v.min(axis=0), v.max(axis=0)
        size = hi - lo
        size[ax] = 0.02
        at = lo.copy()
        at[ax] = lo[ax] - 0.02 if d > 0 else lo[ax]
        sc.box(at, size, cols[q["skin"]], grain=0.04)
    return sc


def render_pair(res, atlas, path):
    size, lo = res["size"], res["lo"]
    gr = res["gr"]
    off = np.array([gr.X[lo[0]] - 0.5, gr.Y[lo[1]] - 0.5, gr.Z[lo[2]] - 0.5])        # structure origin in hull coordinates
    centre_s = np.array(res["dims"], float) / 2.0
    scale = 450.0 / size
    left = render(mesh_scene(res, atlas), W, H, scale, centre_s, yaw=YAW, pitch=PITCH)
    bh = sm.hull_module_k2(size, aligned=False)
    g = bh.build(k=2)
    right = render(bh.scene(g), W, H, scale, centre_s + off, yaw=YAW, pitch=PITCH)
    sheet = np.concatenate([on(left, SKY), np.full((H, 6, 4), 255, np.uint8), on(right, SKY)], axis=1)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as fh:
        fh.write(sm.png_bytes(sheet))
    print("wrote", path)
