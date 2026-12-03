"""Interstice A0b: writes src/main/resources/assets/interstice/rig/moves/step_up.json (the step-up pose keys).

Run from the module root:  python -I tools/gen_step_pose.py

The key tables below are the approved look (user, 2026-12-03, rounds 1 and 2): they were read off
docs/consults/interstice-a0-step-up/gen/sheet.py (build_keys, build_spent) and chain.py (build) and converted to Castle
Lib channels by that sheet's own joint_row rule, with two corrections the sheet's row did not make:
  - hip, knee, ankle: hip flexion = thigh angle (from straight down, + ahead); knee flexion = thigh - shin;
    ankle dorsiflexion = foot - shin (+ = toes up). Same as sheet.joint_row.
  - shoulder flexion = upper-arm angle MINUS the waist lean (the shoulder rides the upper half of the body, which leans);
    elbow flexion = forearm angle minus upper-arm angle; neck flexion = -0.7 * lean (the sheet's default head: it stays
    level while the torso leans, so relative to the torso the neck extends).
Values are in anatomical degrees, clamped to the castlelib joints.json ranges; every clamp is printed.

Frame: 'lead' is the leg that steps up first (and the arm on that side), 'trail' the other. The mod mirrors for a left
lead. Channels, in order: see CHANNELS.
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "src", "main", "resources", "assets", "interstice", "rig", "moves", "step_up.json")

CHANNELS = ["lead_hip", "lead_knee", "lead_ankle", "trail_hip", "trail_knee", "trail_ankle",
            "lead_shoulder", "lead_elbow", "trail_shoulder", "trail_elbow", "waist", "neck"]

# Ranges from mods/castle-lib/src/main/resources/assets/castlelib/rig/joints.json (min, max). Hip max is 130 with the
# knee bent 30 or more, else 100 (rule hip_flexion_knee).
RANGE = {"hip": (-30, 130), "knee": (0, 140), "ankle": (-50, 30), "shoulder": (-45, 180), "elbow": (-5, 145),
         "waist": (-25, 50), "neck": (-75, 60)}


def row(t, lead, trail, arm_lead, arm_trail, lean, neck=None):
    """lead/trail: (hip, knee, ankle) degrees. arm_*: (shoulder relative to the trunk, elbow). neck from the lean unless
    given (a tired step hangs the head forward: a positive neck flexion)."""
    n = round(-0.7 * lean, 1) if neck is None else neck
    return dict(t=t, v=[lead[0], lead[1], lead[2], trail[0], trail[1], trail[2],
                        arm_lead[0], arm_lead[1], arm_trail[0], arm_trail[1], lean, n])


# ---- fresh single step (sheet.py build_keys: 1 Contact .. 6 Settle), lead frame as drawn (right lead)
# A0d scope 2 (user, 2026-12-03, "it should read as climbing, not just instantly magically stepping up", and choppy from a
# distance): the track is 10 ticks (the sheet's times x 1.25), the lift peak is no earlier than tick 2.6 and no channel swings more
# than about 48 degrees a tick (the printed swing report checks it); the mod samples between keys on a Catmull-Rom curve.
# The climb is sold by the lead knee high to the step (hip 112, knee 85-102), a push-off of the trail leg (hip extended to its
# limit and the ankle plantar at the lift keys), the torso leaning in (lean 22 at the reach) and the arms helping (the lead arm
# reaching forward, the trail arm swinging back).
FRESH = [
    row(0.0, (37.7, 53.2, 7.5), (-10.1, 19.1, 7.2), (-18, 10), (18, 18), 4),
    row(2.6, (112, 102, 0), (-30, 32, -28), (-43, 12), (35, 40), 14),
    row(3.3, (113.9, 84.7, -29.3), (-48, 62, -34), (-52, 14), (37, 40), 22),
    row(5.75, (37.5, 104.9, 28.0), (72, 90, 6), (-4, 22), (12, 31), 12),
    row(7.75, (-18.9, 28.4, -0.7), (30.5, 16.6, -9.9), (24, 20), (-20, 24), 6),
    row(10.0, (-10.1, 19.1, 7.2), (15.0, 0.1, -22.9), (19, 18), (-17, 10), 3),
]
# push key times: the pose a following step blends from (it never plays reach and settle in a chain)
FRESH_CAP = 5.75

# ---- spent band (sheet.py build_spent: Plant, Push, Settle on 11 ticks). The sheet's spent panel has no contact or drive
# key: they are the fresh ones stretched by 11/8 (the look worker's text: "slower to start").
# A0d (user, 2026-12-03, "make the tired step more visible"): 13 ticks, a deeper crouch on the plant (knees 138 / 76, was
# 126 / 60), a lower and later lead-leg lift with the toe down (hip 88 at tick 2.2, was 112 at 1.5; ankle -24, was 0),
# waist lean 24-30 through the climb, the head hanging forward (neck +9..+13, was -0.7 x lean), and a settle that
# overshoots upright and catches: waist 14 -> 4 (sway back, tick 11) -> 12 (forward, tick 12) -> 9 (rest, tick 13).
SPENT = [
    row(0.0, FRESH[0]["v"][0:3], FRESH[0]["v"][3:6], FRESH[0]["v"][6:8], FRESH[0]["v"][8:10], 8, 3),
    row(3.0, (88.0, 98.0, -24.0), (-26.0, 34.0, -30.0), (-36, 14), (30, 40), 24, 9),
    row(5.4, (130.0, 138.0, -4.0), (-46.0, 76.0, -12.0), (-64.6, 116.1), (4, 30), 30, 13),
    row(8.4, (2.0, 100.0, 24.0), (20.0, 96.0, 8.0), (-26.3, 0.0), (-10, 28), 28, 13),
    row(11.2, (-5.8, 24.0, 11.9), (13.8, 0.1, -19.8), (3, 18), (-17, 14), 14, 10),
    row(12.2, (-5.8, 30.0, 11.9), (13.8, 0.1, -19.8), (3, 18), (-17, 14), 4, 5),
    row(13.2, (-5.8, 36.0, 11.9), (13.8, 6.0, -19.8), (3, 18), (-17, 14), 12, 10),
    row(14.0, (-5.8, 24.0, 11.9), (13.8, 0.1, -19.8), (3, 18), (-17, 14), 9, 8),
]
SPENT_CAP = 8.4

# A0d: later steps of a tired climb play the fresh chain keys (approved height rule); this offset is added to them (and to a
# worn first step) in the lead frame, scaled by the pose envelope and by the band: spent or crash 1, worn 0.5.
# Channels as CHANNELS: lead hip, knee, ankle; trail hip, knee, ankle; lead shoulder, elbow; trail shoulder, elbow; waist; neck.
TIRED_OVERLAY = [0, 10, -10, 0, 10, 0, -8, 0, 0, 0, 10, 12]

# ---- a step that follows another before it has finished (chain.py build, keys 4 to 12). Time 0 is the step firing, with
# the leg that was swinging through (the previous step's push key, mirrored into this step's frame) now the lead leg;
# keys 5, 6, 7 of chain.py (step 2, drive, plant, push, lean 14-18) are used in this step's lead frame, then 11 Reach and
# 12 Settle (the climb's end). If another step follows, the modifier never plays past the push key (CHAIN_CAP).
CHAIN = [
    row(0.0, (72, 90, 6), (52.7, 112.5, 28.0), (9, 31), (-7, 22), 15),
    row(2.6, (112, 102, 0), (-30, 32, -28), (-44, 12), (34, 40), 14),
    row(3.3, (115.6, 85.1, -30.5), (-48, 62, -34), (-52, 14), (37, 40), 22),
    row(5.5, (52.7, 112.5, 28.0), (72, 90, 6), (-7, 22), (9, 31), 15),
    row(7.75, (-18.9, 28.4, -0.7), (30.5, 16.6, -9.9), (24, 20), (-20, 24), 6),
    row(10.0, (-10.1, 19.1, 7.2), (15.0, 0.1, -22.9), (19, 18), (-17, 10), 3),
]
CHAIN_CAP = 5.5


def clamp_key(name, key, report):
    v = key["v"]
    knee_lead, knee_trail = v[1], v[4]
    for i, c in enumerate(CHANNELS):
        joint = c.split("_", 1)[1] if c[:4] in ("lead", "trai") else c
        lo, hi = RANGE[joint]
        if joint == "hip":
            knee = knee_lead if c.startswith("lead") else knee_trail
            if knee < 30:
                hi = 100
        nv = max(lo, min(hi, v[i]))
        if nv != v[i]:
            report.append("%s t=%.2f %s %s -> %s" % (name, key["t"], c, v[i], nv))
            v[i] = nv
        v[i] = round(v[i], 1)


def main():
    report = []
    tracks = {
        "fresh": dict(ticks=10.0, cap=FRESH_CAP, keys=FRESH),
        "spent": dict(ticks=14.0, cap=SPENT_CAP, keys=SPENT),
        "chain": dict(ticks=10.0, cap=CHAIN_CAP, keys=CHAIN),
    }
    for name, tr in tracks.items():
        for k in tr["keys"]:
            clamp_key(name, k, report)
        # swing report: degrees per tick between neighbouring keys (the brief asks for about 45 at most)
        for a, b in zip(tr["keys"], tr["keys"][1:]):
            for i, c in enumerate(CHANNELS):
                rate = abs(b["v"][i] - a["v"][i]) / (b["t"] - a["t"])
                if rate > 48.0:
                    report.append("swing %s t=%.2f..%.2f %s %.1f deg/tick" % (name, a["t"], b["t"], c, rate))
    doc = {
        "version": 1,
        "status": "Generated by tools/gen_step_pose.py: do not edit. Approved look: docs/consults/interstice-a0-step-up/.",
        "channels": CHANNELS,
        "note": "lead = the leg that steps up first and the arm on its side; the mod mirrors for a left lead. Anatomical degrees.",
        "tracks": tracks,
        "tired_overlay": TIRED_OVERLAY,
    }
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        json.dump(doc, f, indent=1)
        f.write("\n")
    print("wrote", os.path.normpath(OUT))
    for r in report:
        print("clamped", r)
    return 0


if __name__ == "__main__":
    sys.exit(main())
