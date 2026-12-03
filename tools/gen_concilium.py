"""Interstice: data, lang and art moved from Thaumic Concilium (split 0.43.0, lq-113, part 3). Run from the Interstice repo root:

    python -I tools/gen_concilium.py            data, lang, art (stdlib only)
    python tools/gen_concilium.py --sounds      also the four Tally Knot cue sounds (needs numpy and soundfile, so plain python)

Everything the six deleted Concilium generators wrote for the fae (gen_c4a_fae, gen_c4b_cart_art, gen_c4b_fae_art,
gen_c4b_ravager_gear_art, gen_c4c_knot, gen_c4c_knot_sounds, all at Concilium 67fc917), embedded unchanged below the marker lines
(`#| ` prefixed; only output paths and the generated Java's package changed), the fae and dagger parts of Concilium's gen_lang.py,
and the dagger's tags and two effect icons from gen_phase5b_trunk.py. Ids changed: thaumicconcilium: -> interstice: for moved things;
the research category stays thaumicconcilium:concilium, and the hint entry's parent thaumicconcilium:thaumaturges.

Output (all enabled only with Concilium, by ConciliumContent):
  src/main/resources/packs/concilium/          server data pack: castlelib casting kit and two mob spells, scan, research hint entry `fae`,
                                               entity aspects, tags (folk_food, dagger_stun, dagger_slow)
  src/main/resources/packs/concilium_assets/   client resource pack: lang, item models, sounds.json, textures (entity, item, mob_effect),
                                               sounds (only with --sounds)
  src/main/java/.../ports/concilium/client/mob/GibbetCartParts.java, RavagerGearParts.java   (generated, committed)
"""
import json, math, os, struct, sys, types

HERE = os.path.dirname(os.path.abspath(__file__))
MODULE = os.path.dirname(HERE)
WORKSPACE = os.path.abspath(os.path.join(MODULE, '..', '..'))
DATA_ROOT = os.path.join(MODULE, 'src', 'main', 'resources', 'packs', 'concilium')
ASSETS_ROOT = os.path.join(MODULE, 'src', 'main', 'resources', 'packs', 'concilium_assets')
sys.path.insert(0, os.path.join(WORKSPACE, 'tools', 'art-style'))
from pngio import write_png  # noqa: E402

NS = 'interstice'
T = 'thaumaturge'
CAT = 'thaumicconcilium:concilium'


# ---------------------------------------------------------------- the helpers the moved generators import (a slice of Concilium's genlib)
def _root_for(path):
    return ASSETS_ROOT if path.startswith('assets/') else DATA_ROOT


def w(path, obj):
    """Write obj as indented JSON under the data pack ('data/...') or the assets pack ('assets/...')."""
    p = os.path.join(_root_for(path), path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', newline='\n') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


def r(path):
    p = os.path.join(_root_for(path), path)
    if not os.path.exists(p):
        return {'values': {}} if 'data_maps' in path else {}
    with open(p) as f:
        return json.load(f)


def asp(a):
    return a if ':' in a else f'{T}:{a}'


def aspects(pairs):
    return [{'aspect': asp(a), 'amount': n} for a, n in pairs]


def note(n):
    """Research note amount from a TC4 aspect amount (divide by 2.5, at least 1)."""
    return max(1, round(n / 2.5))


def entry(name, col, row, icon, parents, notes, recipes=(), warp=0, meta=None, complexity=2, stages=2, autounlock=False, addenda=None):
    """Research entry data/interstice/thaumaturge/research_entry/<name>.json (lang keys research.interstice.<name>.title / .stage_N)."""
    st = []
    for i in range(stages):
        s = {'text': f'research.{NS}.{name}.stage_{i}'}
        if i == 0 and not autounlock:
            s['required_knowledge'] = [{'type': 'theory', 'category': CAT, 'amount': 1}]
        st.append(s)
    if warp:
        st[0]['warp'] = warp
    if recipes:
        st[-1]['recipes'] = list(recipes)
    obj = {'category': CAT, 'name': f'research.{NS}.{name}.title', 'parents': list(parents), 'column': col, 'row': row,
           'icons': [icon], 'stages': st,
           'note_aspects': [{'aspect': asp(a), 'amount': note(n)} for a, n in notes], 'complexity': complexity}
    m = list(meta or []) + (['autounlock'] if autounlock else [])
    if m:
        obj['meta'] = m
    if addenda:
        obj['addenda'] = addenda
    w(f'data/{NS}/thaumaturge/research_entry/{name}.json', obj)


def add_entity_aspects(entity, pairs):
    p = f'data/{T}/data_maps/entity_type/entity_aspects.json'
    m = r(p)
    m['values'][f'{NS}:{entity}'] = aspects(pairs)
    w(p, m)


def spawn_egg_model(entity):
    w(f'assets/{NS}/models/item/{entity}_spawn_egg.json', {'parent': 'minecraft:item/template_spawn_egg'})


_genlib = types.ModuleType('genlib')
_genlib.__dict__.update(dict(NS=NS, T=T, ROOT=ASSETS_ROOT, CAT=CAT, w=w, r=r, asp=asp, aspects=aspects, note=note, entry=entry,
                             add_entity_aspects=add_entity_aspects, spawn_egg_model=spawn_egg_model, write_png=write_png,
                             json=json, math=math, os=os, struct=struct, sys=sys))
sys.modules['genlib'] = _genlib


def run_embedded(name):
    """Run one embedded generator (the `#| ` lines between its BEGIN and END markers) in a fresh namespace."""
    lines, on = [], False
    with open(os.path.abspath(__file__), encoding='utf-8') as f:
        for line in f:
            if line.startswith('#== BEGIN ' + name):
                on = True
            elif line.startswith('#== END ' + name):
                break
            elif on:
                lines.append(line[3:] if line.startswith('#| ') else line[2:])
    sys.argv = sys.argv[:1]   # the embedded art generators read argv[1] as the workspace root
    ns = {'__name__': '__main__', '__file__': os.path.abspath(__file__)}
    exec(compile(''.join(lines), name, 'exec'), ns)


os.makedirs(DATA_ROOT, exist_ok=True)
os.makedirs(ASSETS_ROOT, exist_ok=True)
with open(os.path.join(DATA_ROOT, 'pack.mcmeta'), 'w', newline='\n') as _f:
    json.dump({'pack': {'pack_format': 48, 'description': 'Interstice: Concilium fae and dagger (data)'}}, _f, indent=2)
    _f.write('\n')
with open(os.path.join(ASSETS_ROOT, 'pack.mcmeta'), 'w', newline='\n') as _f:
    json.dump({'pack': {'pack_format': 34, 'description': 'Interstice: Concilium fae and dagger (assets)'}}, _f, indent=2)
    _f.write('\n')

# ---------------------------------------------------------------- the dagger's tags (gen_phase5b_trunk.py at 67fc917; the lists stay Concilium's ids)
TC = 'thaumicconcilium'
STUN = [f'{T}:cultist_knight', f'{T}:cultist_cleric', f'{TC}:crimson_archer', f'{TC}:crimson_bard']                               # full stun
SLOW = [f'{TC}:crimson_paladin', f'{TC}:crimson_bulwark', f'{T}:cultist_ranger', f'{T}:cultist_ranger_captain', f'{TC}:crimson_ranger']  # Slowness
w(f'data/{NS}/tags/entity_type/dagger_stun.json', {'replace': False, 'values': STUN})
w(f'data/{NS}/tags/entity_type/dagger_slow.json', {'replace': False, 'values': SLOW})


# Mob effect icons (18 x 18): Bleed is a red drop, Stunned a violet ring with a bar.
def _canvas(n):
    return [(0, 0, 0, 0)] * (n * n)


def _put(px, n, x, y, c):
    if 0 <= x < n and 0 <= y < n:
        px[y * n + x] = c if len(c) == 4 else c + (255,)


def _save(path, n, px):
    write_png(os.path.join(_root_for(path), path), n, n, px)


_px = _canvas(18)
for _y in range(18):
    for _x in range(18):
        _dx, _dy = _x - 8.5, _y - 10.0
        if _dx * _dx + _dy * _dy <= 20 or (_y < 10 and _y >= 2 and abs(_dx) <= (_y - 2) * 0.55):
            _put(_px, 18, _x, _y, (170, 15, 30))
_save(f'assets/{NS}/textures/mob_effect/bleed.png', 18, _px)
_px = _canvas(18)
for _y in range(18):
    for _x in range(18):
        _r = ((_x - 8.5) ** 2 + (_y - 8.5) ** 2) ** 0.5
        if 5.0 <= _r <= 7.5 or (7 <= _x <= 10 and 4 <= _y <= 13):
            _put(_px, 18, _x, _y, (150, 90, 210))
_save(f'assets/{NS}/textures/mob_effect/stunned.png', 18, _px)

# ---------------------------------------------------------------- the moved generators
_WITH_SOUNDS = '--sounds' in sys.argv
for _name in ('gen_c4a_fae', 'gen_c4c_knot', 'gen_c4b_fae_art', 'gen_c4b_cart_art', 'gen_c4b_ravager_gear_art'):
    run_embedded(_name)
if _WITH_SOUNDS:
    os.environ['CONCILIUM_PACK_ASSETS'] = ASSETS_ROOT
    run_embedded('gen_c4c_knot_sounds')

# ---------------------------------------------------------------- lang (the fae and dagger parts of Concilium's gen_lang.py at 67fc917, ids renamed)
L = {}
L[f'subtitles.{NS}.knot_answer'] = 'Tally Knot answers'
L[f'subtitles.{NS}.knot_thin'] = 'Tally Knot gutters'
L[f'subtitles.{NS}.knot_cult'] = 'Thread draws taut'
L[f'subtitles.{NS}.knot_empty'] = 'Bead slides down a thread'
L[f'entity.{NS}.fae'] = 'Small Folk'
L[f'item.{NS}.fae_spawn_egg'] = 'Small Folk Spawn Egg'
L[f'entity.{NS}.fae_cage'] = 'Fae Cage'
L[f'item.{NS}.fae_caravan_spawner'] = 'Fae Caravan'
L[f'item.{NS}.fae_caravan_spawner.desc'] = 'Creative only'
# C4c part 1: the Tally Knot and the Cut Thread (our own text)
L[f'item.{NS}.tally_knot'] = 'Tally Knot'
L[f'item.{NS}.cut_thread'] = 'Cut Thread'
L[f'{NS}.tooltip.knot_owner'] = 'Tied for %s'
L[f'{NS}.tooltip.knot_resting'] = 'Resting'
L[f'{NS}.tooltip.knot_frayed'] = 'Frayed'
L[f'{NS}.tooltip.cut_thread'] = 'A keepsake. It calls nothing.'
L[f'research.{NS}.fae.title'] = 'Small Folk'
L[f'research.{NS}.fae.stage_0'] = (
    'The crimson keep small folk in cages, and where the cult passes they carry them. Each is a living wellspring of vis: it '
    'draws the aura in, spends it on small wards and bolts, and gives some of it back to the air about it. <BR>A small one '
    'freed while one of its captors still lives will stay with whoever freed it for a day, following and warding. At '
    'the day\'s end, or when you send it away, it leaves and ties a Tally Knot for its friend. One that dies in that day leaves '
    'only a cut thread. <BR>Raised, the knot calls one of the Small Folk for a short while, for a share of the land\'s vis '
    'and a small sweet gift of food. It will not answer where the land is thin, where the cult is near, or when you have '
    'nothing to give, and it rests between calls. A small one killed while called leaves the knot frayed for a day.')
# The dagger's mechanics (cut from Concilium's text in part 1b)
L[f'{NS}.tooltip.crimson_dagger'] = ('Hold right-click to raise it. Raised, with Death Gaze, it stills the lesser cultists you look at. '
                                     'Then stab: the wound bleeds. With Neo Vitae, sneak and right-click to cut your own hand for an Ara Vitae.')
L[f'message.{NS}.dagger_no_vitae'] = 'The dagger has nothing to bleed into'
L[f'message.{NS}.dagger_no_altar'] = 'No Ara Vitae within reach'
L[f'effect.{NS}.bleed'] = 'Bleed'
L[f'effect.{NS}.stunned'] = 'Stunned'
w(f'assets/{NS}/lang/en_us.json', L)
print('concilium (Interstice) generated')

#== BEGIN gen_c4a_fae
#| """C4a part 1: the fae ("Small Folk") data: the casting kit, its two presets, the scan file, the hint entry, the spawn egg model.
#| Mirrors gen_c3b_bard.py. The name, egg and entry text are in gen_lang.py. The fae has no loot table (its one essentia crystal is
#| dropped in code, as the host wisp does)."""
#| import sys, os
#| sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
#| from genlib import *
#|
#| NAME = 'fae'
#|
#| # PROVISIONAL(c4a-wellspring): the budget capacity in vis (the default of a casting mob is 50).
#| CAPACITY = 200
#|
#|
#| def n(part, settings=None, children=(), ns=T):
#|     d = {'part': f'{ns}:{part}'}
#|     if settings: d['settings'] = settings
#|     if children: d['children'] = list(children)
#|     return d
#|
#|
#| def spell(style, *children):
#|     return {'style': style, 'root': {'part': 'thaumaturge:origin', 'children': list(children)}}
#|
#|
#| # bolt: the shape of mob_spell/bulwark_bolt.json (Projectile > Fire) with power 1 (the bulwark's is 2).
#| w(f'data/{NS}/castlelib/mob_spell/fae_bolt.json', spell('instant', n('projectile', children=[n('fire', {'power': 1})])))
#| # ward (G2: "a short ward on the player"): Projectile > Imbue terra (resistance), aimed at the ally target. Self > Aegis would
#| # ward the fae itself, since castlelib:cast's self part is the caster. PROVISIONAL(c4a-ward): potency 1, duration 2.
#| w(f'data/{NS}/castlelib/mob_spell/fae_ward.json', spell('instant', n('projectile', children=[
#|     {'part': 'thaumaturge:imbue', 'aspect': 'thaumaturge:terra', 'settings': {'potency': 1, 'duration': 2}}])))
#|
#| # PROVISIONAL(c4a-hand): hand MAIN until Castle Lib has an instrument hand.
#| w(f'data/{NS}/castlelib/casting_kit/{NAME}.json', {
#|     'entities': f'{NS}:{NAME}',
#|     'tier': 'thaumaturge:focus_1',
#|     'capacity': CAPACITY,
#|     'loadout': {},
#|     'moves': [
#|         {'id': 'bolt', 'type': 'castlelib:cast', 'preset': f'{NS}:fae_bolt', 'hand': 'main', 'max_range': 16, 'cooldown': 40},
#|         {'id': 'ward', 'type': 'castlelib:cast', 'preset': f'{NS}:fae_ward', 'hand': 'main', 'max_range': 16, 'cooldown': 40},
#|     ],
#| })
#|
#| spawn_egg_model(NAME)
#| # part 2: the creative-only caravan item (PROVISIONAL(c4a-qa-item)): the vanilla iron bars texture by reference, no new art
#| w(f'assets/{NS}/models/item/fae_caravan_spawner.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'minecraft:block/iron_bars'}})
#| add_entity_aspects(NAME, [('victus', 10), ('auram', 10), ('praecantatio', 5)])
#| w(f'data/{NS}/thaumaturge/scan/{NAME}.json', {'entities': [f'{NS}:{NAME}'], 'key': f'{NS}:scanned/{NAME}'})
#| # The hint entry (hidden + autounlock, one stage); it gates nothing. Cell (-5, 9), beside the Bard's (-6, 9).
#| entry(NAME, -5, 9, f'{NS}:{NAME}_spawn_egg', ['thaumicconcilium:thaumaturges', f'{NS}:scanned/{NAME}'],
#|       [('victus', 3), ('auram', 3)], meta=['hidden'], complexity=1, stages=1, autounlock=True)
#| print('fae data written')
#|
#== END gen_c4a_fae

#== BEGIN gen_c4c_knot
#| """C4c parts 1 and 4: the Folk food tag (K1), the Tally Knot's textures, item models and model states, the Cut Thread.
#|
#| The object (part 4): a short loop of waxed thread, one silverwood bead on it, no metal. Seen at 16 x 16, the loop hangs from
#| the bead at the top; the bead is the only thing that carries light (the pale end of crystal_ordo, #d9e6ff when lit, the
#| spent grey #59607a when it rests). One icon per state, drawn with the art kit:
#|   tally_knot          ready (bead bright)            tally_knot_resting  the ten minutes between calls (bead dull)
#|   tally_knot_frayed   thread parted at one point     cut_thread          a cut loop, no bead (a keepsake, a second item)
#|   cue frames (shown while a cue is younger than 20 ticks, see client/KnotClient):
#|   tally_knot_lit      answered: the bead lights, a little glow
#|   tally_knot_gutter   thin land: the bead dim, a spark below it
#|   tally_knot_pull_left / _right  cult near: the loop pulled out sideways, bead dark
#|   tally_knot_slack    nothing to give: the bead slipped to the bottom of a slack loop; no light anywhere in this frame
#| The model state is the item property thaumicconcilium:knot (client/KnotClient): 0 ready, 0.1 resting, 0.2 frayed,
#| 0.5 lit, 0.6 gutter, 0.7 pull left, 0.8 pull right, 0.9 slack. Overrides are listed in ascending threshold order.
#| Run from the module root: python -I tools/gen_c4c_knot.py (also run by gen_all.py)."""
#| import sys, os
#| HERE = os.path.dirname(os.path.abspath(__file__))
#| sys.path.insert(0, HERE)
#| sys.path.insert(0, os.path.abspath(os.path.join(HERE, '..', '..', '..', 'tools', 'art-style')))
#| from genlib import *
#| import artkit
#| from artkit import Sprite, ramp, tone
#|
#| # K1 (user, 2026-12-03): sweet foods. The wild fae's own foods join it when the trades (G3/G4) are built.
#| w(f'data/{NS}/tags/item/folk_food.json', {'replace': False, 'values': [
#|     'minecraft:sweet_berries', 'minecraft:glow_berries', 'minecraft:honey_bottle', 'minecraft:cookie']})
#|
#| # ---------------------------------------------------------------- materials (the knot's own, shared by every frame)
#| artkit.MATERIALS['waxed_thread'] = ramp('a68c60', shift=10, spread=0.75)   # dull warm, waxed
#| artkit.MATERIALS['bead_spent'] = ramp('59607a', shift=12, spread=0.8)      # the dull bead: the "spent" grey of the fae palette
#| artkit.MATERIALS['bead_dark'] = ramp('3d4155', shift=10, spread=0.7)       # a bead with no light in it
#|
#|
#| def blank():
#|     return [['.'] * 16 for _ in range(16)]
#|
#|
#| def ring(g, cx, cy, rx, ry, ch='T', thick=1.55):
#|     """An elliptical loop of thread, about `thick` pixels wide."""
#|     for y in range(16):
#|         for x in range(16):
#|             dx, dy = (x - cx) / rx, (y - cy) / ry
#|             d = (dx * dx + dy * dy) ** 0.5
#|             if abs(d - 1.0) * min(rx, ry) <= thick / 2:
#|                 g[y][x] = ch
#|
#|
#| def line(g, x0, y0, x1, y1, ch='T'):
#|     n = max(abs(x1 - x0), abs(y1 - y0), 1)
#|     for i in range(n + 1):
#|         x = round(x0 + (x1 - x0) * i / n)
#|         y = round(y0 + (y1 - y0) * i / n)
#|         if 0 <= x < 16 and 0 <= y < 16:
#|             g[y][x] = ch
#|
#|
#| def bead(g, x, y, ch='B'):
#|     """A round bead, 5 wide and 4 high, its corners trimmed; (x, y) is the top left."""
#|     for dy in range(4):
#|         for dx in range(5):
#|             if dy in (1, 2) or dx in (1, 2, 3):
#|                 if 0 <= y + dy < 16 and 0 <= x + dx < 16:
#|                     g[y + dy][x + dx] = ch
#|
#|
#| def rows(g):
#|     return [''.join(r) for r in g]
#|
#|
#| def sprite(g, bead_mat, seed=3):
#|     return Sprite(rows(g), {'T': 'waxed_thread', 'B': bead_mat}, grain=0.09, seed=seed)
#|
#|
#| def hang():
#|     """The loop hanging from its bead (ready, resting, lit, gutter, frayed share it)."""
#|     g = blank()
#|     ring(g, 7.5, 8.6, 4.4, 5.2)
#|     # the two ends of the tie, hanging from the lower right
#|     line(g, 10, 12, 11, 14)
#|     line(g, 9, 13, 9, 15)
#|     return g
#|
#|
#| def finish_bright(s):
#|     # a pale glint on the lit side of the bead, from crystal_ordo's light end
#|     s.detail(6, 3, tone('crystal_ordo', 5)).detail(7, 3, tone('crystal_ordo', 4)).detail(6, 4, tone('crystal_ordo', 4))
#|     return s
#|
#|
#| OUT = f'assets/{NS}/textures/item'
#| SPRITES = {}
#|
#| # ready: bead bright pale
#| g = hang(); bead(g, 6, 2); SPRITES['tally_knot'] = finish_bright(sprite(g, 'silverwood'))
#| # resting: the same, the bead dull
#| g = hang(); bead(g, 6, 2); SPRITES['tally_knot_resting'] = sprite(g, 'bead_spent').detail(7, 3, tone('bead_spent', 4))   # one dull glint: a bead, not a pebble
#| # frayed: the thread parted on the right, loose fibres at the break, bead dull
#| g = hang(); bead(g, 6, 2)
#| for y in (7, 8, 9):
#|     for x in (11, 12, 13):
#|         g[y][x] = '.'
#| s = sprite(g, 'bead_spent')
#| s.detail(10, 7, tone('waxed_thread', 3)).detail(11, 6, tone('waxed_thread', 4)).detail(10, 10, tone('waxed_thread', 2)).detail(12, 11, tone('waxed_thread', 3))
#| SPRITES['tally_knot_frayed'] = s
#| # cut thread: a loop cut open at the top, no bead, the cut ends splayed and pale
#| g = blank(); ring(g, 7.5, 8.4, 4.8, 5.4, thick=2.2)
#| for y in (2, 3, 4):
#|     for x in (6, 7, 8, 9):
#|         g[y][x] = '.'
#| line(g, 10, 12, 11, 14); line(g, 9, 13, 9, 15)
#| s = sprite(g, 'bead_spent', seed=5)
#| s.detail(5, 3, tone('waxed_thread', 5)).detail(10, 3, tone('waxed_thread', 5)).detail(4, 2, tone('waxed_thread', 4)).detail(11, 2, tone('waxed_thread', 4))
#| SPRITES['cut_thread'] = s
#| # lit (cue: answered): the bead is crystal_ordo's pale end, with a little glow
#| g = hang(); bead(g, 6, 2); s = sprite(g, 'crystal_ordo').halo('crystal_ordo', alpha=90, reach=1)
#| SPRITES['tally_knot_lit'] = s
#| # gutter (cue: thin land): the bead dim, a spark below it inside the loop
#| g = hang(); bead(g, 6, 2); s = sprite(g, 'bead_spent')
#| s.detail(7, 6, tone('crystal_ordo', 5)).detail(8, 6, tone('crystal_ordo', 3)).detail(7, 7, tone('crystal_ordo', 2))
#| SPRITES['tally_knot_gutter'] = s
#| # pull left / right (cue: cult near): the loop pulled out sideways toward the cult, the bead dark
#| for side, sx in (('left', 1), ('right', -1)):
#|     # drawn pulled to the left (the bead at the hand end, right); the right-hand frame is its mirror
#|     g = blank()
#|     ring(g, 6.0, 8.0, 5.2, 3.4)
#|     bead(g, 11, 6)
#|     if sx < 0:
#|         g = [row[::-1] for row in g]
#|     SPRITES[f'tally_knot_pull_{side}'] = sprite(g, 'bead_dark', seed=7)
#| # slack (cue: nothing to give): the bead slipped to the bottom of a slack, sagging loop; dark, no light at all
#| g = blank(); ring(g, 7.5, 7.0, 5.8, 3.4)
#| bead(g, 5, 8)
#| SPRITES['tally_knot_slack'] = sprite(g, 'bead_dark', seed=9)
#|
#| for name, sp in SPRITES.items():
#|     sp.save(os.path.join(ROOT, OUT, name + '.png'))
#|
#| # ---------------------------------------------------------------- models
#| CUE_MODELS = {  # property value -> model suffix (ascending: the last override whose threshold is reached wins)
#|     0.1: 'resting', 0.2: 'frayed', 0.5: 'lit', 0.6: 'gutter', 0.7: 'pull_left', 0.8: 'pull_right', 0.9: 'slack'}
#| # How the knot is held (lq-247: with the stock flat-item hold only the bead was in the own view, a grey lump, and from
#| # outside the loop lay flat across the fist). A person holds a loop of thread pinched at the bead and lets it hang:
#| #   own view: the whole loop, small, low at the edge of the view, turned to face the eye, the bead on top;
#| #   from outside: the bead at the fist, the loop hanging below it and facing ahead (in the hand's frame +y is ahead of
#| #   the fist and +z is up the arm, so a quarter turn about x stands the sprite up).
#| # The left hand mirrors the right. Every state's model carries the same hold, so a cue frame does not jump.
#| HOLD = {
#|     'firstperson_righthand': {'rotation': [0, -45, 6], 'translation': [0.5, 4.3, 0], 'scale': [0.32, 0.32, 0.32]},
#|     'firstperson_lefthand': {'rotation': [0, -45, 6], 'translation': [0.5, 4.3, 0], 'scale': [0.32, 0.32, 0.32]},
#|     'thirdperson_righthand': {'rotation': [90, 0, 0], 'translation': [0, 1.5, -2.6], 'scale': [0.45, 0.45, 0.45]},
#|     'thirdperson_lefthand': {'rotation': [90, 0, 0], 'translation': [0, 1.5, -2.6], 'scale': [0.45, 0.45, 0.45]},
#| }
#| for name in SPRITES:
#|     if name == 'cut_thread':
#|         continue
#|     w(f'assets/{NS}/models/item/{name}.json' if name != 'tally_knot' else f'assets/{NS}/models/item/tally_knot.json',
#|       {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'{NS}:item/{name}'}, 'display': HOLD,
#|        **({'overrides': [{'predicate': {f'{NS}:knot': v}, 'model': f'{NS}:item/tally_knot_{suffix}'}
#|                          for v, suffix in sorted(CUE_MODELS.items())]} if name == 'tally_knot' else {})})
#| w(f'assets/{NS}/models/item/cut_thread.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'{NS}:item/cut_thread'}})
#| # ---------------------------------------------------------------- sounds.json (read-modify-write; the ogg files come from gen_c4c_knot_sounds.py)
#| sj = r(f'assets/{NS}/sounds.json')
#| for snd in ('knot_answer', 'knot_thin', 'knot_cult', 'knot_empty'):
#|     sj[snd] = {'subtitle': f'subtitles.{NS}.{snd}', 'sounds': [{'name': f'{NS}:{snd}', 'stream': False}]}
#| w(f'assets/{NS}/sounds.json', sj)
#| print('c4c knot data written')
#|
#== END gen_c4c_knot

#== BEGIN gen_c4b_cart_art
#| """C4b look 2: the gibbet cart (model layout and textures).
#|
#|     python -I mods/thaumic-concilium/tools/gen_c4b_cart_art.py <workspace root>
#|
#| Transcribes `cart_gibbet` and `_bed` of docs/concepts/fae/gen/figures.py (the sketch: pixels, 16 a block, y up, front = +z, the pole
#| at +z) box by box. It writes three things from the one box list below:
#|   * src/main/java/.../client/mob/GibbetCartParts.java : the generated part tree (LayerDefinition), parts named for the states;
#|   * textures/entity/gibbet_cart.png      : the base atlas (one slot per distinct material and size, shelf packed);
#|   * textures/entity/gibbet_cart_glow.png : the same layout, only the lit boxes (the lantern, the jar), drawn with RenderType.eyes.
#| The object: a cult's gibbet cart, seasoned timber bed on plank wheels with iron straps, an oak-and-iron post with a brace and a lantern
#| on a hook, a crimson pennant with the gold ring, a round iron cage under a brass rim hung by a chain, a glass jar of vis beneath it.
#|
#| Space: the sketch's (x, y up, z front) are the entity's local space; the model part space is vanilla's (x, y down from 24, z), the
#| renderer turns it with scale(-1,-1,1) after the 180 degree yaw turn, so x_model = x, y_model = 24 - y, z_model = -z, and a sketch
#| rotation (rx, ry, rz) is (rx, -ry, -rz) in the part. A part that turns about q and then moves by v sits at q + v with its cubes
#| relative to q. Fractional sizes are an int box plus a CubeDeformation, so the unwrap is whole pixels. No pixel is taken from any other mod.
#| """
#| import math
#| import os
#| import sys
#|
#| ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
#| sys.path.insert(0, os.path.join(ROOT, 'tools', 'art-style'))
#| from artkit import MATERIALS
#| from pngio import write_png
#|
#| MOD = os.path.join(ROOT, 'mods', 'interstice', 'src', 'main')
#| OUT = os.path.join(MOD, 'resources', 'packs', 'concilium_assets', 'assets', 'interstice', 'textures', 'entity')
#| JAVA = os.path.join(MOD, 'java', 'dev', 'movingcastle', 'interstice', 'ports', 'concilium', 'client', 'mob', 'GibbetCartParts.java')
#|
#|
#| def hexc(s):
#|     return (int(s[1:3], 16), int(s[3:5], 16), int(s[5:7], 16), 255)
#|
#|
#| def grime(c, k):
#|     return (round(c[0] * k + 52 * (1 - k)), round(c[1] * k + 46 * (1 - k)), round(c[2] * k + 42 * (1 - k)), 255)
#|
#|
#| def pad(r):
#|     r = list(r)
#|     while len(r) < 6:
#|         r.append(r[-1])
#|     return r
#|
#|
#| def scaled(c):
#|     return [tuple(max(0, min(255, round(v * f))) for v in c[:3]) + (255,) for f in (0.45, 0.62, 0.8, 1.0, 1.12, 1.25)]
#|
#|
#| RED = pad(hexc(c) for c in ("#150201", "#4e281a", "#832027", "#8c252c", "#95272e"))
#| CGOLD = pad(hexc(c) for c in ("#aa7a02", "#c78312", "#ce932e", "#d6af39"))
#| CIRON = pad(hexc(c) for c in ("#0c0c0c", "#1a1a1a", "#1e1e20", "#2a2a2e", "#48484e"))
#| VIS = hexc("#d9e6ff")
#| GLASS_OFF = hexc("#3a4048")
#|
#| # material: (ramp, base tone, grain)
#| MAT = {
#|     'TIMBER': ([grime(c, 0.8) for c in MATERIALS['seasoned_timber']], 2, 0.10),
#|     'TIMBER_D': ([grime(c, 0.75) for c in MATERIALS['seasoned_timber']], 1, 0.10),
#|     'OAK': ([grime(c, 0.7) for c in MATERIALS['hewn_oak']], 1, 0.12),
#|     'BRASS': ([grime(c, 0.85) for c in MATERIALS['brass']], 3, 0.06),
#|     'BRASS_D': ([grime(c, 0.85) for c in MATERIALS['brass']], 2, 0.06),
#|     'CIRON2': (CIRON, 2, 0.08),
#|     'CIRON3': (CIRON, 3, 0.08),
#|     'CIRON4': (CIRON, 4, 0.08),
#|     'RED2': (RED, 2, 0.10),
#|     'RED1': (RED, 1, 0.10),
#|     'CGOLD2': (CGOLD, 2, 0.0),
#|     'CGOLD1': (CGOLD, 1, 0.0),
#|     'RAG': ([grime(c, 0.7) for c in MATERIALS['burlap']], 2, 0.18),
#|     'RAG_D': ([grime(c, 0.7) for c in MATERIALS['burlap']], 1, 0.18),
#|     'EMBER': (MATERIALS['ember'], 4, 0.05),
#|     'VISJ': (scaled(VIS), 3, 0.03),
#|     'GLASS_OFF': (scaled(GLASS_OFF), 3, 0.05),
#| }
#| SHADE = {'top': 1, 'front': 0, 'right': 0, 'left': -1, 'back': -1, 'bottom': -2}
#|
#|
#| def noise(x, y, seed):
#|     n = (x * 73856093) ^ (y * 19349663) ^ (seed * 83492791)
#|     return ((n >> 7) & 0xff) / 255.0
#|
#|
#| # ---------------------------------------------------------------- the part tree
#| class P:
#|     def __init__(self, name, q=(0, 0, 0), rot=(0, 0, 0), move=(0, 0, 0)):
#|         self.name, self.q, self.rot, self.move = name, q, rot, move
#|         self.boxes, self.kids = [], []
#|
#|     def box(self, at, size, mat, lit=False):
#|         self.boxes.append((at, size, mat, lit))
#|         return self
#|
#|     def kid(self, p):
#|         self.kids.append(p)
#|         return p
#|
#|
#| root = P('root')
#|
#|
#| def add(parent, name, **kw):
#|     return parent.kid(P(name, **kw))
#|
#|
#| # --- fixed: the bed, clutter, pole, straps, axle
#| fixed = add(root, 'fixed')
#| for x in (-18, 15):
#|     wheel = add(root, 'wheel_%s' % ('l' if x < 0 else 'r'), q=(x, 11, 0))
#|     # A round plank wheel (lq-247). Eight planks, each as long as the wheel is wide and 2 R tan(pi/16) broad, turned in steps
#|     # of 22.5 degrees: together they are a regular 16-sided disc whose corners stand only 2 percent proud of its flats.
#|     # (Before: eight full SQUARES turned in steps of 11.25 degrees. A square's corners reach 1.41 R, so the rim had 32 teeth
#|     # nearly 4 pixels deep and the wheel read as a gear.) Each plank is a hair thicker than the next one, so their faces
#|     # never share a plane (no flicker) and the upright plank lies on top.
#|     R = 9.2
#|     BROAD = 2 * R * math.tan(math.pi / 16)
#|     for i in range(8):
#|         lift = 0.012 * (7 - i)
#|         add(wheel, 'slab%d' % i, q=(x, 11, 0), rot=(i * 22.5, 0, 0)).box(
#|             (x - lift, 11 - R, -BROAD / 2), (3 + 2 * lift, 2 * R, BROAD), 'TIMBER_D')
#|     for k, a in enumerate((0, 45)):
#|         add(wheel, 'strap%d' % k, q=(x, 11, 0), rot=(a * 2, 0, 0)).box((x - 0.3 if x < 0 else x + 2.8, 10, -8), (0.5, 2, 16), 'CIRON3')
#|     wheel.box((x - 0.6 if x < 0 else x + 2.6, 8.5, -2.5), (1, 5, 5), 'CIRON4')   # the hub cap: on the wheel, it turns with it
#| fixed.box((-16, 10, -1), (32, 2, 2), 'CIRON3')
#| fixed.box((-13, 13, -20), (26, 3, 40), 'TIMBER')
#| for z in (-20.3, 19.3):
#|     fixed.box((-13.4, 12.6, z), (26.8, 3.8, 1), 'CIRON3')
#| fixed.box((-1.75, 12.5, 19.6), (3.5, 3, 1.4), 'CIRON4')                # the pole's hinge on the bed's front band
#| # The pole (lq-247, the user: "make sure the cart's handles read as attached to the ravager"): hinged at the bed's front, 18 pixels to
#| # the iron ring that hangs from the ravager's girth strap (gen_c4b_ravager_gear_art.py; the ring is 38 pixels ahead of the axle when
#| # the cart is 2.5 blocks behind), with an iron pin through the ring. The renderer turns and stretches it to the ring (CartRide.pole).
#| pole = add(root, 'pole', q=(0, 14, 20))
#| pole.box((-1, 13, 20), (2, 2, 18), 'TIMBER_D')
#| pole.box((-0.75, 12.85, 37.0), (1.5, 1.5, 2.5), 'CIRON4')
#| for (x, z, w, d, hgt), m in zip(((-11, 9, 7, 8, 6), (4, 10, 6, 6, 5), (-10, -19, 6, 5, 4)), ('RAG_D', 'OAK', 'RAG')):
#|     fixed.box((x, 16, z), (w, hgt, d), m)                            # two sacks and a crate (the first thing to drop)
#|
#| # --- jar: lit (closed), dark (opened), broken stub (smashed); the brass caps stay with the first two
#| add(root, 'jar_lit').box((-2.5, 16, -2.5), (5, 7, 5), 'VISJ', True)
#| add(root, 'jar_dark').box((-2.5, 16, -2.5), (5, 7, 5), 'GLASS_OFF')
#| caps = add(root, 'jar_caps')
#| caps.box((-2.9, 23, -2.9), (5.8, 1.4, 5.8), 'BRASS')
#| caps.box((-2.9, 15.7, -2.9), (5.8, 0.9, 5.8), 'BRASS_D')
#| broken = add(root, 'jar_broken')
#| broken.box((-2.5, 16, -2.5), (5, 2, 5), 'GLASS_OFF')
#| broken.box((3, 16, -1.5), (2, 0.6, 1.5), 'GLASS_OFF')
#|
#| # --- the post: turns about its foot (the smashed cart leans it); arm full or stub, brace, hook, lantern, the chain left hanging
#| mast = add(root, 'mast', q=(0, 16, -16))
#| mast.box((-1.5, 16, -17.5), (3, 38, 3), 'TIMBER_D')
#| mast.box((-2, 16, -18), (4, 3, 4), 'CIRON3')
#| add(mast, 'arm_full', q=(0, 16, -16)).box((-1.5, 51, -17.5), (3, 3, 26), 'TIMBER')
#| add(mast, 'arm_stub', q=(0, 16, -16)).box((-1.5, 51, -17.5), (3, 3, 8), 'TIMBER')
#| add(mast, 'brace', q=(0, 41, -14.5), rot=(-45, 0, 0)).box((-1, 40, -14.5), (2, 2, 15), 'TIMBER_D')
#| mast.box((-2.4, 44, -18.6), (1, 3.2, 1), 'CIRON3')
#| add(mast, 'lantern', q=(0, 16, -16)).box((-3.4, 40.6, -19.2), (2, 3.2, 2), 'EMBER', True)
#| add(mast, 'chain_stub', q=(0, 16, -16)).box((-0.5, 47, -10.5), (1, 6, 1), 'CIRON4')
#|
#| # --- the pennant on the arm's tip (full cart only); the cult's ring in four gold bits on both faces
#| pen = add(root, 'pennant')
#| pen.box((-0.4, 43, 8.6), (0.8, 10, 6), 'RED2')
#| pen.box((-0.5, 42.4, 8.6), (1, 0.8, 6), 'CGOLD1')
#| pen.box((-0.5, 23, -0.5), (1, 1.4, 1), 'BRASS_D')                    # the chain's eye on the bed, under the cage
#| for fx in (-0.7, 0.4):
#|     for dy, dz, h, w in ((0, 0, 1, 4), (3, 0, 1, 4), (1, 0, 2, 1), (1, 3, 2, 1)):
#|         pen.box((fx, 46 + dy, 9.6 + dz), (0.3, h, w), 'CGOLD2')
#|
#|
#| # --- the cage: round in plan, twelve bars on a 14 x 14 floor, brass rim, two-step cap
#| RING = [(-6.5, -2.5), (-6.5, 1.5), (5.5, -2.5), (5.5, 1.5), (-2.5, -6.5), (1.5, -6.5), (-2.5, 5.5), (1.5, 5.5),
#|         (-5.2, -5.2), (4.2, -5.2), (-5.2, 4.2), (4.2, 4.2)]
#| DOOR = (5, 4)
#|
#|
#| def cage_body(c, door_bars):
#|     for i, (x, z) in enumerate(RING):
#|         if i in DOOR and not door_bars:
#|             continue
#|         c.box((x, 2, z), (1, 14, 1), 'CIRON4')
#|     c.box((-7, 16, -7), (14, 1.5, 14), 'BRASS_D')
#|     c.box((-5, 17.5, -5), (10, 2, 10), 'CIRON3')
#|     c.box((-2, 19.5, -2), (4, 1.5, 4), 'BRASS')
#|
#|
#| hang = add(root, 'hang', q=(0, 51, 0))                                # sways; the cage and its chain hang from here
#| hang.box((-0.5, 45, -0.5), (1, 6, 1), 'CIRON4')
#| cage = add(hang, 'cage', q=(0, 0, 0), move=(0, 24, 0))
#| cage_body(cage, True)
#| add(cage, 'floor_solid').box((-7, 0, -7), (14, 2, 14), 'CIRON3')
#| frame = add(cage, 'frame')
#| for x, z, w, d in ((-7, -7, 14, 1.4), (-7, 5.6, 14, 1.4), (-7, -7, 1.4, 14), (5.6, -7, 1.4, 14)):
#|     frame.box((x, 0.6, z), (w, 1.4, d), 'CIRON3')
#| trap = add(cage, 'trap', q=(0, 1.2, -7), rot=(80, 0, 0))               # the floor hangs from its rear hinge (O1, the user's answer)
#| trap.box((-7, 0, -7), (14, 1.6, 14), 'CIRON3')
#| trap.box((-1, -0.6, 4.4), (2, 0.8, 2.4), 'BRASS')
#| latch = add(cage, 'latch')
#| latch.box((-2.5, 8, -7), (5, 1.2, 1), 'BRASS')
#| latch.box((-2.5, 2, -6.9), (5, 1, 1), 'CIRON3')
#| latch.box((-2.5, 15, -6.9), (5, 1, 1), 'CIRON3')
#|
#| # --- smashed: the cage burst on the ground beside the cart, loose bars, a pole piece, a scrap of the pennant
#| burst = add(root, 'burst', q=(0, 0, 0), rot=(0, 30, 78), move=(-27, 7, -22))
#| cage_body(burst, False)
#| burst.box((-7, 0, -7), (14, 2, 14), 'CIRON3')
#| ruin = add(root, 'ruin')
#| add(ruin, 'bar_a', q=(-40, 0, -8), rot=(0, 40, 0)).box((-40, 0, -8), (1, 1, 15), 'CIRON4')
#| add(ruin, 'bar_b', q=(-30, 0, 16), rot=(0, -65, 0)).box((-30, 0, 16), (1, 1, 13), 'CIRON4')
#| add(ruin, 'pole_piece', q=(0, 0, 12), rot=(0, 70, 0), move=(14, 0, 4)).box((-1.5, 0, 12), (3, 3, 17), 'TIMBER')
#| add(ruin, 'rag', q=(18, 0, -6), rot=(0, 25, 0)).box((18, 0, -6), (0.8, 0.8, 9), 'RED2')
#|
#|
#| # ---------------------------------------------------------------- the atlas
#| def isz(v):
#|     return max(1, int(round(v)))
#|
#|
#| slots = {}          # key -> [u, v, w, h]
#|
#|
#| def key_of(box):
#|     at, size, mat, lit = box
#|     return (mat, lit, isz(size[0]), isz(size[1]), isz(size[2]))
#|
#|
#| def collect(p):
#|     for b in p.boxes:
#|         slots.setdefault(key_of(b), None)
#|     for k in p.kids:
#|         collect(k)
#|
#|
#| collect(root)
#| TEX_W = 256
#| order = sorted(slots, key=lambda k: (-(k[3] + k[4]), k))
#| x = y = shelf = 0
#| for k in order:
#|     w, h = 2 * (k[4] + k[2]), k[4] + k[3]
#|     if x + w > TEX_W:
#|         x, y, shelf = 0, y + shelf, 0
#|     slots[k] = (x, y, w, h)
#|     x += w
#|     shelf = max(shelf, h)
#| TEX_H = ((y + shelf + 15) // 16) * 16
#|
#|
#| def paint(px, key, u, v, glow, seed):
#|     mat, lit, dx, dy, dz = key
#|     ramp, tone, grain = MAT[mat]
#|
#|     def put(xx, yy, face):
#|         if glow:
#|             f = {'top': 1.0, 'front': 0.96, 'right': 0.96, 'left': 0.9, 'back': 0.9, 'bottom': 0.85}[face]
#|             c = VIS if mat == 'VISJ' else ramp[min(5, tone + 1)]
#|             px[yy * TEX_W + xx] = tuple(round(a * f) for a in c[:3]) + (255,)
#|             return
#|         t = tone + SHADE[face]
#|         r = noise(xx, yy, seed)
#|         if r < grain:
#|             t -= 1
#|         elif r > 1 - grain:
#|             t += 1
#|         px[yy * TEX_W + xx] = ramp[max(0, min(5, t))]
#|     for j in range(dz):
#|         for a in range(dx):
#|             put(u + dz + a, v + j, 'top')
#|             put(u + dz + dx + a, v + j, 'bottom')
#|     for j in range(dy):
#|         for a in range(dz):
#|             put(u + a, v + dz + j, 'right')
#|             put(u + dz + dx + a, v + dz + j, 'left')
#|         for a in range(dx):
#|             put(u + dz + a, v + dz + j, 'front')
#|             put(u + 2 * dz + dx + a, v + dz + j, 'back')
#|
#|
#| base = [(0, 0, 0, 0)] * (TEX_W * TEX_H)
#| glow = [(0, 0, 0, 0)] * (TEX_W * TEX_H)
#| for n, k in enumerate(order):
#|     u, v, _, _ = slots[k]
#|     paint(base, k, u, v, False, n + 1)
#|     if k[1]:
#|         paint(glow, k, u, v, True, n + 1)
#| write_png(os.path.join(OUT, 'gibbet_cart.png'), TEX_W, TEX_H, base)
#| write_png(os.path.join(OUT, 'gibbet_cart_glow.png'), TEX_W, TEX_H, glow)
#|
#|
#| # ---------------------------------------------------------------- the Java
#| def f(v):
#|     s = ('%.4f' % v).rstrip('0').rstrip('.')
#|     return (s if s not in ('', '-0') else '0') + 'F'
#|
#|
#| def vec(d):
#|     return (d[0], -d[1], -d[2])
#|
#|
#| def java_part(p, parent_q, parent_name, depth, lines, counter, absolute):
#|     q = p.q
#|     org = tuple(q[i] + p.move[i] for i in range(3))
#|     if absolute:
#|         pos = (org[0], 24 - org[1], -org[2])
#|     else:
#|         pos = vec(tuple(org[i] - parent_q[i] for i in range(3)))
#|     rot = tuple(math.radians(v) for v in (p.rot[0], -p.rot[1], -p.rot[2]))
#|     var = 'p%d' % counter[0]
#|     counter[0] += 1
#|     cubes = ''
#|     for at, size, mat, lit in p.boxes:
#|         k = key_of((at, size, mat, lit))
#|         u, v, _, _ = slots[k]
#|         ints = (k[2], k[3], k[4])
#|         grow = [(size[i] - ints[i]) / 2.0 for i in range(3)]
#|         rel = (at[0] - q[0], at[1] - q[1], at[2] - q[2])
#|         x0 = rel[0]
#|         y0 = -(rel[1] + size[1])
#|         z0 = -(rel[2] + size[2])
#|         cubes += '\n                .texOffs(%d, %d).addBox(%s, %s, %s, %s, %s, %s, new CubeDeformation(%s, %s, %s))' % (
#|             u, v, f(x0 + grow[0]), f(y0 + grow[1]), f(z0 + grow[2]), f(ints[0]), f(ints[1]), f(ints[2]), f(grow[0]), f(grow[1]), f(grow[2]))
#|     pad_ = '        '
#|     lines.append('%sPartDefinition %s = %s.addOrReplaceChild("%s", CubeListBuilder.create()%s,\n%s        PartPose.offsetAndRotation(%s, %s, %s, %s, %s, %s));'
#|                  % (pad_, var, parent_name, p.name, cubes, pad_, f(pos[0]), f(pos[1]), f(pos[2]), f(rot[0]), f(rot[1]), f(rot[2])))
#|     for k in p.kids:
#|         java_part(k, q, var, depth + 1, lines, counter, False)
#|
#|
#| lines = []
#| counter = [0]
#| for top in root.kids:
#|     java_part(top, (0, 0, 0), 'root', 0, lines, counter, True)
#|
#| src = '''package dev.movingcastle.interstice.ports.concilium.client.mob;
#|
#| import net.minecraft.client.model.geom.builders.CubeDeformation;
#| import net.minecraft.client.model.geom.builders.CubeListBuilder;
#| import net.minecraft.client.model.geom.builders.LayerDefinition;
#| import net.minecraft.client.model.geom.builders.MeshDefinition;
#| import net.minecraft.client.model.geom.PartPose;
#| import net.minecraft.client.model.geom.builders.PartDefinition;
#|
#| /**
#|  * GENERATED by {@code tools/gen_c4b_cart_art.py} (the gibbet cart, C4b look 2): do not edit; change the generator. The parts the renderer
#|  * switches by state are the root's children: jar_lit, jar_dark, jar_caps, jar_broken, mast (arm_full, arm_stub, chain_stub), hang (cage:
#|  * floor_solid, frame, trap, latch), pennant, burst, ruin. Texture %dx%d.
#|  */
#| final class GibbetCartParts {
#|     static final int TEX_W = %d;
#|     static final int TEX_H = %d;
#|
#|     private GibbetCartParts() {
#|     }
#|
#|     static LayerDefinition create() {
#|         MeshDefinition mesh = new MeshDefinition();
#|         PartDefinition root = mesh.getRoot();
#| %s
#|         return LayerDefinition.create(mesh, TEX_W, TEX_H);
#|     }
#| }
#| ''' % (TEX_W, TEX_H, TEX_W, TEX_H, '\n'.join(lines))
#| os.makedirs(os.path.dirname(JAVA), exist_ok=True)
#| with open(JAVA, 'w', newline='\n') as fh:
#|     fh.write(src)
#| print('gibbet cart: %d slots, atlas %dx%d, %d parts' % (len(slots), TEX_W, TEX_H, counter[0]))
#|
#== END gen_c4b_cart_art

#== BEGIN gen_c4b_ravager_gear_art
#| """C4b look 4: the caravan ravager's cult gear (model layout and texture).
#|
#|     python -I mods/thaumic-concilium/tools/gen_c4b_ravager_gear_art.py <workspace root>
#|
#| Writes, from the one box list below:
#|   * src/main/java/.../client/mob/RavagerGearParts.java : the generated part tree (LayerDefinition), two parts: `blanket` (in the
#|     ravager model's own space, the body does not animate) and `collar` (in the NECK part's local space: the layer turns the pose with the
#|     ravager's neck, which lunges when it bites);
#|   * textures/entity/ravager_gear.png : the atlas (one slot per distinct material and size, shelf packed).
#| The ravager's own model and texture stay vanilla. Coordinates are vanilla's model space (x, y DOWN from the 24 line, z with the ravager's
#| rear at +z); the body is x +-7, y -12..8, z -8..8 (torso) and x +-6, y -10..8, z 8..21 (rump); the neck pivots at (0, -7, 5.5).
#| Cult cloth red and dull gold from the Concilium palette (docs/concepts/fae/round2/NOTES.md); wrought iron from the art kit.
#| The cart is joined to the ravager by a girth strap with an iron ring under the belly (lq-247); the cart's pole is pinned through it.
#| The trace chains from the collar (second in the drop order) are not built: the cart's pole ends under the ravager's belly, 1 pixel under the body between
#| its front legs (the cart sits 2.5 blocks behind the ravager's origin, its pole 44 pixels forward of the cart), so a chain from the collar's
#| side cannot reach it without passing through a front leg or the flank. No pixel is taken from any other mod.
#| """
#| import os
#| import sys
#|
#| ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
#| sys.path.insert(0, os.path.join(ROOT, 'tools', 'art-style'))
#| from artkit import MATERIALS  # noqa: F401  (kit import keeps the style lint's source of truth in view)
#| from pngio import write_png
#|
#| MOD = os.path.join(ROOT, 'mods', 'interstice', 'src', 'main')
#| OUT = os.path.join(MOD, 'resources', 'packs', 'concilium_assets', 'assets', 'interstice', 'textures', 'entity')
#| JAVA = os.path.join(MOD, 'java', 'dev', 'movingcastle', 'interstice', 'ports', 'concilium', 'client', 'mob', 'RavagerGearParts.java')
#|
#|
#| def hexc(s):
#|     return (int(s[1:3], 16), int(s[3:5], 16), int(s[5:7], 16), 255)
#|
#|
#| def pad(r):
#|     r = list(r)
#|     while len(r) < 6:
#|         r.append(r[-1])
#|     return r
#|
#|
#| RED = pad(hexc(c) for c in ("#150201", "#4e281a", "#832027", "#8c252c", "#95272e"))
#| CGOLD = pad(hexc(c) for c in ("#aa7a02", "#c78312", "#ce932e", "#d6af39"))
#| CIRON = pad(hexc(c) for c in ("#0c0c0c", "#1a1a1a", "#1e1e20", "#2a2a2e", "#48484e"))
#|
#| # material: (ramp, base tone, grain)
#| MAT = {
#|     # The blanket's cloth (lq-247): both names sit on tone 3, so with the face shading the cloth runs #832027..#95272e and
#|     # only a stray grain pixel reaches #4e281a. At tones 2 and 1 the flanks' far faces fell to the ramp's #150201: nearly black.
#|     'RED2': (RED, 3, 0.10),
#|     'RED1': (RED, 3, 0.10),
#|     'CGOLD2': (CGOLD, 2, 0.0),
#|     'CIRON3': (CIRON, 3, 0.08),
#|     'CIRON4': (CIRON, 4, 0.08),
#|     'STRAP': (MATERIALS['leather'], 2, 0.10),
#| }
#| SHADE = {'top': 1, 'front': 0, 'right': 0, 'left': -1, 'back': -1, 'bottom': -2}
#|
#| # (part, (x, y, z), (dx, dy, dz), material); vanilla model space, see the header
#| BOXES = [
#|     # the blanket: over the torso and the rump, drapes down both flanks, a gold hem at their foot and along the front edge
#|     ('blanket', (-7.8, -12.9, -6.0), (15.6, 0.9, 14.0), 'RED2'),
#|     ('blanket', (-6.8, -10.9, 8.0), (13.6, 0.9, 13.8), 'RED2'),
#|     ('blanket', (7.0, -12.5, -6.0), (0.9, 11.0, 14.0), 'RED1'),
#|     ('blanket', (-7.9, -12.5, -6.0), (0.9, 11.0, 14.0), 'RED1'),
#|     ('blanket', (6.0, -10.5, 8.0), (0.9, 9.0, 13.8), 'RED1'),
#|     ('blanket', (-6.9, -10.5, 8.0), (0.9, 9.0, 13.8), 'RED1'),
#|     ('blanket', (6.95, -2.7, -6.0), (1.0, 1.2, 14.0), 'CGOLD2'),
#|     ('blanket', (-7.95, -2.7, -6.0), (1.0, 1.2, 14.0), 'CGOLD2'),
#|     ('blanket', (5.95, -2.7, 8.0), (1.0, 1.2, 13.8), 'CGOLD2'),
#|     ('blanket', (-6.95, -2.7, 8.0), (1.0, 1.2, 13.8), 'CGOLD2'),
#|     ('blanket', (-7.85, -13.0, -6.4), (15.7, 1.1, 0.9), 'CGOLD2'),
#|     # the girth strap (lq-247, the user: the cart must read as attached): dark leather round the chest just behind the front legs, over the
#|     # blanket and under the belly, a gold buckle on each flank below the hem, and under the belly an iron ring the cart's pole is pinned
#|     # through (the ring's hole is 12.5 to 14.7 pixels above the ground, 2.3 behind the ravager's middle: the pole's height and reach)
#|     ('blanket', (-8.3, -13.5, 1.0), (16.6, 0.6, 2.6), 'STRAP'),
#|     ('blanket', (7.9, -13.5, 1.0), (0.6, 22.0, 2.6), 'STRAP'),
#|     ('blanket', (-8.5, -13.5, 1.0), (0.6, 22.0, 2.6), 'STRAP'),
#|     ('blanket', (-8.5, 8.0, 1.0), (17.0, 0.6, 2.6), 'STRAP'),
#|     ('blanket', (8.4, 1.0, 1.3), (0.5, 2.5, 2.0), 'CGOLD2'),
#|     ('blanket', (-8.9, 1.0, 1.3), (0.5, 2.5, 2.0), 'CGOLD2'),
#|     ('blanket', (-2.0, 8.6, 1.8), (4.0, 0.7, 1.0), 'CIRON4'),
#|     ('blanket', (-2.0, 9.3, 1.8), (0.9, 2.2, 1.0), 'CIRON4'),
#|     ('blanket', (1.1, 9.3, 1.8), (0.9, 2.2, 1.0), 'CIRON4'),
#|     ('blanket', (-2.0, 11.5, 1.8), (4.0, 0.7, 1.0), 'CIRON4'),
#|     # the collar: an iron ring at the neck's base, behind the head (neck-local: world z -9..-6, y -12.8..8.8), with a stud each side
#|     ('collar', (-7.8, -5.8, -14.5), (15.6, 1.0, 3.0), 'CIRON3'),
#|     ('collar', (-7.8, 14.8, -14.5), (15.6, 1.0, 3.0), 'CIRON3'),
#|     ('collar', (6.8, -4.8, -14.5), (1.0, 19.6, 3.0), 'CIRON3'),
#|     ('collar', (-7.8, -4.8, -14.5), (1.0, 19.6, 3.0), 'CIRON3'),
#|     ('collar', (7.8, 3.6, -14.0), (0.5, 2.4, 2.0), 'CIRON4'),
#|     ('collar', (-8.3, 3.6, -14.0), (0.5, 2.4, 2.0), 'CIRON4'),
#| ]
#|
#|
#| def noise(x, y, seed):
#|     n = (x * 73856093) ^ (y * 19349663) ^ (seed * 83492791)
#|     return ((n >> 7) & 0xff) / 255.0
#|
#|
#| def isz(v):
#|     return max(1, int(round(v)))
#|
#|
#| def key_of(b):
#|     return (b[3], isz(b[2][0]), isz(b[2][1]), isz(b[2][2]))
#|
#|
#| slots = {}
#| for b in BOXES:
#|     slots.setdefault(key_of(b), None)
#| TEX_W = 128
#| order = sorted(slots, key=lambda k: (-(k[2] + k[3]), k))
#| x = y = shelf = 0
#| for k in order:
#|     w, h = 2 * (k[3] + k[1]), k[3] + k[2]
#|     if x + w > TEX_W:
#|         x, y, shelf = 0, y + shelf, 0
#|     slots[k] = (x, y, w, h)
#|     x += w
#|     shelf = max(shelf, h)
#| TEX_H = ((y + shelf + 15) // 16) * 16
#|
#|
#| def paint(px, key, u, v, seed):
#|     mat, dx, dy, dz = key
#|     ramp, tone, grain = MAT[mat]
#|
#|     def put(xx, yy, face):
#|         t = tone + SHADE[face]
#|         r = noise(xx, yy, seed)
#|         if r < grain:
#|             t -= 1
#|         elif r > 1 - grain:
#|             t += 1
#|         px[yy * TEX_W + xx] = ramp[max(0, min(5, t))]
#|     for j in range(dz):
#|         for a in range(dx):
#|             put(u + dz + a, v + j, 'top')
#|             put(u + dz + dx + a, v + j, 'bottom')
#|     for j in range(dy):
#|         for a in range(dz):
#|             put(u + a, v + dz + j, 'right')
#|             put(u + dz + dx + a, v + dz + j, 'left')
#|         for a in range(dx):
#|             put(u + dz + a, v + dz + j, 'front')
#|             put(u + 2 * dz + dx + a, v + dz + j, 'back')
#|
#|
#| base = [(0, 0, 0, 0)] * (TEX_W * TEX_H)
#| for n, k in enumerate(order):
#|     u, v, _, _ = slots[k]
#|     paint(base, k, u, v, n + 1)
#| os.makedirs(OUT, exist_ok=True)
#| write_png(os.path.join(OUT, 'ravager_gear.png'), TEX_W, TEX_H, base)
#|
#|
#| def f(v):
#|     s = ('%.4f' % v).rstrip('0').rstrip('.')
#|     return (s if s not in ('', '-0') else '0') + 'F'
#|
#|
#| lines = []
#| for part in ('blanket', 'collar'):
#|     cubes = ''
#|     for b in BOXES:
#|         if b[0] != part:
#|             continue
#|         k = key_of(b)
#|         u, v, _, _ = slots[k]
#|         at, size = b[1], b[2]
#|         ints = (k[1], k[2], k[3])
#|         grow = [(size[i] - ints[i]) / 2.0 for i in range(3)]
#|         cubes += '\n                .texOffs(%d, %d).addBox(%s, %s, %s, %s, %s, %s, new CubeDeformation(%s, %s, %s))' % (
#|             u, v, f(at[0] + grow[0]), f(at[1] + grow[1]), f(at[2] + grow[2]), f(ints[0]), f(ints[1]), f(ints[2]),
#|             f(grow[0]), f(grow[1]), f(grow[2]))
#|     lines.append('        root.addOrReplaceChild("%s", CubeListBuilder.create()%s,\n                PartPose.ZERO);' % (part, cubes))
#|
#| src = '''package dev.movingcastle.interstice.ports.concilium.client.mob;
#|
#| import net.minecraft.client.model.geom.PartPose;
#| import net.minecraft.client.model.geom.builders.CubeDeformation;
#| import net.minecraft.client.model.geom.builders.CubeListBuilder;
#| import net.minecraft.client.model.geom.builders.LayerDefinition;
#| import net.minecraft.client.model.geom.builders.MeshDefinition;
#| import net.minecraft.client.model.geom.builders.PartDefinition;
#|
#| /**
#|  * GENERATED by {@code tools/gen_c4b_ravager_gear_art.py} (the caravan ravager's cult gear, C4b look 4): do not edit; change the generator.
#|  * Two parts: {@code blanket} (vanilla ravager model space) and {@code collar} (the ravager's neck part's local space). Texture %dx%d.
#|  */
#| final class RavagerGearParts {
#|     static final int TEX_W = %d;
#|     static final int TEX_H = %d;
#|
#|     private RavagerGearParts() {
#|     }
#|
#|     static LayerDefinition create() {
#|         MeshDefinition mesh = new MeshDefinition();
#|         PartDefinition root = mesh.getRoot();
#| %s
#|         return LayerDefinition.create(mesh, TEX_W, TEX_H);
#|     }
#| }
#| ''' % (TEX_W, TEX_H, TEX_W, TEX_H, '\n'.join(lines))
#| with open(JAVA, 'w', newline='\n') as fh:
#|     fh.write(src)
#| print('ravager gear: %d slots, atlas %dx%d, %d boxes' % (len(slots), TEX_W, TEX_H, len(BOXES)))
#|
#== END gen_c4b_ravager_gear_art

#== BEGIN gen_c4b_fae_art
#| """C4b look 1: the Small Folk's skin (the wick) and its glow layer.
#|
#|     python -I mods/thaumic-concilium/tools/gen_c4b_fae_art.py <workspace root>
#|
#| Writes assets/thaumicconcilium/textures/entity/fae.png (64x64, base) and fae_glow.png (the same layout, only the chest slit,
#| drawn in the light colour; the renderer draws it with RenderType.eyes while the fae is lit). The base texture carries the
#| slit in its spent colour, so a fae with no light shows a dark grey-blue slit and the glow layer is skipped.
#|
#| The object: a captive of the crimson cult, a small grey-buff body (silverwood ramp, grimed toward brown-grey), a burlap rag
#| over the back and in two strips down the front leaving the one-pixel slit, an iron collar with a small gold tag, a broken
#| shackle on one ankle, black eyes and no mouth. The held things are our own boxes (client/mob/FaeModel.java; the UV boxes below
#| mirror it): a reed pipe with two dark bands and a pale bead, a bell chime of timber with three brass bells on hemp threads, a
#| jaw harp (iron fork, brass tongue). Palette: docs/concepts/fae/round2/NOTES.md. No pixel is taken from any other mod.
#| """
#| import os
#| import sys
#|
#| ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', '..'))
#| sys.path.insert(0, os.path.join(ROOT, 'tools', 'art-style'))
#| from artkit import MATERIALS
#| from pngio import write_png
#|
#| OUT = os.path.join(ROOT, 'mods', 'interstice', 'src', 'main', 'resources', 'packs', 'concilium_assets', 'assets', 'interstice', 'textures', 'entity')
#| W = H = 64
#|
#| LIGHT = (0xd9, 0xe6, 0xff, 255)   # the wellspring's light, lit
#| SPENT = (0x59, 0x60, 0x7a, 255)   # the same slit with no vis in it
#| INK = (18, 16, 22, 255)
#| IRON_HI = (0x48, 0x48, 0x4e, 255)
#|
#|
#| def grime(c, k):
#|     """Pull a colour toward a dull brown-grey: nothing on a captive is clean."""
#|     return (round(c[0] * k + 52 * (1 - k)), round(c[1] * k + 46 * (1 - k)), round(c[2] * k + 42 * (1 - k)), 255)
#|
#|
#| SKIN = [grime(c, 0.8) for c in MATERIALS['silverwood']]
#| RAG = [grime(c, 0.7) for c in MATERIALS['burlap']]
#| OAK = [grime(c, 0.85) for c in MATERIALS['hewn_oak']]
#| REED = [grime(c, 0.95) for c in MATERIALS['parchment']]   # pale straw: the one pale warm thing on the fae
#| HOLE = grime(MATERIALS['seasoned_timber'][0], 0.9)
#| TIMBER = [grime(c, 0.9) for c in MATERIALS['seasoned_timber']]
#| IRON = MATERIALS['wrought_iron']
#| CHAR = MATERIALS['char']
#| BRASS = MATERIALS['brass']
#| GOLD = MATERIALS['gold']
#| HEMP = MATERIALS['hemp']
#| BONE = MATERIALS['silverwood']
#|
#| # tone offset per face: light from the top left
#| SHADE = {'top': 1, 'front': 0, 'right': 0, 'left': -1, 'back': -1, 'bottom': -2}
#|
#|
#| def noise(x, y, seed):
#|     n = (x * 73856093) ^ (y * 19349663) ^ (seed * 83492791)
#|     return ((n >> 7) & 0xff) / 255.0
#|
#|
#| def box(px, u, v, dx, dy, dz, ramp, tone=3, seed=1, grain=0.12, fn=None):
#|     """Paint the six faces of a vanilla-unwrapped box at texOffs (u, v). fn(face, a, j) may return a colour or None."""
#|     def put(x, y, face, a, j):
#|         c = fn(face, a, j) if fn else None
#|         if c is None:
#|             t = tone + SHADE[face]
#|             r = noise(x, y, seed)
#|             if r < grain:
#|                 t -= 1
#|             elif r > 1 - grain:
#|                 t += 1
#|             c = ramp[max(0, min(5, t))]
#|         px[y * W + x] = c
#|     for j in range(dz):
#|         for a in range(dx):
#|             put(u + dz + a, v + j, 'top', a, j)
#|             put(u + dz + dx + a, v + j, 'bottom', a, j)
#|     for j in range(dy):
#|         for a in range(dz):
#|             put(u + a, v + dz + j, 'right', a, j)
#|             put(u + dz + dx + a, v + dz + j, 'left', a, j)
#|         for a in range(dx):
#|             put(u + dz + a, v + dz + j, 'front', a, j)
#|             put(u + 2 * dz + dx + a, v + dz + j, 'back', a, j)
#|
#|
#| def base():
#|     px = [(0, 0, 0, 0)] * (W * H)
#|     # head 5x5x5: black eyes (1 wide, 2 tall, columns 1 and 3), no mouth
#|     def head(face, a, j):
#|         if face == 'front' and a in (1, 3) and j in (2, 3):
#|             return INK
#|         return None
#|     box(px, 0, 0, 5, 5, 5, SKIN, 3, 1, fn=head)
#|     # body 3x5x2: the slit is the middle column of the front, rows 2..4
#|     def body(face, a, j):
#|         if face == 'front' and a == 1 and 2 <= j <= 4:
#|             return SPENT
#|         return None
#|     box(px, 0, 10, 3, 5, 2, SKIN, 2, 2, fn=body)
#|     box(px, 20, 0, 1, 4, 1, SKIN, 2, 3)            # leg (the left one is the same, mirrored)
#|     box(px, 24, 0, 1, 5, 1, SKIN, 2, 4)            # arm
#|     box(px, 28, 0, 1, 2, 4, SKIN, 2, 5)            # ear
#|     # collar (iron, near black, one highlight on its top face), tag (gold)
#|     def collar(face, a, j):
#|         return IRON_HI if face == 'top' and a == 1 and j == 0 else None
#|     box(px, 0, 17, 4, 1, 3, IRON, 2, 6, fn=collar)
#|     box(px, 14, 17, 1, 1, 1, GOLD, 3, 7, grain=0)
#|     # rag: back piece and the two front strips (one drawing, the left strip is the same)
#|     box(px, 10, 10, 4, 5, 1, RAG, 2, 8, grain=0.2)
#|     box(px, 20, 10, 1, 5, 1, RAG, 2, 9, grain=0.2)
#|     # shackle: ring and the trailing link (two links share it)
#|     box(px, 30, 10, 2, 1, 2, IRON, 2, 10)
#|     box(px, 30, 13, 1, 1, 2, IRON, 2, 11)
#|     # reed pipe: pale straw (the one pale warm thing on the fae, so it reads apart from the rag behind it), two dark bands, a bone bead
#|     def pipe(face, a, j):
#|         # three finger holes on the face turned out from the back (the unwrap's first strip) and on the one turned up
#|         along = a if face in ('right', 'left') else j
#|         return HOLE if face in ('right', 'top') and along in (2, 4, 6) else None
#|     box(px, 0, 22, 1, 1, 9, REED, 3, 12, grain=0.08, fn=pipe)
#|     box(px, 20, 22, 1, 1, 1, TIMBER, 1, 13, grain=0)
#|     box(px, 24, 22, 1, 1, 1, BONE, 4, 14, grain=0)
#|     # bell chime: stem, crossbar, bell, three threads of unequal length
#|     box(px, 28, 22, 1, 6, 1, TIMBER, 3, 15)
#|     box(px, 32, 22, 7, 1, 1, OAK, 3, 16)
#|     box(px, 48, 22, 1, 1, 1, BRASS, 3, 17, grain=0)
#|     for k, (u, n) in enumerate(((52, 2), (56, 3), (60, 4))):
#|         box(px, u, 22, 1, n, 1, HEMP, 2, 18 + k, grain=0.1)
#|     # jaw harp (half-pixel boxes): thong, the iron bow (top, side, shoulder) and arm, the brass tongue and its trigger
#|     box(px, 0, 34, 1, 1, 1, HEMP, 2, 21, grain=0)
#|     box(px, 4, 34, 5, 1, 1, IRON, 4, 22, grain=0.1)
#|     box(px, 16, 34, 1, 2, 1, IRON, 3, 23, grain=0)
#|     box(px, 20, 34, 2, 1, 1, IRON, 3, 24, grain=0)
#|     box(px, 26, 34, 1, 3, 1, IRON, 4, 25, grain=0.1)
#|     box(px, 30, 34, 1, 7, 1, BRASS, 4, 26, grain=0)
#|     box(px, 34, 34, 1, 1, 2, BRASS, 4, 27, grain=0)
#|     return px
#|
#|
#| def glow():
#|     px = [(0, 0, 0, 0)] * (W * H)
#|     for j in range(2, 5):                           # the body's front face starts at (2, 10 + 2)
#|         px[(10 + 2 + j) * W + (2 + 1)] = LIGHT
#|     return px
#|
#|
#| write_png(os.path.join(OUT, 'fae.png'), W, H, base())
#| write_png(os.path.join(OUT, 'fae_glow.png'), W, H, glow())
#| print('fae textures written')
#|
#== END gen_c4b_fae_art

#== BEGIN gen_c4c_knot_sounds
#| """C4c part 4: the Tally Knot's four cue sounds, generated (original, no sampled audio). Mono, 44.1 kHz, Ogg Vorbis, about one
#| second each, quiet (peaks near -10 dBFS). Needs numpy and soundfile, so run with plain python from the module root:
#|     python tools/gen_c4c_knot_sounds.py
#| The ogg files are committed; gen_all.py does not run this.
#|   knot_answer  a soft rising glassy tone (two partials a fifth apart, sliding up, bell-like decay)
#|   knot_thin    a gutter: a falling breathy tone that dies (band-passed noise riding a falling sine)
#|   knot_cult    a taut thread drawn tight: a low creak with a slight pull (pulsing saw, pitch creeping up, rasp)
#|   knot_empty   a wooden bead sliding down a thread, then a soft hollow knock at the bottom; no tone of light
#| """
#| import os
#| import numpy as np
#| import soundfile as sf
#|
#| SR = 44100
#| OUT = os.path.join(os.environ['CONCILIUM_PACK_ASSETS'], 'assets', 'interstice', 'sounds')
#| rng = np.random.default_rng(41)
#|
#|
#| def tt(sec):
#|     return np.arange(int(SR * sec)) / SR
#|
#|
#| def bandpass(x, lo, hi):
#|     spec = np.fft.rfft(x)
#|     f = np.fft.rfftfreq(len(x), 1 / SR)
#|     spec[(f < lo) | (f > hi)] = 0
#|     return np.fft.irfft(spec, len(x))
#|
#|
#| def env(t, attack, decay):
#|     return np.minimum(1.0, t / attack) * np.exp(-t / decay)
#|
#|
#| def sweep(t, f0, f1, dur):
#|     """A sine whose frequency glides f0 -> f1 over `dur` seconds (then holds)."""
#|     f = f0 + (f1 - f0) * np.clip(t / dur, 0, 1)
#|     return np.sin(2 * np.pi * np.cumsum(f) / SR)
#|
#|
#| def finish(name, x, peak=0.32):
#|     x = x / np.max(np.abs(x)) * peak
#|     n = int(SR * 0.04)
#|     x[-n:] *= np.linspace(1, 0, n)             # no click at the end
#|     path = os.path.join(OUT, name + '.ogg')
#|     os.makedirs(OUT, exist_ok=True)
#|     sf.write(path, x.astype('float32'), SR, format='OGG', subtype='VORBIS')
#|     print('wrote', path)
#|
#|
#| # answered: rising glassy
#| t = tt(1.0)
#| x = (sweep(t, 620, 930, 0.45) + 0.45 * sweep(t, 930, 1395, 0.45) + 0.18 * sweep(t, 1860, 2790, 0.45)) * env(t, 0.03, 0.34)
#| finish('knot_answer', x)
#|
#| # thin land: a gutter, falling, breathy
#| t = tt(1.0)
#| tone = sweep(t, 560, 190, 0.8)
#| breath = bandpass(rng.normal(size=len(t)), 700, 2600)
#| breath /= np.max(np.abs(breath))
#| x = (0.8 * tone + 0.55 * breath * (0.5 + 0.5 * np.sin(2 * np.pi * 9 * t))) * env(t, 0.02, 0.28)
#| finish('knot_thin', x)
#|
#| # cult near: a thread drawn tight, a low creak with a slight pull
#| t = tt(1.0)
#| f = 78 + 22 * np.clip(t / 0.9, 0, 1) ** 2 + 4 * np.sin(2 * np.pi * 13 * t)
#| phase = 2 * np.pi * np.cumsum(f) / SR
#| saw = sum(np.sin(k * phase) / k for k in range(1, 9))
#| rasp = bandpass(rng.normal(size=len(t)), 400, 3200)
#| rasp /= np.max(np.abs(rasp))
#| creak = 0.55 + 0.45 * np.sin(2 * np.pi * (11 + 9 * t) * t) ** 2
#| x = (saw * 0.35 + 1.0 * rasp * creak) * np.minimum(1.0, t / 0.06) * np.exp(-np.clip(t - 0.55, 0, None) / 0.2)
#| finish('knot_cult', x)
#|
#| # nothing to give: a bead slides down a thread (a thin rasp that slows), then a soft hollow knock; no tone of light
#| t = tt(1.0)
#| slide_end = 0.55
#| rub = bandpass(rng.normal(size=len(t)), 1800, 5200)
#| rub /= np.max(np.abs(rub))
#| stutter = 0.6 + 0.4 * np.sin(2 * np.pi * (34 - 24 * np.clip(t / slide_end, 0, 1)) * t)
#| slide = rub * stutter * np.minimum(1.0, t / 0.015) * (t < slide_end) * (1 - 0.4 * np.clip(t / slide_end, 0, 1))
#| tk = np.clip(t - 0.6, 0, None)
#| knock = (np.sin(2 * np.pi * 168 * tk) + 0.5 * np.sin(2 * np.pi * 331 * tk)) * np.exp(-tk / 0.05) * (t >= 0.6)
#| click = bandpass(rng.normal(size=len(t)), 500, 2500) * np.exp(-tk / 0.006) * (t >= 0.6)
#| x = 0.38 * slide + 0.9 * knock + 0.5 * click / (np.max(np.abs(click)) + 1e-9)
#| finish('knot_empty', x)
#|
#== END gen_c4c_knot_sounds
