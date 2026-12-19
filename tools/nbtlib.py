"""Minimal NBT writer + structure-template builder used by gen_landmarks.py (no third-party deps)."""
import gzip
import struct

# ---------------------------------------------------------------- NBT encoding
END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTEARR, STRING, LIST, COMPOUND, INTARR = range(12)


class Byte(int): pass
class Double(float): pass


def _s(v):
    b = v.encode('utf-8')
    return struct.pack('>H', len(b)) + b


def _tid(v):
    if isinstance(v, bool): return BYTE
    if isinstance(v, Byte): return BYTE
    if isinstance(v, int): return INT
    if isinstance(v, Double): return DOUBLE
    if isinstance(v, float): return FLOAT
    if isinstance(v, str): return STRING
    if isinstance(v, dict): return COMPOUND
    if isinstance(v, list): return LIST
    raise TypeError(type(v))


def _payload(v):
    t = _tid(v)
    if t == BYTE: return struct.pack('>b', int(v))
    if t == INT: return struct.pack('>i', v)
    if t == FLOAT: return struct.pack('>f', v)
    if t == DOUBLE: return struct.pack('>d', v)
    if t == STRING: return _s(v)
    if t == COMPOUND:
        out = b''
        for k, x in v.items():
            out += bytes([_tid(x)]) + _s(k) + _payload(x)
        return out + b'\x00'
    if t == LIST:
        if not v: return bytes([END]) + struct.pack('>i', 0)
        et = _tid(v[0])
        return bytes([et]) + struct.pack('>i', len(v)) + b''.join(_payload(x) for x in v)


def write_nbt(path, root):
    data = bytes([COMPOUND]) + _s('') + _payload(root)
    with open(path, 'wb') as f:
        f.write(gzip.compress(data, 9, mtime=0))


# ---------------------------------------------------------------- template builder
def parse_block(spec):
    """'oak_stairs[facing=east,half=bottom]' -> ('minecraft:oak_stairs', {'facing':'east','half':'bottom'})"""
    props = {}
    name = spec
    if '[' in spec:
        name, rest = spec.split('[', 1)
        for kv in rest.rstrip(']').split(','):
            if kv:
                k, v = kv.split('=')
                props[k] = v
    if ':' not in name:
        name = 'minecraft:' + name
    return name, props


class Template:
    """Sparse block grid. Axes: x = depth (front wall at x=0), y = up, z = width. Unset cells are left untouched at placement."""

    def __init__(self, D, H, W):
        self.D, self.H, self.W = D, H, W
        self.cells = {}
        self.entities = []

    def set(self, x, y, z, spec, nbt=None):
        if y >= self.H and y < 64:
            self.H = y + 1  # templates grow vertically on demand
        if not (0 <= x < self.D and 0 <= y < self.H and 0 <= z < self.W):
            raise IndexError('out of template: %s %s %s (%s %s %s) %s' % (x, y, z, self.D, self.H, self.W, spec))
        self.cells[(x, y, z)] = (spec, nbt)

    def get(self, x, y, z):
        c = self.cells.get((x, y, z))
        return c[0] if c else None

    def fill(self, x1, y1, z1, x2, y2, z2, spec):
        for x in range(min(x1, x2), max(x1, x2) + 1):
            for y in range(min(y1, y2), max(y1, y2) + 1):
                for z in range(min(z1, z2), max(z1, z2) + 1):
                    self.set(x, y, z, spec)

    def shell(self, x1, y1, z1, x2, y2, z2, spec):
        for x in range(x1, x2 + 1):
            for y in range(y1, y2 + 1):
                for z in range(z1, z2 + 1):
                    if x in (x1, x2) or z in (z1, z2) or y in (y1, y2):
                        self.set(x, y, z, spec)

    def clear(self, x1, y1, z1, x2, y2, z2):
        self.fill(x1, y1, z1, x2, y2, z2, 'air')

    def entity(self, x, y, z, eid, extra=None):
        nbt = {'id': eid}
        if extra:
            nbt.update(extra)
        self.entities.append({'pos': [Double(x + 0.5), Double(y), Double(z + 0.5)], 'blockPos': [x, y, z], 'nbt': nbt})

    def save(self, path):
        palette = []
        index = {}
        blocks = []
        for (x, y, z), (spec, nbt) in sorted(self.cells.items()):
            name, props = parse_block(spec)
            key = (name, tuple(sorted(props.items())))
            if key not in index:
                index[key] = len(palette)
                e = {'Name': name}
                if props:
                    e['Properties'] = dict(sorted(props.items()))
                palette.append(e)
            b = {'pos': [x, y, z], 'state': index[key]}
            if nbt is not None:
                b['nbt'] = nbt
            blocks.append(b)
        root = {
            'DataVersion': 3465,
            'size': [self.D, self.H, self.W],
            'palette': palette,
            'blocks': blocks,
            'entities': self.entities,
        }
        import os
        os.makedirs(os.path.dirname(path), exist_ok=True)
        write_nbt(path, root)
