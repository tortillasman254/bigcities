"""Find a valid (non-forced) site near a point and spawn a city there: python tools/try_spawn.py <biome> <x> <z> [radius] [step]"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from rcon import rcon
biome, x0, z0 = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
radius = int(sys.argv[4]) if len(sys.argv) > 4 else 600
step = int(sys.argv[5]) if len(sys.argv) > 5 else 150
pts = sorted(((dx, dz) for dx in range(-radius, radius + 1, step) for dz in range(-radius, radius + 1, step)), key=lambda p: p[0] ** 2 + p[1] ** 2)
for dx, dz in pts:
    x, z = x0 + dx, z0 + dz
    out = rcon(f'execute in minecraft:overworld positioned {x} 80 {z} run bigcity spawn {biome}', int(os.environ.get('RCON_PORT', '25577')))
    last = out.strip().splitlines()[-1] if out.strip() else ''
    print(x, z, last[:160], flush=True)
    if 'City generated' in last:
        print('SITE', x, z)
        print(rcon(f'execute in minecraft:overworld positioned {x} 80 {z} run bigcity map', int(os.environ.get('RCON_PORT', '25577'))).strip())
        print(rcon(f'execute in minecraft:overworld positioned {x} 80 {z} run bigcity info', int(os.environ.get('RCON_PORT', '25577'))).strip())
        break
