"""Interstice: data and art moved from the Gadomancy port (split 0.18.0, lq-111, part B). Run from the Interstice repo root:

    python -I tools/gen_gadomancy.py

Moved unchanged from Gadomancy's tools/gen_g3_golems.py (the seal parts) and the lang block of its tools/gen_lang.py; only ids changed
(gadomancy: -> interstice:, research category stays gadomancy:gadomancy). Output, all enabled only with Gadomancy:
  src/main/resources/packs/gadomancy/            server data pack: two infusion recipes, research entry alchemy_seals, two base aspects
  src/main/resources/packs/gadomancy_assets/     client resource pack: lang and item models
  src/main/resources/assets/interstice/textures/item/seal_essentia_*.png(+.mcmeta)   the two seal icons (new files, harmless alone)

G3-E1 original: TC4's Alchemy golem core (COREALCHEMY, ConfigResearch.java:2405-2422; recipe "CoreAlchemy", ConfigRecipes.java:3331-3347):
infusion, instability 2 (here 1 after the /2.5 rule), centre the decanting core, ring a warded jar and 3 glass bottles; praecantatio 15,
aqua 15, motus 15. The host has no decanting seal, so the centres are the host's Empty seal (gives Draw) and Store seal (gives Fill)
(decision Q6 a, user 2026-11-27). Research (decision Q7 a): entry in the Gadomancy tab, parents the host's seal_empty and infusion,
complexity 2, concealed; aspects aqua 3, motus 3, praecantatio 3, potentia 3. Art: the disc is the host's blank golem seal (Thaumaturge's
seal_blank.png, read from the Thaumaturge jar in libs/, used with its author's permission), the mark is ours (art kit).
"""
import json
import os
import sys
import zipfile
import glob

NS = 'interstice'
T = 'thaumaturge'
CAT = 'gadomancy:gadomancy'
DATA = 'src/main/resources/packs/gadomancy'
ASSETS = 'src/main/resources/packs/gadomancy_assets'
TEX = 'src/main/resources/assets/interstice/textures/item'


def w(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write('\n')


def aspects(pairs):
    return [{'aspect': f'{T}:{a}', 'amount': n} for a, n in pairs]


# ---------------------------------------------------------------- pack.mcmeta
w(f'{DATA}/pack.mcmeta', {'pack': {'pack_format': 48, 'description': 'Interstice: Gadomancy seals (data)'}})
w(f'{ASSETS}/pack.mcmeta', {'pack': {'pack_format': 34, 'description': 'Interstice: Gadomancy seals (assets)'}})

# ---------------------------------------------------------------- recipes
RING = [{'item': f'{T}:jar_normal'}] + [{'item': 'minecraft:glass_bottle'}] * 3
ASPECTS = aspects([('praecantatio', 15), ('aqua', 15), ('motus', 15)])
for key, cat in (('draw', 'seal_empty'), ('fill', 'seal_fill')):
    w(f'{DATA}/data/{NS}/recipe/infusion/seal_essentia_{key}.json', {
        'type': f'{T}:infusion', 'catalyst': {'item': f'{T}:{cat}'}, 'components': RING, 'aspects': ASPECTS,
        'instability': 1, 'research': {'entry': f'{NS}:alchemy_seals', 'stage': 1},
        'result': {'count': 1, 'id': f'{NS}:seal_essentia_{key}'}})

# ---------------------------------------------------------------- research (cell (4,-1) in the golem corner of the Gadomancy tab)
w(f'{DATA}/data/{NS}/thaumaturge/research_entry/alchemy_seals.json', {
    'category': CAT, 'name': f'research.{NS}.alchemy_seals.title',
    'parents': [f'{T}:seal_empty', f'{T}:infusion'], 'column': 4, 'row': -1, 'icons': [f'{NS}:seal_essentia_draw'],
    'stages': [
        {'text': f'research.{NS}.alchemy_seals.stage_0',
         'required_knowledge': [{'type': 'theory', 'category': CAT, 'amount': 1}]},
        {'text': f'research.{NS}.alchemy_seals.stage_1',
         'recipes': [f'{NS}:infusion/seal_essentia_draw', f'{NS}:infusion/seal_essentia_fill']}],
    'note_aspects': aspects([('aqua', 1), ('motus', 1), ('praecantatio', 1), ('potentia', 1)]),
    'complexity': 2, 'meta': ['hidden']})

# ---------------------------------------------------------------- aspects of the seal items (merged into the pack table by the data map)
w(f'{DATA}/data/{T}/data_maps/item/base_aspects.json', {'values': {
    f'{NS}:seal_essentia_draw': aspects([('aqua', 10), ('instrumentum', 5), ('vacuos', 5)]),
    f'{NS}:seal_essentia_fill': aspects([('aqua', 10), ('instrumentum', 5), ('motus', 5)])}})

# ---------------------------------------------------------------- models and lang
for key in ('draw', 'fill'):
    w(f'{ASSETS}/assets/{NS}/models/item/seal_essentia_{key}.json',
      {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'{NS}:item/seal_essentia_{key}'}})

LANG = {
    'item.interstice.seal_essentia_draw': 'Control Seal: Essentia Draw',
    'item.interstice.seal_essentia_fill': 'Control Seal: Essentia Fill',
    'research.interstice.alchemy_seals.stage_0': "A golem's hands were made for things you can hold, but its body can be taught to carry a measure of essentia as well. Two seals carry the lesson: one marks where the golem draws essentia from, and the other where it pours it out. The golem carries one aspect at a time, only with its hands empty, and a sturdier golem, or one fitted with the hauler addon, carries more. What it carries is shown as a jar in front of it, and is lost with the golem if it is destroyed or picked up.",
    'research.interstice.alchemy_seals.stage_1': "Essentia Draw goes on a jar, a reservoir, or any block that gives essentia on the face it is set on. Set on the block below a stack of alembics, it takes from the whole stack, the topmost first. It takes as much as the golem can carry of one aspect.<BR><BR>Essentia Fill goes on a jar or on any block that takes essentia on that face, such as the middle of a condenser. A sealed jar fills every jar connected to it as well. It first seeks a labeled jar of that aspect that is not full, then an empty labeled jar, then a full labeled void jar. After those come an unlabeled jar of that aspect that is not full, an empty unlabeled jar, an unlabeled void jar holding that aspect, and last an empty void jar. Of each kind the nearest is filled first.<BR><BR>Each seal is an infusion: a Control Seal: Empty (Draw) or a Control Seal: Store (Fill) in the middle, around it a warded jar and three glass bottles.",
    'research.interstice.alchemy_seals.title': 'Alchemy Seals',
}
w(f'{ASSETS}/assets/{NS}/lang/en_us.json', dict(sorted(LANG.items())))

# ---------------------------------------------------------------- art
ROOT_WS = os.path.abspath(os.path.join('..', '..'))
KIT = os.path.join(ROOT_WS, 'tools', 'art-style')
JARS = sorted(glob.glob(os.path.join('libs', 'thaumaturge-*.jar')))
if not os.path.isdir(KIT) or not JARS:
    print('art kit or Thaumaturge jar not found, seal icons not redrawn:', KIT, JARS)
    sys.exit(0)
sys.path.insert(0, KIT)
from artkit import tone  # noqa: E402
from pngio import read_png, write_png  # noqa: E402

# The disc is the host's blank golem seal; the mark is a pressed gold arrow with a drop of essentia in aqua blue. Draw is made from
# the Empty seal: the arrow rises at the top, away from the drop below it. Fill is made from the Store seal: the drop is at the top
# and the arrow points down under it. The two are mirror images top to bottom, so they tell apart at hotbar size by where the gold
# sits. Three frames: the mark glows and dims (the strip's .mcmeta).
with zipfile.ZipFile(JARS[-1]) as z:
    _, _, DISC = read_png(z.read('assets/thaumaturge/textures/item/seal_blank.png'))
UP = ['.......Gg.......', '......GGgg......', '.....GGGggg.....', '.......Gg.......', '.......gd.......']
DOWN = ['.......Gg.......', '.......Gg.......', '.....GGGggg.....', '......GGgd......', '.......gd.......']
DROP = ['.......Aa.......', '......AAab......', '......Aaab......', '.......ab.......']
BLANK = ['................']
MARKS = {'draw': BLANK * 3 + UP + BLANK + DROP + BLANK * 3, 'fill': BLANK * 3 + DROP + BLANK + DOWN + BLANK * 3}


def seal(name):
    px = []
    for glow in (0, 1, 2):
        frame = list(DISC)
        col = {'G': tone('gold', 3 + glow), 'g': tone('gold', 2 + glow), 'd': tone('gold', 1 + glow),
               'A': tone('crystal_aqua', 3 + glow), 'a': tone('crystal_aqua', 2 + glow), 'b': tone('crystal_aqua', 1 + glow)}
        for y, row in enumerate(MARKS[name]):
            for x, ch in enumerate(row):
                if ch != '.':
                    frame[y * 16 + x] = col[ch]
        px += frame
    path = os.path.join(TEX, f'seal_essentia_{name}.png')
    write_png(path, 16, 48, px)
    with open(path + '.mcmeta', 'w', newline='\n') as f:
        f.write('{\n  "animation": {\n    "frametime": 4,\n    "frames": [0, 1, 2, 1]\n  }\n}\n')


seal('draw')
seal('fill')
