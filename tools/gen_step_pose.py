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


# ---- A0e (user, 2026-12-03): the three climbs of tools/concept-art/out/interstice-climb (gen/climb_sheet.py; its read-out
# is the source of every number below: legs as printed by S.joint_row, arms as the sheet's segment angles, head as given).
# srow() maps a sheet key to channels the way the earlier consult did: shoulder = upper-arm angle minus the waist lean, elbow =
# forearm minus upper-arm angle, neck = the sheet's head (default -0.7 x lean). The near arm (armR) is the lead side's.
def srow(t, lead, trail, arm_near, arm_far, lean, head=None):
    return row(t, lead, trail, (arm_near[0] - lean, arm_near[1] - arm_near[0]), (arm_far[0] - lean, arm_far[1] - arm_far[0]),
               lean, head)


# the walking pose at contact (the stride the climb starts from), as the earlier fresh key 0
WALK = ((37.7, 53.2, 7.5), (-10.1, 19.1, 7.2), (-18, 10), (18, 18))

# Rested (FRESH, SURGE): 10 ticks = the sheet's crouch (track 0-2) + its ticks 0,1,2,3,5,8 at track 2,3,4,5,7,10.
FRESH = [
    row(0.0, WALK[0], WALK[1], WALK[2], WALK[3], 4),
    srow(2.0, (45, 42, -3), (11, 79, 28), (-20, -8), (25, 48), 12),
    srow(3.0, (118, 118, 15), (-12, 0, -33), (-30, -14), (38, 70), 16),
    srow(4.0, (130, 52, 18), (-12, 18, -25), (-36, -18), (48, 84), 20),
    srow(5.0, (127, 78, -49), (-8, 37, -25), (-38, -20), (55, 92), 25),
    srow(7.0, (78, 98, 20), (-10, 35, -15), (6, 30), (20, 50), 16),
    srow(10.0, (-10, 19, 7), (15, 0, -23), (22, 40), (-14, -4), 3),
]
# push key: the pose a following step blends from (it never plays the settle in a chain): the sheet's "Rise" (tick 5)
FRESH_CAP = 7.0

# Tired (SPENT, CRASH): 20 ticks = the sag (track 0-2) + the sheet's ticks 3,6,9,13,16 at track 5,8,11,15,18, and the
# standing settle at 20. Lead-side hand to the knee from "Toe scuff" (5) to "Heave" (11), arms out at "Catch" (15); the head
# hangs (neck positive) and comes up last. The knee-hand arm values are the sheet's solved ones (shoulder clamps are printed).
SPENT = [
    row(0.0, WALK[0], WALK[1], WALK[2], WALK[3], 8, 3),
    srow(2.0, (59, 69, 10), (14, 98, 28), (8, 14), (2, 10), 22, 18),
    srow(5.0, (86, 86, -30), (13, 75, 28), (30.1, 30.1), (-6, 4), 26, 20),
    srow(8.0, (138, 78, -60), (-10, 25, -25), (-74.9, 68.8), (-24, -6), 32, 14),
    srow(11.0, (126, 128, 3), (-8, 32, -20), (-49.9, 72.1), (-30, -10), 34, 10),
    srow(15.0, (-8, 70, 28), (53, 57, 4), (42, 66), (58, 84), 30, 2),
    srow(18.0, (8, 50, 28), (25, 40, 15), (5, 12), (0, 8), 12, 14),
    row(20.0, (-5.8, 24.0, 11.9), (13.8, 0.1, -19.8), (3, 18), (-17, 14), 9, 8),
]
SPENT_CAP = 11.0

# Boots of the Traveller (any band): 5 ticks = the sheet's ticks 0..5 as drawn: upright body (lean 2-8), ordinary arm swing,
# toe-first touch at "Toe down" (the lead boot's sole is pitched toes-down in the world by 14 degrees; against the steeply
# back-leaning shin that reads as +19 dorsiflexion), both feet off the ground at "Float". Push key: "Over" (tick 3).
BOOTS = [
    srow(0.0, (25, 70, 5), (-21, 0, -15), (-14, -4), (20, 40), 4),
    srow(1.0, (140, 101, -45), (-42, 54, -16), (-24, -8), (30, 58), 8),
    srow(2.0, (73, 106, 19), (-22, 78, -16), (-10, 6), (18, 44), 8),
    srow(3.0, (14, 33, 19), (48, 86, -6), (12, 34), (-4, 14), 5),
    srow(4.0, (-20, 10, -22), (36, 28, 6), (20, 42), (-16, -2), 2),
    srow(5.0, (-10, 19, 7), (15, 0, -23), (22, 40), (-14, -4), 3),
]
BOOTS_CAP = 3.0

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


# A0f: new length / A0e length, per track (the keys below stay written in the A0e ticks).
RATIO = {"fresh": 0.8, "spent": 0.8, "chain": 0.8}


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
        "spent": dict(ticks=20.0, cap=SPENT_CAP, keys=SPENT),
        "chain": dict(ticks=10.0, cap=CHAIN_CAP, keys=CHAIN),
        "boots": dict(ticks=5.0, cap=BOOTS_CAP, keys=BOOTS),
    }
    for name, tr in tracks.items():
        for k in tr["keys"]:
            clamp_key(name, k, report)
        # A0f (decisions.md:544): the keys are in track ticks, so the shorter approved climbs rescale them by the length ratio
        # (rested and chain 8/10, tired 16/20; boots stay 5). Done after the clamp so the angles are the approved ones.
        r = RATIO.get(name, 1.0)
        if r != 1.0:
            for k in tr["keys"]:
                k["t"] = round(k["t"] * r, 4)
            tr["ticks"] = round(tr["ticks"] * r, 4)
            tr["cap"] = round(tr["cap"] * r, 4)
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
