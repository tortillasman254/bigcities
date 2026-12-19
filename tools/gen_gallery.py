#!/usr/bin/env python3
"""
Gallery images for the CurseForge page, written to branding/gallery/ (1600x900 PNG).
These are NOT in-game screenshots: they are built from what the mod really generates (top-down maps written by `/bigcity map`, and
isometric renders of the real NBT templates). Usage: python tools/gen_gallery.py [capital_map.png] [city_map.png]
"""
import os
import sys
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from landmark_lib import PALETTES  # noqa: E402
from landmark_builders import BUILDERS  # noqa: E402
from house_builders import HOUSES  # noqa: E402
from house_lib import connect  # noqa: E402
import render_preview  # noqa: E402

OUT = os.path.join(HERE, '..', 'branding', 'gallery')
W, H = 1600, 900
BG = (24, 26, 34)
GOLD = (255, 214, 110)


def font(size, bold=True):
    return ImageFont.truetype('C:/Windows/Fonts/impact.ttf' if bold else 'C:/Windows/Fonts/segoeui.ttf', size)


def canvas(title, subtitle):
    img = Image.new('RGB', (W, H), BG)
    d = ImageDraw.Draw(img)
    for y in range(110):                                   # subtle header gradient
        c = tuple(int(BG[i] + (46 - BG[i] if i == 0 else 40 - BG[i] if i == 1 else 70 - BG[i]) * (1 - y / 110)) for i in range(3))
        d.line([(0, y), (W, y)], fill=c)
    d.text((48, 18), title, font=font(54), fill=GOLD)
    d.text((50, 80), subtitle, font=font(24, False), fill=(205, 208, 220))
    d.text((W - 250, H - 34), 'BIG CITIES  -  Forge 1.20.1', font=font(18, False), fill=(120, 124, 140))
    return img, d


def fit(im, w, h):
    s = min(w / im.width, h / im.height)
    return im.resize((max(1, int(im.width * s)), max(1, int(im.height * s))), Image.NEAREST)


def tpl(builder_fn, P, v):
    t = builder_fn(P, v, None) if builder_fn in BUILDERS.values() else builder_fn(P, v)
    return connect(t)


def map_image(path, title, subtitle, notes, name):
    img, d = canvas(title, subtitle)
    m = Image.open(path).convert('RGB')
    m = fit(m, 820, 760)
    img.paste(m, (48, 120))
    d.rectangle([47, 119, 48 + m.width, 120 + m.height], outline=(90, 94, 110), width=1)
    x, y = 930, 140
    for head, body in notes:
        d.text((x, y), head, font=font(28), fill=GOLD)
        y += 40
        for line in body:
            d.text((x + 6, y), line, font=font(22, False), fill=(222, 224, 235))
            y += 30
        y += 22
    img.save(os.path.join(OUT, name))


def landmarks_image():
    img, d = canvas('15 kinds of landmarks', 'Tavern, kitchen, bakery, forge, library, church, town hall, mill, stables... two designs each, per biome')
    P = PALETTES['plains']
    items = []
    for name, fn in BUILDERS.items():
        items.append((name.replace('_', ' '), render_preview.render(tpl(fn, P, 0))))
    cols, cw, ch = 5, 300, 238
    for i, (label, im) in enumerate(items):
        cx, cy = 50 + (i % cols) * (cw + 4), 118 + (i // cols) * (ch + 6)
        s = min(1.5, (ch - 40) / im.height, (cw - 14) / im.width)
        im2 = im.resize((int(im.width * s), int(im.height * s)), Image.NEAREST)
        img.paste(im2, (cx + (cw - im2.width) // 2, cy + ch - 34 - im2.height), im2)
        d.text((cx + 12, cy + ch - 30), label.title(), font=font(22, False), fill=(235, 235, 240))
    img.save(os.path.join(OUT, '3_landmarks.png'))


def houses_image():
    img, d = canvas('10 house types, 2 variants each', 'Townhouses, villas, manors, courtyard houses, cottages, longhouses, half-timbered houses...')
    P = PALETTES['plains']
    items = []
    for name, fn in HOUSES.items():
        items.append((name.replace('_', ' ') + ' ', render_preview.render(connect(fn(P, 0)))))
    cols, cw, ch = 5, 300, 330
    for i, (label, im) in enumerate(items):
        cx, cy = 50 + (i % cols) * (cw + 4), 125 + (i // cols) * (ch + 8)
        s = min((cw - 14) / im.width, (ch - 44) / im.height, 1.9)
        im2 = im.resize((int(im.width * s), int(im.height * s)), Image.NEAREST)
        img.paste(im2, (cx + (cw - im2.width) // 2, cy + ch - 36 - im2.height), im2)
        d.text((cx + 12, cy + ch - 32), label.title(), font=font(22, False), fill=(235, 235, 240))
    img.save(os.path.join(OUT, '4_houses.png'))


def biomes_image():
    img, d = canvas('Five biome styles', 'Same buildings, local materials: plains, desert, savanna, taiga and snowy cities')
    rows = [('manor', HOUSES['manor'], 0), ('tavern', BUILDERS['tavern'], 0)]
    y0 = 120
    for r, (label, fn, v) in enumerate(rows):
        for i, biome in enumerate(['plains', 'desert', 'savanna', 'taiga', 'snowy']):
            im = render_preview.render(tpl(fn, PALETTES[biome], v))
            cx, cy, cw, ch = 50 + i * 310, y0 + r * 365, 306, 350
            s = min((cw - 14) / im.width, (ch - 44) / im.height, 1.9)
            im2 = im.resize((int(im.width * s), int(im.height * s)), Image.NEAREST)
            img.paste(im2, (cx + (cw - im2.width) // 2, cy + ch - 36 - im2.height), im2)
            d.text((cx + 12, cy + ch - 32), '%s - %s' % (label, biome), font=font(22, False), fill=(235, 235, 240))
    img.save(os.path.join(OUT, '5_biomes.png'))


def main():
    os.makedirs(OUT, exist_ok=True)
    cap = sys.argv[1] if len(sys.argv) > 1 else None
    city = sys.argv[2] if len(sys.argv) > 2 else None
    if cap:
        map_image(cap, 'Capitals: 770 blocks across',
                  'A 3x3 metropolis, seen from above. Each quarter has its own personality.',
                  [('Nine different quarters', ['Market, craftsmen, inns, temple,', 'scholars, garrison, gardens,', 'residential and the grand centre.']),
                   ('Avenues and bridges', ['Broad avenues link the quarters', 'and cross rivers and lakes on bridges.']),
                   ('Walls on the outside only', ['Towers, gates and a belt of farms,', 'orchards and vineyards.']),
                   ('Rare, and worth the trip', ['Capitals replace the villages in their', 'footprint. Bring a bed and a map.'])], '1_capital.png')
    if city:
        map_image(city, 'Cities: 250 blocks across', 'Streets, a market square, walls, towers and farmland, seen from above.',
                  [('90 to 130 houses', ['Vanilla blocks, local biome style,', 'plus 10 custom house types.']),
                   ('Real districts', ['Market centre, inns, craftsmen,', 'residential streets, outskirts.']),
                   ('A ring of farms', ['13 kinds of fields: wheat, vineyards,', 'orchards, greenhouses, pens, paddies.']),
                   ('Alive', ['Villagers spawn progressively near you.', 'Open a chest in sight of a villager', 'and the guards come for you.'])], '2_city.png')
    landmarks_image()
    houses_image()
    biomes_image()
    print('gallery written to', os.path.abspath(OUT), sorted(os.listdir(OUT)))


if __name__ == '__main__':
    main()
