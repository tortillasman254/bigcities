"""Isometric preview renderer for templates (nbtlib.Template), to eyeball buildings without launching the game.
Viewer stands in the street, looking at the front (x = 0) and the right side (high z) of the building."""
from PIL import Image, ImageDraw
from nbtlib import parse_block

WOOD = {'oak': (162, 130, 78), 'spruce': (114, 84, 48), 'acacia': (168, 90, 50), 'jungle': (160, 115, 80), 'birch': (196, 179, 123), 'dark_oak': (66, 43, 20)}
LOGS = {'oak': (102, 81, 49), 'spruce': (58, 37, 16), 'acacia': (103, 96, 86), 'jungle': (85, 67, 25)}
BASE = {
    'cobblestone': (127, 127, 127), 'mossy_cobblestone': (110, 126, 100), 'stone_bricks': (122, 121, 122), 'stone': (125, 125, 125),
    'sandstone': (216, 203, 155), 'smooth_sandstone': (223, 214, 170), 'cut_sandstone': (218, 206, 160), 'smooth_stone': (158, 158, 158),
    'white_terracotta': (209, 178, 161), 'orange_terracotta': (161, 83, 37), 'brown_terracotta': (77, 51, 35), 'light_blue_terracotta': (113, 108, 137),
    'glass_pane': (175, 213, 230), 'glass': (175, 213, 230), 'hay_block': (190, 160, 30), 'bookshelf': (140, 105, 65), 'barrel': (125, 92, 52),
    'chest': (165, 115, 40), 'furnace': (95, 95, 95), 'smoker': (90, 80, 70), 'crafting_table': (150, 105, 60), 'dirt_path': (148, 121, 65),
    'grass_block': (100, 150, 60), 'dirt': (134, 96, 67), 'campfire': (230, 130, 40), 'lantern': (250, 210, 100), 'ladder': (150, 115, 60),
    'composter': (120, 85, 45), 'poppy': (220, 40, 40), 'dandelion': (250, 220, 40), 'cornflower': (70, 110, 240), 'iron_bars': (150, 150, 150),
    'water': (60, 100, 220), 'anvil': (70, 70, 70), 'jigsaw': (148, 121, 65),
}
DYES = {'white': (235, 235, 235), 'red': (170, 45, 40), 'yellow': (245, 200, 40), 'orange': (235, 120, 25), 'light_blue': (90, 170, 220), 'green': (85, 110, 30),
        'blue': (55, 60, 160), 'brown': (115, 75, 45), 'light_gray': (150, 150, 145), 'purple': (125, 45, 175), 'pink': (240, 140, 170), 'lime': (115, 185, 30)}
THIN = ('_fence', '_wall', '_pane', 'iron_bars', 'lantern', 'ladder', 'torch', 'chain')


def color(name):
    if name in BASE: return BASE[name]
    for d, c in DYES.items():
        if name.startswith(d + '_'): return c
    stem = name
    for suf in ('_stairs', '_slab', '_fence_gate', '_fence', '_wall', '_door', '_trapdoor', '_planks'):
        if stem.endswith(suf): stem = stem[:-len(suf)]; break
    if stem in BASE: return BASE[stem]
    if stem.replace('stone_brick', 'stone_bricks') in BASE: return BASE[stem.replace('stone_brick', 'stone_bricks')]
    for w, c in LOGS.items():
        if name in (w + '_log', 'stripped_' + w + '_log'): return c if not name.startswith('stripped') else tuple(min(255, v + 45) for v in c)
    for w, c in WOOD.items():
        if stem == w or stem.startswith(w): return c
    if name.startswith('potted_'): return (120, 80, 60)
    h = sum(ord(ch) for ch in name) % 60
    return (120 + h, 110 + h // 2, 130 - h // 2)


def shade(c, f): return tuple(max(0, min(255, int(v * f))) for v in c)


def render(t, scale=1.0):
    """Returns a PIL image of template t."""
    TW, TH, CH = 8, 4, 9          # half tile width, half tile height, cube height (pixels)
    D, W = t.D, t.W
    H = max(y for (_, y, _) in t.cells) + 1
    w = (D + W) * TW + 4
    h = (D + W) * TH + H * CH + 6
    img = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    ox, oy = D * TW + 2, H * CH + 2

    def P(a, b, y): return (ox + (b - a) * TW, oy + (a + b) * TH - y * CH)

    cells = []
    for (x, y, z), (spec, nbt) in t.cells.items():
        name, props = parse_block(spec)
        name = name.split(':', 1)[1]
        if name == 'jigsaw':
            name = parse_block((nbt or {}).get('final_state', 'minecraft:air'))[0].split(':', 1)[1]
        if name in ('air', 'structure_void'): continue
        cells.append((D - 1 - x, z, y, name, props))
    cells.sort(key=lambda c: (c[0] + c[1], c[2]))
    for a, b, y, name, props in cells:
        c = color(name)
        lo, hi, inset = 0.0, 1.0, 0.0
        if name.endswith('_slab'):
            lo, hi = (0.5, 1.0) if props.get('type') == 'top' else (0.0, 0.5)
        elif name.endswith('_carpet') or name == 'dirt_path': hi = 0.12 if name.endswith('_carpet') else 0.94
        elif name.endswith('_bed'): hi = 0.55
        elif name.endswith(THIN) or name in THIN or name.startswith('potted_') or name in ('poppy', 'dandelion', 'cornflower', 'campfire'):
            inset = 0.32
            if name in ('campfire',) or name.startswith('potted_') or name in ('poppy', 'dandelion', 'cornflower'): hi = 0.5
        elif name.endswith('_door'): inset = 0.0
        a0, a1, b0, b1 = a + inset, a + 1 - inset, b + inset, b + 1 - inset
        y0, y1 = y + lo, y + hi
        d.polygon([P(a0, b0, y1), P(a0, b1, y1), P(a1, b1, y1), P(a1, b0, y1)], fill=shade(c, 1.0))          # top
        d.polygon([P(a1, b0, y1), P(a1, b1, y1), P(a1, b1, y0), P(a1, b0, y0)], fill=shade(c, 0.78))        # front (street) face
        d.polygon([P(a0, b1, y1), P(a1, b1, y1), P(a1, b1, y0), P(a0, b1, y0)], fill=shade(c, 0.6))         # right face
    if scale != 1.0:
        img = img.resize((int(w * scale), int(h * scale)), Image.NEAREST)
    return img


def sheet(items, cols, cell=(300, 300), bg=(34, 36, 44)):
    """items: list of (label, PIL image). Returns a contact sheet."""
    rows = (len(items) + cols - 1) // cols
    out = Image.new('RGB', (cols * cell[0], rows * cell[1]), bg)
    d = ImageDraw.Draw(out)
    for i, (label, im) in enumerate(items):
        cx, cy = (i % cols) * cell[0], (i // cols) * cell[1]
        s = min((cell[0] - 10) / im.width, (cell[1] - 30) / im.height, 1.6)
        im2 = im.resize((max(1, int(im.width * s)), max(1, int(im.height * s))), Image.NEAREST)
        out.paste(im2, (cx + (cell[0] - im2.width) // 2, cy + cell[1] - 22 - im2.height), im2)
        d.text((cx + 8, cy + cell[1] - 18), label, fill=(230, 230, 230))
    return out
