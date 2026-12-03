"""Interstice A0b: writes tools/render-harness/scenes/interstice_a0_step.json (the step-up look in game).

Run from the module root:  python -I tools/gen_step_scene.py   (the lane runs the scene, not the builder)

Arena (the harness world: stone floor at y -61, player feet at y -60, start 0.5 -60 0.5 facing south = +z):
  hill   x 0..2: one-block steps at z 3, 4, 5 (tops at -59, -58, -57), then a platform to z 14.
  stairs x 7..9: oak stairs rising toward +z at z 3, 4, 5 (half-block rises), then a platform to z 14.
Each scene clears the area first, tp's the player to its lane and holds forward (and sprint) for the climb.
Side and front views use the free camera; the lens is fixed, the player walks through it.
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


def scene(name, x0, build, cam, keys, wait_release=44, view_extra=None):
    s = {"name": name, "wait": 50, "hud": False, "fov": 60,
         "commands": CLEAR + build(x0) + ["/tp @s %.1f -60 0.5 0 0" % (x0 + 0.5)],
         "player": {"yaw": 0, "pitch": 0},
         "actions": [{"at": 2, "type": "fly", "on": False},
                     {"at": 3, "type": "move_hold", "keys": keys},
                     {"at": wait_release, "type": "move_release"}],
         "record": {"start": 6, "frames": 40, "every": 1, "scale": 0.5}}
    if cam == "first":
        s["camera"] = "first"
        s["player"] = {"yaw": 0, "pitch": 10}
    else:
        s["camera_free"] = cam
    return s


def main():
    side_hill = {"pos": [6.5, -57.5, 5.0], "look_at": [0.5, -58.5, 5.0]}
    front_hill = {"pos": [3.0, -55.5, 15.0], "look_at": [0.5, -58.0, 5.0]}
    side_stairs = {"pos": [13.5, -57.5, 5.0], "look_at": [7.5, -58.5, 5.0]}
    scenes = [
        scene("step_side_walk", 0.5, hill, side_hill, ["forward"]),
        scene("step_front_walk", 0.5, hill, front_hill, ["forward"]),
        scene("step_first_walk", 0.5, hill, "first", ["forward"]),
        scene("step_side_sprint", 0.5, hill, side_hill, ["forward", "sprint"], wait_release=34),
        scene("step_first_sprint", 0.5, hill, "first", ["forward", "sprint"], wait_release=34),
        scene("stairs_side_walk", 7.5, stairs, side_stairs, ["forward"]),
        scene("stairs_first_walk", 7.5, stairs, "first", ["forward"]),
    ]
    with open(OUT, "w", encoding="utf-8", newline="\n") as f:
        json.dump({"scenes": scenes}, f, indent=2)
        f.write("\n")
    print("wrote", os.path.normpath(OUT))


if __name__ == "__main__":
    main()
