"""
Death Knell as one of Iron's Arms 'n Artifice's guns: the GeckoLib model, its texture and its glow texture.

LOTM wiki: an iron black revolver that looks a little longer than an ordinary one. After the card art: a long octagonal
barrel with a flared crown, silver scrollwork engraved along barrel and frame, a curled hammer spur, a fluted six-round
cylinder and a grip wrapped in brown cloth bands. The engraving is also the whole of the glow texture, so it lights
crimson when spirituality is poured into the gun.

The bone names, parents and pivots are the ones Iron's blackpowder revolver animations drive (the hammer cocks,
break_action tips the barrel open, cylinder_spin turns, the arm bones carry the hands); only the muzzle sits further
forward. Every cube and pixel is made here.

    python blender/death_knell_gun.py
"""
import json
import math
import os
import random
import struct
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/tensuralotm")
SIZE = 128
MUZZLE = -16.7                                     # Iron's revolver ends at -14.75
AXIS = 4.5                                         # height of the barrel's axis
CYL = (3.6, -1.1)                                  # the cylinder's axis height and middle

BONES = [("root", None, [5.8, 3.9, -0.5]), ("right_arm", "root", [0, 0, 0]), ("left_arm", "root", [0, 0, 0]),
         ("gun", "root", [0, 1.4, 2.5]), ("hammer", "gun", [0, 3.25, 2.75]),
         ("break_action", "gun", [-0.14928, 2.4763, -3.17052]), ("attachment_muzzle", "break_action", [0, AXIS, MUZZLE]),
         ("attachment_bayonet", "break_action", [0, 3.5, -13]), ("attachment_optic", "break_action", [0, 5.6, -5]),
         ("cylinder", "break_action", [-0.14928, 2.7263, 0.82948]), ("cylinder_spin", "cylinder", [0, 3.6, -1])]

# 16x16 material cells: base colour, how strong the worn edge is, how noisy the surface is
MATERIALS = {
    "iron": ((40, 41, 48), 26, 5), "iron_dark": ((24, 24, 29), 14, 4), "iron_light": ((70, 72, 82), 34, 6),
    "steel": ((56, 58, 68), 30, 7), "silver": ((178, 182, 194), 46, 8), "wrap": ((112, 74, 44), 16, 16),
    "wrap_dark": ((78, 49, 29), 12, 14), "groove": ((13, 13, 16), 0, 2), "brass": ((190, 146, 66), 40, 8),
    "grip": ((33, 32, 37), 18, 6)}
NAMES = list(MATERIALS)
ART = {"barrel": (0, 32, 96, 8), "frame": (0, 48, 40, 24), "shield": (48, 48, 16, 32), "strap": (0, 80, 48, 8)}


# ---- cubes --------------------------------------------------------------------------------------------------------
def crop(size, cell=16):
    """Big faces take the whole cell, worn edges and all; small ones only its middle."""
    px = size * 4
    return (0, cell) if px >= 11 else ((cell - max(1, px)) / 2, max(1, px))


def cube(origin, size, mat, rot=None, pivot=None):
    i = NAMES.index(mat)
    u0, v0 = (i % 8) * 16, (i // 8) * 16
    sx, sy, sz = size
    faces = {}
    for face, (w, h) in {"north": (sx, sy), "south": (sx, sy), "east": (sz, sy), "west": (sz, sy), "up": (sx, sz), "down": (sx, sz)}.items():
        (u, uw), (v, vh) = crop(w), crop(h)
        faces[face] = {"uv": [round(u0 + u, 3), round(v0 + v, 3)], "uv_size": [round(uw, 3), round(vh, 3)]}
    return place({"origin": origin, "size": size, "uv": faces}, rot, pivot)


def place(c, rot, pivot):
    c["origin"] = [round(x, 4) for x in c["origin"]]
    c["size"] = [round(x, 4) for x in c["size"]]
    if rot:
        c["rotation"] = [round(x, 4) for x in rot]
        c["pivot"] = [round(x, 4) for x in pivot]
    return c


def engraving(origin, size, art, faces):
    """A thin plate lying on the metal, showing one piece of the engraving on the given faces."""
    u, v, w, h = ART[art]
    return place({"origin": origin, "size": size, "uv": {f: {"uv": [u, v], "uv_size": [w, h]} for f in faces}}, None, None)


def prism(width, z0, length, y, mat, sides=8):
    """A regular prism along z, from boxes turned about its axis: four make an octagon, six a twelve-sided cylinder."""
    h = width * math.tan(math.pi / sides)
    return [cube([-width / 2, y - h / 2, z0], [width, h, length], mat, [0, 0, 360 / sides * k], [0, y, z0])
            for k in range(sides // 2)]


def model():
    out = {name: [] for name, _, _ in BONES}
    G, H, B, C = out["gun"], out["hammer"], out["break_action"], out["cylinder_spin"]

    # --- the long barrel
    B += prism(1.5, MUZZLE + 0.5, 13.0, AXIS, "iron")
    B += prism(1.84, MUZZLE, 0.75, AXIS, "iron_light")                                             # flared crown
    B += prism(1.66, MUZZLE + 0.75, 0.3, AXIS, "silver")                                           # band behind it
    B += prism(1.68, -4.2, 0.35, AXIS, "silver")                                                   # band at the frame
    B.append(cube([-0.3, AXIS - 0.3, MUZZLE - 0.02], [0.6, 0.6, 0.05], "groove"))                  # the bore
    B.append(cube([-0.3, AXIS - 0.3, MUZZLE - 0.02], [0.6, 0.6, 0.05], "groove", [0, 0, 45], [0, AXIS, MUZZLE]))
    B.append(cube([-0.22, 5.2, MUZZLE + 1.1], [0.44, 0.32, 12.0], "iron_dark"))                    # sighting rib
    B.append(cube([-0.1, 5.45, MUZZLE + 1.15], [0.2, 0.62, 0.35], "silver"))                       # blade sight
    B.append(cube([-0.1, 5.4, MUZZLE + 1.5], [0.2, 0.42, 0.6], "iron_light"))
    for x in (-0.77, 0.75):
        B.append(engraving([x, AXIS - 0.31, MUZZLE + 1.3], [0.02, 0.62, 11.0], "barrel", ("east", "west")))
    B.append(cube([-0.42, 2.98, -11.8], [0.84, 0.84, 8.4], "iron_dark"))                           # ejector housing
    B.append(cube([-0.3, 3.1, -12.6], [0.6, 0.6, 0.85], "steel"))                                  # ejector rod
    B.append(cube([-0.42, 2.98, -12.75], [0.84, 0.84, 0.3], "iron_light"))                         # its head
    B.append(cube([-0.82, 2.45, -4.1], [1.64, 2.7, 0.75], "iron"))                                 # barrel seat
    B.append(cube([-0.62, 5.08, -3.7], [1.24, 0.5, 5.0], "iron"))                                  # top strap
    B.append(engraving([-0.6, 5.585, -3.5], [1.2, 0.01, 4.4], "strap", ("up",)))
    B.append(cube([-0.8, 4.9, 1.15], [1.6, 0.72, 0.6], "iron_light"))                              # stirrup latch
    B.append(cube([-0.95, 5.1, 1.3], [1.9, 0.34, 0.3], "silver"))                                  # latch ears
    B.append(cube([-0.55, 5.55, 1.3], [0.35, 0.28, 0.3], "iron_dark"))                             # rear sight
    B.append(cube([0.2, 5.55, 1.3], [0.35, 0.28, 0.3], "iron_dark"))
    B.append(cube([-0.72, 2.05, -3.9], [1.44, 0.9, 0.9], "steel"))                                 # hinge knuckle

    # --- the cylinder: twelve-sided, six flutes, six rounds
    cy, cz = CYL
    C += prism(3.0, cz - 2.0, 3.9, cy, "steel", 12)
    C += prism(2.7, cz - 2.15, 0.2, cy, "iron_light", 12)                                          # chamfered front
    C += prism(3.06, cz + 1.35, 0.35, cy, "iron_light", 12)                                        # rear ring
    for k in range(6):
        C.append(cube([1.36, cy - 0.26, cz - 1.9], [0.17, 0.52, 2.5], "groove", [0, 0, 60 * k], [0, cy, cz]))
        C.append(cube([1.36, cy - 0.12, cz + 0.85], [0.17, 0.24, 0.3], "groove", [0, 0, 60 * k + 30], [0, cy, cz]))    # stops
        a = math.radians(60 * k)
        x, y = 0.93 * math.cos(a), cy + 0.93 * math.sin(a)
        C.append(cube([x - 0.27, y - 0.27, cz - 2.18], [0.54, 0.54, 0.05], "groove"))              # chamber mouths
        C.append(cube([x - 0.36, y - 0.36, cz + 1.9], [0.72, 0.72, 0.14], "brass"))                # cartridge heads
        C.append(cube([x - 0.13, y - 0.13, cz + 2.02], [0.26, 0.26, 0.04], "silver"))              # primers
    C.append(cube([-0.3, cy - 0.3, cz - 2.3], [0.6, 0.6, 0.2], "iron_dark"))                       # pin

    # --- frame
    G.append(cube([-0.8, 1.2, -3.5], [1.6, 0.85, 4.9], "iron"))                                    # lower frame
    G.append(cube([-0.88, 1.0, 1.15], [1.76, 3.95, 1.35], "iron"))                                 # recoil shield
    G.append(cube([-0.7, 1.2, 2.4], [1.4, 1.9, 0.75], "iron"))                                     # back strap shoulder
    G.append(cube([-0.6, 0.95, -3.3], [1.2, 0.3, 4.6], "iron_dark"))                               # belly
    for x in (-0.82, 0.8):
        G.append(engraving([x, 1.22, -3.1], [0.02, 0.8, 4.1], "frame", ("east", "west")))
    for x in (-0.9, 0.88):
        G.append(engraving([x, 1.15, 1.2], [0.02, 3.6, 1.25], "shield", ("east", "west")))
        G.append(cube([x - 0.02, 1.5, -3.4], [0.06, 0.3, 0.25], "silver"))                         # frame screw

    # trigger guard: a bow of short bars, and a curved trigger
    pts = [(-2.9, 1.1), (-2.8, 0.2), (-2.1, -0.45), (-1.0, -0.62), (0.1, -0.35), (0.85, 0.3), (1.2, 1.1)]
    for (z0, y0), (z1, y1) in zip(pts, pts[1:]):
        length = math.hypot(z1 - z0, y1 - y0)
        G.append(cube([-0.26, y0 - 0.12, z0 - 0.04], [0.52, 0.24, length + 0.08], "iron_light",
                      [-math.degrees(math.atan2(y1 - y0, z1 - z0)), 0, 0], [0, y0, z0]))
    G.append(cube([-0.15, 0.35, -0.85], [0.3, 0.85, 0.3], "silver", [12, 0, 0], [0, 1.2, -0.7]))
    G.append(cube([-0.15, -0.15, -0.62], [0.3, 0.6, 0.26], "silver", [-16, 0, 0], [0, 0.4, -0.5]))

    # --- the grip: three segments curving back, iron under crossed bands of cloth
    y, z = 1.75, 2.15
    for seg, (angle, length) in enumerate(((13, 2.15), (22, 2.1), (33, 1.85))):
        rot, pivot = [angle, 0, 0], [0, y, z]
        G.append(cube([-0.78, y - length - 0.12, z - 1.0], [1.56, length + 0.24, 2.0], "grip", rot, pivot))
        for k in range(2):
            top = y - 0.12 - k * length / 2
            tilt = 7 if (seg + k) % 2 == 0 else -7
            G.append(cube([-0.9, top - length / 2 + 0.1, z - 1.12], [1.8, length / 2 - 0.02, 2.24],
                          "wrap" if (seg + k) % 2 == 0 else "wrap_dark", [angle, 0, tilt], pivot))
        y, z = y - length * math.cos(math.radians(angle)), z + length * math.sin(math.radians(angle))
    rot, pivot = [33, 0, 0], [0, y, z]
    G.append(cube([-0.95, y - 0.45, z - 1.15], [1.9, 0.5, 2.3], "iron_light", rot, pivot))        # butt cap
    G.append(cube([-0.7, y - 0.62, z - 0.85], [1.4, 0.2, 1.7], "silver", rot, pivot))
    for dx, dy, w, h in ((-0.3, -1.25, 0.6, 0.14), (-0.3, -1.2, 0.14, 0.6), (0.16, -1.2, 0.14, 0.6)):   # lanyard ring
        G.append(cube([dx, y + dy, z - 0.08], [w, h, 0.16], "silver", rot, pivot))
    G.append(cube([-0.98, y - 1.5, z + 0.35], [0.08, 2.2, 0.75], "wrap", [33, 0, 6], pivot))       # a loose end of cloth
    G.append(cube([-1.05, y - 2.3, z + 0.4], [0.08, 1.0, 0.55], "wrap_dark", [26, 0, 13], pivot))

    # --- the hammer and its curled spur
    H.append(cube([-0.28, 2.95, 2.25], [0.56, 1.95, 0.8], "iron_light"))
    H.append(cube([-0.12, 4.35, 2.0], [0.24, 0.35, 0.35], "steel"))                                # nose
    H.append(cube([-0.36, 4.62, 2.5], [0.72, 0.36, 0.95], "silver", [-14, 0, 0], [0, 4.8, 2.5]))
    H.append(cube([-0.36, 4.9, 3.3], [0.72, 0.32, 0.6], "silver", [-48, 0, 0], [0, 5.0, 3.35]))
    for k in range(3):
        H.append(cube([-0.38, 4.96, 2.75 + k * 0.22], [0.76, 0.06, 0.08], "groove", [-14, 0, 0], [0, 4.8, 2.5]))
    return out


# ---- textures -----------------------------------------------------------------------------------------------------
def scroll(w, h, kind):
    """Engraved lines as a set of pixels: a running vine with curling tendrils, drawn at four times the size."""
    s = 4
    hits = {}

    def dot(x, y, r):
        for yy in range(int((y - r) * s), int((y + r) * s) + 1):
            for xx in range(int((x - r) * s), int((x + r) * s) + 1):
                if (xx / s - x) ** 2 + (yy / s - y) ** 2 <= r * r and 0 <= xx < w * s and 0 <= yy < h * s:
                    hits.setdefault((xx // s, yy // s), set()).add((xx, yy))

    def spiral(cx, cy, r, start, turns, thick=0.45):
        n = int(60 * abs(turns) + 8)
        for i in range(n + 1):
            t = i / n
            a = start + turns * 2 * math.pi * t
            rr = r * (1 - 0.85 * t)
            dot(cx + rr * math.cos(a), cy + rr * math.sin(a), thick)

    if kind == "vine":                                             # along the barrel and the top strap
        mid, amp, wave = h / 2, h * 0.28, 12.0
        for i in range(w * 6):
            x = i / 6
            dot(x, mid + amp * math.sin(x / wave * 2 * math.pi), 0.42)
        k = 0
        x = wave / 4
        while x < w:
            up = 1 if k % 2 == 0 else -1
            spiral(x + 1.5, mid - up * amp * 0.45, h * 0.27, up * math.pi / 2, up * 1.2, 0.38)
            x += wave / 2
            k += 1
    else:                                                          # a framed panel of mirrored scrolls about a star
        for i in range(w * 4):
            dot(i / 4, 0.5, 0.45)
            dot(i / 4, h - 0.6, 0.45)
        for i in range(h * 4):
            dot(0.5, i / 4, 0.45)
            dot(w - 0.6, i / 4, 0.45)
        cx, cy, r = w / 2 - 0.05, h / 2 - 0.05, min(w, h) * 0.2
        for k in range(4):
            a = k * math.pi / 2
            for i in range(20):
                t = i / 19
                dot(cx + r * t * math.cos(a), cy + r * t * math.sin(a), 0.75 * (1 - t) + 0.25)
        long_x = w >= h
        reach = (w if long_x else h) * 0.3
        q = min(w, h) * 0.24
        for sx in (-1, 1):
            for sy in (-1, 1):
                ox, oy = (reach, q * 0.85) if long_x else (q * 0.85, reach)
                spiral(cx + sx * ox, cy + sy * oy, q, math.pi / 2 * (1 - sy), sx * sy * 1.5, 0.42)
    return {p for p, s_ in hits.items() if len(s_) >= 5}


def textures():
    rng = random.Random(22)
    px = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    glow = [[(0, 0, 0, 0)] * SIZE for _ in range(SIZE)]
    for i, name in enumerate(NAMES):
        (r, g, b), edge, noise = MATERIALS[name]
        for y in range(16):
            for x in range(16):
                d = -noise + rng.random() * noise * 2
                if x in (0, 15) or y == 0:
                    d += edge * (0.6 + 0.4 * rng.random())                                          # worn bright edges
                elif y == 15:
                    d -= edge * 0.5
                if name.startswith("wrap"):
                    d += 10 if (x + y) % 4 < 2 else -8                                              # twill weave
                if name in ("steel", "iron_light"):
                    d += 5 if y % 3 == 0 else 0                                                     # brushed
                px[(i // 8) * 16 + y][(i % 8) * 16 + x] = tuple(max(0, min(255, int(c + d))) for c in (r, g, b)) + (255,)
    for name, (u, v, w, h) in ART.items():
        for x, y in scroll(w, h, "vine" if name in ("barrel", "strap") else "panel"):
            shade = 168 + int(40 * math.sin((x + y) * 0.6)) + rng.randint(-8, 8)
            px[v + y][u + x] = (shade, shade + 3, min(255, shade + 12), 255)
            heat = 0.78 + 0.22 * math.sin(x * 0.35 + y * 0.2)
            glow[v + y][u + x] = (int(255 * heat), int(34 * heat), int(38 * heat), 255)            # clear elsewhere: laid over the gun
    return px, glow


def write_png(path, pixels):
    raw = b"".join(b"\x00" + b"".join(bytes(p) for p in row) for row in pixels)

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as fh:
        fh.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", SIZE, SIZE, 8, 6, 0, 0, 0))
                 + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def main():
    cubes = model()
    bones = []
    for name, parent, pivot in BONES:
        bone = {"name": name, "pivot": pivot}
        if parent:
            bone["parent"] = parent
        if cubes[name]:
            bone["cubes"] = cubes[name]
        bones.append(bone)
    geo = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
        "identifier": "geometry.death_knell", "texture_width": SIZE, "texture_height": SIZE, "visible_bounds_width": 3,
        "visible_bounds_height": 2.5, "visible_bounds_offset": [0, 0.75, 0]}, "bones": bones}]}
    path = os.path.join(ASSETS, "geo/item/death_knell.geo.json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as fh:
        json.dump(geo, fh, indent=1)
    px, glow = textures()
    write_png(os.path.join(ASSETS, "textures/item/death_knell.png"), px)
    write_png(os.path.join(ASSETS, "textures/item/death_knell_glow.png"), glow)
    # With Iron's Arms 'n Artifice the item is drawn by its renderer, held as its pistols are (KleinRevolverPack adds this)
    pack = os.path.join(ROOT, "src/main/resources/resourcepacks/death_knell_gun")
    os.makedirs(os.path.join(pack, "assets/tensuralotm/models/item"), exist_ok=True)
    with open(os.path.join(pack, "assets/tensuralotm/models/item/death_knell.json"), "w", encoding="utf-8") as fh:
        json.dump({"parent": "irons_artifice:item/pistol_display"}, fh, indent=2)
    with open(os.path.join(pack, "pack.mcmeta"), "w", encoding="utf-8") as fh:
        json.dump({"pack": {"description": "Death Knell as one of Iron's Arms 'n Artifice's guns (Tensura x LOTM Bridge)",
                            "pack_format": 34}}, fh, indent=2)
    print("cubes", sum(len(v) for v in cubes.values()))


if __name__ == "__main__":
    main()
