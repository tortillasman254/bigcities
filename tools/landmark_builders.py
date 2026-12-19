"""
One builder per landmark type. Each takes (P, variant, mod) and returns a Template (front wall at x=0, street to the west).
  P       palette dict of the biome flavour (see landmark_lib.PALETTES)
  variant 0 or 1: two distinct designs per type (different footprint / roof / floor plan)
  mod     None for the vanilla base pack; a dict of block overrides for compat packs (tavern / kitchen prototype)
Every building that needs real job sites contains the genuine vanilla workstation block.
Depth (D) is kept <= 11 so a building fits the standard 11-13 deep rows of the city planner.
"""
from nbtlib import Template
from landmark_lib import *

CITY = 'bigcities:chests/city/'
# City containers use the deliberately poor tables of tools/gen_loot.py, never the vanilla village tables (see that file).
W_LOOT = {
    'butcher': CITY + 'provisions', 'fisher': CITY + 'provisions', 'shepherd': CITY + 'provisions', 'tannery': CITY + 'provisions',
    'tool': CITY + 'stock', 'armor': CITY + 'stock', 'weapon': CITY + 'stock', 'mason': CITY + 'stock', 'fletcher': CITY + 'stock',
    'cartog': CITY + 'civic', 'temple': CITY + 'civic',
    'house': CITY + 'household',
}


def M(mod, key, default):
    """block override lookup for compat packs"""
    return (mod or {}).get(key, default)


# ---------------------------------------------------------------- generic body
def body(D, W, h, P, floors=1, roof_style=None, h2=3, windows=True, front_door=True, door_z=None, pillars=True):
    """Returns (template, info). Body occupies x 0..D-1, z 1..W-2; floor at y=0."""
    z0, z1 = 1, W - 2
    top = h + 1 + (h2 + 1 if floors == 2 else 0)   # first roof layer index
    H = top + (D // 2 + 3 if not P['flat'] and roof_style != 'flat' else 4) + 2
    t = Template(D, H, W)
    floor(t, P, 0, D - 1, z0, z1)
    walls(t, P, 0, D - 1, z0, z1, h, windows=windows, pillars=pillars)
    if floors == 2:
        for x in range(0, D):
            for z in range(z0, z1 + 1):
                t.set(x, h + 1, z, P['base'] if (x in (0, D - 1) or z in (z0, z1)) else P['planks'])
        walls(t, P, 0, D - 1, z0, z1, h2, y0=h + 2, windows=windows, win_y=2, pillars=pillars)
    zc = door_z if door_z is not None else (z0 + z1) // 2
    if front_door:
        # clear window possibly at door position then place door
        t.set(0, 1, zc, 'air'); t.set(0, 2, zc, 'air')
        door(t, P, 0, 1, zc, EAST)
        entrance(t, P, zc)
    style = roof_style or ('flat' if P['flat'] else 'gable')
    if style == 'flat':
        flat_roof(t, P, 0, D - 1, z0, z1, top)
    else:
        gable(t, P, 0, D - 1, z0, z1, top)
    return t, dict(z0=z0, z1=z1, zc=zc, top=top, floors=floors, h=h, h2=h2)


def stair_inside(t, P, x, z, y_from, y_to):
    """stairs ascending toward +x starting at (x, y_from) up to y_to (floor above at y_to+1). Cuts the hole in the floor above."""
    n = y_to - y_from + 1
    for i in range(n):
        t.set(x + i, y_from + i, z, stairs(P['stairs'], EAST))
        # headroom hole in the floor above the last two steps
    for i in range(max(0, n - 2), n):
        t.set(x + i, y_to + 1, z, 'air')


def lighting(t, P, positions):
    for (x, y, z) in positions:
        lantern(t, x, y, z, True)


def sit_table(t, P, x, y, z, along='z'):
    """2-seat table with two chairs; table at (x,z), chairs either side."""
    table(t, P, x, y, z)
    if along == 'z':
        chair(t, P, x, y, z - 1, NORTH)
        chair(t, P, x, y, z + 1, SOUTH)
    else:
        chair(t, P, x - 1, y, z, WEST)
        chair(t, P, x + 1, y, z, EAST)


def counter(t, P, x, z0, z1, y=1, top='stone'):
    for z in range(z0, z1 + 1):
        t.set(x, y, z, P['planks'])
        t.set(x, y + 1, z, slab(P['slab'], 'top') if top == 'wood' else slab('smooth_stone_slab', 'bottom'))


# ================================================================ 1. TAVERN
def tavern(P, v, mod=None):
    """Two-storey inn: bar + dining room downstairs, rented rooms (beds) upstairs.
    mod (compat pack) may provide: bar_counter(conn), barrel, stool, tap, cabinet. Vanilla blocks otherwise."""
    D, W = (11, 17) if v == 0 else (11, 19)
    t, i = body(D, W, 4, P, floors=2, roof_style='gable', h2=3)
    z0, z1 = i['z0'], i['z1']
    mod = mod or {}
    cx = D - 4                                   # bar line
    bar_zs = list(range(z0 + 3, z1 - 1))
    for k, z in enumerate(bar_zs):
        if 'bar_counter' in mod:
            conn = 'left' if k == 0 else 'right' if k == len(bar_zs) - 1 else 'middle'
            t.set(cx, 1, z, mod['bar_counter'](conn))
        else:
            t.set(cx, 1, z, P['planks'])
            t.set(cx, 2, z, slab('smooth_stone_slab', 'bottom'))
        for y in (1, 2):                         # back-bar shelving: kegs / barrels
            if 'barrel' in mod:
                t.set(D - 2, y, z, mod['barrel'] if z % 2 == 0 else P['planks'])
            elif z % 2 == 0:
                barrel(t, D - 2, y, z, 'west')
            else:
                t.set(D - 2, y, z, P['planks'])
    if 'cabinet' in mod:
        t.set(D - 3, 1, i['zc'], mod['cabinet'])
    t.set(cx, 2, z0 + 3, 'brewing_stand')        # cleric job site on the bar
    t.set(cx, 2, z1 - 2, 'cauldron')             # leatherworker job site
    if 'tap' in mod:
        t.set(cx, 2, z0 + 5, mod['tap'])
    for z in range(z0 + 4, z1 - 2, 2):           # bar stools
        if 'stool' in mod:
            t.set(cx - 1, 1, z, mod['stool'])
        else:
            t.set(cx - 1, 1, z, P['fence'])
            t.set(cx - 1, 2, z, slab(P['slab'], 'bottom'))
    zs = list(range(z0 + 3, z1 - 2, 4))          # dining tables
    for z in zs:
        sit_table(t, P, 3, 1, z, 'z')
        sit_table(t, P, 6 if v == 0 else 7, 1, z + (1 if v else 0), 'x' if v else 'z')
    chimney(t, P, 3, 0, 1, i['top'] + 3)         # fireplace in the left wall + chimney outside
    t.set(3, 1, 1, 'campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]')
    for (x, y) in ((3, 2), (3, 3), (2, 1), (4, 1)):
        t.set(x, y, 1, P['stone'])
    lighting(t, P, [(3, 4, z) for z in zs] + [(7, 4, z) for z in zs])
    stair_inside(t, P, 1, z1 - 1, 1, 4)          # stairs up, then the inn rooms
    y = 6
    for rz in range(z0 + 3, z1 - 3, 4):
        for x in range(3, D - 1):
            for yy in (y, y + 1, y + 2):
                t.set(x, yy, rz + 2, P['wall'])  # partition
        t.set(3, y, rz + 2, 'air'); t.set(3, y + 1, rz + 2, 'air')
        bed(t, P, D - 3, y, rz, EAST, P['bed'])
        bed(t, P, D - 3, y, rz + 1, EAST, ['red_bed', 'blue_bed', 'green_bed'][rz % 3])
        t.set(4, y, rz, 'chest[facing=south,type=single,waterlogged=false]', {'id': 'minecraft:chest', 'LootTable': W_LOOT['house']})
        lantern(t, 5, y + 2, rz, True)
        villager_spot(t, P, 6, 5, rz)
    villager_spot(t, P, 5, 0, z0 + 2)
    t.set(2, y, z0 + 1, P['carpet'])
    return t


# ================================================================ 2. KITCHEN / RESTAURANT
def kitchen(P, v, mod=None):
    """Restaurant: cooking line (smokers, furnaces) + prep table + dining room.
    mod (compat pack) may provide: stove (block spec), pot, stockpot, chopping_board, rack."""
    D, W = (9, 15) if v == 0 else (11, 17)
    t, i = body(D, W, 4, P, floors=1, roof_style='gable')
    z0, z1 = i['z0'], i['z1']
    mod = mod or {}
    x = D - 2
    vanilla = ['smoker[facing=west,lit=false]', 'furnace[facing=west,lit=false]', 'smoker[facing=west,lit=false]', 'furnace[facing=west,lit=false]']
    zi = z0 + 2
    for k in range(4):
        zz = zi + k * 2
        if zz > z1 - 2:
            break
        if 'stove' in mod:                       # modded kitchen: ONLY the modded workstation, so the vanilla AI picks the modded profession
            t.set(x, 1, zz, mod['stove'])
            t.set(x, 2, zz, mod['pot'] if k % 2 == 1 else mod['stockpot'])
        else:
            t.set(x, 1, zz, vanilla[k])
            t.set(x, 2, zz, P['stone'] if k % 2 else 'air')
    if 'stove' in mod:
        t.set(x - 1, 1, z0 + 2, 'flower_pot')    # no competing vanilla job sites next to the modded stoves
    else:
        t.set(x - 1, 1, z1 - 3, 'cauldron')
        t.set(x - 1, 1, z0 + 2, 'composter[level=0]')
    for z in range(z0 + 3, z1 - 2):              # prep table
        t.set(D - 5, 1, z, P['planks'])
        t.set(D - 5, 2, z, slab('smooth_stone_slab', 'bottom'))
    if 'chopping_board' in mod:
        t.set(D - 5, 2, z0 + 4, mod['chopping_board'])
        t.set(D - 5, 2, z1 - 4, mod['chopping_board'])
    else:
        barrel(t, D - 5, 2, z0 + 4, 'up')
        t.set(D - 5, 2, z1 - 4, 'crafting_table')
    chest(t, D - 2, 1, z1 - 1, WEST, W_LOOT['butcher'])
    if 'stove' in mod:
        chest(t, x - 2, 1, z1 - 1, WEST, W_LOOT['butcher'])
    else:
        barrel(t, x - 2, 1, z1 - 1, 'up', W_LOOT['butcher'])
    for z in list(range(z0 + 2, z1 - 1, 4)):     # dining room
        sit_table(t, P, 3, 1, z, 'z')
        sit_table(t, P, 5, 1, z + 1, 'z')
    for z in range(z0 + 1, z1 - 1, 3):
        lantern(t, 3, 4, z, True)
        lantern(t, 7 if D > 9 else 6, 4, z, True)
    chimney(t, P, D - 2, 0, 1, i['top'] + 3)
    for z in range(zi, min(z1 - 1, zi + 8)):     # hood over the stoves
        t.set(D - 2, 3, z, P['stone'])
    if 'rack' in mod:
        t.set(D - 3, 2, zi, 'air')
        t.set(D - 3, 3, zi + 1, mod['rack'])
    villager_spot(t, P, 4, 0, z0 + 3)
    return t


# ================================================================ 3. BAKERY
def bakery(P, v, mod=None):
    D, W = (9, 11) if v == 0 else (11, 13)
    t, i = body(D, W, 4, P, floors=1, roof_style='gable')
    z0, z1 = i['z0'], i['z1']
    # ovens on the back wall
    for z in range(z0 + 2, z1 - 1, 2):
        t.set(D - 2, 1, z, 'furnace[facing=west,lit=true]')
        t.set(D - 2, 2, z, P['stone'])
    t.set(D - 3, 1, z0 + 1, 'composter[level=3]')
    t.set(D - 3, 1, z1 - 1, 'crafting_table')
    # sales counter with cakes
    counter(t, 3, z0 + 2, z1 - 2, 1, 'wood')
    for z in range(z0 + 3, z1 - 2, 2):
        t.set(3, 3, z, 'cake[bites=0]') if False else t.set(3, 3, z, 'air')
    t.set(3, 3, z0 + 3, 'cake[bites=0]') if False else None
    # hay and flour sacks (hay blocks), barrels, loot chest
    for k in range(2):
        t.set(D - 2, 1 + k, z1 - 1, 'hay_block[axis=y]')
        t.set(D - 3, 1, z1 - 1 - 0, 'hay_block[axis=y]') if k == 0 else None
    chest(t, D - 2, 1, z0 + 1, WEST, W_LOOT['house'])
    barrel(t, D - 4, 1, z1 - 1, 'up', W_LOOT['house'])
    for z in range(z0 + 2, z1 - 1, 3):
        lantern(t, 3, 4, z, True)
    chimney(t, P, D - 2, 0, 1, i['top'] + 2)
    if v == 1:
        porch(t, P, 0, 0, 1, 1) if False else None
    villager_spot(t, P, 5, 0, z0 + 3)
    return t


# ================================================================ 4. BUTCHER
def butcher(P, v, mod=None):
    D, W = (9, 11) if v == 0 else (11, 11)
    t, i = body(D, W, 4, P, floors=1, roof_style='gable')
    z0, z1 = i['z0'], i['z1']
    t.set(D - 2, 1, z0 + 1, 'smoker[facing=west,lit=false]')
    t.set(D - 2, 1, z0 + 3, 'smoker[facing=west,lit=false]')
    t.set(D - 2, 1, z1 - 1, 'cauldron')
    chest(t, D - 2, 1, z1 - 3, WEST, W_LOOT['butcher'])
    counter(t, 3, z0 + 2, z1 - 2, 1, 'wood')
    for z in range(z0 + 2, z1 - 1, 2):
        t.set(2, 3, z, P['fence'])
        t.set(2, 2, z, 'air')
    for z in (z0 + 2, z1 - 2):
        t.set(D - 3, 1, z, 'hay_block[axis=y]')
        t.set(D - 3, 2, z, 'hay_block[axis=y]') if v else None
    # hanging meat rack: chains of fences with lanterns
    for z in range(z0 + 2, z1 - 1, 3):
        lantern(t, 4, 4, z, True)
    if v == 1:
        for z in range(z0 + 1, z1):
            t.set(D - 4, 1, z, P['planks']); t.set(D - 4, 2, z, slab(P['slab'], 'bottom'))
    chimney(t, P, D - 2, 0, 1, i['top'] + 2)
    villager_spot(t, P, 5, 0, z0 + 3)
    return t


# ================================================================ 5. FISHMONGER
def fishmonger(P, v, mod=None):
    D, W = (9, 11) if v == 0 else (11, 13)
    t, i = body(D, W, 4, P, floors=1, roof_style='gable')
    z0, z1 = i['z0'], i['z1']
    # fisherman workstation = barrel; plus water troughs (cauldron) and stacked crates
    for z in range(z0 + 1, z1, 2):
        barrel(t, D - 2, 1, z, 'up', None)
    barrel(t, D - 2, 2, z0 + 1, 'up', None)
    t.set(D - 3, 1, z0 + 1, 'water_cauldron[level=3]')
    t.set(D - 3, 1, z1 - 1, 'water_cauldron[level=3]')
    chest(t, D - 3, 1, i['zc'], WEST, W_LOOT['fisher'])
    counter(t, 3, z0 + 2, z1 - 2, 1, 'wood')
    # display: trapdoors as ice-boxes
    for z in range(z0 + 3, z1 - 2, 2):
        t.set(3, 3, z, 'air')
        t.set(2, 1, z, 'blue_ice') if v else t.set(2, 1, z, 'packed_ice')
    for z in range(z0 + 2, z1 - 1, 3):
        lantern(t, 4, 4, z, True)
    # fishing net on the front wall: cobweb strips would be mob-ish, use vines of fence & lead-free decoration
    for z in (z0 + 1, z1 - 1):
        t.set(1, 3, z, P['fence'])
    return t


# ================================================================ 6. COVERED MARKET
def covered_market(P, v, mod=None):
    D, W = (11, 19) if v == 0 else (9, 17)
    t = Template(D, 8, W)
    z0, z1 = 1, W - 2
    floor(t, P, 0, D - 1, z0, z1)
    # open hall: log pillars + roof; back wall solid
    for x in (0, 5, D - 1):
        for z in range(z0, z1 + 1, 4):
            for y in range(1, 5):
                t.set(x, y, z, log(P))
    for z in range(z0, z1 + 1):
        for y in range(1, 5):
            t.set(D - 1, y, z, P['wall'])
    # roof
    if P['flat'] or v == 1:
        for x in range(0, D):
            for z in range(z0 - 1, z1 + 2):
                t.set(x, 5, z, P['planks'] if (x + z) % 2 == 0 else P['wall'])
    else:
        gable(t, P, 0, D - 1, z0, z1, 5)
    # stalls: counter + goods + awning on fences
    goods = ['melon', 'pumpkin', 'hay_block[axis=y]', 'composter[level=4]', 'barrel[facing=up,open=false]', 'loom[facing=west]', 'carved_pumpkin[facing=west]']
    k = 0
    for z in range(z0 + 1, z1, 4):
        for x in (2, 8):
            t.set(x, 1, z, P['planks'])
            t.set(x, 1, z + 1, P['planks'])
            g = goods[k % len(goods)]
            if g.startswith('barrel'):
                barrel(t, x, 2, z, 'up', None)
            else:
                t.set(x, 2, z, g)
            t.set(x, 2, z + 1, goods[(k + 3) % len(goods)] if not goods[(k + 3) % len(goods)].startswith('barrel') else 'melon')
            k += 1
        lantern(t, 2, 4, z, True)
        lantern(t, 8, 4, z, True)
    entrance(t, P, (z0 + z1) // 2)
    # central aisle left free; planters at the front
    return t


# ================================================================ 7. FORGE / ARMORY
def forge(P, v, mod=None):
    D, W = (9, 11) if v == 0 else (11, 13)
    t, i = body(D, W, 4, P, floors=1, roof_style='gable')
    z0, z1 = i['z0'], i['z1']
    # smelting corner: blast furnace (armorer), lava cauldron, anvil, grindstone (weaponsmith), smithing table (toolsmith)
    t.set(D - 2, 1, z0 + 1, 'blast_furnace[facing=west,lit=false]')
    t.set(D - 2, 1, z0 + 3, 'furnace[facing=west,lit=false]')
    t.set(D - 2, 1, z0 + 5, 'smithing_table')
    t.set(D - 2, 1, z1 - 1, 'lava_cauldron')
    t.set(D - 4, 1, z0 + 1, 'grindstone[face=floor,facing=north]')
    t.set(D - 4, 1, z1 - 1, 'anvil[facing=east]')
    t.set(D - 4, 1, z1 - 3, 'stonecutter[facing=west]') if v else None
    chest(t, D - 2, 1, z1 - 3, WEST, W_LOOT['armor'])
    # open fire pit chimney
    for y in range(2, 4):
        t.set(D - 2, y, z0 + 1, P['stone']); t.set(D - 2, y, z0 + 3, P['stone'])
    chimney(t, P, D - 2, 0, 1, i['top'] + 2)
    # weapon rack: fences with iron bars as 'swords'
    for z in range(z0 + 2, z1 - 1, 2):
        t.set(2, 2, z, 'iron_bars')
        t.set(2, 3, z, 'iron_bars')
    for z in range(z0 + 2, z1 - 1, 3):
        lantern(t, 5, 4, z, True)
    villager_spot(t, P, 5, 0, z0 + 3)
    return t


# ================================================================ 8. LIBRARY
def library(P, v, mod=None):
    D, W = (9, 13) if v == 0 else (11, 15)
    t, i = body(D, W, 4, P, floors=2, roof_style='gable', h2=3)
    z0, z1 = i['z0'], i['z1']
    # shelves along the side walls and back, lecterns (librarian) + cartography table, reading tables
    for z in range(z0 + 1, z1):
        for y in (1, 2):
            t.set(D - 2, y, z, 'bookshelf')
    for x in range(3, D - 3):
        for y in (1, 2):
            t.set(x, y, z0 + 1, 'bookshelf'); t.set(x, y, z1 - 1, 'bookshelf')
    t.set(2, 1, z0 + 2, 'lectern[facing=east,has_book=false,powered=false]')
    t.set(2, 1, z1 - 2, 'lectern[facing=east,has_book=false,powered=false]')
    t.set(D - 3, 1, i['zc'], 'cartography_table')
    for z in (z0 + 3, z1 - 3):
        sit_table(t, P, 5, 1, z, 'z')
    chest(t, 3, 1, i['zc'], WEST, W_LOOT['cartog'])
    for z in range(z0 + 2, z1 - 1, 3):
        lantern(t, 4, 4, z, True)
    stair_inside(t, P, 1, z1 - 2, 1, 4)
    # gallery upstairs
    y = 6
    for x in range(3, D - 1):
        t.set(x, y, z0 + 1, 'bookshelf'); t.set(x, y + 1, z0 + 1, 'bookshelf')
    for z in range(z0 + 1, z1 - 1):
        t.set(D - 2, y, z, 'bookshelf'); t.set(D - 2, y + 1, z, 'bookshelf')
    t.set(5, y, i['zc'], 'enchanting_table') if v else t.set(5, y, i['zc'], 'lectern[facing=east,has_book=false,powered=false]')
    for z in range(z0 + 2, z1 - 1, 3):
        lantern(t, 5, y + 2, z, True)
    villager_spot(t, P, 4, 5, z0 + 3)
    villager_spot(t, P, 3, 0, z0 + 4)
    return t


# ================================================================ 9. CHURCH / TEMPLE
def church(P, v, mod=None):
    D, W = (9, 11) if v == 0 else (11, 13)
    nave_h = 6
    t = Template(D, 20, W)
    z0, z1 = 1, W - 2
    floor(t, P, 0, D - 1, z0, z1)
    walls(t, P, 0, D - 1, z0, z1, nave_h, windows=False)
    for z in range(z0 + 2, z1 - 1, 3):
        for x in (0, D - 1):
            pass
        t.set(0, 3, z, 'glass_pane'); t.set(0, 4, z, 'glass_pane')
    for x in range(2, D - 2, 3):
        for z in (z0, z1):
            t.set(x, 3, z, 'glass_pane'); t.set(x, 4, z, 'glass_pane')
    zc = (z0 + z1) // 2
    t.set(0, 1, zc, 'air'); t.set(0, 2, zc, 'air')
    door(t, P, 0, 1, zc, EAST); entrance(t, P, zc)
    gable(t, P, 0, D - 1, z0, z1, nave_h + 1)
    # altar and pews
    for z in range(z0 + 1, z1):
        t.set(D - 2, 1, z, P['cslab'].replace('slab', 'slab') + '[type=bottom]') if False else None
    for dz in (-1, 0, 1):
        t.set(D - 2, 1, zc + dz, P['stone'])
    t.set(D - 2, 2, zc, 'brewing_stand')              # cleric job site on the altar
    t.set(D - 3, 1, zc, P['cslab'] + '[type=bottom]')
    for x in (3, 5, 7):
        for z in list(range(z0 + 1, zc - 0)) + list(range(zc + 1, z1)):
            if abs(z - zc) >= 1:
                t.set(x, 1, z, stairs(P['stairs'], WEST) if False else stairs(P['stairs'], EAST))
    # bell tower over the entrance: 3x3 tower rising above the roof ridge
    tz0 = zc - 1
    for y in range(nave_h + 1, nave_h + 6):
        for z in (tz0, tz0 + 2):
            for x in (0, 2):
                t.set(x, y, z, log(P))
    t.set(1, nave_h + 4, zc, 'bell[attachment=ceiling,facing=north,powered=false]')
    for x in range(0, 3):
        for z in range(tz0, tz0 + 3):
            t.set(x, nave_h + 6, z, slab(P['slab'], 'bottom'))
    for x in range(1, 2):
        t.set(1, nave_h + 7, zc, P['fence'])
    lantern(t, 1, nave_h + 5, zc - 1, True) if False else None
    for z in range(z0 + 2, z1 - 1, 3):
        lantern(t, 4, 6, z, True)
    chest(t, D - 2, 1, z0 + 1, WEST, W_LOOT['temple'])
    if v == 1:
        # side chapel with candles
        for z in (z0 + 1, z1 - 1):
            t.set(D - 3, 1, z, 'white_candle[candles=3,lit=true,waterlogged=false]')
    villager_spot(t, P, 4, 0, zc + 2)
    return t


# ================================================================ 10. TOWN HALL
def town_hall(P, v, mod=None):
    D, W = (11, 19)
    t, i = body(D, W, 4, P, floors=2, roof_style='gable', h2=3)
    z0, z1 = i['z0'], i['z1']
    zc = i['zc']
    # columns across the front (inside the front wall line as pilasters)
    for z in range(z0 + 2, z1 - 1, 4):
        for y in range(1, 5):
            t.set(0, y, z, log(P))
    # clock/bell tower above the middle of the roof
    tz = zc - 1
    base_y = i['top'] + 5
    for y in range(base_y - 2, base_y + 4):
        for x in (3, 5):
            for z in (tz, tz + 2):
                t.set(x, y, z, log(P))
    t.set(4, base_y + 1, zc, 'bell[attachment=ceiling,facing=north,powered=false]')
    for x in range(3, 6):
        for z in range(tz, tz + 3):
            t.set(x, base_y + 4, z, slab(P['slab'], 'bottom'))
    t.set(4, base_y + 5, zc, P['fence'])
    # council hall: long table, lecterns, map room
    for z in range(z0 + 3, z1 - 2):
        t.set(D - 4, 1, z, P['planks']); t.set(D - 4, 2, z, slab(P['slab'], 'bottom'))
    for z in range(z0 + 3, z1 - 2, 2):
        chair(t, P, D - 5, 1, z, WEST)
        chair(t, P, D - 3, 1, z, EAST)
    t.set(2, 1, z0 + 2, 'lectern[facing=east,has_book=false,powered=false]')
    t.set(2, 1, z1 - 2, 'cartography_table')
    chest(t, 2, 1, zc, WEST, W_LOOT['cartog'])
    for z in range(z0 + 2, z1 - 1, 3):
        lantern(t, 3, 4, z, True); lantern(t, 7, 4, z, True)
    stair_inside(t, P, 1, z1 - 1, 1, 4)
    # upper floor: offices with beds for the clerks
    y = 6
    for z in range(z0 + 2, z1 - 1, 4):
        bed(t, P, D - 3, y, z, EAST)
        t.set(4, y, z, 'lectern[facing=east,has_book=false,powered=false]')
    for z in range(z0 + 1, z1, 4):
        lantern(t, 5, y + 2, z, True)
    villager_spot(t, P, 6, 0, zc)
    villager_spot(t, P, 6, 5, zc)
    return t


# ================================================================ 11. STABLES
def stables(P, v, mod=None):
    D, W = (9, 15) if v == 0 else (9, 17)
    t = Template(D, 9, W)
    z0, z1 = 1, W - 2
    floor(t, P, 0, D - 1, z0, z1)
    for x in range(1, D - 1):
        for z in range(z0 + 1, z1):
            t.set(x, 0, z, 'coarse_dirt' if (x + z) % 3 == 0 else 'dirt')
    # posts, roof
    for x in (0, D // 2, D - 1):
        for z in range(z0, z1 + 1, 3):
            for y in range(1, 4):
                t.set(x, y, z, log(P))
    for z in range(z0, z1 + 1):
        for y in range(1, 4):
            t.set(D - 1, y, z, P['wall'])
    gable(t, P, 0, D - 1, z0, z1, 4) if not P['flat'] else [t.set(x, 4, z, P['planks']) for x in range(0, D) for z in range(z0 - 1, z1 + 2)]
    # stalls: fence partitions with a hay bale + a horse (entity, 1 per two stalls)
    n = 0
    for z in range(z0 + 1, z1 - 1, 3):
        for y in (1, 2):
            for x in range(4, D - 1):
                t.set(x, y, z + 3 if False else z, P['fence']) if False else None
        t.set(D - 2, 1, z + 1, 'hay_block[axis=y]')
        for x in range(3, D - 1):
            t.set(x, 1, z, P['fence'])
        t.set(D - 3, 1, z + 1, 'barrel[facing=up,open=false]', {'id': 'minecraft:barrel'}) if n % 2 else None
        if n % 2 == 0:
            t.entity(D - 4, 1, z + 1, 'minecraft:horse', {'Tame': 1})
        n += 1
    entrance(t, P, (z0 + z1) // 2)
    # tack room corner: loom (shepherd) and chest
    t.set(2, 1, z1 - 1, 'loom[facing=east]')
    chest(t, 2, 1, z1 - 2, EAST, W_LOOT['shepherd'])
    for z in range(z0 + 1, z1, 4):
        lantern(t, 5, 4, z, True)
    return t


# ================================================================ 12. MILL (windmill)
def mill(P, v, mod=None):
    D, W = 9, 15
    t = Template(D, 17, W)
    tx0, tx1 = 2, 8            # tower footprint x 2..8 would be 7 wide; sails occupy x 0..1 in front
    tz0, tz1 = 4, 10
    # tower body: walls with slight taper
    for y in range(0, 12):
        inset = 0 if y < 8 else 1
        for x in range(tx0 + inset, tx1 - inset + 1):
            for z in range(tz0 + inset, tz1 - inset + 1):
                edge = x in (tx0 + inset, tx1 - inset) or z in (tz0 + inset, tz1 - inset)
                if y == 0:
                    t.set(x, 0, z, P['base'])
                elif edge:
                    t.set(x, y, z, P['wall'] if (x + z + y) % 7 else P['stone'])
    # floors
    for y in (4, 8):
        inset = 0 if y < 8 else 1
        for x in range(tx0 + 1 + inset, tx1 - inset):
            for z in range(tz0 + 1 + inset, tz1 - inset):
                t.set(x, y, z, P['planks'])
    for y in (1, 5, 9):
        pass
    # roof cone
    for k, y in enumerate(range(12, 16)):
        a, b = tx0 + 1 + k, tx1 - 1 - k
        c0, c1 = tz0 + 1 + k, tz1 - 1 - k
        if a > b or c0 > c1:
            break
        for x in range(a, b + 1):
            for z in range(c0, c1 + 1):
                if x in (a, b) or z in (c0, c1) or True:
                    t.set(x, y, z, P['planks'] if (a == b or c0 == c1) else stairs(P['roof'], EAST) if x == a else stairs(P['roof'], WEST) if x == b else P['planks'])
    # door + entrance on the front (x = tx0)
    zc = (tz0 + tz1) // 2
    t.set(tx0, 1, zc, 'air'); t.set(tx0, 2, zc, 'air')
    door(t, P, tx0, 1, zc, EAST)
    jigsaw(t, 0, 0, zc, 'west_up', 'minecraft:building_entrance', 'minecraft:building_entrance', 'minecraft:empty', P['base'], 'aligned')
    for z in (zc - 2, zc + 2):
        t.set(tx0, 2, z, 'glass_pane'); t.set(tx0, 6, z, 'glass_pane')
    # path from the door out to the street edge
    for x in range(1, tx0):
        t.set(x, 0, zc, 'dirt_path')
    # sails: four blades from a hub on the front face of the tower (x = 1)
    hub_y, hub_z = 9, zc
    t.set(1, hub_y, hub_z, log(P) if not P['log_axis'] else '%s[axis=x]' % P['log'])
    for r in range(1, 6):
        for dy, dz in ((r, 0), (-r, 0), (0, r), (0, -r)):
            y, z = hub_y + dy, hub_z + dz
            if 0 <= y < t.H and 0 <= z < W:
                t.set(1, y, z, P['fence'])
        # cloth on the trailing side of each blade (wool)
        if r >= 2:
            for dy, dz, ddy, ddz in ((r, 0, 0, 1), (-r, 0, 0, -1), (0, r, -1, 0), (0, -r, 1, 0)):
                y, z = hub_y + dy + ddy, hub_z + dz + ddz
                if 0 <= y < t.H and 0 <= z < W:
                    t.set(1, y, z, 'white_wool')
    # interior: millstone (grindstone), hay, composter (farmer), chest of grain
    t.set(tx0 + 2, 1, tz0 + 2, 'grindstone[face=floor,facing=north]')
    t.set(tx0 + 2, 1, tz1 - 2, 'composter[level=2]')
    t.set(tx1 - 1, 1, tz0 + 1, 'hay_block[axis=y]'); t.set(tx1 - 1, 2, tz0 + 1, 'hay_block[axis=y]')
    t.set(tx1 - 1, 1, tz1 - 1, 'hay_block[axis=y]')
    chest(t, tx1 - 1, 1, zc, WEST, W_LOOT['house'])
    lantern(t, 5, 3, zc, True)
    # ladder to the upper floor
    for y in range(1, 5):
        t.set(tx1 - 1, y, zc + 1, 'ladder[facing=west]') if False else t.set(tx1 - 1, y, tz1 - 1, 'ladder[facing=west]') if False else None
    for y in range(1, 8):
        t.set(tx1 - 1, y, tz0 + 2, 'ladder[facing=west]') if False else None
    t.set(tx1 - 1, 4, tz0 + 2, 'air') if False else None
    return t


# ================================================================ 13. WAREHOUSE
def warehouse(P, v, mod=None):
    D, W = (9, 15) if v == 0 else (11, 17)
    t, i = body(D, W, 4, P, floors=1, roof_style='gable', windows=False)
    z0, z1 = i['z0'], i['z1']
    # big door at the front (3 wide) already: widen
    zc = i['zc']
    for z in (zc - 1, zc + 1):
        t.set(0, 1, z, 'air'); t.set(0, 2, z, 'air')
        t.set(0, 1, z, P['trapdoor'] + '[facing=east,half=bottom,open=true]') if False else None
    # shelving: barrels in stacks (storage), crates (chests with loot), hay, sacks
    loots = [W_LOOT['house'], W_LOOT['mason'], W_LOOT['butcher'], W_LOOT['fisher']]
    k = 0
    for z in range(z0 + 1, z1, 2):
        for x in (D - 2, D - 3):
            barrel(t, x, 1, z, 'up', loots[(k + x) % len(loots)])
            if v == 1 or x == D - 2:
                barrel(t, x, 2, z, 'up', None)
        k += 1
    for x in range(2, D - 4, 2):
        chest(t, x, 1, z0 + 1, EAST if False else NORTH, loots[x % len(loots)]) if False else None
        t.set(x, 1, z0 + 1, 'hay_block[axis=y]')
        t.set(x, 1, z1 - 1, 'hay_block[axis=y]')
        t.set(x, 2, z1 - 1, 'hay_block[axis=y]') if x % 4 == 2 else None
    chest(t, 3, 1, z0 + 1, SOUTH, loots[0]) if False else None
    t.set(2, 1, z1 - 3, 'composter[level=1]')
    for z in range(z0 + 2, z1 - 1, 3):
        lantern(t, 5, 4, z, True)
    if v == 1:
        # loft: partial second platform with ladder
        for x in range(1, 5):
            for z in range(z0 + 1, z1):
                t.set(x, 4, z, P['planks'])
    return t


# ================================================================ 14. WELL / FOUNTAIN
def well_fountain(P, v, mod=None):
    D, W = 9, 9
    t = Template(D, 7, W)
    for x in range(D):
        for z in range(W):
            t.set(x, 0, z, P['base'] if (x in (0, D - 1) or z in (0, W - 1)) else P['planks'] if False else P['stone'] if (x + z) % 2 else P['base'])
    jigsaw(t, 0, 0, 4, 'west_up', 'minecraft:building_entrance', 'minecraft:building_entrance', 'minecraft:empty', P['base'], 'aligned')
    cx, cz = 4, 4
    if v == 0:
        # roofed well
        for dx in range(-1, 2):
            for dz in range(-1, 2):
                if abs(dx) == 1 or abs(dz) == 1:
                    t.set(cx + dx, 1, cz + dz, P['stone'])
        t.set(cx, 1, cz, 'water')
        t.set(cx, 0, cz, 'water')
        for dx in (-1, 1):
            for dz in (-1, 1):
                for y in (2, 3):
                    t.set(cx + dx, y, cz + dz, P['fence'])
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                if abs(dx) + abs(dz) <= 3:
                    t.set(cx + dx, 4, cz + dz, slab(P['slab'], 'bottom'))
        t.set(cx, 4, cz, P['planks'])
        t.set(cx, 3, cz, 'bell[attachment=ceiling,facing=north,powered=false]')
    else:
        # tiered fountain
        for dx in range(-2, 3):
            for dz in range(-2, 3):
                if max(abs(dx), abs(dz)) == 2:
                    t.set(cx + dx, 1, cz + dz, P['stone'])
                else:
                    t.set(cx + dx, 1, cz + dz, 'water')
        for dx in range(-1, 2):
            for dz in range(-1, 2):
                if max(abs(dx), abs(dz)) == 1:
                    t.set(cx + dx, 2, cz + dz, P['stone'])
                else:
                    t.set(cx + dx, 2, cz + dz, 'water')
        t.set(cx, 3, cz, P['cwall']); t.set(cx, 4, cz, 'water'); t.set(cx, 5, cz, lantern_block())
    # benches and lamps at the corners
    for dx, dz, f in ((-3, 0, EAST), (3, 0, WEST), (0, -3, SOUTH), (0, 3, NORTH)):
        t.set(cx + dx, 1, cz + dz, stairs(P['stairs'], f))
    for dx, dz in ((-3, -3), (3, -3), (-3, 3), (3, 3)):
        t.set(cx + dx, 1, cz + dz, P['fence']); t.set(cx + dx, 2, cz + dz, P['fence']); t.set(cx + dx, 3, cz + dz, 'lantern[hanging=false]')
    return t


def lantern_block():
    return 'lantern[hanging=false]'



# ================================================================ 15. TENEMENT (apartment house: many beds)
def tenement(P, v, mod=None):
    D, W = (9, 13) if v == 0 else (10, 15)
    t, i = body(D, W, 3, P, floors=2, roof_style='gable', h2=3)
    z0, z1 = i['z0'], i['z1']
    zc = i['zc']
    colors = ['red_bed', 'blue_bed', 'green_bed', 'yellow_bed', 'white_bed', 'orange_bed']
    k = 0
    for fl, y in ((0, 1), (1, 5)):
        # partition wall in the middle with a doorway, beds against the back wall in both halves
        for x in range(2, D - 1):
            for yy in range(y, y + 3):
                t.set(x, yy, zc, P['wall'])
        t.set(2, y, zc, 'air'); t.set(2, y + 1, zc, 'air')
        t.set(3, y, zc, 'air') if False else None
        for (za, zb) in ((z0 + 1, zc - 1), (zc + 1, z1 - 1)):
            for z in range(za + 1, zb + 1):
                bed(t, P, D - 3, y, z, EAST, colors[k % len(colors)]); k += 1
            t.set(D - 2, y, za, 'chest[facing=west,type=single,waterlogged=false]', {'id': 'minecraft:chest', 'LootTable': W_LOOT['house']})
            lantern(t, 4, y + 2, (za + zb) // 2, True)
    # stairs up along the front-left
    stair_inside(t, P, 1, z0 + 1, 1, 4)
    for z in (z0 + 2, z1 - 2):
        villager_spot(t, P, 5, 0, z)
    villager_spot(t, P, 5, 4, z0 + 2)
    villager_spot(t, P, 5, 4, z1 - 2)
    if v == 1:
        # attic beds under the roof
        top = i['top']
        bed(t, P, D // 2 - 1, top, z0 + 3, EAST, 'purple_bed') if False else None
    return t


BUILDERS = {
    'tavern': tavern, 'kitchen': kitchen, 'bakery': bakery, 'butcher': butcher, 'fishmonger': fishmonger,
    'covered_market': covered_market, 'forge': forge, 'library': library, 'church': church, 'town_hall': town_hall,
    'stables': stables, 'mill': mill, 'warehouse': warehouse, 'well_fountain': well_fountain, 'tenement': tenement,
}
