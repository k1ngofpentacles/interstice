# SPDX-License-Identifier: MIT
"""Tests for Fluxbrain F8a (shell_mesh.py). Plain `python` (numpy):  python mods/interstice/tools/check/test_shell_mesh.py
Reads the committed hull_<n>.bin and recomputes the shell independently of the generator's numpy face pass."""
import os
import struct
import sys
import unittest

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "fluxbrain"))
import shell_mesh as sm  # noqa: E402

CACHE = {}


def res(size):
    if size not in CACHE:
        CACHE[size] = sm.compute(size)
    return CACHE[size]


def parse(size):
    data = open(os.path.join(sm.OUT, "hull_%d.bin" % size), "rb").read()
    assert data[:4] == b"FBSM"
    ver, sz, no, nq = struct.unpack_from("<HHII", data, 4)
    dims = list(data[16:19])
    bounds = struct.unpack_from("<6f", data, 20)
    off = 44
    owners = [tuple(data[off + 4 * i:off + 4 * i + 3]) + (data[off + 4 * i + 3],) for i in range(no)]
    off += 4 * no
    quads = []
    for i in range(nq):
        verts = [struct.unpack_from("<BBBHH", data, off + 7 * v) for v in range(4)]
        owner, skin, normal = struct.unpack_from("<HBB", data, off + 28)
        quads.append((verts, owner, skin, normal))
        off += 32
    assert off == len(data)
    return {"version": ver, "size": sz, "dims": dims, "bounds": bounds, "owners": owners, "quads": quads, "bytes": len(data)}


class ShellMesh(unittest.TestCase):
    def test_alignment(self):
        import math
        for size in sm.SIZES:
            r = res(size)
            gr, g2 = r["gr"], r["g2"]
            X2, Y2, Z2 = g2["X"][:, 0, 0], g2["Y"][0, :, 0], g2["Z"][0, 0, :]
            for axis, c1, c2 in ((0, gr.X, X2), (1, gr.Y, Y2), (2, gr.Z, Z2)):
                self.assertEqual(len(c2), 2 * len(c1))
                for i, c in enumerate(c1):
                    self.assertAlmostEqual(c2[2 * i], c - 0.25, places=9, msg="axis %d block %d" % (axis, i))
                    self.assertAlmostEqual(c2[2 * i + 1], c + 0.25, places=9)
            # the concept's own k = 2 z axis is NOT aligned (documented in the generator): proof the shift is needed
            raw = sm.hull_module_k2(size, aligned=False).build(k=2)["Z"][0, 0, :]
            self.assertNotEqual(len(raw), 2 * len(gr.Z))

    def test_owners_are_shell_blocks_and_quads_stay_inside_them(self):
        for size in sm.SIZES:
            r, m = res(size), parse(size)
            lo = r["lo"]
            self.assertEqual(m["dims"], r["dims"])
            shell = {tuple(c) for c in r["owners"]}
            self.assertEqual(len(m["owners"]), len(shell))
            for (x, y, z, f) in m["owners"]:
                c = (x + lo[0], y + lo[1], z + lo[2])
                self.assertIn(c, shell)
                self.assertIn(r["names"][c], sm.SHELL_BLOCKS)
                self.assertTrue(any(r["outside"][c[0] + d[0], c[1] + d[1], c[2] + d[2]]
                                    for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))
                                    if all(0 <= c[a] + d[a] < r["shell"].shape[a] for a in range(3))))
            for verts, owner, skin, normal in m["quads"]:
                ox, oy, oz, _ = m["owners"][owner]
                for (x, y, z, u, v) in verts:
                    for val, o in ((x, ox), (y, oy), (z, oz)):
                        self.assertTrue(2 * o <= val <= 2 * o + 2)
                self.assertTrue(m["owners"][owner][3] == 1)

    def sub_faces(self, m):
        """Expand every quad into its half-block faces: (sub-voxel cell on the solid side, normal) in structure half units."""
        out = []
        for verts, owner, skin, normal in m["quads"]:
            ax, d = sm.NORMALS[normal]
            p = np.array([[v[0], v[1], v[2]] for v in verts])
            lo, hi = p.min(axis=0), p.max(axis=0)
            self.assertEqual(lo[ax], hi[ax])
            # winding: (v1 - v0) x (v2 - v1) points along the normal
            e1, e2 = (p[1] - p[0]).astype(float), (p[2] - p[1]).astype(float)
            cr = np.cross(e1, e2)
            nv = np.zeros(3)
            nv[ax] = d
            self.assertGreater(cr @ nv, 0)
            others = [a for a in range(3) if a != ax]
            for i in range(lo[others[0]], hi[others[0]]):
                for j in range(lo[others[1]], hi[others[1]]):
                    c = [0, 0, 0]
                    c[ax] = lo[ax] - 1 if d > 0 else lo[ax]
                    c[others[0]], c[others[1]] = i, j
                    out.append((tuple(c), normal, owner))
        return out

    def test_no_internal_faces_and_watertight(self):
        for size in sm.SIZES:
            r, m = res(size), parse(size)
            lo = r["lo"]
            kept, solid2, shell, names, occ, outside = r["kept"], r["solid2"], r["shell"], r["names"], r["occ"], r["outside"]
            sub_lo = [2 * lo[a] for a in range(3)]
            faces = self.sub_faces(m)
            seen = {}
            for (c, normal, owner) in faces:
                s = tuple(c[a] + sub_lo[a] for a in range(3))              # sub-voxel on the solid side
                self.assertTrue(kept[s], "a face on a sub-voxel that is not a solid shell sub-voxel")
                ax, d = sm.NORMALS[normal]
                n = list(s)
                n[ax] += d
                n = tuple(n)
                b = tuple(v // 2 for v in n)
                inside_grid = all(0 <= n[a] < kept.shape[a] for a in range(3))
                if inside_grid:
                    self.assertFalse(kept[n], "a face between two solid shell sub-voxels")
                    if occ[b]:
                        self.assertTrue(shell[b], "a face against a block that is not shell (white matter, deck, organ)")
                        self.assertNotEqual(names[b], "white_matter")
                        self.assertFalse(solid2[n])
                    else:
                        self.assertTrue(outside[b], "a face against hall or sac air")
                self.assertNotIn((s, normal), seen, "a face covered twice")
                seen[(s, normal)] = owner
            # independent expectation, voxel by voxel
            expect = set()
            for s in map(tuple, np.argwhere(kept)):
                for normal, (ax, d) in enumerate(sm.NORMALS):
                    n = list(s)
                    n[ax] += d
                    n = tuple(n)
                    if not all(0 <= n[a] < kept.shape[a] for a in range(3)):
                        expect.add((s, normal))
                        continue
                    b = tuple(v // 2 for v in n)
                    if (not occ[b]) and outside[b]:
                        expect.add((s, normal))
                    elif occ[b] and shell[b] and not solid2[n]:
                        expect.add((s, normal))
            got = {((c[0] + sub_lo[0], c[1] + sub_lo[1], c[2] + sub_lo[2]), nm) for (c, nm, _) in faces}
            self.assertEqual(got, expect)

    def test_block_hull_from_half_block_grid(self):
        """F8a2: the block hull is derived from the same k = 2 voxels the mesh uses: a block is solid iff any of its 8 sub-voxels is."""
        for size in sm.SIZES:
            r = res(size)
            gr, s2 = r["gr"], r["solid2"]
            sh = gr.solid.shape
            any8 = s2.reshape(sh[0], 2, sh[1], 2, sh[2], 2).any(axis=(1, 3, 5))
            self.assertTrue((any8 == gr.solid).all(), "block solidity is not 'any sub-voxel solid'")
            # a hall block has no solid sub-voxel
            self.assertFalse((gr.hollow & gr.solid).any())
            self.assertTrue((gr.key[gr.solid] >= 0).all())
            self.assertTrue((gr.key[~gr.solid] < 0).all())

    def test_dropped_exposed_under_three_percent(self):
        for size in sm.SIZES:
            r = res(size)
            kept = int(r["kept"].sum())
            dropped = int(r["dropped_exposed"].sum())
            self.assertLess(100.0 * dropped / kept, 3.0, "size %d: %d of %d" % (size, dropped, kept))
            # every shell block with no solid sub-voxel is flagged so in the .bin (it has no quads)
            self.assertEqual(sum(1 for o in parse(size)["owners"] if o[3] == 0), int(r["empty_shell"].sum()))

    def test_counts_stable(self):
        import json
        for size in sm.SIZES:
            r = res(size)
            data, bmin, bmax = sm.encode(r)
            on_disk = open(os.path.join(sm.OUT, "hull_%d.bin" % size), "rb").read()
            self.assertEqual(data, on_disk, "hull_%d.bin differs from a fresh run: rerun shell_mesh.py" % size)
            s = json.load(open(os.path.join(sm.OUT, "hull_%d.json" % size)))
            self.assertEqual(s["quads"], len(r["quads"]))
            self.assertEqual(s["bytes"], len(data))
            self.assertEqual(s["shell_blocks"], int(r["shell"].sum()))
            self.assertGreater(len(r["quads"]), 1000)

    # ---- F8b: what ShellMesh.java reads (header, counts, owner flags, the heart offset), read here the way the Java does ----

    def test_shell_mesh_java_reader_view(self):
        import json
        for size in sm.SIZES:
            data = open(os.path.join(sm.OUT, "hull_%d.bin" % size), "rb").read()
            # ShellMesh.java: the little-endian int at 0 is 0x4D534246 ("FBSM"), version u16 at 4, size u16 at 6, counts at 8 and 12
            self.assertEqual(struct.unpack_from("<I", data, 0)[0], 0x4D534246)
            self.assertEqual(struct.unpack_from("<H", data, 4)[0], 1)
            self.assertEqual(struct.unpack_from("<H", data, 6)[0], size)
            n_owner, n_quad = struct.unpack_from("<II", data, 8)
            self.assertEqual(len(data), 44 + 4 * n_owner + 32 * n_quad)        # the length check the constructor makes
            p = parse(size)
            self.assertEqual((n_owner, n_quad), (len(p["owners"]), len(p["quads"])))
            # drawn flag (bit0) on exactly the owners that have quads; drawnOwners() of the Java equals this
            has = {q[1] for q in p["quads"]}
            for i, o in enumerate(p["owners"]):
                self.assertEqual(o[3] & 1, 1 if i in has else 0, "owner %d" % i)
            # the offsets the accessors use: quad q at 44 + 4 * owners + 32 * q, vertex v at +7 * v, owner/skin/normal at +28/+30/+31
            base = 44 + 4 * n_owner
            verts, owner, skin, normal = p["quads"][n_quad // 2]
            off = base + 32 * (n_quad // 2)
            self.assertEqual(struct.unpack_from("<H", data, off + 28)[0], owner)
            self.assertEqual((data[off + 30], data[off + 31]), (skin, normal))
            self.assertEqual((data[off + 7 * 2], data[off + 7 * 2 + 1], data[off + 7 * 2 + 2]), tuple(verts[2][:3]))
            self.assertEqual(struct.unpack_from("<HH", data, off + 7 * 2 + 3), tuple(verts[2][3:]))
            # the heart: the template position and facing in the json are the crimson_heart cell of the template
            s = json.load(open(os.path.join(sm.OUT, "hull_%d.json" % size)))
            r = res(size)
            hearts = [(c, st) for c, st in r["cells"].items() if sm.state_name(st) == "crimson_heart"]
            self.assertEqual(len(hearts), 1)
            hc = hearts[0][0]
            self.assertEqual(s["heart"]["pos"], [hc[a] - r["lo"][a] for a in range(3)])
            self.assertEqual(s["heart"]["facing"], "east")
            org = json.load(open(os.path.join(sm.MODULE, "tools", "fluxbrain", "fluxbrain_hull_%d.json" % size)))
            self.assertEqual(s["heart"]["pos"], org["organs"]["crimson_heart"][0]["structure"])
            six = ("grey_matter", "grey_matter_stained", "white_matter", "deck_plate", "eye_lens", "taint_pustule")
            self.assertEqual(s["hull_blocks"], sum(org["counts"][k] for k in six))

    def test_rotation_rule_of_the_form_check(self):
        # ShellMesh.rotX / rotZ: r clockwise quarter turns, (x, z) -> (-z, x) once; east (1, 0) goes to south (0, 1)
        def rot(x, z, r):
            for _ in range(r & 3):
                x, z = -z, x
            return x, z
        self.assertEqual(rot(1, 0, 1), (0, 1))
        self.assertEqual(rot(1, 0, 2), (-1, 0))
        self.assertEqual(rot(1, 0, 3), (0, -1))
        # the Java switch tables, written out
        java = {0: lambda x, z: (x, z), 1: lambda x, z: (-z, x), 2: lambda x, z: (-x, -z), 3: lambda x, z: (z, -x)}
        for r in range(4):
            for x, z in ((3, 5), (-2, 7), (0, 0)):
                self.assertEqual(rot(x, z, r), java[r](x, z))

    def test_formed_blockstates_and_empty_model(self):
        import json
        assets = os.path.join(sm.RES)
        empty = json.load(open(os.path.join(assets, "models", "block", "fluxbrain", "formed_empty.json")))
        self.assertNotIn("elements", empty)
        for bid in ("grey_matter", "grey_matter_stained", "eye_lens", "taint_pustule"):
            v = json.load(open(os.path.join(assets, "blockstates", bid + ".json")))["variants"]
            self.assertEqual(set(v), {"formed=false", "formed=true"}, bid)
            self.assertEqual(v["formed=true"]["model"], "interstice:block/fluxbrain/formed_empty")
            self.assertEqual(v["formed=false"]["model"], "interstice:block/" + bid)
        for bid in ("white_matter", "deck_plate"):
            self.assertEqual(set(json.load(open(os.path.join(assets, "blockstates", bid + ".json")))["variants"]), {""})

    def test_cut_filter_keeps_exactly_the_quads_of_uncut_owners(self):
        """F8c: mirrors ShellMesh.quadKept (a quad is kept iff its owner's bit is clear) and prints the buffer sizes."""
        import random
        rng = random.Random(8)
        for size in sm.SIZES:
            m = parse(size)
            drawn = [i for i, o in enumerate(m["owners"]) if o[3] & 1]
            by_owner = {}
            for qi, (_v, owner, _s, _n) in enumerate(m["quads"]):
                by_owner.setdefault(owner, []).append(qi)
            self.assertTrue(set(by_owner) <= set(drawn), "quads belong to drawn owners only")
            for frac in (0.0, 0.1, 1.0):
                cuts = set(rng.sample(drawn, round(frac * len(drawn))))
                kept = [qi for qi, q in enumerate(m["quads"]) if q[1] not in cuts]
                want = [qi for o in sorted(by_owner) if o not in cuts for qi in by_owner[o]]
                self.assertEqual(sorted(kept), sorted(want))
                self.assertEqual(len(kept) + sum(len(by_owner.get(o, ())) for o in cuts), len(m["quads"]))
                if frac == 0.1:
                    print("F8c size %d: %d drawn owners, 10%% cut = %d, kept quads %d of %d, rebuild vertex bytes %d (full %d)" % (
                        size, len(drawn), len(cuts), len(kept), len(m["quads"]), len(kept) * 4 * 24, len(m["quads"]) * 4 * 24))
                if frac == 0.0:
                    self.assertEqual(len(kept), len(m["quads"]))
                if frac == 1.0:
                    self.assertEqual(kept, [])

    def test_owner_lookup_inverts_the_placement_rule(self):
        """F8c: FormedIndex.lookup turns a world offset back by (4 - r) quarter turns; place() then lookup is the identity."""
        def rot_x(x, z, r):
            return (x, -z, -x, z)[r & 3]

        def rot_z(x, z, r):
            return (z, x, -z, -x)[r & 3]
        for r in range(4):
            for x, z in ((0, 0), (3, 5), (-2, 7), (11, -4)):
                wx, wz = rot_x(x, z, r), rot_z(x, z, r)
                self.assertEqual((rot_x(wx, wz, (4 - r) & 3), rot_z(wx, wz, (4 - r) & 3)), (x, z), "r=%d" % r)


if __name__ == "__main__":
    unittest.main(verbosity=2)
