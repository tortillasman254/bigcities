#!/usr/bin/env python3
"""
Builds the house catalogue (tools/house_builders.py): 10 types x 2 variants x 5 biomes.

Output is a STAGING folder, houses_wip/, NOT the mod's resources: these templates are not referenced by any template pool and are not
shipped in the jar until a later iteration wires them in.
  houses_wip/structures/<biome>/<type>_<v>.nbt
  houses_wip/preview_<biome>.png        isometric contact sheet of the 20 houses
  houses_wip/REPORT.txt                 size, beds, chests, villager spots per house
Usage: python tools/gen_houses.py
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from landmark_lib import PALETTES, BIOMES  # noqa: E402
from house_builders import HOUSES  # noqa: E402
from house_lib import connect  # noqa: E402
from nbtlib import parse_block  # noqa: E402
import render_preview  # noqa: E402
import walk_check  # noqa: E402

OUT = os.path.join(HERE, '..', 'houses_wip')
INSTALL = os.path.join(HERE, '..', 'src', 'main', 'resources', 'data', 'bigcities', 'structures', 'city')


def stats(t):
    beds = chests = spots = ent = modded = 0
    for (x, y, z), (spec, nbt) in t.cells.items():
        name, props = parse_block(spec)
        if not name.startswith('minecraft:'): modded += 1
        short = name.split(':', 1)[1]
        if short.endswith('_bed') and props.get('part') == 'head': beds += 1
        if short == 'chest': chests += 1
        if short == 'jigsaw':
            if nbt['name'] == 'minecraft:building_entrance': ent += 1
            else: spots += 1
    return beds, chests, spots, ent, modded


def main():
    os.makedirs(OUT, exist_ok=True)
    lines = []
    problems = 0
    for biome in BIOMES:
        P = PALETTES[biome]
        items = []
        for name, builder in HOUSES.items():
            for v in (0, 1):
                t = builder(P, v)
                connect(t)
                t.save(os.path.join(OUT, 'structures', biome, '%s_%d.nbt' % (name, v)))
                if '--install' in sys.argv:
                    t.save(os.path.join(INSTALL, biome, 'house', '%s_%d.nbt' % (name, v)))
                beds, chests, spots, ent, modded = stats(t)
                H = max(y for (_, y, _) in t.cells) + 1
                _, unreachable = walk_check.check(t)
                ok = ent == 1 and t.D <= 11 and t.W <= 19 and beds >= 1 and modded == 0 and not unreachable
                if not ok: problems += 1
                lines.append('%s %-8s %-18s size %2dx%2dx%2d (depth x height x width)  beds %d  chests %d  villager spots %d  entrance %d'
                             % ('OK ' if ok else 'BAD', biome, '%s_%d' % (name, v), t.D, H, t.W, beds, chests, spots, ent))
                items.append(('%s_%d  %dx%d  %d beds' % (name, v, t.D, t.W, beds), render_preview.render(t)))
        render_preview.sheet(items, cols=5, cell=(300, 290)).save(os.path.join(OUT, 'preview_%s.png' % biome))
    with open(os.path.join(OUT, 'REPORT.txt'), 'w', newline='\n') as f:
        f.write('\n'.join(lines) + '\n')
    print('\n'.join(l for l in lines if ' plains ' in l))
    print('templates:', len(lines), 'problems:', problems)


if __name__ == '__main__':
    main()
