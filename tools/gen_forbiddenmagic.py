"""Interstice: data moved from the Forbidden Magic port. Run from the Interstice repo root:

    python tools/gen_forbiddenmagic.py

One section per moved feature (part 2 adds the flower data).
"""
import json
import os

ROOT = 'src/main/resources'


def w(path, obj):
    p = os.path.join(ROOT, path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write('\n')


# ------------------------------------------------------------ Infernus fallback pack
# Offered by ports/forbiddenmagic/InfernumFallback only when thaumadditions is absent. The aspect values are frozen
# from Forbidden Magic's former output, mods/forbidden-magic-thaumaturge/src/main/resources/packs/infernum_fallback/
# data/thaumadditions/thaumaturge/aspect/infernum.json (aspect texture stays in FM's jar and is referenced).
INFERNUM_PACK = 'packs/forbiddenmagic/infernum_fallback'
w(f'{INFERNUM_PACK}/pack.mcmeta',
  {'pack': {'pack_format': 48, 'description': 'Interstice: infernum aspect for Forbidden Magic without Thaumic Additions'}})
w(f'{INFERNUM_PACK}/data/thaumadditions/thaumaturge/aspect/infernum.json', {
    'tag': 'infernum',
    'color': 16711680,
    'components': ['thaumaturge:ignis', 'thaumaturge:praecantatio'],
    'blend': 771,
    'texture': 'forbiddenmagic:textures/aspects/infernus.png',
})

# ------------------------------------------------------------ Floating and potted flowers
# Registered by ports/forbiddenmagic/FlowerVariants (Botania loaded; the Bloodthorn also with Neo Vitae). Moved from
# Forbidden Magic's tools/gen_botania_data.py and gen_neovitae_data.py; ids are interstice:floating_<f> / potted_<f>,
# the plain flowers stay forbiddenmagic:<f>. Textures stay in Forbidden Magic's jar (referenced through its models).
NS = 'interstice'
FM = 'forbiddenmagic'
B = 'botania'
FLOWER_NAMES = {'euclidaisy': 'Euclidaisy', 'whisperweed': 'Whisperweed', 'tainthistle': 'Tainthistle',
                'bloodthorn': 'Bloodthorn'}
FLOWER_KIND = {'euclidaisy': 'functional', 'whisperweed': 'functional', 'tainthistle': 'generating',
               'bloodthorn': 'functional'}


def conds(f):
    mods = [FM, B] + (['neovitae'] if f == 'bloodthorn' else [])
    return [{'type': 'neoforge:mod_loaded', 'modid': m} for m in mods]


def opt(ids):
    return {'replace': False, 'values': [{'id': i, 'required': False} for i in ids]}


lang = {}
for f, name in FLOWER_NAMES.items():
    c = conds(f)
    # A floating flower is made the way every Botania flower is: any floating flower plus the flower.
    w(f'data/{NS}/recipe/floating_{f}.json', {
        'neoforge:conditions': c, 'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'group': f'{B}:floating_flower',
        'ingredients': [{'tag': f'{B}:floating_flowers'}, {'item': f'{FM}:{f}'}],
        'result': {'count': 1, 'id': f'{NS}:floating_{f}'}})
    for prefix in ('floating_', 'potted_'):
        w(f'assets/{NS}/blockstates/{prefix}{f}.json', {'variants': {'': {'model': f'{NS}:block/{prefix}{f}'}}})
        if prefix == 'floating_':
            pools = [{'rolls': 1.0, 'bonus_rolls': 0.0, 'conditions': [{'condition': 'minecraft:survives_explosion'}],
                      'entries': [{'type': 'minecraft:item', 'name': f'{NS}:floating_{f}'}]}]
        else:
            pools = [{'rolls': 1.0, 'bonus_rolls': 0.0, 'conditions': [{'condition': 'minecraft:survives_explosion'}],
                      'entries': [{'type': 'minecraft:item', 'name': 'minecraft:flower_pot'}]},
                     {'rolls': 1.0, 'bonus_rolls': 0.0, 'conditions': [{'condition': 'minecraft:survives_explosion'}],
                      'entries': [{'type': 'minecraft:item', 'name': f'{FM}:{f}'}]}]
        w(f'data/{NS}/loot_table/blocks/{prefix}{f}.json', {
            'neoforge:conditions': c, 'type': 'minecraft:block', 'random_sequence': f'{NS}:blocks/{prefix}{f}',
            'pools': pools})
    floating_model = {'parent': 'minecraft:block/block', 'flower': {'parent': f'{FM}:block/{f}'}, 'loader': f'{B}:floating_flower'}
    w(f'assets/{NS}/models/block/floating_{f}.json', floating_model)
    w(f'assets/{NS}/models/block/potted_{f}.json',
      {'parent': 'minecraft:block/flower_pot_cross', 'textures': {'plant': f'{FM}:block/{f}'}})
    w(f'assets/{NS}/models/item/floating_{f}.json', floating_model)
    lang[f'block.{NS}.floating_{f}'] = f'Floating {name}'
    lang[f'block.{NS}.potted_{f}'] = f'Potted {name}'

# Botania floating flower tags and the vanilla flower pot tag: optional entries, so a missing flower never breaks a tag.
for kind in ('functional', 'generating'):
    fl = [f for f in FLOWER_NAMES if FLOWER_KIND[f] == kind]
    for domain in ('block', 'item'):
        w(f'data/{B}/tags/{domain}/{kind}_floating_flowers.json', opt([f'{NS}:floating_{f}' for f in fl]))
w('data/minecraft/tags/block/flower_pots.json', opt([f'{NS}:potted_{f}' for f in FLOWER_NAMES]))

# The lang file is shared by every port's content: read it if present, update only our keys, write it back.
lang_path = os.path.join(ROOT, 'assets/interstice/lang/en_us.json')
cur = {}
if os.path.exists(lang_path):
    with open(lang_path, encoding='utf-8') as fh:
        cur = json.load(fh)
cur.update(lang)
w('assets/interstice/lang/en_us.json', cur)
