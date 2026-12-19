"""Palettes and building helpers shared by the landmark builders (vanilla blocks only in the base pack)."""
import random

# ---------------------------------------------------------------- palettes (one per biome flavour)
# roles: log, beam (stripped log), planks (floor/furniture), wall (infill), base (foundation), stairs/slab (planks),
# roof/roofslab, fence, gate, door, trapdoor, cstairs/cslab/cwall (stone), glass, accent (decorative block), bed colours...
PALETTES = {
    'plains': dict(log='oak_log', beam='stripped_oak_log', planks='oak_planks', wall='oak_planks', base='cobblestone',
                   stairs='oak_stairs', slab='oak_slab', roof='oak_stairs', roofslab='oak_slab', fence='oak_fence', gate='oak_fence_gate',
                   door='oak_door', trapdoor='oak_trapdoor', cstairs='cobblestone_stairs', cslab='cobblestone_slab', cwall='cobblestone_wall',
                   stone='cobblestone', accent='white_terracotta', bed='red_bed', carpet='red_carpet', flat=False, log_axis=True,
                   villagers='minecraft:village/plains/villagers'),
    'desert': dict(log='cut_sandstone', beam='cut_sandstone', planks='smooth_sandstone', wall='sandstone', base='smooth_sandstone',
                   stairs='sandstone_stairs', slab='sandstone_slab', roof='sandstone_stairs', roofslab='sandstone_slab', fence='jungle_fence', gate='jungle_fence_gate',
                   door='acacia_door', trapdoor='jungle_trapdoor', cstairs='smooth_sandstone_stairs', cslab='smooth_sandstone_slab', cwall='sandstone_wall',
                   stone='sandstone', accent='orange_terracotta', bed='yellow_bed', carpet='yellow_carpet', flat=True, log_axis=False,
                   villagers='minecraft:village/desert/villagers'),
    'savanna': dict(log='acacia_log', beam='stripped_acacia_log', planks='acacia_planks', wall='acacia_planks', base='cobblestone',
                    stairs='acacia_stairs', slab='acacia_slab', roof='acacia_stairs', roofslab='acacia_slab', fence='acacia_fence', gate='acacia_fence_gate',
                    door='acacia_door', trapdoor='acacia_trapdoor', cstairs='cobblestone_stairs', cslab='cobblestone_slab', cwall='cobblestone_wall',
                    stone='cobblestone', accent='orange_terracotta', bed='orange_bed', carpet='orange_carpet', flat=True, log_axis=True,
                    villagers='minecraft:village/savanna/villagers'),
    'taiga': dict(log='spruce_log', beam='stripped_spruce_log', planks='spruce_planks', wall='spruce_planks', base='cobblestone',
                  stairs='spruce_stairs', slab='spruce_slab', roof='spruce_stairs', roofslab='spruce_slab', fence='spruce_fence', gate='spruce_fence_gate',
                  door='spruce_door', trapdoor='spruce_trapdoor', cstairs='cobblestone_stairs', cslab='cobblestone_slab', cwall='cobblestone_wall',
                  stone='cobblestone', accent='brown_terracotta', bed='green_bed', carpet='green_carpet', flat=False, log_axis=True,
                  villagers='minecraft:village/taiga/villagers'),
    # snowy is told apart from taiga by pale stripped-spruce walls, dark oak roofs and doors, and stone-brick masonry
    'snowy': dict(log='spruce_log', beam='stripped_spruce_log', planks='spruce_planks', wall='stripped_spruce_wood', base='stone_bricks',
                  stairs='spruce_stairs', slab='spruce_slab', roof='dark_oak_stairs', roofslab='dark_oak_slab', fence='spruce_fence', gate='spruce_fence_gate',
                  door='dark_oak_door', trapdoor='dark_oak_trapdoor', cstairs='stone_brick_stairs', cslab='stone_brick_slab', cwall='stone_brick_wall',
                  stone='stone_bricks', accent='light_blue_terracotta', bed='light_blue_bed', carpet='light_blue_carpet', flat=False, log_axis=True,
                  villagers='minecraft:village/snowy/villagers'),
}
BIOMES = list(PALETTES)

# direction helpers: x is depth (front at x=0, street to the west), z is width
EAST, WEST, SOUTH, NORTH = 'east', 'west', 'south', 'north'
OPP = {EAST: WEST, WEST: EAST, SOUTH: NORTH, NORTH: SOUTH}


def log(P, axis='y'):
    return '%s[axis=%s]' % (P['log'], axis) if P['log_axis'] else P['log']


def beam(P, axis='y'):
    return '%s[axis=%s]' % (P['beam'], axis) if P['log_axis'] else P['beam']


def stairs(name, facing, half='bottom', shape='straight'):
    return '%s[facing=%s,half=%s,shape=%s]' % (name, facing, half, shape)


def slab(name, typ='bottom'):
    return '%s[type=%s]' % (name, typ)


def door(t, P, x, y, z, facing=EAST, hinge='left'):
    t.set(x, y, z, '%s[facing=%s,half=lower,hinge=%s,open=false]' % (P['door'], facing, hinge))
    t.set(x, y + 1, z, '%s[facing=%s,half=upper,hinge=%s,open=false]' % (P['door'], facing, hinge))


def bed(t, P, x, y, z, facing=EAST, color=None):
    """foot at (x,z), head one step in 'facing' direction."""
    name = color or P['bed']
    dx = {EAST: 1, WEST: -1, SOUTH: 0, NORTH: 0}[facing]
    dz = {EAST: 0, WEST: 0, SOUTH: 1, NORTH: -1}[facing]
    t.set(x, y, z, '%s[facing=%s,part=foot,occupied=false]' % (name, facing))
    t.set(x + dx, y, z + dz, '%s[facing=%s,part=head,occupied=false]' % (name, facing))


def lantern(t, x, y, z, hanging=True):
    t.set(x, y, z, 'lantern[hanging=%s]' % ('true' if hanging else 'false'))


def wall_torch(t, x, y, z, facing):
    t.set(x, y, z, 'wall_torch[facing=%s]' % facing)


def chest(t, x, y, z, facing, loot):
    t.set(x, y, z, 'chest[facing=%s,type=single,waterlogged=false]' % facing, {'id': 'minecraft:chest', 'LootTable': loot})


def barrel(t, x, y, z, facing='up', loot=None):
    nbt = {'id': 'minecraft:barrel'}
    if loot:
        nbt['LootTable'] = loot
    t.set(x, y, z, 'barrel[facing=%s,open=false]' % facing, nbt)


def jigsaw(t, x, y, z, orientation, name, target, pool, final, joint='rollable'):
    t.set(x, y, z, 'jigsaw[orientation=%s]' % orientation,
          {'id': 'minecraft:jigsaw', 'name': name, 'target': target, 'pool': pool, 'final_state': final, 'joint': joint})


def entrance(t, P, z, final=None):
    """The street connection used by the planner to orient the building (front faces WEST)."""
    jigsaw(t, 0, 0, z, 'west_up', 'minecraft:building_entrance', 'minecraft:building_entrance', 'minecraft:empty',
           final or P['base'], 'aligned')


def villager_spot(t, P, x, y, z):
    """A vanilla villagers-pool jigsaw: the planner spawns an unemployed villager there for a fraction of buildings."""
    jigsaw(t, x, y, z, 'up_north', 'minecraft:bottom', 'minecraft:bottom', P['villagers'], P['planks'])


MOD = {}   # compat packs fill this while building modded variants: 'table' (block spec), 'chair' (callable facing -> spec)


def table(t, P, x, y, z, top='slab'):
    if 'table' in MOD:
        t.set(x, y, z, MOD['table'])
        return
    t.set(x, y, z, P['fence'])
    t.set(x, y + 1, z, slab(P['slab'], 'bottom') if top == 'slab' else 'smooth_stone_slab[type=bottom]' if top == 'stone' else 'oak_pressure_plate')


def chair(t, P, x, y, z, away):
    """stair seat whose back is on the 'away' side of the table"""
    if 'chair' in MOD:
        t.set(x, y, z, MOD['chair'](OPP[away]))
        return
    t.set(x, y, z, stairs(P['stairs'], away))


def flower_pot(t, x, y, z, kind='poppy'):
    t.set(x, y, z, 'potted_%s' % kind)


# ---------------------------------------------------------------- structural helpers
def floor(t, P, x0, x1, z0, z1, y=0):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = x in (x0, x1) or z in (z0, z1)
            t.set(x, y, z, P['base'] if edge else P['planks'])


def walls(t, P, x0, x1, z0, z1, h, y0=1, windows=True, win_y=2, pillars=True):
    """Four walls y0..y0+h-1 with corner pillars and glass-pane windows every other bay."""
    for y in range(y0, y0 + h):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if x in (x0, x1) or z in (z0, z1):
                    corner = x in (x0, x1) and z in (z0, z1)
                    t.set(x, y, z, log(P) if (corner and pillars) else P['wall'])
    if windows:
        for z in range(z0 + 2, z1 - 1, 3):
            for x in (x0, x1):
                if x == 0 and abs(z - (z0 + z1) // 2) < 2:
                    continue
                t.set(x, y0 + win_y - 1, z, 'glass_pane')
        for x in range(x0 + 2, x1 - 1, 3):
            for z in (z0, z1):
                t.set(x, y0 + win_y - 1, z, 'glass_pane')


def gable(t, P, x0, x1, z0, z1, y):
    """Gable roof, ridge along z (parallel to the street). Slopes face front/back; gable ends on the side walls."""
    xa, xb = x0, x1
    k = 0
    while xa <= xb:
        for z in range(z0 - 1, z1 + 2):
            if xa == xb:
                t.set(xa, y + k, z, P['planks'])
            else:
                t.set(xa, y + k, z, stairs(P['roof'], EAST))
                t.set(xb, y + k, z, stairs(P['roof'], WEST))
        for x in range(xa + 1, xb):
            t.set(x, y + k, z0, P['wall'])
            t.set(x, y + k, z1, P['wall'])
        xa += 1
        xb -= 1
        k += 1
    return k


def flat_roof(t, P, x0, x1, z0, z1, y, parapet=True):
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, y, z, P['planks'])
            if parapet and (x in (x0, x1) or z in (z0, z1)):
                t.set(x, y + 1, z, slab(P['cslab'], 'bottom'))


def roof(t, P, x0, x1, z0, z1, y, style=None):
    if style is None:
        style = 'flat' if P['flat'] else 'gable'
    if style == 'flat':
        flat_roof(t, P, x0 - 1, x1 + 1, z0 - 1, z1 + 1, y)
        return 2
    return gable(t, P, x0, x1, z0, z1, y)


def porch(t, P, x0, x1, z0, z1, y=0, h=3):
    """open porch in front of the main body: floor, four fence posts and a slab roof."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, y, z, P['planks'])
            t.set(x, y + h, z, slab(P['slab'], 'bottom'))
    for x in (x0, x1):
        for z in (z0, z1):
            for yy in range(1, h):
                t.set(x, y + yy, z, P['fence'])


def chimney(t, P, x, z, y0, y1):
    for y in range(y0, y1 + 1):
        t.set(x, y, z, P['stone'])
    t.set(x, y1 + 1, z, 'campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]')


def stair_up(t, P, x, z, y0, y1, facing_up=EAST):
    """straight stair run along +x (ascending toward EAST) from y0 to y1 inclusive, 1 block wide."""
    for i, y in enumerate(range(y0, y1 + 1)):
        xx = x + i
        t.set(xx, y, z, stairs(P['stairs'], facing_up))
        for yy in range(y0, y):
            pass


def furniture_row_beds(t, P, x, z0, z1, y, step=3, facing=EAST):
    n = 0
    for z in range(z0, z1 + 1, step):
        bed(t, P, x, y, z, facing)
        n += 1
    return n


def rng(seed):
    return random.Random(seed)
