"""Primitives for the house catalogue (tools/house_builders.py): storeys, roofs, and the connection pass.

Why a connection pass: pool elements are placed with knownShape=true (SinglePoolElement#getSettings), so the game does NOT recompute
neighbour-dependent block states. Glass panes, fences, iron bars and walls must therefore carry their connections in the template,
exactly like vanilla village templates do; otherwise they show up as lone posts.
"""
from nbtlib import parse_block
from landmark_lib import (EAST, WEST, SOUTH, NORTH, log, beam, stairs, slab, door, bed, lantern, chest, barrel, jigsaw, entrance,
                          villager_spot)

DIRS = {EAST: (1, 0), WEST: (-1, 0), SOUTH: (0, 1), NORTH: (0, -1)}
NONSOLID_SUFFIX = ('_stairs', '_slab', '_door', '_trapdoor', '_fence', '_fence_gate', '_wall', '_pane', '_bed', '_carpet', '_candle',
                   '_leaves', '_sapling', '_torch', '_plate', '_button')
NONSOLID = {'air', 'water', 'lava', 'glass_pane', 'iron_bars', 'lantern', 'torch', 'wall_torch', 'campfire', 'chest', 'ladder', 'brewing_stand',
            'cauldron', 'water_cauldron', 'lava_cauldron', 'composter', 'grindstone', 'anvil', 'bell', 'lectern', 'flower_pot', 'chain',
            'stonecutter', 'enchanting_table', 'cake', 'dirt_path', 'farmland', 'poppy', 'dandelion', 'cornflower', 'azure_bluet', 'oxeye_daisy',
            'allium', 'grass', 'fern', 'sweet_berry_bush', 'wheat', 'carrots', 'potatoes', 'beetroots', 'vine', 'lily_pad', 'cactus'}


def _name(t, x, y, z):
    spec = t.get(x, y, z)
    if spec is None:
        return None
    name, _ = parse_block(spec)
    name = name.split(':', 1)[1]
    if name == 'jigsaw':      # a jigsaw turns into its final_state when placed
        nbt = t.cells[(x, y, z)][1] or {}
        name = parse_block(nbt.get('final_state', 'minecraft:air'))[0].split(':', 1)[1]
    return name


def is_solid(name):
    if name is None or name in NONSOLID or name.startswith('potted_'):
        return False
    return not name.endswith(NONSOLID_SUFFIX)


def connect(t):
    """Writes north/south/east/west (and up for walls) on every pane, bar, fence and wall of the template from its neighbours."""
    for (x, y, z), (spec, nbt) in list(t.cells.items()):
        name, props = parse_block(spec)
        short = name.split(':', 1)[1]
        pane = short in ('glass_pane', 'iron_bars') or short.endswith('_stained_glass_pane')
        fence = short.endswith('_fence')
        wall = short.endswith('_wall')
        if not (pane or fence or wall) or any(k in props for k in (EAST, WEST, NORTH, SOUTH)):
            continue
        links = {}
        for d, (dx, dz) in DIRS.items():
            n = _name(t, x + dx, y, z + dz)
            ok = is_solid(n)
            if n is not None:
                if pane and (n in ('glass_pane', 'iron_bars') or n.endswith('_pane') or n.endswith('_wall')): ok = True
                if fence and (n.endswith('_fence') or n.endswith('_fence_gate')): ok = True
                if wall and (n.endswith('_wall') or n in ('glass_pane', 'iron_bars') or n.endswith('_fence_gate')): ok = True
            links[d] = ok
        if wall:
            above = _name(t, x, y + 1, z)
            tall = above is not None and (is_solid(above) or above.endswith('_wall'))
            straight = (links[EAST] and links[WEST] and not links[NORTH] and not links[SOUTH]) or \
                       (links[NORTH] and links[SOUTH] and not links[EAST] and not links[WEST])
            for d in DIRS: props[d] = ('tall' if tall else 'low') if links[d] else 'none'
            props['up'] = 'false' if (straight and above in (None, 'air')) else 'true'
            props['waterlogged'] = 'false'
        else:
            for d in DIRS: props[d] = 'true' if links[d] else 'false'
            props['waterlogged'] = 'false'
        t.cells[(x, y, z)] = ('%s[%s]' % (name, ','.join('%s=%s' % kv for kv in sorted(props.items()))), nbt)
    return t


# ---------------------------------------------------------------- structure primitives
def storey(t, P, x0, x1, z0, z1, y, h, wall=None, corner=None, edge=None, win=('f', 'b', 'l', 'r'), step=3, tall=False):
    """One floor: floor plate at y, walls y+1..y+h with corner posts, windows at y+2 (and y+3 when tall) on the chosen faces
    (f = front x0, b = back x1, l = low z, r = high z)."""
    wall = wall or P['wall']
    corner = corner or log(P)
    edge = edge or P['base']
    if P['flat'] and y > 0:
        edge = P['accent']      # flat-roofed palettes (desert, savanna): a terracotta band marks each upper floor
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            border = x in (x0, x1) or z in (z0, z1)
            t.set(x, y, z, edge if border else P['planks'])
            if border:
                c = x in (x0, x1) and z in (z0, z1)
                for yy in range(y + 1, y + h + 1):
                    t.set(x, yy, z, corner if c else wall)
            else:
                for yy in range(y + 1, y + h + 1):
                    t.set(x, yy, z, 'air')
    ys = (y + 2, y + 3) if tall else (y + 2,)
    for face in win:
        if face in ('f', 'b'):
            xx = x0 if face == 'f' else x1
            for z in range(z0 + 2, z1 - 1, step):
                for yy in ys: t.set(xx, yy, z, 'glass_pane')
        else:
            zz = z0 if face == 'l' else z1
            for x in range(x0 + 2, x1 - 1, step):
                for yy in ys: t.set(x, yy, zz, 'glass_pane')


def front_door(t, P, x, z, y=1):
    """Door in the front wall at (x, z) plus the street-connection jigsaw at the lot edge (x = 0)."""
    t.set(x, y, z, 'air'); t.set(x, y + 1, z, 'air')
    door(t, P, x, y, z, EAST)
    if x > 0:
        for xx in range(1, x):
            if t.get(xx, 0, z) is None: t.set(xx, 0, z, 'dirt_path')
    entrance(t, P, z, final='minecraft:dirt_path' if x > 0 else None)


def gable_z(t, P, x0, x1, z0, z1, y, oz=1, wall=None, stair=None, ridge=None):
    """Roof with its ridge parallel to the street (slopes face front and back). oz = side overhang."""
    wall = wall or P['wall']; stair = stair or P['roof']; ridge = ridge or P['planks']
    xa, xb, k = x0, x1, 0
    while xa <= xb:
        for z in range(z0 - oz, z1 + oz + 1):
            if xa == xb:
                t.set(xa, y + k, z, ridge)
            else:
                t.set(xa, y + k, z, stairs(stair, EAST))
                t.set(xb, y + k, z, stairs(stair, WEST))
        for x in range(xa + 1, xb):
            t.set(x, y + k, z0, wall); t.set(x, y + k, z1, wall)
        xa += 1; xb -= 1; k += 1
    return k


def gable_x(t, P, x0, x1, z0, z1, y, of=0, ob=0, oz=1, wall=None, stair=None, ridge=None):
    """Roof with its ridge perpendicular to the street (the gable end faces the street). of / ob = front / back overhang."""
    wall = wall or P['wall']; stair = stair or P['roof']; ridge = ridge or P['planks']
    za, zb, k = z0 - oz, z1 + oz, 0
    while za <= zb:
        for x in range(x0 - of, x1 + ob + 1):
            if za == zb:
                t.set(x, y + k, za, ridge)
            else:
                t.set(x, y + k, za, stairs(stair, SOUTH))
                t.set(x, y + k, zb, stairs(stair, NORTH))
        for z in range(za + 1, zb):
            t.set(x0, y + k, z, wall); t.set(x1, y + k, z, wall)
        za += 1; zb -= 1; k += 1
    return k


def flat(t, P, x0, x1, z0, z1, y, parapet='slab'):
    """Flat roof / terrace. parapet: 'slab', 'wall' (low wall all around), 'crenel' (battlements) or None."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, y, z, P['planks'])
            if x in (x0, x1) or z in (z0, z1):
                if parapet == 'slab': t.set(x, y + 1, z, slab(P['cslab']))
                elif parapet == 'wall': t.set(x, y + 1, z, P['cwall'])
                elif parapet == 'crenel' and (x + z) % 2 == 0: t.set(x, y + 1, z, P['stone'])


def roof(t, P, kind, x0, x1, z0, z1, y, **kw):
    """Gable in wooded biomes, flat terrace in the flat-roofed palettes (desert, savanna)."""
    if P['flat']:
        flat(t, P, x0, x1, z0, z1, y, parapet='slab')
        return 2
    return (gable_z if kind == 'z' else gable_x)(t, P, x0, x1, z0, z1, y, **kw)


def stair_run(t, P, x, z, y, h=3):
    """Inner stair rising toward +x from (x, y) to the floor plate of the next storey (plate at y + h). It has h + 1 steps: the last
    one sits IN the plate layer so its top is flush with the upper floor. Headroom (and the hole in the plate) is cleared above."""
    for i in range(h + 1):
        t.set(x + i, y + i, z, stairs(P['stairs'], EAST))
        for yy in range(y + i + 1, y + i + 4):
            t.set(x + i, yy, z, 'air')


def chimney(t, P, x, z, y0, y1):
    """Stone stack with a lit campfire on top: the campfire smoke makes the chimney smoke (client-side particles, no block entity
    needed) and lights the roof, which keeps mobs from spawning there."""
    for y in range(y0, y1 + 1): t.set(x, y, z, P['stone'])
    t.set(x, y1 + 1, z, 'campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]')


def table_set(t, P, x, y, z, axis='z'):
    t.set(x, y, z, P['fence']); t.set(x, y + 1, z, 'oak_pressure_plate' if False else P['carpet'])
    if axis == 'z':
        t.set(x, y, z - 1, stairs(P['stairs'], NORTH)); t.set(x, y, z + 1, stairs(P['stairs'], SOUTH))
    else:
        t.set(x - 1, y, z, stairs(P['stairs'], WEST)); t.set(x + 1, y, z, stairs(P['stairs'], EAST))


def home_chest(t, x, y, z, facing=WEST):
    chest(t, x, y, z, facing, 'bigcities:chests/city/household')
