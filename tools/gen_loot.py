#!/usr/bin/env python3
"""
Loot tables for city containers: data/bigcities/loot_tables/chests/city/{household,provisions,stock,civic}.json

A capital holds hundreds of containers, and vanilla village tables hand out iron, gold, diamonds and emeralds. Here every container
rolls THREE pools, so loot feels like real life: usually modest, never empty, occasionally a windfall.
  1. BASE   (always): 1-2 mundane items, never empty.
  2. BONUS  (0-2 rolls, ~half empty): more mundane items, a small chance of an emerald.
  3. JACKPOT (one roll): most of the time nothing; with chance JACKPOT[table] one valuable find (diamonds, an emerald stack, iron or gold,
     a stack-rich windfall of 2-4 valuable items at once: diamonds, emeralds, ingots, enchanted books/tools/armor, rarely netherite scrap or an
     enchanted golden apple; see WINDFALL). At ~1 % per container a capital still hides a handful of windfalls, not hundreds.
Datapacks can override these four files to change the economy.
"""
import json
import os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', 'src', 'main', 'resources', 'data', 'bigcities', 'loot_tables', 'chests', 'city')

# probability that a container holds a windfall
JACKPOT = {'household': 0.010, 'provisions': 0.010, 'stock': 0.012, 'civic': 0.030}


def uni(lo, hi):
    return {'type': 'minecraft:uniform', 'min': lo, 'max': hi}


def entry(item, weight, lo=1, hi=1, functions=None):
    e = {'type': 'minecraft:item', 'name': 'minecraft:' + item, 'weight': weight}
    fn = list(functions or [])
    if hi > 1:
        fn.insert(0, {'function': 'minecraft:set_count', 'count': uni(lo, hi)})
    if fn:
        e['functions'] = fn
    return e


def empty(weight):
    return {'type': 'minecraft:empty', 'weight': weight}


def enchanted(item, lo, hi, weight):
    return entry(item, weight, functions=[{'function': 'minecraft:enchant_with_levels', 'levels': uni(lo, hi), 'treasure': False}])


# A windfall is a table of its own (shared by the four city tables): 2-4 valuable stacks at once.
WINDFALL = {
    'type': 'minecraft:chest',
    'pools': [{
        'rolls': uni(2, 4),
        'entries': [
            entry('diamond', 4, 3, 6), entry('emerald', 5, 8, 20), entry('iron_ingot', 4, 10, 24), entry('gold_ingot', 3, 8, 16),
            entry('lapis_lazuli', 2, 8, 20), entry('experience_bottle', 2, 4, 10), entry('golden_apple', 2, 2, 4),
            entry('ender_pearl', 1, 2, 4), entry('netherite_scrap', 1, 1, 2), entry('enchanted_golden_apple', 1),
            entry('enchanted_book', 3, functions=[{'function': 'minecraft:enchant_with_levels', 'levels': uni(20, 30), 'treasure': True}]),
            enchanted('diamond_sword', 15, 30, 1), enchanted('diamond_pickaxe', 15, 30, 1), enchanted('diamond_chestplate', 15, 30, 1),
            enchanted('iron_chestplate', 10, 25, 2), enchanted('iron_sword', 10, 25, 2), enchanted('bow', 10, 25, 2),
        ]
    }]
}


def jackpot_pool(p, extra=None):
    hit = max(1, round(p * 10000))
    return {'rolls': 1, 'entries': [empty(10000 - hit), {'type': 'minecraft:loot_table', 'name': 'bigcities:chests/city/windfall', 'weight': hit}]}


def table(name, base, bonus, extra_jackpot=None):
    return {
        'type': 'minecraft:chest',
        'pools': [
            {'rolls': uni(1, 2), 'entries': base},
            {'rolls': uni(0, 2), 'entries': [empty(40)] + bonus + [entry('emerald', 1)]},
            jackpot_pool(JACKPOT[name], extra_jackpot),
        ]
    }


TABLES = {
    'household': table('household',
        base=[entry('bread', 8, 1, 2), entry('apple', 6, 1, 2), entry('carrot', 6, 1, 3), entry('potato', 6, 1, 3), entry('wheat_seeds', 6, 1, 4),
              entry('stick', 5, 1, 4), entry('candle', 2)],
        bonus=[entry('paper', 4, 1, 2), entry('string', 4, 1, 2), entry('coal', 4, 1, 3), entry('leather', 3), entry('white_wool', 3, 1, 2)]),
    'provisions': table('provisions',
        base=[entry('bread', 8, 1, 3), entry('beef', 5, 1, 2), entry('porkchop', 5, 1, 2), entry('chicken', 5, 1, 2), entry('cod', 5, 1, 2),
              entry('salmon', 4, 1, 2), entry('egg', 4, 1, 3)],
        bonus=[entry('sugar', 4, 1, 2), entry('bone', 3, 1, 2), entry('leather', 3), entry('kelp', 3, 1, 3), entry('cooked_beef', 2, 1, 2)]),
    'stock': table('stock',
        base=[entry('oak_planks', 8, 2, 6), entry('cobblestone', 8, 4, 12), entry('stick', 6, 1, 4), entry('coal', 6, 1, 3), entry('hay_block', 3)],
        bonus=[entry('string', 4, 1, 2), entry('flint', 4, 1, 2), entry('white_wool', 3, 1, 3), entry('iron_nugget', 3, 1, 4), entry('bucket', 1)],
        extra_jackpot=[entry('iron_pickaxe', 1)]),
    'civic': table('civic',
        base=[entry('paper', 10, 1, 4), entry('book', 6, 1, 2), entry('white_candle', 3), entry('feather', 4, 1, 3)],
        bonus=[entry('ink_sac', 4, 1, 2), entry('gold_nugget', 3, 1, 3), entry('compass', 1), entry('map', 1)]),
}


def main():
    os.makedirs(OUT, exist_ok=True)
    TABLES_ALL = dict(TABLES, windfall=WINDFALL)
    for name, t in TABLES_ALL.items():
        with open(os.path.join(OUT, name + '.json'), 'w', newline='\n') as f:
            json.dump(t, f, indent=2)
            f.write('\n')
    print('wrote', len(TABLES_ALL), 'city loot tables')


if __name__ == '__main__':
    main()
