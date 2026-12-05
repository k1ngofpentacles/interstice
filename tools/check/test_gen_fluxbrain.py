# SPDX-License-Identifier: MIT
"""Checks for the Fluxbrain F1a shape data. Run from the module root after gen_fluxbrain.py:
    python -I tools/check/test_gen_fluxbrain.py
"""
import json
import os
import unittest

MODULE = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
ASSETS = os.path.join(MODULE, "src", "main", "resources", "assets", "interstice")
SHAPES = os.path.join(ASSETS, "fluxbrain", "shapes")
TEX = os.path.join(ASSETS, "textures", "block", "fluxbrain")
IDS = ["crimson_heart", "flux_gland", "fin", "eye_ring", "gut_vat", "conduits", "pilot_seat", "quickflesh", "paste_pot",
       "bladder_membrane"]
POSES = {"crimson_heart": {"rest", "beat"}, "flux_gland": {"idle", "puff"},
         "fin": {"moored", "cruising", "turn_out", "turn_in", "hanging", "stump"},
         "eye_ring": {"open", "tired", "starving", "crash", "shut"}, "gut_vat": {"empty", "full"},
         "conduits": {"rooted", "withered"}}


def load(oid):
    with open(os.path.join(SHAPES, oid + ".json"), encoding="utf-8") as f:
        return json.load(f)


def boxes(shape, pose):
    return [b for p in shape["poses"][pose]["parts"] for b in p["boxes"]]


def part(shape, pose, name):
    return next(p for p in shape["poses"][pose]["parts"] if p["name"] == name)


class FluxbrainShapes(unittest.TestCase):
    def test_every_shape_parses_with_poses_and_limits(self):
        with open(os.path.join(TEX, "palette.json"), encoding="utf-8") as f:
            pal = json.load(f)
        for oid in IDS:
            s = load(oid)
            self.assertEqual(len(s["bounds"]), 6, oid)
            self.assertEqual(len(s["origin"]), 3, oid)
            self.assertTrue(POSES.get(oid, {"default"}) <= set(s["poses"]), oid)
            for pose in s["poses"]:
                bs = boxes(s, pose)
                self.assertTrue(0 < len(bs) <= 160, "%s/%s: %d boxes" % (oid, pose, len(bs)))
                for b in bs:
                    self.assertIn("%s:%d" % (b["material"], b["tone"]), pal["cells"], oid)
                    for k in range(3):
                        self.assertGreater(b["to"][k], b["from"][k], oid)
                    if not any(p["rotation"] != [0, 0, 0] and b in p["boxes"] for p in s["poses"][pose]["parts"]):
                        for k in range(3):   # unturned boxes lie inside the bounds (turned ones are bounded by the generator)
                            self.assertGreaterEqual(b["from"][k], s["bounds"][k], oid)
                            self.assertLessEqual(b["to"][k], s["bounds"][k + 3], oid)

    def test_palette_cells_inside_the_atlas(self):
        with open(os.path.join(TEX, "palette.json"), encoding="utf-8") as f:
            pal = json.load(f)
        w, h = pal["size"]
        for key, c in pal["cells"].items():
            self.assertLessEqual(c["u"] + pal["cell"], w, key)
            self.assertLessEqual(c["v"] + pal["cell"], h, key)
        self.assertTrue(os.path.getsize(os.path.join(TEX, "palette.png")) > 100)

    def test_judge1_sac_vein_is_not_a_centred_cross(self):
        s = load("crimson_heart")
        veins = [b for b in boxes(s, "rest") if b["material"] == "taint" and b["tone"] == 3
                 and abs(b["to"][2] - b["from"][2] - 0.03) < 1e-6 and abs(b["to"][0] - b["from"][0] - 0.035) < 1e-6
                 and b["from"][1] < 1.2]
        self.assertGreaterEqual(len(veins), 4)
        xs = [(b["from"][0] + b["to"][0]) / 2 for b in veins]
        self.assertTrue(min(xs) < max(xs))
        # the left arm is longer than the right: not mirror-symmetric about the stem
        stem = min(veins, key=lambda b: b["from"][1])
        sx = (stem["from"][0] + stem["to"][0]) / 2
        left = sum(b["to"][1] - b["from"][1] for b in veins if (b["from"][0] + b["to"][0]) / 2 < sx - 0.01)
        right = sum(b["to"][1] - b["from"][1] for b in veins if (b["from"][0] + b["to"][0]) / 2 > sx + 0.01)
        self.assertGreater(left, right + 0.05)

    def test_judge2_gland_spout_steps_are_not_even(self):
        s = load("flux_gland")
        steps = sorted([b for b in boxes(s, "idle") if b["material"] == "bone" and 0.9 < b["from"][1] < 1.2
                        and b["to"][0] - b["from"][0] > 0.1], key=lambda b: b["from"][1])
        centres = [(b["from"][0] + b["to"][0]) / 2 for b in steps]
        self.assertGreater(len(centres), 1)
        self.assertGreater(max(centres) - min(centres), 0.04)      # one step leans off the stack

    def test_judge3_lids_follow_folds_not_a_clean_disc(self):
        s = load("eye_ring")
        pane = part(s, "starving", "pane")
        lid = [b for b in pane["boxes"] if b["material"] == "flesh" and b["tone"] == 1]
        self.assertGreater(len(lid), 3)
        widths = {round(b["to"][0] - b["from"][0], 3) for b in lid}
        self.assertGreater(len(widths), 3)
        folds = [b for b in pane["boxes"] if b["material"] == "flesh" and b["tone"] in (2, 4)]
        self.assertGreater(len(folds), 3)
        # the lid strips run past the open pane's circle (the clean disc is gone)
        open_pane = part(s, "open", "pane")
        open_w = max(b["to"][0] - b["from"][0] for b in open_pane["boxes"])
        self.assertGreater(max(b["to"][0] - b["from"][0] for b in lid), open_w * 0.5)
        self.assertGreater(max(max(b["to"][0] for b in lid), 0), 0)

    def test_judge4_apron_has_a_gap_down_to_the_soil(self):
        s = load("gut_vat")
        apron = part(s, "full", "apron")
        strips = [b for b in apron["boxes"] if b["material"] == "flesh"]
        reaching = sorted((b["from"][0] + b["to"][0]) / 2 for b in strips if b["from"][1] <= 0.06)
        top_only = [b for b in strips if b["from"][1] > 0.3]
        self.assertGreaterEqual(len(reaching), 3)
        self.assertGreaterEqual(len(top_only), 1)                  # the gap strip keeps only its upper edge
        gaps = [b - a for a, b in zip(reaching, reaching[1:])]
        self.assertTrue(any(g > 0.4 for g in gaps))


class BandTests(unittest.TestCase):
    def test_bands_file(self):
        path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "main", "resources", "data",
                            "interstice", "fluxbrain", "bands.json")
        with open(path, encoding="utf-8") as f:
            bands = json.load(f)
        self.assertEqual([b["id"] for b in bands],
                         ["fed", "hungry", "starving", "bleeding", "cold", "surge", "crash", "tired", "overfed"])
        self.assertEqual({b["id"] for b in bands if b["far"]}, {"starving", "bleeding", "surge", "crash", "cold"})
        for b in bands:
            self.assertLessEqual(sum(b["lids"].values()), 0.333 + 1e-9)


class LidLayerTests(unittest.TestCase):
    """F5: the eye ring's lid layers. Pane height 2.4 (radius 1.2); a lid covers k/24 of it."""

    def skin(self, pose):
        return [b for b in boxes(load("eye_ring"), pose) if b["material"] == "flesh" and b["tone"] == 1]

    def test_every_layer_exists_within_the_box_limit(self):
        s = load("eye_ring")
        names = ["lid_top_%d" % k for k in range(1, 13)] + ["lid_bottom_%d" % k for k in range(1, 13)] \
            + ["lid_shut", "pane_grey"] + ["pin_%d" % k for k in range(1, 9)]
        for n in names:
            self.assertIn(n, s["poses"], n)
            self.assertTrue(0 < len(boxes(s, n)) <= 160, n)
        self.assertEqual(len(boxes(s, "open")), 53)   # the lid-free base is unchanged

    def test_eighth_layer_covers_a_third_of_the_pane(self):
        # F6: a third of the open aperture (radius 0.6, height 1.2) inside the iris leaves, not of the 2.4 pane
        for side, pose in (("top", "lid_top_8"), ("bottom", "lid_bottom_8")):
            sk = self.skin(pose)
            if side == "top":
                inner = min(b["from"][1] for b in sk)
                covered = 2.6 + 0.6 - inner
            else:
                inner = max(b["to"][1] for b in sk)
                covered = inner - (2.6 - 0.6)
            self.assertLess(abs(covered / 1.2 - 1.0 / 3.0) / (1.0 / 3.0), 0.05, side)
        top = self.skin("lid_top_8")
        self.assertGreater(min(b["from"][1] for b in top), 2.6)          # the top lid stays above the centre
        self.assertLess(max(b["to"][1] for b in self.skin("lid_bottom_8")), 2.6)
        # the skin runs out to the pane's edge behind the leaves
        self.assertGreater(max(b["to"][1] for b in top), 2.6 + 1.19)

    def test_lids_grow_with_k_and_shut_closes_the_pane(self):
        cov = []
        for k in range(1, 13):
            sk = self.skin("lid_top_%d" % k)
            cov.append(max(b["to"][1] for b in sk) - min(b["from"][1] for b in sk))
        self.assertEqual(cov, sorted(cov))
        sk = self.skin("lid_shut")
        self.assertAlmostEqual(max(b["to"][1] for b in sk) - min(b["from"][1] for b in sk), 2.4, delta=0.02)

    def test_pin_8_leaves_a_hole_about_a_twelfth_of_the_pane_width(self):
        widths = []
        for pose in ("pin_1", "pin_8"):
            bs = boxes(load("eye_ring"), pose)
            lefts = sorted(b["to"][0] for b in bs if b["from"][0] < 1.5 - 0.01)
            rights = sorted(b["from"][0] for b in bs if b["from"][0] > 1.5 - 0.01)
            widths.append(max(r - l for l, r in zip(lefts, rights)) if lefts and rights else 0)
        self.assertGreater(widths[0], widths[1])
        self.assertAlmostEqual(widths[1] / 2.4, 1.0 / 12.0, delta=0.02)

    def test_lid_edge_follows_folds(self):
        widths = {round(b["to"][0] - b["from"][0], 3) for b in self.skin("lid_top_8")}
        self.assertGreater(len(widths), 3)


class TintTests(unittest.TestCase):
    """F6: the tint table and the far-reading effects."""

    def read(self, name):
        with open(os.path.join(ASSETS, "fluxbrain", name), encoding="utf-8") as f:
            return json.load(f)

    def test_every_band_has_a_tint_entry_and_fed_changes_nothing(self):
        t = self.read("band_tints.json")
        with open(os.path.join(MODULE, "src", "main", "resources", "data", "interstice", "fluxbrain", "bands.json"),
                  encoding="utf-8") as f:
            ids = [b["id"] for b in json.load(f)]
        self.assertEqual(sorted(t["bands"]), sorted(ids))
        fed = t["bands"]["fed"]
        self.assertEqual(set(fed) - {"pupil", "sag", "node"}, set())
        self.assertEqual(fed["node"]["t"], 0.0)

    def test_the_sheet_rules_one_colour_one_meaning(self):
        b = self.read("band_tints.json")["bands"]
        self.assertTrue(b["surge"]["vein"].get("lit"))
        self.assertEqual(b["surge"]["node"]["state"], "bright")
        self.assertEqual(b["crash"]["node"]["state"], "flicker")
        self.assertEqual(b["starving"]["node"]["state"], "off")
        self.assertEqual(b["starving"]["sag"], 9.0)
        self.assertEqual(sum(1 for v in b.values() if v["sag"] > 0), 1)
        self.assertEqual((b["surge"]["pupil"], b["crash"]["pupil"]), (1.0, 0.0))
        for bid in ("bleeding", "cold", "overfed"):                 # no blood-red tint: red is only blood
            for g in ("vein", "brain", "lining"):
                if g in b[bid]:
                    r, gr, bl = b[bid][g]["to"]
                    self.assertFalse(r > 150 and gr < 100 and bl < 100, (bid, g))
        for bid, v in b.items():                                     # tints are small moves toward their colour
            for g in ("vein", "brain", "lining"):
                if g in v:
                    self.assertTrue(0.0 < v[g]["t"] <= 1.0, (bid, g))

    def test_groups_cover_organ_materials_without_overlap(self):
        g = self.read("band_tints.json")["groups"]
        seen = set()
        for name, d in g.items():
            for m in d["materials"]:
                for lit in ([False, True] if d["lit"] is None else [d["lit"]]):
                    self.assertNotIn((m, lit), seen, name)
                    seen.add((m, lit))
        self.assertIn(("taint", True), seen)

    def test_palette_has_the_white_cell_and_rgb(self):
        with open(os.path.join(TEX, "palette.json"), encoding="utf-8") as f:
            c = json.load(f)["cells"]
        self.assertEqual(c["tint:white"]["rgb"], [255, 255, 255])
        self.assertTrue(all("rgb" in v for v in c.values()))

    def test_state_fx_covers_the_far_bands_and_not_the_quiet_ones(self):
        fx = self.read("state_fx.json")["bands"]
        self.assertEqual(sorted(fx), ["bleeding", "cold", "crash", "starving", "surge"])
        self.assertTrue(fx["bleeding"]["airborne_only"])
        self.assertEqual(fx["cold"]["every_beats"], 4)
        self.assertEqual(fx["crash"]["skip_every"], 4)
        for v in fx.values():
            self.assertLessEqual(v["scale"], 4.0)                    # vanilla clamps dust scale at 4


class FinTests(unittest.TestCase):
    def test_stump_is_the_bud_only(self):
        s = load("fin")
        self.assertEqual([p["name"] for p in s["poses"]["stump"]["parts"]], ["bud"])
        self.assertGreater(len(s["poses"]["cruising"]["parts"]), 3)

    def test_fins_file(self):
        path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "main", "resources", "data",
                            "interstice", "fluxbrain", "fins.json")
        with open(path, encoding="utf-8") as f:
            t = json.load(f)
        self.assertEqual(t["pairs"], {"28": 1, "36": 2, "48": 3})
        self.assertEqual(t["regrow_ticks"], 600)
        self.assertGreaterEqual(t["turn_floor"], 0.0)
        self.assertLess(t["turn_floor"], 1.0)


class HullBlockTests(unittest.TestCase):
    HULL = ["grey_matter", "grey_matter_stained", "white_matter", "deck_plate", "eye_lens", "taint_pustule"]

    def model(self, bid):
        with open(os.path.join(ASSETS, "models", "block", bid + ".json"), encoding="utf-8") as f:
            return json.load(f)

    def test_every_texture_a_model_names_exists_and_ctm_names_match(self):
        for bid in self.HULL:
            for tex in self.model(bid)["textures"].values():
                self.assertTrue(tex.startswith("interstice:block/fluxbrain/hull/"), tex)
                self.assertTrue(os.path.exists(os.path.join(TEX, "hull", tex.rsplit("/", 1)[1] + ".png")), tex)

    def test_only_the_three_greys_are_tinted_and_the_pustule_glows_without_light_level(self):
        for bid in self.HULL:
            tinted = any("tintindex" in f for e in self.model(bid)["elements"] for f in e["faces"].values())
            self.assertEqual(tinted, bid in ("grey_matter", "grey_matter_stained", "white_matter"), bid)
        glow = self.model("taint_pustule")["elements"][1]
        self.assertEqual(glow["neoforge_data"]["block_light"], 15)
        self.assertFalse(glow["shade"])
        self.assertEqual(self.model("taint_pustule")["render_type"], "minecraft:cutout")

    def test_tint_spec_lists_the_greys(self):
        with open(os.path.join(ASSETS, "fluxbrain", "hull_blocks.json"), encoding="utf-8") as f:
            spec = json.load(f)
        self.assertEqual(set(spec), {"grey_matter", "grey_matter_stained", "white_matter"})
        for v in spec.values():
            self.assertIn(v["group"], ("lining", "vein"))


class HullMassTests(unittest.TestCase):
    """F7e: the mass table of docs/design/interstice-fluxbrain-hull-mass.md section 3 (decisions.md:857), PROVISIONAL(hull-lift)."""
    TABLE = {"grey_matter": 1.03, "grey_matter_stained": 1.03, "white_matter": 1.03, "deck_plate": 1.10,
             "eye_lens": 1.03, "taint_pustule": 1.01, "bladder_membrane": 0.25}

    def test_mass_files_pin_the_table(self):
        folder = os.path.join(MODULE, "src", "main", "resources", "data", "interstice", "physics_block_properties")
        files = sorted(n[:-5] for n in os.listdir(folder))
        self.assertEqual(files, sorted(self.TABLE))
        for bid, mass in self.TABLE.items():
            with open(os.path.join(folder, bid + ".json"), encoding="utf-8") as f:
                d = json.load(f)
            self.assertEqual(d["selector"], "interstice:" + bid)
            self.assertEqual(d["properties"], {"sable:mass": mass})

    def test_flux_gas_is_named(self):
        with open(os.path.join(ASSETS, "lang", "en_us.json"), encoding="utf-8") as f:
            self.assertEqual(json.load(f)["interstice.lifting_gas.flux"], "Flux Gas")


class ThinWall28KeepsOthersTests(unittest.TestCase):
    """F8a3: the 28's one-block wall (decisions.md:926) must leave the 36 and 48 structures and shell meshes byte-identical.
    Pinned sha256 prefixes (16 hex) taken before the change; a deliberate later change to the 36/48 updates them here."""
    PINS = {
        os.path.join("src", "main", "resources", "data", "interstice", "structure", "fluxbrain_hull_36.nbt"): "f21d3c62a08fd4de",
        os.path.join("tools", "fluxbrain", "fluxbrain_hull_36.json"): "874cf91997affa11",
        os.path.join("src", "main", "resources", "assets", "interstice", "fluxbrain", "shell", "hull_36.bin"): "2d529a91835f253a",
        os.path.join("src", "main", "resources", "assets", "interstice", "fluxbrain", "shell", "hull_36.json"): "5bb19811e4e36fba",
        os.path.join("src", "main", "resources", "data", "interstice", "structure", "fluxbrain_hull_48.nbt"): "30efe9a36b56a44b",
        os.path.join("tools", "fluxbrain", "fluxbrain_hull_48.json"): "4c276d9119394a72",
        os.path.join("src", "main", "resources", "assets", "interstice", "fluxbrain", "shell", "hull_48.bin"): "d79de9ff86dacc06",
        os.path.join("src", "main", "resources", "assets", "interstice", "fluxbrain", "shell", "hull_48.json"): "b6d1686d876a736e",
    }

    def test_36_and_48_unchanged(self):
        import hashlib
        for rel, want in self.PINS.items():
            with open(os.path.join(MODULE, rel), "rb") as f:
                self.assertEqual(hashlib.sha256(f.read()).hexdigest()[:16], want, rel)

    def test_28_has_a_one_block_wall(self):
        with open(os.path.join(MODULE, "tools", "fluxbrain", "fluxbrain_hull_28.json"), encoding="utf-8") as f:
            c28 = json.load(f)["counts"]
        with open(os.path.join(MODULE, "tools", "fluxbrain", "fluxbrain_hull_36.json"), encoding="utf-8") as f:
            c36 = json.load(f)["counts"]
        # white matter is the lining behind the cortex: a one-block wall leaves only the hall floor's and folds' share of it
        self.assertLess(c28["white_matter"] / c28["grey_matter"], 0.5 * c36["white_matter"] / c36["grey_matter"])


if __name__ == "__main__":
    unittest.main()
