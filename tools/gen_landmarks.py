#!/usr/bin/env python3
"""
Generates the landmark catalogue of the BASE pack (vanilla blocks only):
  data/bigcities/structures/city/<biome>/landmark/<type>_<variant>.nbt        (14 types x 2 variants x 5 biomes)
  data/bigcities/worldgen/template_pool/city/<biome>/landmark/<type>.json     (one pool per type/biome)
  data/bigcities/bigcities_landmarks/<type>.json                              (catalogue entries read by LandmarkManager)
The 15th landmark type, the market square, is the code-generated central plaza.
Usage: python tools/gen_landmarks.py
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from landmark_lib import PALETTES, BIOMES  # noqa: E402
from landmark_builders import BUILDERS  # noqa: E402
from house_lib import connect  # noqa: E402

OUT = os.path.join(HERE, '..', 'src', 'main', 'resources', 'data', 'bigcities')

CATALOG = {
    #  group:        (districts,                                     weight, min, max, min_distance, theme multipliers)
    'tavern':         (['inn', 'center', 'plaza'],                     10, 4, 14, 40, {'merchant': 1.6}),
    'kitchen':        (['inn', 'center', 'artisan'],                    8, 3, 12, 40, {'merchant': 1.3}),
    'bakery':         (['center', 'residential', 'artisan', 'inn'],     6, 2, 8, 50, {'merchant': 1.2}),
    'butcher':        (['artisan', 'center', 'periphery'],              5, 2, 6, 55, {'artisan': 1.3}),
    'fishmonger':     (['center', 'inn', 'artisan'],                    4, 1, 5, 60, {'merchant': 1.3}),
    'covered_market': (['center', 'plaza', 'inn'],                      3, 1, 3, 80, {'merchant': 2.0}),
    'forge':          (['artisan', 'periphery'],                        6, 2, 8, 45, {'artisan': 1.7}),
    'library':        (['artisan', 'center', 'plaza'],                  3, 1, 4, 70, {'artisan': 1.3}),
    'church':         (['plaza', 'residential', 'artisan'],             3, 3, 6, 55, {}),
    'town_hall':      (['plaza'],                                       1, 1, 1, 200, {}),
    'stables':        (['periphery', 'residential'],                    5, 2, 8, 45, {'agricultural': 1.8}),
    'mill':           (['periphery'],                                   3, 1, 3, 70, {'agricultural': 2.0}),
    'warehouse':      (['periphery', 'artisan'],                        5, 2, 8, 45, {'merchant': 1.3}),
    'well_fountain':  (['residential', 'center', 'inn', 'artisan'],     6, 4, 14, 28, {}),
    'tenement':       (['residential', 'inn', 'artisan', 'center', 'periphery'], 14, 8, 36, 16, {}),
}


def write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', newline='\n') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


def main():
    import gen_loot
    gen_loot.main()
    n = 0
    for biome in BIOMES:
        P = PALETTES[biome]
        for group, builder in BUILDERS.items():
            elements = []
            for v in (0, 1):
                t = builder(P, v, None)
                connect(t)
                rel = 'city/%s/landmark/%s_%d' % (biome, group, v)
                t.save(os.path.join(OUT, 'structures', rel + '.nbt'))
                n += 1
                elements.append({
                    'weight': 1,
                    'element': {
                        'element_type': 'minecraft:single_pool_element',
                        'location': 'bigcities:' + rel,
                        'processors': 'minecraft:empty',
                        'projection': 'rigid'
                    }
                })
            write_json(os.path.join(OUT, 'worldgen', 'template_pool', 'city', biome, 'landmark', group + '.json'),
                       {'fallback': 'minecraft:empty', 'elements': elements})
    for group, (districts, weight, mn, mx, dist, themes) in CATALOG.items():
        write_json(os.path.join(OUT, 'bigcities_landmarks', group + '.json'), {
            'group': group,
            'districts': districts,
            'weight': weight, 'min': mn, 'max': mx, 'min_distance': dist,
            'theme_weights': themes,
            'pools': {b: 'bigcities:city/%s/landmark/%s' % (b, group) for b in BIOMES},
        })
    print('wrote %d templates, %d pools, %d catalogue entries' % (n, n // 2, len(CATALOG)))


if __name__ == '__main__':
    main()
