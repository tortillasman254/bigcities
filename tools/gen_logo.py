#!/usr/bin/env python3
"""Generates the mod logo (400x400 PNG, pixel-art city skyline at dusk) -> src/main/resources/logo.png and branding/logo_400.png."""
import os
import random
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
S = 100          # art resolution (pixels), upscaled x4 with nearest neighbour for the chunky Minecraft look
rnd = random.Random(7)

img = Image.new('RGB', (S, S))
px = img.load()

# --- sky gradient: deep blue -> violet -> orange glow at the horizon
stops = [(0.00, (22, 26, 64)), (0.45, (78, 52, 112)), (0.70, (214, 108, 84)), (1.00, (255, 190, 98))]
def lerp(a, b, t): return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))
def sky(y):
    t = y / (S * 0.78)
    for (t0, c0), (t1, c1) in zip(stops, stops[1:]):
        if t <= t1: return lerp(c0, c1, max(0.0, (t - t0) / (t1 - t0)))
    return stops[-1][1]
for y in range(S):
    for x in range(S): px[x, y] = sky(y)

d = ImageDraw.Draw(img)
# stars
for _ in range(34):
    x, y = rnd.randrange(S), rnd.randrange(0, 34)
    px[x, y] = (255, 244, 200) if rnd.random() < 0.7 else (190, 200, 255)
# sun / moon glow disc
cx, cy, r = 72, 52, 11
for y in range(cy - r, cy + r + 1):
    for x in range(cx - r, cx + r + 1):
        if (x - cx) ** 2 + (y - cy) ** 2 <= r * r: px[x, y] = (255, 226, 140)

# --- far hills
base = 78
for x in range(S):
    h = 7 + int(4 * (1 + __import__('math').sin(x / 9.0)) + 2 * (1 + __import__('math').sin(x / 3.7)) / 2)
    for y in range(base - h, base + 1): px[x, y] = (62, 48, 92)

# --- city buildings (back row lighter, front row darker) with lit windows
def building(x0, w, h, roof, wall, win, ground=88):
    d.rectangle([x0, ground - h, x0 + w - 1, ground], fill=wall)
    for i in range(w):                                   # pitched roof / battlement
        if roof == 'gable':
            ph = min(i, w - 1 - i)
            d.rectangle([x0 + i, ground - h - ph - 1, x0 + i, ground - h - 1], fill=(120, 58, 52) if ph % 2 == 0 else (104, 50, 48))
        elif roof == 'crenel' and i % 2 == 0:
            d.rectangle([x0 + i, ground - h - 2, x0 + i, ground - h - 1], fill=wall)
    for wy in range(ground - h + 3, ground - 3, 5):
        for wx in range(x0 + 2, x0 + w - 2, 4):
            if rnd.random() < 0.72: px[wx, wy] = win; px[wx, wy + 1] = win

lit = (255, 214, 110)
back = (74, 62, 108)
front = (46, 38, 74)
for x0, w, h, roof in [(2, 9, 22, 'gable'), (13, 8, 30, 'crenel'), (23, 10, 20, 'gable'), (35, 7, 36, 'crenel'),
                       (62, 9, 26, 'gable'), (72, 8, 34, 'crenel'), (82, 10, 22, 'gable'), (93, 7, 28, 'crenel')]:
    building(x0, w, h, roof, back, lit, ground=84)

# central keep / town hall with a tower and a bell
d.rectangle([40, 38, 59, 84], fill=(92, 76, 118))
for i in range(40, 60, 2): d.rectangle([i, 35, i, 38], fill=(92, 76, 118))
d.rectangle([46, 20, 53, 38], fill=(104, 86, 130))
for i in range(46, 54, 2): d.rectangle([i, 17, i, 20], fill=(104, 86, 130))
d.polygon([(45, 20), (54, 20), (49, 10)], fill=(140, 62, 54))
d.rectangle([49, 5, 49, 10], fill=(60, 50, 40))
d.rectangle([50, 5, 53, 7], fill=(220, 60, 60))
for wy in range(42, 80, 7):
    for wx in (44, 50, 55): d.rectangle([wx, wy, wx + 1, wy + 2], fill=lit)
d.rectangle([48, 74, 51, 84], fill=(54, 36, 30))         # gate

# front row
for x0, w, h, roof in [(0, 12, 14, 'gable'), (14, 9, 18, 'gable'), (24, 11, 12, 'gable'), (65, 10, 16, 'gable'), (77, 12, 13, 'gable'), (90, 10, 18, 'gable')]:
    building(x0, w, h, roof, front, (255, 190, 90), ground=90)

# --- wall with towers across the bottom, road through the gate, bridge hint
d.rectangle([0, 88, S - 1, 96], fill=(58, 52, 66))
for x in range(0, S, 2): d.rectangle([x, 85, x, 88], fill=(58, 52, 66))
for tx in (0, 30, 66, 94):
    d.rectangle([tx, 80, tx + 5, 96], fill=(70, 64, 80))
    for i in range(tx, tx + 6, 2): d.rectangle([i, 77, i, 80], fill=(70, 64, 80))
d.rectangle([44, 88, 55, 96], fill=(214, 168, 96))       # road
d.rectangle([0, 96, S - 1, S - 1], fill=(36, 30, 52))
for x in range(0, S, 7): px[x, 94] = (255, 200, 110)      # lanterns along the wall

img = img.resize((S * 4, S * 4), Image.NEAREST)
d = ImageDraw.Draw(img)

# --- title with a chunky outline, Minecraft-ish
def outlined(text, font, y, fill, outline, shadow=(0, 0, 0)):
    w = d.textlength(text, font=font)
    x = (img.width - w) / 2
    for dx in range(-4, 5):
        for dy in range(-4, 5):
            if dx * dx + dy * dy <= 20: d.text((x + dx, y + dy), text, font=font, fill=outline)
    d.text((x, y + 5), text, font=font, fill=shadow)
    d.text((x, y), text, font=font, fill=fill)

big = ImageFont.truetype('C:/Windows/Fonts/impact.ttf', 78)
small = ImageFont.truetype('C:/Windows/Fonts/impact.ttf', 40)
outlined('BIG', big, 6, (255, 226, 120), (60, 30, 20))
outlined('CITIES', small, 86, (255, 255, 255), (60, 30, 20))

out1 = os.path.join(HERE, '..', 'src', 'main', 'resources', 'logo.png')
os.makedirs(os.path.join(HERE, '..', 'branding'), exist_ok=True)
img.save(out1)
img.save(os.path.join(HERE, '..', 'branding', 'logo_400.png'))
print('logo written', img.size)
