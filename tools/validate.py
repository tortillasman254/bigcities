"""Sanity report over generated landmark templates: size, beds, workstations, entrance jigsaw."""
import os, sys, glob
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbtread
WORK = {'smoker','blast_furnace','barrel','loom','fletching_table','lectern','cartography_table','brewing_stand','grindstone','smithing_table','stonecutter','cauldron','composter','bell'}
root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'data', 'bigcities', 'structures', 'city')
biomes = sys.argv[1:] or ['plains']
bad = 0
for b in biomes:
    for f in sorted(glob.glob(os.path.join(root, b, 'landmark', '*.nbt'))):
        d = nbtread.load(f); pal = d['palette']; size = d['size']
        beds = 0; work = {}; ent = False; vill = 0
        for blk in d['blocks']:
            n = pal[blk['state']]['Name'].split(':')[1]
            if n.endswith('_bed') and pal[blk['state']].get('Properties', {}).get('part') == 'head': beds += 1
            if n in WORK: work[n] = work.get(n, 0) + 1
            if n == 'jigsaw':
                nm = blk['nbt']['name']
                if nm == 'minecraft:building_entrance': ent = True
                else: vill += 1
        ok = ent and size[0] <= 11 and size[2] <= 19
        if not ok: bad += 1
        print(('OK  ' if ok else 'BAD '), os.path.basename(f).ljust(22), 'size', size, 'beds', beds, 'villagerJ', vill, 'work', work, 'entities', len(d['entities']))
print('bad:', bad)
