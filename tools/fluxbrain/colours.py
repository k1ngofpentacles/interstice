# SPDX-License-Identifier: MIT
"""One source for the Fluxbrain's light purple (chief, 2026-12-04, after decisions.md:824).

The hull's judged pustule ramp (`hull.PUS`, hull textures r3) is the light end of the taint on the whole ship: the
organs' taint tones 4 and 5 (palette cells), the F6 surge and pustule tints and the surge sparks all read it here, so
the hull and the organs cannot drift apart. Tones 0-3 stay the art kit's taint ramp. Hue 275-277 (violet), never pink.
"""
import artkit
import hull

PUS = hull.PUS
LIGHT_TAINT_FROM = 4          # taint tones from here up come from PUS


def taint_tone(i):
    """RGBA of taint tone i: the kit's ramp for 0-3, the hull's pustule ramp for 4-5."""
    return tuple(PUS[i]) if i >= LIGHT_TAINT_FROM else tuple(artkit.tone("taint", i))


def tone(material, i):
    """artkit.tone, with the taint's light end from the pustule ramp."""
    return taint_tone(i) if material == "taint" else tuple(artkit.tone(material, i))
