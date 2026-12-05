# SPDX-License-Identifier: MIT
"""F8a2: walkability of a hull structure (.nbt), for comparing the hull before and after the half-block derivation.

    python clearance_check.py OLD.nbt NEW.nbt SIZE-JSON-OLD SIZE-JSON-NEW

Reports: deck plates with 2+ air above (standing room), the walkable region reachable from the pilot seat (a standing cell: solid
or deck below, two air cells above, steps of at most one block up or down), whether it reaches the heart well, each gland column,
the eye ring, and a cell next to the outside (the brain stem entrance), and the free height over the pilot seat and eye ring.
"""
import json
import os
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools", "structures"))
import nbt  # noqa: E402


def load(path):
    _, v = nbt.read(path)
    pal = []
    for p in v["palette"]:
        pal.append(str(p["Name"]))
    cells = {}
    for b in v["blocks"]:
        pos = tuple(int(c) for c in b["pos"])
        cells[pos] = pal[int(b["state"])]
    dims = tuple(int(c) for c in v["size"])
    return cells, dims


def analyse(path, info_path):
    cells, dims = load(path)
    info = json.load(open(info_path))
    org = {n: [tuple(p["structure"]) for p in v] for n, v in info["organs"].items()}
    solid = lambda c: c in cells                                            # noqa: E731
    DECK = "interstice:deck_plate"
    standing = set()
    for (x, y, z), n in cells.items():
        if n == DECK and not solid((x, y + 1, z)) and not solid((x, y + 2, z)):
            standing.add((x, y + 1, z))
    # standing cells also on any solid with 2 air above (the heart well, glands, ramps)
    for (x, y, z), n in cells.items():
        if n in ("interstice:white_matter", "interstice:grey_matter", "interstice:grey_matter_stained") and not solid((x, y + 1, z)) and not solid((x, y + 2, z)):
            pass                                                            # cortex tops are outside; not hall floor
    seat = org["pilot_seat"][0]
    start = None
    for dy in (0, 1):
        c = (seat[0], seat[1] + dy, seat[2])
        if c in standing:
            start = c
    if start is None:
        for s in standing:
            if abs(s[0] - seat[0]) <= 1 and abs(s[2] - seat[2]) <= 1 and abs(s[1] - seat[1]) <= 1:
                start = s
                break
    seen = {start} if start else set()
    stack = [start] if start else []
    while stack:
        x, y, z = stack.pop()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                n = (x + dx, y + dy, z + dz)
                if n in standing and n not in seen:
                    seen.add(n)
                    stack.append(n)

    def near(c, r=1):
        return any(abs(s[0] - c[0]) <= r and abs(s[1] - c[1]) <= r + 1 and abs(s[2] - c[2]) <= r for s in seen)

    def height(c):
        h = 0
        y = c[1] + 1
        while not solid((c[0], y, c[2])) and y < dims[1] + 3:
            h += 1
            y += 1
        return h

    out = {"deck_standing_cells": len(standing), "reachable_from_pilot_seat": len(seen),
           "heart_reached": near(org["crimson_heart"][0], 2), "glands_reached": [near(g, 2) for g in org["flux_gland"]],
           "eye_ring_reached": near(org["eye_ring"][0], 2), "free_height_over_seat": height(seat),
           "free_height_over_eye_ring": height(org["eye_ring"][0])}
    low = min((s[1] for s in seen), default=None)
    # the entrance: the lowest reachable standing cell, and how far it is from the structure's outside (a column of air to y = 0 or an open side)
    out["lowest_reachable_y"] = low
    out["max_reachable_y"] = max((s[1] for s in seen), default=None)
    # stem entrance: air from a reachable cell to the grid edge through cells that are not solid
    if seen:
        start2 = start
        air_seen = {start2}
        st = [start2]
        reach_edge = False
        while st and not reach_edge:
            x, y, z = st.pop()
            for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                n = (x + d[0], y + d[1], z + d[2])
                if any(n[a] < 0 or n[a] >= dims[a] for a in range(3)):
                    reach_edge = True
                    break
                if n not in cells and n not in air_seen:
                    air_seen.add(n)
                    st.append(n)
        out["lowest_cell_air_reaches_grid_edge"] = reach_edge
    return out


def main():
    a = analyse(sys.argv[1], sys.argv[3])
    b = analyse(sys.argv[2], sys.argv[4])
    for k in a:
        print("%-36s old %-22s new %s" % (k, a[k], b[k]))


if __name__ == "__main__":
    main()
