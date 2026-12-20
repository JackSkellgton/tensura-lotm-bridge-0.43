"""
Klein's revolver for Iron's Arms 'n Artifice: a new GeckoLib model and texture for irons_artifice:blackpowder_revolver.

A black Victorian top-break revolver: octagonal barrel with a raised rib and blade sight, a fluted six-round cylinder
showing brass cartridge heads, a silver latch, hammer spur and trigger, and a dark wooden bird's-head grip with a
silver cap and lanyard ring.

Only the skeleton is taken from the original (bone names, parents and pivots, which Iron's animations drive: the
hammer cocks, break_action tips the barrel open, cylinder_spin turns); every cube and the texture are new.

    python blender/klein_revolver.py <path to the original blackpowder_revolver.geo.json>

Writes the built-in resource pack under src/main/resources/resourcepacks/klein_revolver (KleinRevolverPack).
"""
import json
import math
import os
import struct
import sys
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PACK = os.path.join(ROOT, "src/main/resources/resourcepacks/klein_revolver")
GEO = os.path.join(PACK, "assets/irons_artifice/geo/item/blackpowder_revolver.geo.json")
TEX = os.path.join(PACK, "assets/irons_artifice/textures/item/blackpowder_revolver.png")

# materials: (light, mid, dark) shades, one 8x8 cell each on the 64x64 texture
MATERIALS = {
    "black": ((62, 63, 72), (34, 35, 40), (18, 18, 22)),
    "steel": ((92, 95, 108), (58, 60, 70), (36, 37, 44)),
    "silver": ((236, 239, 246), (190, 195, 206), (130, 135, 148)),
    "brass": ((236, 198, 112), (194, 150, 66), (132, 94, 36)),
    "wood": ((104, 62, 40), (72, 42, 28), (44, 25, 17)),
    "groove": ((26, 26, 30), (16, 16, 19), (10, 10, 12)),
}
NAMES = list(MATERIALS)


def cell(mat, shade):
    i = NAMES.index(mat) * 3 + shade
    return (i % 8) * 8, (i // 8) * 8


def cube(origin, size, mat, rotation=None, pivot=None):
    faces = {}
    for face, shade in (("up", 0), ("north", 1), ("south", 1), ("east", 1), ("west", 1), ("down", 2)):
        u, v = cell(mat, shade)
        faces[face] = {"uv": [u + 2, v + 2], "uv_size": [4, 4]}
    c = {"origin": [round(x, 4) for x in origin], "size": [round(x, 4) for x in size], "uv": faces}
    if rotation:
        c["rotation"] = rotation
        c["pivot"] = pivot
    return c


def model():
    cubes = {b: [] for b in ("gun", "hammer", "break_action", "cylinder_spin")}
    G, H, B, C = (cubes[k] for k in ("gun", "hammer", "break_action", "cylinder_spin"))

    # --- barrel (tips open with break_action) -- axis y = 4.5, muzzle at z = -14.75
    B.append(cube([-0.75, 3.75, -14.5], [1.5, 1.5, 11.1], "black"))
    B.append(cube([-0.75, 3.75, -14.5], [1.5, 1.5, 11.1], "steel", [0, 0, 45], [0, 4.5, -9]))        # octagonal
    B.append(cube([-0.45, 5.05, -14.45], [0.9, 0.45, 11.0], "black"))                                 # sight rib
    B.append(cube([-0.12, 5.45, -14.35], [0.24, 0.55, 0.9], "silver"))                                # blade sight
    B.append(cube([-0.95, 3.55, -14.8], [1.9, 1.9, 0.45], "black"))                                   # muzzle crown
    B.append(cube([-0.32, 4.2, -14.82], [0.64, 0.6, 0.05], "groove"))                                 # the bore
    B.append(cube([-0.5, 2.95, -10.2], [1.0, 0.85, 6.6], "black"))                                    # ejector housing
    B.append(cube([-0.3, 3.05, -10.5], [0.6, 0.6, 0.4], "silver"))                                    # ejector rod tip
    B.append(cube([-0.85, 4.85, -3.55], [1.7, 0.55, 4.5], "black"))                                   # top strap
    B.append(cube([-0.95, 4.7, 0.7], [1.9, 0.8, 0.75], "silver"))                                     # stirrup latch
    B.append(cube([-0.7, 2.1, -3.9], [1.4, 0.9, 0.6], "steel"))                                       # hinge knuckle

    # --- cylinder: six chambers about y = 3.6, from z = -3.2 to 1.0
    C.append(cube([-1.45, 2.15, -3.2], [2.9, 2.9, 4.2], "steel"))
    C.append(cube([-1.45, 2.15, -3.2], [2.9, 2.9, 4.2], "black", [0, 0, 45], [0, 3.6, -1.1]))
    for k in range(3):                                                                                 # flutes
        C.append(cube([-1.55, 3.45, -2.6], [3.1, 0.3, 3.0], "groove", [0, 0, 30 + 60 * k], [0, 3.6, -1.1]))
    C.append(cube([-1.25, 2.35, -3.35], [2.5, 2.5, 0.2], "steel", [0, 0, 22.5], [0, 3.6, -1.1]))      # front rim
    for k in range(6):                                                                                 # cartridge heads
        a = math.radians(k * 60)
        x, y = 0.95 * math.cos(a), 3.6 + 0.95 * math.sin(a)
        C.append(cube([x - 0.32, y - 0.32, 0.98], [0.64, 0.64, 0.14], "brass"))
        C.append(cube([x - 0.12, y - 0.12, 1.1], [0.24, 0.24, 0.04], "silver"))                       # primers

    # --- frame, guard and grip (the gun bone)
    G.append(cube([-0.85, 1.45, -3.6], [1.7, 1.25, 4.6], "black"))                                    # lower frame
    G.append(cube([-0.85, 1.45, 1.0], [1.7, 3.55, 1.45], "black"))                                    # recoil shield
    G.append(cube([-0.55, 2.0, -3.75], [1.1, 0.6, 0.3], "silver"))                                    # frame screw plate
    G.append(cube([-0.3, 0.1, -2.6], [0.6, 0.3, 3.1], "black"))                                       # trigger guard
    G.append(cube([-0.3, 0.1, -2.75], [0.6, 1.5, 0.3], "black"))
    G.append(cube([-0.15, 0.55, -1.2], [0.3, 1.1, 0.35], "silver", [15, 0, 0], [0, 1.4, -1.0]))      # trigger
    grip = ([18, 0, 0], [0, 1.6, 2.4])                                                                # bird's head rake
    G.append(cube([-0.85, -4.3, 1.35], [1.7, 6.0, 2.25], "black", *grip))                             # grip frame
    G.append(cube([-0.98, -3.7, 1.55], [1.96, 5.0, 1.85], "wood", *grip))                             # wood panels
    for k in range(4):                                                                                 # chequering
        G.append(cube([-1.0, -3.2 + k * 1.1, 1.75], [2.0, 0.2, 1.45], "groove", *grip))
    G.append(cube([-0.92, -4.75, 1.3], [1.84, 0.5, 2.35], "silver", *grip))                           # grip cap
    G.append(cube([-0.14, -5.3, 2.6], [0.28, 0.55, 0.55], "silver", *grip))                           # lanyard ring
    G.append(cube([-1.0, -0.6, 2.1], [2.0, 0.3, 0.3], "silver", *grip))                               # grip screw

    # --- hammer (cocks about its pivot)
    H.append(cube([-0.3, 3.0, 2.15], [0.6, 2.1, 0.75], "black"))
    H.append(cube([-0.38, 4.75, 2.5], [0.76, 0.42, 1.05], "silver"))                                  # chequered spur
    H.append(cube([-0.12, 4.55, 1.95], [0.24, 0.3, 0.3], "steel"))                                    # firing pin nose
    return cubes


def write_png(path, w, h, pixels):
    raw = b"".join(b"\x00" + b"".join(bytes(p) for p in row) for row in pixels)

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    data = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))
    with open(path, "wb") as fh:
        fh.write(data)


def texture():
    px = [[(0, 0, 0, 0)] * 64 for _ in range(64)]
    for mat in NAMES:
        for shade in range(3):
            u, v = cell(mat, shade)
            r, g, b = MATERIALS[mat][shade]
            for y in range(8):
                for x in range(8):
                    px[v + y][u + x] = (r, g, b, 255)
    return px


def main():
    with open(sys.argv[1], encoding="utf-8") as fh:
        geo = json.load(fh)
    g = geo["minecraft:geometry"][0]
    g["description"]["texture_width"] = 64
    g["description"]["texture_height"] = 64
    new = model()
    for bone in g["bones"]:
        bone.pop("cubes", None)
        if bone["name"] in new:
            bone["cubes"] = new[bone["name"]]
    os.makedirs(os.path.dirname(GEO), exist_ok=True)
    os.makedirs(os.path.dirname(TEX), exist_ok=True)
    with open(GEO, "w", encoding="utf-8") as fh:
        json.dump(geo, fh, indent=1)
    write_png(TEX, 64, 64, texture())
    with open(os.path.join(PACK, "pack.mcmeta"), "w", encoding="utf-8") as fh:
        json.dump({"pack": {"description": "Klein's revolver for Iron's Arms 'n Artifice (Tensura x LOTM Bridge)",
                            "pack_format": 34}}, fh, indent=2)
    print("bones", [b["name"] for b in g["bones"]], "cubes", sum(len(v) for v in new.values()))


if __name__ == "__main__":
    main()
