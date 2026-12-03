# Interstice

A dark fantasy steampunk content mod for Minecraft 1.21.1 (NeoForge), built on
Thaumaturge and Castle Lib.

Interstice is the connective tissue between mods: the content that belongs to no single mod, the mechanics that
only make sense when several are installed together, and the player's own body as it moves through the world. It is
data driven, and each part switches on only when the mods it touches are loaded.

**Status: public beta (0.6.0).** Things work, things are missing, and some looks are placeholders. See
[Rough edges](#rough-edges) before you file a bug.

## What it does today

### The climb
- **Walk up one-block rises without jumping.** It costs about what a jump costs: you stop at the ledge, crouch, push
  off and climb, in about half a second. Stairs and slabs stay the quicker way up. Fences and walls still need a jump.
- **Tiredness shows.** When your body is spent, the climb takes twice as long, with a deeper crouch, a hand on the knee
  and a catching step at the top. In first person only the view height changes, with no snap.
- **Boots of the Traveller** (Thaumaturge) skip the wait: a light spring with a puff of air, a short float, and
  walking speed kept. Sneak to get the normal climb. They never let you step higher than one block.
- Server owners can turn the step off or lower it in `interstice-server.toml` (`stepUp.enabled`, `stepUp.height`).
- `/interstice body <fresh|worn|spent|crash>` (operators) sets your body state, for trying the tired climb.

### Content shared between the ported addons
Each group loads only when its source mod is installed:
- **Forbidden Magic:** floating and potted versions of Euclidaisy, Whisperweed, Tainthistle and Bloodthorn.
- **Thaumic Horizons:** the Tenancy group (the soul record, joining and ranks, Signing, Conditioning, hints, and the
  plane command).
- **Gadomancy:** essentia golem seals, carried essentia, and familiar aura upkeep.
- **Thaumic Concilium:** the fae companion, the Tally Knot, the caravan, and the Crimson Dagger's raise, stun, Bleed,
  Stunned and self-cut.

## Requirements

| Mod | Version | |
|---|---|---|
| Minecraft | 1.21.1 | required |
| NeoForge | 21.1.265 or later | required |
| Thaumaturge | 1.1.x | required |
| Castle Lib | 0.8.5 or later | required |
| Thaumic Concilium, Thaumic Horizons, Gadomancy, Forbidden Magic, Thaumic Bases, Neo Vitae, Botania | the moving castle ports | optional: each enables its group |

Works in single player, on LAN, and on a server. Install it on both sides.

## Looks still owed
- **Every vanilla player animation is being redone** on Castle Lib's rig (walking, running, swimming, combat and
  more). Only the climb is done. The rest still uses the vanilla motion until its turn comes.
- **The seal icons** for the essentia golem seals are placeholders and will be redrawn.
- **The tired climb's hand on the knee** reads weaker than drawn, because of a shoulder limit in the rig.
- **The first-person cast views** come with the combat animations.

## Rough edges
- At the end of a tired climb your speed jumps from half to full in one tick, where it should ease back.
- If you sprint into a step, the climb's slowdown ends your sprint, and holding the key starts it again after the
  climb.
- Faint dark specks sometimes show near the Boots of the Traveller during the boot hop. The cause is not known yet.
- A lift or ship deck rising under you can play the climb animation. It is only visual.
- Sneaking no longer stops you at a one-block drop. This is intended, because walking up that drop is now an ordinary
  step.
- The content groups have mostly been tested with all the ports installed. Report anything that breaks with one of
  them missing.

## Licence and credits

Interstice is MIT (see `LICENSE`). Its code is written new: parts that follow an original addon or Thaumcraft 4
re-implement the behaviour and copy no code. The sources, original authors and licences of everything moved in are
listed in `CREDITS.md`.

Thaumaturge assets are used with its author's permission. Interstice is not affiliated with or endorsed by the
Thaumaturge authors or the authors of the original 1.7.10 addons.
