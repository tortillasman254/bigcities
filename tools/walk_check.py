"""Reachability check for a template: can a 2-block-tall walker go from the entrance to every bed and chest?
Moves: 4 directions with a step of at most one block up or down (stairs or a jump), and ladders vertically."""
from collections import deque
from house_lib import _name, is_solid

PASS = {'air', 'ladder', 'wall_torch', 'torch', 'oak_pressure_plate', 'poppy', 'dandelion', 'cornflower', 'dirt_path'}


def passable(n):
    return n is None or n in PASS or n.endswith('_door') or n.endswith('_carpet')


def floor_ok(t, x, y, z):
    """Can one stand with feet at y (block below supports)?"""
    if not (0 <= x < t.D and 0 <= z < t.W): return False
    below = _name(t, x, y - 1, z)
    if y - 1 == 0 and below is None: below = 'ground'          # untouched lot cell: the pad's ground level
    if y - 1 < 0: return False
    support = below == 'ground' or is_solid(below) or (below is not None and (below.endswith('_stairs') or below.endswith('_slab') or below == 'dirt_path'))
    return support and passable(_name(t, x, y, z)) and passable(_name(t, x, y + 1, z))


def check(t):
    """Returns (reached_count, list of unreachable 'kind@pos')."""
    start = None
    for (x, y, z), (spec, nbt) in t.cells.items():
        if nbt and nbt.get('name') == 'minecraft:building_entrance': start = (x, y + 1, z)
    seen = {start}; q = deque([start])
    while q:
        x, y, z = q.popleft()
        nxt = []
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                nxt.append((x + dx, y + dy, z + dz))
        if _name(t, x, y, z) == 'ladder' or _name(t, x, y + 1, z) == 'ladder' or _name(t, x, y - 1, z) == 'ladder':
            nxt += [(x, y + 1, z), (x, y - 1, z)]
        for c in nxt:
            if c in seen: continue
            cx, cy, cz = c
            lad = _name(t, cx, cy, cz) == 'ladder' and passable(_name(t, cx, cy + 1, cz)) and 0 <= cy
            if floor_ok(t, cx, cy, cz) or lad:
                seen.add(c); q.append(c)
    bad = []
    for (x, y, z), (spec, nbt) in t.cells.items():
        n = _name(t, x, y, z)
        if n is None or not (n.endswith('_bed') or n == 'chest'): continue
        ok = any((x + dx, y + dy, z + dz) in seen for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)) for dy in (0, 1, -1))
        if not ok: bad.append('%s@%d,%d,%d' % (n, x, y, z))
    return len(seen), bad
