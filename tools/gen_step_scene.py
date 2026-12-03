"""Interstice A0b: writes tools/render-harness/scenes/interstice_a0_step.json (the step-up look in game).

Run from the module root:  python -I tools/gen_step_scene.py   (the lane runs the scene, not the builder)

Arena (the harness world: stone floor at y -61, player feet at y -60, start 0.5 -60 0.5 facing south = +z):
  hill   x -2..0 (the player walks its right edge, x 0.5, so a side lens sees the legs): one-block steps at z 3, 4, 5 (tops at -59, -58, -57), then a platform to z 14.
  stairs x 5..7 (player at x 7.5): oak stairs rising toward +z at z 3, 4, 5 (half-block rises), then a platform to z 14.
Each scene clears the area first, tp's the player to its lane and holds forward (and sprint) for the climb.
Side views follow the player on a camera_path at 6 blocks; tired scenes set the server band (/interstice body).
"""
import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "..", "..", "tools", "render-harness", "scenes", "interstice_a0_step.json")

CLEAR = ["/fill -6 -61 -6 14 -50 18 air", "/fill -6 -61 -6 14 -61 18 minecraft:stone"]


def hill(x0):
    cmds = []
    for i, z in enumerate((3, 4, 5)):
        cmds.append("/fill %d -60 %d %d %d %d minecraft:stone_bricks" % (x0 - 2, z, x0, -60 + i, z))
    cmds.append("/fill %d -60 6 %d -58 14 minecraft:stone_bricks" % (x0 - 2, x0))
    return cmds


def stairs(x0):
    cmds = []
    for i, z in enumerate((3, 4, 5)):
        if i:
            cmds.append("/fill %d -60 %d %d %d %d minecraft:stone_bricks" % (x0 - 2, z, x0, -60 + i - 1, z))
        cmds.append("/fill %d %d %d %d %d %d minecraft:oak_stairs[facing=south]" % (x0 - 2, -60 + i, z, x0, -60 + i, z))
    cmds.append("/fill %d -60 6 %d -58 14 minecraft:stone_bricks" % (x0 - 2, x0))
    return cmds


# Server band through the lane's own op command (move/BodyCommand, A0d): the client look and the server's step slow
# both follow it. FALLBACK_BAND uses Castle Lib's client-only debug band (look only, no slow).
BAND_CMD = "/interstice body %s"
FALLBACK_BAND = "/castlelib band %s"

# Expected player path, from the earlier key sheets: (scene tick, z, feet y). The lens follows it at the old distance
# (6 blocks to the side, 1.6 above the feet), looking at the waist, so the player stays large and the head in frame.
PATHS = {
    "walk": [(4, 1.2, -60.0), (12, 2.8, -60.0), (20, 4.2, -59.0), (27, 5.6, -58.0), (45, 9.8, -57.0)],
    "sprint": [(4, 1.4, -60.0), (11, 3.0, -60.0), (16, 4.2, -59.0), (21, 5.8, -58.0), (45, 13.0, -57.0)],
    "tired": [(4, 1.2, -60.0), (13, 2.8, -60.0), (22, 4.2, -59.0), (31, 5.6, -58.0), (45, 8.5, -57.0)],
}


def follow(x0, pace):
    return [{"at": t, "pos": [x0 + 6.0, y + 1.6, round(z - 0.6, 2)], "look_at": [x0, y + 0.9, z], "fov": 60}
            for t, z, y in PATHS[pace]]


def scene(name, x0, build, cam, keys, wait_release=44, band="fresh", fallback=False):
    s = {"name": name, "wait": 50, "hud": False, "fov": 60,
         "commands": CLEAR + build(x0) + ["/tp @s %.1f -60 0.5 0 0" % (x0 + 0.5),
                                          (FALLBACK_BAND if fallback else BAND_CMD) % band],
         "player": {"yaw": 0, "pitch": 0},
         "actions": [{"at": 2, "type": "fly", "on": False},
                     {"at": 3, "type": "move_hold", "keys": keys},
                     {"at": wait_release, "type": "move_release"}],
         # 960x540 key frames for the motion check; the 60 fps video (frames between ticks) is the clip for the user.
         "record": {"start": 6, "frames": 40, "every": 1, "scale": 1.0},
         "capture": {"start": 5, "seconds": 2.0, "fps": 60}}
    if cam == "first":
        s["camera"] = "first"
        s["player"] = {"yaw": 0, "pitch": 10}
    elif isinstance(cam, dict):
        s["camera_free"] = cam
    else:
        s["camera_path"] = follow(x0 + 0.5, cam)
    return s


def main():
    # The r2 distance (9 blocks, fixed): how other players see a step-up. Kept as the check that it reads from afar.
    far = {"pos": [9.5, -55.5, 6.0], "look_at": [0.5, -58.0, 6.0]}
    scenes = [
        scene("step_side_walk_far", 0.0, hill, far, ["forward"]),
        scene("step_side_walk_tired_far", 0.0, hill, far, ["forward"], band="spent"),
        scene("step_side_walk", 0.0, hill, "walk", ["forward"]),
        scene("step_side_walk_tired", 0.0, hill, "tired", ["forward"], band="spent"),
        scene("step_side_sprint", 0.0, hill, "sprint", ["forward", "sprint"], wait_release=34),
        scene("stairs_side_walk", 7.0, stairs, "walk", ["forward"]),
        scene("step_first_walk", 0.0, hill, "first", ["forward"]),
        scene("step_first_walk_tired", 0.0, hill, "first", ["forward"], band="spent"),
    ]
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        json.dump({"scenes": scenes}, f, indent=2)
        f.write("\n")
    print("wrote", os.path.normpath(OUT))


if __name__ == "__main__":
    main()
