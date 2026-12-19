#!/usr/bin/env python3
"""
Generates the optional compat datapacks into <repo>/compat/<pack>/ (they are bundled in the jar under compat/ and enabled
at runtime only when the target mod is loaded, see CompatPacks.java).

Block ids below were taken from the real jars (blockstates / data / mod classes) of Croptopia 4.0.1, Kaleidoscope Cookery 1.6.0,
Kaleidoscope Tavern 1.2.0 and Waystones 14.1.21. Farmer's Delight is NOT installed on the test machine: its pack is written from
knowledge of the mod and is clearly marked UNVERIFIED (all its tag entries are optional, so wrong ids are simply ignored).

Usage: python tools/gen_compat.py
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
ROOT = os.path.join(HERE, '..', 'compat')
BIOMES = ['plains', 'desert', 'savanna', 'taiga', 'snowy']


def w(pack, rel, obj):
    path = os.path.join(ROOT, pack, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', newline='\n') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


def mcmeta(pack, desc):
    w(pack, 'pack.mcmeta', {'pack': {'description': desc, 'pack_format': 15}})


def tag(pack, name, ids):
    """append (replace=false) optional block ids to a bigcities block tag"""
    w(pack, 'data/bigcities/tags/blocks/%s.json' % name, {'replace': False, 'values': [{'id': i, 'required': False} for i in ids]})


# ---------------------------------------------------------------- Croptopia
def croptopia():
    pk = 'bigcities_compat_croptopia'
    mcmeta(pk, 'Big Cities: Croptopia crops and fruit trees in fields, gardens, greenhouses and orchards')
    c = lambda names: ['croptopia:%s_crop' % n for n in names]
    tag(pk, 'farm_crops_classic', c(['artichoke', 'barley', 'cabbage', 'corn', 'garlic', 'lettuce', 'onion', 'oat', 'radish', 'soybean',
                                      'spinach', 'sweetpotato', 'tomato', 'turnip', 'yam', 'cucumber', 'eggplant', 'zucchini', 'squash', 'leek']))
    tag(pk, 'farm_crops_garden', c(['asparagus', 'basil', 'bellpepper', 'broccoli', 'cauliflower', 'celery', 'chile_pepper', 'greenbean',
                                     'greenonion', 'kale', 'mustard', 'rhubarb', 'rutabaga', 'tomatillo', 'turmeric', 'ginger', 'peanut', 'pepper', 'blackbean']))
    tag(pk, 'farm_crops_greenhouse', c(['tomato', 'cucumber', 'eggplant', 'bellpepper', 'chile_pepper', 'coffee', 'tea', 'vanilla']))
    tag(pk, 'farm_crops_berry', c(['blackberry', 'blueberry', 'elderberry', 'raspberry', 'strawberry', 'cranberry', 'currant', 'grape']))
    tag(pk, 'farm_crops_pumpkin', c(['cantaloupe', 'honeydew']))
    tag(pk, 'farm_crops_paddy', c(['rice']))
    # fruit leaves: Croptopia fruit "crops" of trees are leaf blocks (LeafCropBlock: age/distance/persistent)
    leaves = {
        'plains': ['apple', 'cherry', 'plum', 'pear', 'peach', 'apricot', 'nectarine', 'persimmon'],
        'taiga': ['apple', 'pear', 'cherry', 'plum'],
        'snowy': ['apple', 'pear', 'cherry'],
        'savanna': ['orange', 'lemon', 'lime', 'grapefruit', 'kumquat', 'fig', 'mango', 'almond', 'avocado'],
        'desert': ['date', 'fig', 'lemon', 'orange', 'almond'],
    }
    for b, names in leaves.items():
        tag(pk, 'orchard_leaves_%s' % b, c(names))


# ---------------------------------------------------------------- Kaleidoscope (Cookery + Tavern)
def kaleidoscope():
    import landmark_lib
    import landmark_builders as lb
    from house_lib import connect
    from landmark_lib import PALETTES
    pk = 'bigcities_compat_kaleidoscope'
    mcmeta(pk, 'Big Cities: Kaleidoscope Cookery kitchens (stove = cook workstation) and Kaleidoscope Tavern bars')
    kc = lambda n: 'kaleidoscope_cookery:' + n
    tag(pk, 'farm_crops_classic', [kc('tomato_crop'), kc('lettuce_crop'), kc('chili_crop')])
    tag(pk, 'farm_crops_garden', [kc('tomato_crop'), kc('lettuce_crop'), kc('chili_crop')])
    tag(pk, 'farm_crops_greenhouse', [kc('tomato_crop'), kc('chili_crop')])
    tag(pk, 'farm_crops_paddy', [kc('rice_crop')])
    wood = {'plains': 'oak', 'desert': 'jungle', 'savanna': 'acacia', 'taiga': 'spruce', 'snowy': 'spruce'}
    for biome in BIOMES:
        P = PALETTES[biome]
        wd = wood[biome]
        # ---- kitchen with Kaleidoscope Cookery blocks
        landmark_lib.MOD.clear()
        landmark_lib.MOD.update({
            'table': kc('table_%s' % wd),
            'chair': (lambda wd: (lambda f: '%s[facing=%s]' % (kc('chair_%s' % wd), f)))(wd),
        })
        elements = []
        for v in (0, 1):
            t = connect(lb.kitchen(P, v, {
                'stove': kc('stove') + '[facing=west,lit=false]',
                'pot': kc('pot') + '[facing=west]',
                'stockpot': kc('stockpot') + '[facing=west]',
                'chopping_board': kc('chopping_board') + '[facing=west]',
                'rack': kc('kitchenware_racks') + '[facing=west]',
            }))
            rel = 'city/%s/landmark_kc/kitchen_%d' % (biome, v)
            t.save(os.path.join(ROOT, pk, 'data/bigcities/structures', rel + '.nbt'))
            elements.append({'weight': 1, 'element': {'element_type': 'minecraft:single_pool_element', 'location': 'bigcities:' + rel,
                                                      'processors': 'minecraft:empty', 'projection': 'rigid'}})
        w(pk, 'data/bigcities/worldgen/template_pool/city/%s/landmark_kc/kitchen.json' % biome, {'fallback': 'minecraft:empty', 'elements': elements})
        # ---- tavern with Kaleidoscope Tavern blocks
        landmark_lib.MOD.clear()
        kt = lambda n: 'kaleidoscope_tavern:' + n
        elements = []
        for v in (0, 1):
            t = connect(lb.tavern(P, v, {
                'bar_counter': (lambda conn: kt('bar_counter') + '[connection=%s,facing=west]' % conn),
                'barrel': kt('barrel'),
                'stool': kt('brown_bar_stool') + '[facing=east]',
                'tap': kt('tap') + '[facing=west]',
                'cabinet': kt('bar_cabinet') + '[facing=west,position=single]',
            }))
            rel = 'city/%s/landmark_kt/tavern_%d' % (biome, v)
            t.save(os.path.join(ROOT, pk, 'data/bigcities/structures', rel + '.nbt'))
            elements.append({'weight': 1, 'element': {'element_type': 'minecraft:single_pool_element', 'location': 'bigcities:' + rel,
                                                      'processors': 'minecraft:empty', 'projection': 'rigid'}})
        w(pk, 'data/bigcities/worldgen/template_pool/city/%s/landmark_kt/tavern.json' % biome, {'fallback': 'minecraft:empty', 'elements': elements})
    landmark_lib.MOD.clear()
    # catalogue entries: variants of the base groups (variant_only), gated by the owning mod
    w(pk, 'data/bigcities/bigcities_landmarks/kitchen_kaleidoscope_cookery.json', {
        'group': 'kitchen', 'variant_only': True, 'variant_weight': 3.0, 'required_mods': ['kaleidoscope_cookery'],
        'districts': ['inn', 'center', 'artisan'],
        'pools': {b: 'bigcities:city/%s/landmark_kc/kitchen' % b for b in BIOMES}})
    w(pk, 'data/bigcities/bigcities_landmarks/tavern_kaleidoscope_tavern.json', {
        'group': 'tavern', 'variant_only': True, 'variant_weight': 3.0, 'required_mods': ['kaleidoscope_tavern'],
        'districts': ['inn', 'center', 'plaza'],
        'pools': {b: 'bigcities:city/%s/landmark_kt/tavern' % b for b in BIOMES}})


# ---------------------------------------------------------------- Farmer's Delight (UNVERIFIED: mod not available for inspection)
def farmersdelight():
    pk = 'bigcities_compat_farmersdelight'
    mcmeta(pk, "Big Cities: Farmer's Delight crops (UNVERIFIED ids, all optional)")
    fd = lambda n: 'farmersdelight:' + n
    tag(pk, 'farm_crops_classic', [fd('cabbages'), fd('onions')])
    tag(pk, 'farm_crops_garden', [fd('cabbages'), fd('onions'), fd('tomatoes')])
    tag(pk, 'farm_crops_greenhouse', [fd('cabbages'), fd('onions')])
    tag(pk, 'farm_crops_paddy', [fd('rice')])


# ---------------------------------------------------------------- Waystones (gate waystone)
def waystones():
    pk = 'bigcities_compat_waystones'
    mcmeta(pk, 'Big Cities: one Waystone at the north gate of every city (uses the Waystones village templates)')
    for b in BIOMES:
        loc = 'waystones:village/desert/waystone' if b == 'desert' else 'waystones:village/common/waystone'
        w(pk, 'data/bigcities/worldgen/template_pool/city/%s/gate_waystone.json' % b, {
            'fallback': 'minecraft:empty',
            'elements': [{'weight': 1, 'element': {'element_type': 'minecraft:legacy_single_pool_element', 'location': loc,
                                                   'processors': 'minecraft:empty', 'projection': 'rigid'}}]})


if __name__ == '__main__':
    croptopia(); kaleidoscope(); farmersdelight(); waystones()
    print('compat packs written to', os.path.abspath(ROOT))
