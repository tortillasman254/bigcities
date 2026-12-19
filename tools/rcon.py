"""Tiny RCON client for tests: python tools/rcon.py "<command>" [port] [password]"""
import socket, struct, sys

def rcon(cmd, port=25575, pw='test', timeout=600):
    s = socket.create_connection(('127.0.0.1', port), timeout=timeout)
    def send(i, t, body):
        b = body.encode()
        s.sendall(struct.pack('<iii', len(b) + 10, i, t) + b + b'\x00\x00')
    def recv():
        hdr = b''
        while len(hdr) < 4:
            hdr += s.recv(4 - len(hdr))
        n = struct.unpack('<i', hdr)[0]
        d = b''
        while len(d) < n:
            d += s.recv(n - len(d))
        return struct.unpack('<ii', d[:8]), d[8:-2].decode(errors='replace')
    send(1, 3, pw); recv()
    send(2, 2, cmd)
    (_, _), body = recv()
    s.close()
    return body

if __name__ == '__main__':
    print(rcon(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 25575, sys.argv[3] if len(sys.argv) > 3 else 'test'))
