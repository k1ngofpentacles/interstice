"""Interstice: data and lang moved from the Thaumic Horizons port (the Second Tenancy). Run from the Interstice repo root:

    python tools/gen_horizons.py

Moved from Horizons' tools/gen_h9_tenancy.py and tools/lang_h9_tenancy.py (git history of mods/thaumic-horizons before 0.13.0).
Every file carries a mod_loaded condition on thaumichorizons. Research entries keep the Horizons category; the hub's parent stays
Horizons' self_infusion. Lang is merged into the shared assets/interstice/lang/en_us.json (only our keys are updated).

Grid: the Horizons tab uses columns up to 20, so the hub sits in column 21 at row 1, parent self_infusion; the ranks run down
column 22 beside it, each under the one above; the creed is hidden under the hub; the seven hints are hidden in column 23.
"""
import json
import os

ROOT = 'src/main/resources'
NS = 'interstice'
HZ = 'thaumichorizons'
T = 'thaumaturge'
CAT = f'{HZ}:horizons'
COND = [{'type': 'neoforge:mod_loaded', 'modid': HZ}]


def w(path, obj):
    p = os.path.join(ROOT, path)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'w', encoding='utf-8') as f:
        json.dump({'neoforge:conditions': COND, **obj}, f, indent=2, ensure_ascii=False)
        f.write('\n')


def asp(a):
    return a if ':' in a else f'{T}:{a}'


def it(i):
    return {'item': i if ':' in i else f'{T}:{i}'}


def aspects(pairs):
    return [{'aspect': asp(a), 'amount': n} for a, n in pairs]


def note(n):
    """Research note amount from a TC4 aspect amount (divide by 2.5, at least 1)."""
    return max(1, round(n / 2.5))


def entry(name, col, row, icon, parents, notes, meta=None, complexity=2, stages=2):
    st = []
    for i in range(stages):
        s = {'text': f'research.{NS}.{name}.stage_{i}'}
        if i == 0:
            s['required_knowledge'] = [{'type': 'theory', 'category': CAT, 'amount': 1}]
        st.append(s)
    obj = {'category': CAT, 'name': f'research.{NS}.{name}.title', 'parents': list(parents), 'column': col, 'row': row,
           'icons': [icon], 'stages': st,
           'note_aspects': [{'aspect': asp(a), 'amount': note(n)} for a, n in notes], 'complexity': complexity}
    if meta:
        obj['meta'] = list(meta)
    w(f'data/{NS}/thaumaturge/research_entry/{name}.json', obj)


H = f'{NS}:'
ICON = f'{HZ}:textures/item/human_infusion.png'   # the self-infusion icon, for now

# PROVISIONAL(h9-rank-research): aspects and complexity copied from self_infusion until the rank research is designed
RANK_NOTES = [('humanus', 6), ('praecantatio', 6), ('fabrico', 6)]
RANK_COMPLEXITY = 3

entry('second_tenancy', 21, 1, ICON, [f'{HZ}:self_infusion'], RANK_NOTES, complexity=RANK_COMPLEXITY)
entry('tenancy_lodger', 22, 1, ICON, [f'{H}second_tenancy'], RANK_NOTES, complexity=RANK_COMPLEXITY)
entry('tenancy_tenant', 22, 2, ICON, [f'{H}tenancy_lodger'], RANK_NOTES, complexity=RANK_COMPLEXITY)
entry('tenancy_keyholder', 22, 3, ICON, [f'{H}tenancy_tenant'], RANK_NOTES, complexity=RANK_COMPLEXITY)
# hidden, granted only by code (Tenancy.meetCreedLine): one page, no stage 1
entry('tenancy_creed', 21, 2, ICON, [f'{H}second_tenancy'], RANK_NOTES, meta=['hidden'], complexity=RANK_COMPLEXITY, stages=1)

# ---------------------------------------------------------------- the seven hint entries (H9-2b), hidden, granted only by code
# (Tenancy.teach / teachDeath). Column 23 is free (the ranks run down column 22), rows 1-7 in this order.
HINTS = ['struck_mid_dodge', 'tainted_warded', 'staggered_by_boss', 'full_tumor', 'died_staggered', 'died_taint', 'died_eldritch']
for row, hint in enumerate(HINTS, start=1):
    entry(f'tenancy_hint_{hint}', 23, row, ICON, [f'{H}second_tenancy'], RANK_NOTES, meta=['hidden'], complexity=RANK_COMPLEXITY, stages=1)
# Tenant (rank 2) reads any one of the four encounter hints; Keyholder (rank 3) reads the cause of the first qualifying death after
# Tenant, which must be one of the four death hints (full tumor is on both lists). Tenancy.hintMet.
SIGNING_HINTS = {
    2: ['struck_mid_dodge', 'tainted_warded', 'staggered_by_boss', 'full_tumor'],
    3: ['full_tumor', 'died_staggered', 'died_taint', 'died_eldritch'],
}

# ---------------------------------------------------------------- the Signing recipes (H9-1b), read only by the vat
# rank: (research entry, components, aspects, conditioning min)
# PROVISIONAL(h9-signing-cost): components and aspects are on the scale of the self-infusion recipes until the user sets the price
# PROVISIONAL(h9-rank-conditioning): the two conditioning minimums are for the pack sweep; the mode `any` is the user's answer (H3)
SIGNING = {
    2: ('tenant', 'tenancy_tenant',
        [it('quicksilver'), it('ingot_void'), it('minecraft:diamond'), it('quicksilver'), it('ingot_void')],
        [('humanus', 48), ('praecantatio', 32), ('ordo', 32)], 0.33),
    3: ('keyholder', 'tenancy_keyholder',
        [it('minecraft:nether_star'), it('minecraft:diamond_block'), it('ingot_void'), it('quicksilver'), it('ingot_void'), it('quicksilver')],
        [('humanus', 96), ('praecantatio', 64), ('ordo', 64), ('vinculum', 32)], 0.66),
}
for rank, (name, research, comps, asp_pairs, cmin) in SIGNING.items():
    w(f'data/{NS}/recipe/signing/{name}.json', {
        'type': f'{NS}:signing', 'rank': rank, 'components': comps, 'aspects': aspects(asp_pairs),
        'research': f'{NS}:{research}', 'hints': [f'{NS}:tenancy_hint_{h}' for h in SIGNING_HINTS[rank]],
        'conditioning': {'mode': 'any', 'min': cmin}})

# ---------------------------------------------------------------- the conditioning rules (H9-2a), read by a reload listener
# PROVISIONAL(h9-conditioning-gain): gain per training action and the cap per branch per fight
# PROVISIONAL(h9-conditioning-decay): grace, daily decay and the floor (design H6 is open); floor is half_peak | zero | none (none = no decay)
w(f'data/{NS}/tenancy/conditioning.json', {
    'gain': 0.01, 'fight_cap': 0.05,
    'grace_days': 3, 'decay_per_day': 0.02, 'floor': 'half_peak'})

# ---------------------------------------------------------------- lang (port-only text, the council's lore voice)
CREED = [
    'The body is let, not owned. The soul is the tenant; the husk is the house.',
    'A tenant pays rent in effort, keeps the house sound, and may alter it.',
    'Rent is always paid. What you borrow now, you return later.',
    'Death ends a lease. It does not end the tenant.',
    'Every alteration is entered in the soul\'s ledger, and the ledger is called warp.',
    'Each column is paid in its own coin.',
]

R = {
    'second_tenancy': ('The Second Tenancy', [
        'The notes are in a careful hand and are not signed. A former tenant wrote them for whoever is let the same house. They name '
        'a school, the Second Tenancy, and say at once that it is no order. It has no keep and no members.<BR>Its sigil is a key. '
        'The bow is a closed ring of quicksilver and the bit is cut as a tiny house. A thin ledger line crosses the shaft and breaks '
        'where it meets the bit.<BR>' + CREED[0] + '<BR>' + CREED[1],
        'The rest of the creed is not in these notes.']),
    'tenancy_lodger': ('Lodger', [
        'A Lodger is tuned up to a third of the way along a path and may seat Fittings up to three.',
        'Rank belongs to the school, not to a path, and it is sealed at the vat in a Signing.']),
    'tenancy_tenant': ('Tenant', [
        'A Tenant is tuned up to two thirds of the way along a path and may seat Fittings up to eight.',
        'Rank belongs to the school, not to a path, and it is sealed at the vat in a Signing.']),
    'tenancy_keyholder': ('Keyholder', [
        'A Keyholder is tuned the full way along a path and may seat Fittings nine to twelve, and the capstones.',
        'Rank belongs to the school, not to a path, and it is sealed at the vat in a Signing.']),
    'tenancy_creed': ('The Creed', ['<BR>'.join(CREED)]),
    # H9-2b: the seven hint entries, opened by code when the thing happens. Titles are provisional (lore lint lq-45). Each page says
    # what happened and what the school makes of it.
    'tenancy_hint_struck_mid_dodge': ('Caught Mid-Step', [
        'You have been struck again and again just as you moved out of the way of a blow. A dodge begun too late is only a step '
        'taken in the wrong place. The school marks the lesson, and a Tenant is asked to have learned it.']),
    'tenancy_hint_tainted_warded': ('Taint at the Door', [
        'Taint has reached you while the Silverwood Heart stood between you and it. The Heart turned the harm aside. The school '
        'takes a ward that has been tried for a ward worth the name, and a Tenant is asked to have seen it tried.']),
    'tenancy_hint_staggered_by_boss': ('Beaten Off Balance', [
        'A thing far above your weight has knocked you off your feet. The school calls this a lesson in size. A Tenant is asked to '
        'know what the house cannot bear, and you have been shown.']),
    'tenancy_hint_full_tumor': ('A Full Ledger', [
        'You have died with the warped tumor holding all the warp it could. The ledger was full, and the rent came due in the body. '
        'The school reads this as a lesson in what is owed. A Tenant is asked for it, and it counts toward a Keyholder as well, '
        'but only if it happens again once you hold the lease.']),
    'tenancy_hint_died_staggered': ('Down Before the Blow', [
        'You have died while staggered, with an enemy close enough to finish the work. The school reads this as a lesson in what an '
        'open guard costs. It counts toward a Keyholder, but only if it happens once you are a Tenant.']),
    'tenancy_hint_died_taint': ('Taken by the Taint', [
        'You have died of taint, whether it struck or ate its way through you. The school reads this as a lesson in what the '
        'ledger is made of. It counts toward a Keyholder, but only if it happens once you are a Tenant.']),
    'tenancy_hint_died_eldritch': ('Taken by the Eldritch', [
        'You have died to the eldritch, to a tentacle or a spell that was never meant for a body. The school reads this as a lesson '
        'in what lies outside the house. It counts toward a Keyholder, but only if it happens once you are a Tenant.']),
}
lang = {}
for rid, (title, stages) in R.items():
    lang[f'research.{NS}.{rid}.title'] = title
    for i, text in enumerate(stages):
        lang[f'research.{NS}.{rid}.stage_{i}'] = text
for i in range(5):   # lines 1-4 at joining, line 5 at the first Ledger surge (H9-2a)
    lang[f'message.{NS}.tenancy.creed.{i + 1}'] = CREED[i]

# H9-1b: the Signing's refusals and seals (system messages)
MISSING = {
    'joined': 'The vat has no lease of yours on file. You have not been let a body here.',
    'research': 'You have not worked out what this rank asks of you.',
    'hint': 'Nothing in your history has yet shown the school you are fit for it.',
    'conditioning': 'The path under your feet is not worn deep enough.',
}
for k, v in MISSING.items():
    lang[f'message.{NS}.signing.missing.{k}'] = v
lang[f'message.{NS}.signing.sealed.2'] = 'The Signing holds. You are a Tenant, and the lease is entered in your name.'
lang[f'message.{NS}.signing.sealed.3'] = 'The Signing holds. You are a Keyholder, and the house will open to you.'

# The lang file is shared by every port's content: read it if present, update only our keys, write it back.
lang_path = os.path.join(ROOT, 'assets/interstice/lang/en_us.json')
cur = {}
if os.path.exists(lang_path):
    with open(lang_path, encoding='utf-8') as fh:
        cur = json.load(fh)
cur.update(lang)
os.makedirs(os.path.dirname(lang_path), exist_ok=True)
with open(lang_path, 'w', encoding='utf-8') as f:
    json.dump(cur, f, indent=2, ensure_ascii=False)
    f.write('\n')
print('interstice horizons data and lang done')
