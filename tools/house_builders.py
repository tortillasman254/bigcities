"""
House catalogue: ten distinct house TYPES, two variants each (v = 0 / 1), built from vanilla blocks with the biome palettes of
landmark_lib.PALETTES. Front wall faces the street (west, x = 0); every house carries a 'minecraft:building_entrance' jigsaw on the
lot edge, beds, a household chest and 'villagers' jigsaws, so it can be dropped into the city house pools as-is.
Depth (D) is at most 11 and width at most 19, the sizes the city planner's rows accept.

NOT WIRED YET: gen_houses.py only writes the templates (and previews). No template pool references them, so the mod does not use them
until a later iteration adds them to bigcities:city/<biome>/houses.
"""
from nbtlib import Template
from landmark_lib import EAST, WEST, SOUTH, NORTH, log, beam, stairs, slab, door, bed, lantern, barrel, entrance, villager_spot
from house_lib import storey, front_door, gable_z, gable_x, flat, roof, stair_run, chimney, table_set, home_chest

FURNACE = 'furnace[facing=west,lit=false]'


def desert(P):
    return P['wall'] == 'sandstone'


def wool(P):
    return P['carpet'].replace('_carpet', '_wool')


def pyramid(t, P, x0, x1, z0, z1, y):
    """Four-sided roof. Corners are slabs (corner stair shapes are not recomputed at placement, see house_lib)."""
    k = 0
    while x0 + k <= x1 - k and z0 + k <= z1 - k:
        a, b, c, d = x0 + k, x1 - k, z0 + k, z1 - k
        for x in range(a, b + 1):
            for z in range(c, d + 1):
                if x not in (a, b) and z not in (c, d):
                    continue
                corner = x in (a, b) and z in (c, d)
                if corner or a == b or c == d: t.set(x, y + k, z, slab(P['roofslab']))
                elif x == a: t.set(x, y + k, z, stairs(P['roof'], EAST))
                elif x == b: t.set(x, y + k, z, stairs(P['roof'], WEST))
                elif z == c: t.set(x, y + k, z, stairs(P['roof'], SOUTH))
                else: t.set(x, y + k, z, stairs(P['roof'], NORTH))
        k += 1
    return k


# ================================================================ 1. TOWNHOUSE — narrow three-storey row house with jettied upper floors
def townhouse(P, v):
    D, W = 9, (7 if v == 0 else 9)
    t = Template(D, 18, W)
    z0, z1, zc = 0, W - 1, W // 2
    storey(t, P, 1, 8, z0, z1, 0, 3, wall=P['stone'], win=('b',))
    storey(t, P, 0, 8, z0, z1, 4, 3, edge=beam(P, 'z'), win=('f', 'b'), step=2)
    storey(t, P, 0, 8, z0, z1, 8, 3, edge=beam(P, 'z'), win=('f',), step=2)
    front_door(t, P, 1, zc)
    for z in (zc - 2, zc + 2):
        if z0 < z < z1: t.set(1, 2, z, 'glass_pane')
    for z in (z0, z1): t.set(0, 3, z, stairs(P['stairs'], EAST, 'top'))       # corbels under the jetty
    if P['flat']: flat(t, P, 0, 8, z0, z1, 12, 'slab')
    else: gable_z(t, P, 0, 8, z0, z1, 12, oz=0)
    stair_run(t, P, 2, z1 - 1, 1, 3)
    stair_run(t, P, 2, z0 + 1, 5, 3)
    t.set(7, 1, z0 + 1, FURNACE); t.set(7, 1, zc, 'crafting_table')
    barrel(t, 7, 1, z0 + 2)
    lantern(t, 5, 3, zc)
    bed(t, P, 6, 5, zc, EAST)
    if v == 1: bed(t, P, 6, 5, zc + 1, EAST, 'white_bed')
    home_chest(t, 7, 5, z1 - 1)
    lantern(t, 5, 7, zc)
    bed(t, P, 6, 9, z1 - 1, EAST)
    home_chest(t, 7, 9, zc)
    t.set(4, 9, zc, P['carpet'])
    villager_spot(t, P, 6, 0, zc)
    villager_spot(t, P, 4, 4, zc)
    return t


# ================================================================ 2. SHOP HOUSE — open shop front with a striped awning, flat above
def shop_house(P, v):
    D, W = 9, (9 if v == 0 else 11)
    t = Template(D, 16, W)
    z0, z1 = 1, W - 2
    zc = (z0 + z1) // 2
    storey(t, P, 1, 8, z0, z1, 0, 3, win=('b', 'l', 'r'))
    storey(t, P, 1, 8, z0, z1, 4, 3, win=('f', 'b'), step=2)
    for z in range(z0 + 1, z1 - 2):                                           # counter and open shop window
        t.set(1, 1, z, P['planks']); t.set(1, 2, z, 'air')
    front_door(t, P, 1, z1 - 1)
    for z in range(z0, z1 + 1):                                               # striped awning
        t.set(0, 3, z, wool(P) if (z - z0) % 2 == 0 else 'white_wool')
    for y in (1, 2): t.set(0, y, z0, P['fence'])
    if P['flat']: flat(t, P, 1, 8, z0, z1, 8, 'slab')
    else: gable_x(t, P, 1, 8, z0, z1, 8, of=1, ob=0)
    for z in range(z0 + 1, z0 + 4):                                           # stock on the back wall
        barrel(t, 7, 1, z)
        if z != z0 + 2: barrel(t, 7, 2, z)
    t.set(5, 1, z0 + 1, 'hay_block[axis=y]')
    t.set(2, 2, zc, 'air'); lantern(t, 4, 3, zc)
    stair_run(t, P, 3, z1 - 1, 1, 3)
    bed(t, P, 6, 5, z0 + 1, EAST)
    if v == 1: bed(t, P, 6, 5, z0 + 3, EAST, 'white_bed')
    home_chest(t, 7, 5, zc)
    t.set(2, 5, z0 + 1, 'crafting_table')
    lantern(t, 4, 7, zc)
    villager_spot(t, P, 4, 0, zc)
    villager_spot(t, P, 4, 4, z0 + 2)
    return t


# ================================================================ 3. VILLA — two storeys behind a columned veranda with a balcony
def villa(P, v):
    D, W = 11, (15 if v == 0 else 17)
    t = Template(D, 18, W)
    z0, z1 = 1, W - 2
    zc = (z0 + z1) // 2
    storey(t, P, 2, 10, z0, z1, 0, 4, win=('f', 'b', 'l', 'r'), tall=True)
    storey(t, P, 2, 10, z0, z1, 5, 3, win=('f', 'b', 'l', 'r'))
    for z in range(z0, z1 + 1):                                               # veranda floor, balcony floor and railing
        for x in (0, 1):
            t.set(x, 0, z, P['planks']); t.set(x, 5, z, P['planks'])
        t.set(0, 6, z, P['fence'])
    t.set(1, 6, z0, P['fence']); t.set(1, 6, z1, P['fence'])
    cols = sorted(set(list(range(z0, z1 + 1, 4)) + [z1]))
    for z in cols:
        if abs(z - zc) < 1: continue
        for y in range(1, 5): t.set(0, y, z, log(P))
    front_door(t, P, 2, zc)
    t.set(2, 6, zc, 'air'); t.set(2, 7, zc, 'air'); door(t, P, 2, 6, zc, EAST)   # balcony door
    k = roof(t, P, 'z', 2, 10, z0, z1, 9)
    chimney(t, P, 9, z0 + 1, 1, 9 + k)
    stair_run(t, P, 4, z1 - 1, 1, 4)
    table_set(t, P, 6, 1, z0 + 3)
    t.set(9, 1, z0 + 2, FURNACE); t.set(9, 1, z0 + 3, 'crafting_table'); barrel(t, 9, 1, z0 + 4)
    for z in (zc - 2, zc + 2): lantern(t, 6, 4, z)
    t.set(5, 1, zc, P['carpet']); t.set(6, 1, zc, P['carpet'])
    n = 0
    for z in range(z0 + 1, z1 - 3, 3):
        bed(t, P, 8, 6, z, EAST, [P['bed'], 'white_bed', 'light_gray_bed'][n % 3]); n += 1
    home_chest(t, 9, 6, z1 - 3)
    home_chest(t, 3, 6, z0 + 1, EAST)
    for z in (zc - 2, zc + 2): lantern(t, 6, 8, z)
    villager_spot(t, P, 5, 0, zc + 1)
    villager_spot(t, P, 5, 5, zc)
    villager_spot(t, P, 5, 5, z0 + 2)
    return t


# ================================================================ 4. COURTYARD HOUSE — three wings around a walled yard
def courtyard_house(P, v):
    D, W = 11, (13 if v == 0 else 15)
    t = Template(D, 12, W)
    z0, z1 = 1, W - 2
    zc = (z0 + z1) // 2
    la, lb, ra, rb = z0, z0 + 3, z1 - 3, z1                                    # z ranges of the left and right wings
    storey(t, P, 0, 6, la, lb, 0, 3, win=())
    storey(t, P, 0, 6, ra, rb, 0, 3, win=())
    storey(t, P, 6, 10, z0, z1, 0, 3, win=('b',))
    for z in (la + 1, la + 2, ra + 1, ra + 2): t.set(0, 2, z, 'glass_pane')    # street windows of the wings
    for x in (2, 4):
        t.set(x, 2, lb, 'glass_pane'); t.set(x, 2, ra, 'glass_pane')           # yard windows
    for z in (la + 1, ra + 2):                                                  # doorways wings <-> back wing
        t.set(6, 1, z, 'air'); t.set(6, 2, z, 'air')
    for x in range(0, 6):                                                       # paved yard and its street wall
        for z in range(lb + 1, ra):
            t.set(x, 0, z, P['stone'] if (x + z) % 2 else P['base'])
    for z in range(lb + 1, ra):
        if z != zc: t.set(0, 1, z, P['cwall'])
    entrance(t, P, zc, final='minecraft:' + P['stone'])
    t.set(6, 1, zc, 'air'); t.set(6, 2, zc, 'air'); door(t, P, 6, 1, zc, EAST)
    if P['flat']:
        flat(t, P, 0, 6, la, lb, 4, 'slab'); flat(t, P, 0, 6, ra, rb, 4, 'slab'); flat(t, P, 6, 10, z0, z1, 4, 'slab')
    else:
        gable_x(t, P, 0, 5, la, lb, 4, oz=0); gable_x(t, P, 0, 5, ra, rb, 4, oz=0)
        gable_z(t, P, 6, 10, z0, z1, 4)
    for y in (1, 2): t.set(3, y, lb + 1, P['fence'])                            # yard lamp, bench, pots
    t.set(3, 3, lb + 1, 'lantern[hanging=false]')
    t.set(4, 1, ra - 1, stairs(P['stairs'], NORTH))
    t.set(1, 1, ra - 1, 'potted_cactus' if desert(P) else 'potted_poppy')
    if v == 1:
        t.set(2, 1, zc + 1, P['stone']); t.set(2, 2, zc + 1, 'potted_cactus' if desert(P) else 'potted_azure_bluet')
    t.set(1, 1, la + 1, FURNACE.replace('west', 'east')); t.set(1, 1, la + 2, 'crafting_table'); barrel(t, 3, 1, la + 1)   # kitchen wing
    bed(t, P, 2, 1, ra + 1, WEST); home_chest(t, 4, 1, ra + 2, WEST)                                                       # bedroom wing
    for z in range(z0 + 3, z1 - 2, 3):                                          # back wing: beds on the back wall
        if abs(z - zc) < 1: continue
        bed(t, P, 8, 1, z, EAST)
    table_set(t, P, 8, 1, zc)
    home_chest(t, 9, 1, z0 + 1)
    for z in (z0 + 2, z1 - 2): lantern(t, 8, 3, z)
    villager_spot(t, P, 7, 0, zc + 1)
    villager_spot(t, P, 3, 0, ra + 1)
    return t


# ================================================================ 5. TOWER HOUSE — slim stone tower, wooden top floor or battlements
def tower_house(P, v):
    D, W = 9, 9
    t = Template(D, 22, W)
    S = P['stone']
    for y in (0, 4, 8):
        storey(t, P, 1, 7, 1, 7, y, 3, wall=S, corner=S, edge=S, win=())
        if y > 0:
            t.set(1, y + 2, 4, 'glass_pane'); t.set(4, y + 2, 1, 'glass_pane'); t.set(4, y + 2, 7, 'glass_pane')
    t.set(4, 2, 1, 'glass_pane'); t.set(4, 2, 7, 'glass_pane')
    front_door(t, P, 1, 4)
    if v == 0:
        storey(t, P, 0, 8, 0, 8, 12, 3, edge=beam(P, 'z'), win=('f', 'l', 'r'), step=3)   # jettied wooden top floor
        if P['flat']: flat(t, P, 0, 8, 0, 8, 16, 'slab')
        else: pyramid(t, P, 0, 8, 0, 8, 16)
        bed(t, P, 2, 13, 2, EAST); home_chest(t, 2, 13, 6, EAST); lantern(t, 4, 15, 4)
        top = 12
    else:
        flat(t, P, 1, 7, 1, 7, 12, 'crenel')
        for y in (13, 14): t.set(4, y, 4, P['fence'])
        t.set(4, 15, 4, 'lantern[hanging=false]')
        top = 12
    for y in range(1, top + 1): t.set(6, y, 4, 'ladder[facing=west,waterlogged=false]')    # ladder on the back wall, through every floor
    t.set(6, 1, 2, FURNACE); t.set(6, 1, 6, 'crafting_table'); barrel(t, 2, 1, 6)
    lantern(t, 3, 3, 4)
    bed(t, P, 2, 5, 2, EAST); home_chest(t, 2, 5, 6, EAST); lantern(t, 3, 7, 4)
    bed(t, P, 2, 9, 6, EAST, 'white_bed'); t.set(2, 9, 2, 'bookshelf'); t.set(2, 10, 2, 'bookshelf'); lantern(t, 3, 11, 4)
    villager_spot(t, P, 4, 0, 3)
    villager_spot(t, P, 4, 4, 3)
    return t


# ================================================================ 6. COTTAGE — L-shaped single storey with a fenced front garden
def cottage(P, v):
    D, W = 9, (11 if v == 0 else 13)
    t = Template(D, 10, W)
    z0, z1 = 1, W - 2
    wa, wb = z0, z0 + 3                                                         # the front wing
    storey(t, P, 0, 3, wa, wb, 0, 3, win=())
    storey(t, P, 3, 8, z0, z1, 0, 3, win=('b', 'r'))
    t.set(3, 1, wa + 1, 'air'); t.set(3, 2, wa + 1, 'air')                      # doorway wing <-> main room
    t.set(0, 2, wa + 1, 'glass_pane'); t.set(0, 2, wa + 2, 'glass_pane')
    dz = wb + 3
    front_door(t, P, 3, dz)
    for z in range(wb + 2, z1, 2):
        if z != dz: t.set(3, 2, z, 'glass_pane')
    if P['flat']:
        flat(t, P, 0, 3, wa, wb, 4, 'slab'); flat(t, P, 3, 8, z0, z1, 4, 'slab')
    else:
        gable_z(t, P, 3, 8, z0, z1, 4)
        gable_x(t, P, 0, 4, wa, wb, 4, oz=1)
    for z in range(wb + 1, z1 + 1):                                              # garden fence, gate gap in front of the door
        if z != dz: t.set(0, 1, z, P['fence'])
    for x in (1, 2): t.set(x, 1, z1, P['fence'])
    if not desert(P):
        for (x, z, f) in ((1, wb + 1, 'poppy'), (2, z1 - 1, 'dandelion'), (1, z1 - 1, 'cornflower')):
            if z != dz:
                t.set(x, 0, z, 'grass_block'); t.set(x, 1, z, f)
    t.set(2, 1, wb + 1, 'composter[level=2]')
    barrel(t, 1, 1, wa + 1); t.set(2, 1, wa + 2, 'hay_block[axis=y]')            # pantry wing
    t.set(7, 1, z0 + 1, FURNACE); t.set(7, 1, z0 + 2, 'crafting_table')
    bed(t, P, 6, 1, z1 - 1, EAST)
    if v == 1: bed(t, P, 6, 1, z1 - 3, EAST, 'white_bed')
    home_chest(t, 7, 1, z0 + 3)
    table_set(t, P, 5, 1, z0 + 2)
    lantern(t, 5, 3, dz)
    chimney(t, P, 7, z0 + 1, 2, 7)
    villager_spot(t, P, 5, 0, dz)
    return t


# ================================================================ 7. LONGHOUSE — long low hall under a steep roof, a row of beds
def longhouse(P, v):
    D, W = 7, (15 if v == 0 else 19)
    t = Template(D, 11, W)
    z0, z1 = 1, W - 2
    zc = (z0 + z1) // 2
    storey(t, P, 0, 6, z0, z1, 0, 3, win=('f', 'b'), step=3)
    front_door(t, P, 0, zc)
    k = roof(t, P, 'z', 0, 6, z0, z1, 4)
    n = 0
    for z in range(z0 + 1, z1, 2):
        if abs(z - zc) <= 1: continue
        bed(t, P, 4, 1, z, EAST, [P['bed'], 'white_bed', 'brown_bed'][n % 3]); n += 1
    t.set(2, 1, zc + 3, 'campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]')
    t.set(2, 0, zc + 3, P['stone'])
    table_set(t, P, 2, 1, zc - 3)
    home_chest(t, 1, 1, z0 + 1, EAST); home_chest(t, 1, 1, z1 - 1, EAST)
    for z in (z0 + 3, zc, z1 - 3): lantern(t, 3, 3, z)
    chimney(t, P, 5, zc, 4, 4 + k)
    villager_spot(t, P, 2, 0, zc)
    villager_spot(t, P, 2, 0, z0 + 3)
    villager_spot(t, P, 2, 0, z1 - 3)
    return t


# ================================================================ 8. MANOR — symmetrical two-storey mansion with a portico
def manor(P, v):
    D, W = 11, (17 if v == 0 else 19)
    t = Template(D, 20, W)
    z0, z1 = 1, W - 2
    zc = (z0 + z1) // 2
    storey(t, P, 1, 10, z0, z1, 0, 4, wall=P['stone'], win=('f', 'b', 'l', 'r'), tall=True)
    storey(t, P, 1, 10, z0, z1, 5, 4, wall=P['accent'], win=('f', 'b', 'l', 'r'), tall=True)
    for z in range(zc - 2, zc + 3):                                              # portico: floor, balcony, railing, columns
        t.set(0, 0, z, P['base']); t.set(0, 5, z, P['planks']); t.set(0, 6, z, P['fence'])
    for z in (zc - 2, zc + 2):
        for y in range(1, 5): t.set(0, y, z, log(P))
    for z in (zc - 1, zc, zc + 1):
        for y in (1, 2, 3, 6, 7): t.set(1, y, z, P['stone'] if y < 5 else P['accent'])
    front_door(t, P, 1, zc)
    t.set(1, 6, zc, 'air'); t.set(1, 7, zc, 'air'); door(t, P, 1, 6, zc, EAST)
    k = roof(t, P, 'z', 1, 10, z0, z1, 10)
    chimney(t, P, 9, z0 + 1, 1, 10 + k); chimney(t, P, 9, z1 - 1, 1, 10 + k)
    stair_run(t, P, 4, z1 - 2, 1, 4)
    for z in (z0 + 3, z0 + 6): table_set(t, P, 6, 1, z)
    for y in (1, 2, 3):
        for z in range(zc + 2, z1 - 3): t.set(9, y, z, 'bookshelf')
    t.set(9, 1, z0 + 2, FURNACE); t.set(9, 1, z0 + 3, FURNACE); t.set(9, 1, z0 + 4, 'crafting_table'); barrel(t, 9, 1, z0 + 5)
    for z in (zc - 3, zc + 3): lantern(t, 5, 4, z)
    for x in (2, 3, 4): t.set(x, 1, zc, P['carpet'])
    n = 0
    for z in range(z0 + 1, z1 - 4, 3):
        bed(t, P, 8, 6, z, EAST, [P['bed'], 'white_bed', 'light_gray_bed', 'purple_bed'][n % 4]); n += 1
    home_chest(t, 9, 6, z1 - 4); home_chest(t, 3, 6, z0 + 1, EAST)
    t.set(3, 6, z0 + 3, 'bookshelf'); t.set(3, 7, z0 + 3, 'bookshelf')
    for z in (zc - 3, zc + 3): lantern(t, 5, 9, z)
    villager_spot(t, P, 5, 0, zc + 1)
    villager_spot(t, P, 6, 5, zc)
    villager_spot(t, P, 6, 5, z0 + 2)
    return t


# ================================================================ 9. HALF-TIMBERED — stone ground floor, timber frame above, gable to the street
def half_timbered(P, v):
    D, W = 9, (9 if v == 0 else 11)
    t = Template(D, 16, W)
    z0, z1 = 1, W - 2
    zc = (z0 + z1) // 2
    storey(t, P, 1, 8, z0, z1, 0, 3, wall=P['stone'], win=('b',))
    storey(t, P, 0, 8, z0, z1, 4, 3, wall=P['accent'], edge=beam(P, 'z'), win=())
    for y in (5, 6, 7):                                                           # timber frame: posts every other block
        for z in range(z0, z1 + 1, 2): t.set(0, y, z, log(P)); t.set(8, y, z, log(P))
        for x in range(0, 9, 2): t.set(x, y, z0, log(P)); t.set(x, y, z1, log(P))
    for z in range(z0 + 1, z1, 2): t.set(0, 6, z, 'glass_pane')
    for x in (3, 5): t.set(x, 6, z0, 'glass_pane'); t.set(x, 6, z1, 'glass_pane')
    front_door(t, P, 1, zc)
    for z in (zc - 2, zc + 2):
        if z0 < z < z1: t.set(1, 2, z, 'glass_pane')
    for z in (z0, z1): t.set(0, 3, z, stairs(P['stairs'], EAST, 'top'))
    if P['flat']:
        flat(t, P, 0, 8, z0, z1, 8, 'slab')
    else:
        k = gable_x(t, P, 0, 8, z0, z1, 8, wall=P['accent'])
        for i in range(k - 1): t.set(0, 8 + i, zc, log(P))                        # king post in the street gable
    stair_run(t, P, 3, z1 - 1, 1, 3)
    t.set(7, 1, z0 + 1, FURNACE); t.set(7, 1, z0 + 2, 'crafting_table'); barrel(t, 7, 1, zc + 1)
    table_set(t, P, 4, 1, z0 + 2)
    lantern(t, 5, 3, zc)
    bed(t, P, 6, 5, z0 + 1, EAST)
    if v == 1: bed(t, P, 6, 5, z0 + 3, EAST, 'white_bed')
    home_chest(t, 7, 5, zc + 1)
    lantern(t, 4, 7, zc)
    villager_spot(t, P, 5, 0, zc)
    villager_spot(t, P, 3, 4, z0 + 2)
    return t


# ================================================================ 10. TERRACE HOUSE — flat roof garden reached by an outside stair
def terrace_house(P, v):
    D, W = 9, (9 if v == 0 else 11)
    t = Template(D, 10, W)
    z0, z1 = 0, W - 2
    zc = (z0 + z1) // 2
    storey(t, P, 0, 8, z0, z1, 0, 3, wall=P['stone'], win=('f', 'b', 'l'))
    front_door(t, P, 0, zc)
    flat(t, P, 0, 8, z0, z1, 4, 'wall')
    for i in range(4):                                                            # outside stair along the right wall
        x, y = 2 + i, 1 + i
        t.set(x, y, W - 1, stairs(P['cstairs'], EAST))
        for yy in range(0, y): t.set(x, yy, W - 1, P['stone'])
    t.set(5, 5, z1, 'air'); t.set(6, 5, z1, 'air')                                # gap in the parapet at the top of the stair
    for yy in range(0, 5): t.set(6, yy, W - 1, P['stone'])
    for (x, z) in ((2, z0 + 1), (2, z1 - 2), (6, z0 + 1)):                          # pergola
        for y in (5, 6): t.set(x, y, z, P['fence'])
    for x in range(2, 7):
        for z in range(z0 + 1, z1 - 1):
            if (x + z) % 2 == 0: t.set(x, 7, z, slab(P['slab']))
    t.set(7, 5, z0 + 1, 'hay_block[axis=y]')
    t.set(4, 5, z0 + 1, stairs(P['stairs'], SOUTH))
    t.set(1, 5, z0 + 1, 'potted_cactus' if desert(P) else 'potted_dandelion') if False else None
    t.set(7, 1, z0 + 1, FURNACE); t.set(7, 1, z0 + 2, 'crafting_table')
    bed(t, P, 6, 1, z1 - 1, EAST)
    if v == 1: bed(t, P, 6, 1, z1 - 3, EAST, 'white_bed')
    home_chest(t, 7, 1, zc)
    table_set(t, P, 3, 1, z0 + 2)
    lantern(t, 4, 3, zc)
    villager_spot(t, P, 4, 0, zc + 1)
    return t


HOUSES = {
    'townhouse': townhouse, 'shop_house': shop_house, 'villa': villa, 'courtyard_house': courtyard_house, 'tower_house': tower_house,
    'cottage': cottage, 'longhouse': longhouse, 'manor': manor, 'half_timbered': half_timbered, 'terrace_house': terrace_house,
}
