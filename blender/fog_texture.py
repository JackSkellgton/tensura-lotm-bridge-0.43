"""Writes the soft gray fog puff used to shroud guests in the Sefirah Castle (client/CastleFog).
Plain Python (no Blender needed):  python blender/fog_texture.py"""
import math, os, random, struct, zlib

OUT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                   "src", "main", "resources", "assets", "tensuralotm", "textures", "misc", "fog_puff.png")
N = 64
rng = random.Random(1352)
# a few octaves of smooth value noise, so the puff edge is ragged like drifting fog
grid = {}
def lattice(x, y, o):
    k = (x, y, o)
    if k not in grid:
        grid[k] = rng.random()
    return grid[k]
def noise(x, y):
    total, amp, freq = 0.0, 0.5, 4
    for o in range(4):
        fx, fy = x * freq, y * freq
        ix, iy = int(math.floor(fx)), int(math.floor(fy))
        tx, ty = fx - ix, fy - iy
        sx, sy = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        a = lattice(ix % freq, iy % freq, o) * (1 - sx) + lattice((ix + 1) % freq, iy % freq, o) * sx
        b = lattice(ix % freq, (iy + 1) % freq, o) * (1 - sx) + lattice((ix + 1) % freq, (iy + 1) % freq, o) * sx
        total += amp * (a * (1 - sy) + b * sy)
        amp *= 0.5
        freq *= 2
    return total
rows = []
for y in range(N):
    row = bytearray([0])
    for x in range(N):
        u, v = (x + .5) / N, (y + .5) / N
        d = math.hypot(u - .5, v - .5) / .5                    # 0 centre .. 1 edge
        n = noise(u, v)
        a = max(0.0, 1 - d * (0.85 + 0.45 * n)) ** 1.6          # soft, ragged falloff
        shade = 0.80 + 0.20 * n                                 # light gray with faint mottling
        g = int(255 * shade)
        row += bytes([g, g, min(255, g + 6), int(255 * min(1.0, a * 1.15))])
    rows.append(bytes(row))
def chunk(t, d):
    c = struct.pack(">I", len(d)) + t + d
    return c + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", N, N, 8, 6, 0, 0, 0)) \
    + chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b"")
with open(OUT, "wb") as f:
    f.write(png)
print("wrote", OUT)
