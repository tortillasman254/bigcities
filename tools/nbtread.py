"""Minimal NBT reader (gzip'd structure templates) for inspecting vanilla/mod templates."""
import gzip, struct, sys, json, os


def _read(f, t):
    if t == 1: return struct.unpack('>b', f.read(1))[0]
    if t == 2: return struct.unpack('>h', f.read(2))[0]
    if t == 3: return struct.unpack('>i', f.read(4))[0]
    if t == 4: return struct.unpack('>q', f.read(8))[0]
    if t == 5: return struct.unpack('>f', f.read(4))[0]
    if t == 6: return struct.unpack('>d', f.read(8))[0]
    if t == 7:
        n = struct.unpack('>i', f.read(4))[0]; return list(f.read(n))
    if t == 8:
        n = struct.unpack('>H', f.read(2))[0]; return f.read(n).decode('utf-8', 'replace')
    if t == 9:
        et = f.read(1)[0]; n = struct.unpack('>i', f.read(4))[0]
        return [_read(f, et) for _ in range(n)]
    if t == 10:
        d = {}
        while True:
            tt = f.read(1)[0]
            if tt == 0: return d
            nl = struct.unpack('>H', f.read(2))[0]; name = f.read(nl).decode()
            d[name] = _read(f, tt)
    if t == 11:
        n = struct.unpack('>i', f.read(4))[0]; return list(struct.unpack('>%di' % n, f.read(4 * n)))
    if t == 12:
        n = struct.unpack('>i', f.read(4))[0]; return list(struct.unpack('>%dq' % n, f.read(8 * n)))
    raise ValueError(t)


def load(path):
    with gzip.open(path, 'rb') as f:
        t = f.read(1)[0]
        nl = struct.unpack('>H', f.read(2))[0]; f.read(nl)
        return _read(f, t)


def summary(path):
    d = load(path)
    pal = d.get('palette') or d.get('palettes', [[]])[0]
    size = d['size']
    jig = []
    beds = []
    counts = {}
    for b in d['blocks']:
        st = pal[b['state']]
        n = st['Name']
        counts[n] = counts.get(n, 0) + 1
        if n == 'minecraft:jigsaw':
            jig.append((b['pos'], st.get('Properties', {}).get('orientation'), b.get('nbt', {}).get('pool'), b.get('nbt', {}).get('name'), b.get('nbt', {}).get('target')))
        if n.endswith('_bed') and st.get('Properties', {}).get('part') == 'head':
            beds.append(b['pos'])
    ents = [(e.get('blockPos'), e.get('nbt', {}).get('id')) for e in d.get('entities', [])]
    return size, jig, beds, ents, counts


if __name__ == '__main__':
    for p in sys.argv[1:]:
        size, jig, beds, ents, counts = summary(p)
        print(os.path.basename(p), 'size', size, 'beds', len(beds), 'ents', ents)
        for j in jig: print('   jig', j)
        if '-v' in os.environ.get('NBTV', ''):
            print('   ', sorted(counts.items(), key=lambda x: -x[1])[:25])
