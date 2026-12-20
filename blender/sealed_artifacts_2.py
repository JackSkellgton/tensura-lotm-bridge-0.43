"""
Builds the 3D item models of the Sun Brooch and the Biological Poison Bottle, with their palette texture, the empty Curios
slot icon of the brooch and the icon of the Prophylaxis effect, and renders preview images.

    "D:/Program Files/Blender/blender.exe" -b --factory-startup --python blender/sealed_artifacts_2.py

Sun Brooch (LOTM wiki): a dark golden brooch in the shape of a sunbird. Here: a bird with spread wings and a fanned tail
  before a sun disc with long and short rays, an amber in its breast.
Biological Poison Bottle (LOTM wiki): a translucent brown glass bottle. Closed it has its cork, open it does not.

The modelling and export helpers are those of artifact_items.py (read from it, so both stay alike).
"""
import os, sys, struct, zlib, json, math

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = open(os.path.join(HERE, "artifact_items.py"), encoding="utf8").read()
helpers = SRC[:SRC.index("# " + "=" * 20)]
exporter = SRC[SRC.index("# ---- export"):SRC.index("death_knell()\narrodes()\nwrite_palette()")]
code = (helpers + exporter).replace("artifact_palette", "artifact_palette_2").replace("blender/artifact_items.py", "blender/sealed_artifacts_2.py")
exec(compile(code, "artifact_items.py (helpers)", "exec"))

PALETTE = [
    (0.40, 0.26, 0.07, 255), (0.60, 0.41, 0.12, 255), (0.80, 0.59, 0.21, 255), (0.97, 0.80, 0.40, 255),
    (0.93, 0.42, 0.08, 255), (1.00, 0.97, 0.85, 255), (0.23, 0.145, 0.04, 255), (0.07, 0.04, 0.02, 255),
    (0.40, 0.22, 0.09, 150), (0.66, 0.43, 0.22, 175), (0.67, 0.49, 0.31, 255), (0.47, 0.33, 0.20, 255),
    (0.34, 0.38, 0.11, 255), (0.52, 0.58, 0.20, 255), (0.80, 0.73, 0.56, 255), (0.17, 0.13, 0.10, 255),
]
(GOLD_D, GOLD, GOLD_L, GOLD_B, AMBER, SHINE, GOLD_X, DARK, GLASS_B, GLASS_L, CORK, CORK_D, BREW, BREW_L, PAPER, INK) = range(16)


def png(path, w, h, at):
    rows = []
    for y in range(h):
        row = bytearray([0])
        for x in range(w):
            row += bytes(at(x, y))
        rows.append(bytes(row))

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b""))


def palette_at(x, y):
    r, g, b, a = PALETTE[(y // 8) * 4 + x // 8]
    return int(r * 255), int(g * 255), int(b * 255), a


# =================================================================================================================
# SUN BROOCH
# =================================================================================================================
def feather(N, base, angle, length, width, y0, y1, col):
    """A pointed feather from base in the direction angle (degrees, 0 = +X, 90 = up)."""
    a = math.radians(angle)
    dx, dz = math.cos(a), math.sin(a)
    px, pz = -dz, dx
    shape = [(0, 0.28), (0.45, 0.5), (0.82, 0.36), (1.0, 0.0), (0.82, -0.36), (0.45, -0.5), (0, -0.28)]
    prism(N, [(base[0] + dx * length * t + px * width * s, base[1] + dz * length * t + pz * width * s) for t, s in shape], y0, y1, col)
    rib = [(0.06, 0.07), (0.85, 0.03), (0.85, -0.03), (0.06, -0.07)]
    prism(N, [(base[0] + dx * length * t + px * width * s * 1.6, base[1] + dz * length * t + pz * width * s * 1.6) for t, s in rib],
          y0 - 0.05, y0 + 0.02, GOLD_D)


def sun_brooch():
    N = "sun_brooch"
    # the sun behind the bird
    rod(N, (0, 0.2, 0), (0, 0.75, 0), 3.7, 3.7, GOLD_D, 32)
    for R, r, c in ((3.7, 0.2, GOLD_L), (3.05, 0.09, GOLD)):
        arc(N, R, r, 0, 360, c, T((0, 0.2, 0)) @ Rx(90), seg=32, rseg=5)
    for k in range(24):
        a = math.radians(360 * k / 24)
        long = k % 2 == 0
        r0, r1, w = 3.7, (6.3 if long else 5.0), (0.46 if long else 0.34)
        ca, sa = math.cos(a), math.sin(a)
        pts = [(r0, w), (r0 + (r1 - r0) * 0.35, w * 0.9), (r1, 0), (r0 + (r1 - r0) * 0.35, -w * 0.9), (r0, -w)]
        prism(N, [(x * ca - z * sa, x * sa + z * ca) for x, z in pts], 0.28, 0.62, GOLD if long else GOLD_D)

    # tail
    for i, a in enumerate((-126, -108, -90, -72, -54)):
        feather(N, (0, -1.5), a, 4.4 if i == 2 else 4.0 - 0.3 * abs(i - 2), 1.25, -0.12 - 0.03 * (2 - abs(i - 2)), 0.2, GOLD if i % 2 else GOLD_L)
    # wings: long flight feathers, then a brighter row of coverts over them
    for s in (-1, 1):
        for i in range(7):
            a = 78 - i * 17
            feather(N, (s * 0.9, 0.7), a if s > 0 else 180 - a, 6.2 - 0.42 * i, 1.35, -0.16 - 0.03 * i, 0.16 - 0.03 * i, GOLD if i % 2 else GOLD_L)
        for i in range(5):
            a = 70 - i * 19
            feather(N, (s * 0.7, 0.75), a if s > 0 else 180 - a, 3.5 - 0.3 * i, 1.1, -0.5 - 0.03 * i, -0.2, GOLD_B if i % 2 == 0 else GOLD_L)
        arc(N, 1.5, 0.22, 35 if s > 0 else 95, 85 if s > 0 else 145, GOLD_B, T((s * 0.4, -0.5, 0.2)) @ Rx(90), seg=8, rseg=5)
    # body, breast, head turned to one side, beak and crest
    sphere(N, 1.5, (0, -0.35, -0.35), GOLD, scale=(0.78, 0.52, 1.32))
    sphere(N, 1.2, (0, -0.6, 0.35), GOLD_L, scale=(0.75, 0.5, 0.95))
    rod(N, (0, -0.55, 1.2), (0.2, -0.65, 2.55), 0.62, 0.48, GOLD_L, 10, smooth=True)
    sphere(N, 0.74, (0.3, -0.68, 2.85), GOLD_B, scale=(1.0, 0.8, 0.95))
    rod(N, (0.85, -0.7, 2.85), (1.95, -0.7, 2.55), 0.3, 0.02, GOLD_D, 6)
    sphere(N, 0.16, (0.55, -1.22, 2.98), DARK)
    speck(N, (0.6, -1.4, 3.04), 0.1, SHINE)
    for a, l in ((95, 1.5), (115, 1.75), (135, 1.45)):
        feather(N, (0.1, 3.25), a, l, 0.5, -0.75, -0.6, GOLD_B)
    # breast feathers and the amber
    for x, z in ((0, -0.55), (-0.38, -0.8), (0.38, -0.8), (0, -1.05), (-0.25, -1.4), (0.25, -1.4)):
        feather(N, (x, z), -90, 0.75, 0.5, -1.12 + abs(z + 0.4) * 0.17 + abs(x) * 0.15, -0.6, GOLD_L)
    sphere(N, 0.5, (0, -1.12, 0.35), AMBER, scale=(0.85, 0.5, 1.1))
    arc(N, 0.5, 0.09, 0, 360, GOLD_B, T((0, -1.1, 0.35)) @ Rx(90), seg=14, rseg=4, sx=0.95, sy=1.2)
    speck(N, (-0.12, -1.4, 0.55), 0.2, SHINE)
    # the pin on the back
    rod(N, (-2.6, 1.0, 0), (2.6, 1.0, 0), 0.14, 0.1, GOLD_L, 6)
    for x in (-2.5, 2.4):
        box(N, x - 0.3, x + 0.3, 0.7, 1.2, -0.3, 0.3, GOLD_X)


# =================================================================================================================
# BIOLOGICAL POISON BOTTLE
# =================================================================================================================
def lathe(N, profile, col, segs=14, a0=0.0, a1=360.0, smooth=True, cap=True, rot=0.0):
    """Turns a profile of (radius, z) points, from bottom to top, about the Z axis."""
    bm = bmesh.new()
    full = a1 - a0 >= 360
    n = segs if full else segs + 1
    rings = []
    for r, z in profile:
        rings.append([bm.verts.new((r * math.cos(math.radians(a0 + rot + (a1 - a0) * i / segs)),
                                    r * math.sin(math.radians(a0 + rot + (a1 - a0) * i / segs)), z)) for i in range(n)])
    for lo, hi in zip(rings, rings[1:]):
        for i in range(n if full else n - 1):
            k = (i + 1) % n
            bm.faces.new((lo[i], lo[k], hi[k], hi[i]))
    if full and cap:
        bm.faces.new(list(reversed(rings[0])))
        bm.faces.new(rings[-1])
    return finish(bm, N, col, smooth)


def bottle(N, closed):
    # what is in it first: the glass is see-through and drawn over it
    lathe(N, [(2.1, -5.15), (2.6, -4.8), (2.66, -1.7), (2.66, -1.5)], BREW)
    lathe(N, [(2.6, -1.5), (2.4, -1.42)], BREW_L)
    for x, y, z, r in ((1.0, -2.0, -2.3, 0.28), (-1.5, -1.7, -3.2, 0.2), (0.2, -2.2, -4.0, 0.24), (-0.6, -2.1, -2.0, 0.16)):
        sphere(N, r, (x, y * 1.1, z), BREW_L, sub=1)
    if closed:
        lathe(N, [(0.86, 2.9), (0.95, 4.6), (1.16, 5.0), (1.16, 5.9), (1.0, 6.1)], CORK, segs=10, smooth=False)
        for a in (20, 140, 250):
            box(N, -0.12, 0.12, -1.2, -1.1, 5.2, 5.5, CORK_D, Matrix.Rotation(math.radians(a), 4, 'Z'))
    else:
        rod(N, (0, 0, 4.86), (0, 0, 4.93), 0.95, 0.95, DARK, 12)                            # the open mouth
        for i, (x, z, r) in enumerate(((0.15, 5.3, 0.42), (-0.3, 5.95, 0.36), (0.25, 6.5, 0.27), (-0.05, 7.0, 0.18))):
            sphere(N, r, (x, 0, z), BREW_L if i % 2 else BREW, scale=(1.2, 1.2, 0.8), sub=1)    # what comes out of it
    # an old paper label, nearly the whole front, with a warning on it
    lathe(N, [(3.32, -4.0), (3.32, -1.0)], PAPER, segs=6, a0=-135, a1=-45, smooth=False, cap=False)
    sphere(N, 0.62, (0, -3.42, -2.1), INK, scale=(1.0, 0.16, 0.9))                                # a skull
    box(N, -0.3, 0.3, -3.5, -3.36, -2.95, -2.5, INK)
    for sx in (-1, 1):
        sphere(N, 0.17, (sx * 0.25, -3.51, -2.12), PAPER, scale=(1, 0.3, 1), sub=1)
        box(N, -1.0, 1.0, -3.44, -3.36, -0.1, 0.1, INK, T((0, 0, -3.25)) @ Ry(sx * 22))
    # a string round the neck
    arc(N, 1.28, 0.13, 0, 360, CORK_D, T((0, 0, 2.95)), seg=14, rseg=5)
    # the glass
    lathe(N, [(2.5, -5.6), (3.05, -5.35), (3.2, -4.9), (3.2, -0.2), (2.95, 0.7), (2.2, 1.6), (1.35, 2.2), (1.16, 2.7), (1.16, 4.1)], GLASS_B, cap=True)
    lathe(N, [(1.2, 4.05), (1.5, 4.2), (1.5, 4.75), (1.25, 4.9)], GLASS_L, cap=closed is False)


if "--old-models" not in sys.argv:                                     # they were made anew, after the pictures on the wiki
    sys.exit("The models of this script are now those of remade_artifacts.py. Only its helpers and flat icons are still in use; -- --old-models runs it anyway.")

sun_brooch()
bottle("poison_bottle", True)
bottle("poison_bottle_open", False)
png(TEX_PATH, 32, 32, palette_at)

BROOCH_DISPLAY = {
    "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.15, 1.15, 1.15]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.4, 0.4, 0.4]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1.1, 1.1, 1.1]},
    "thirdperson_righthand": {"rotation": [35, 0, 0], "translation": [0, 2.2, 2.2], "scale": [0.42, 0.42, 0.42]},
    "thirdperson_lefthand": {"rotation": [35, 0, 0], "translation": [0, 2.2, 2.2], "scale": [0.42, 0.42, 0.42]},
    "firstperson_righthand": {"rotation": [0, -15, 0], "translation": [0, 3.6, -1.0], "scale": [0.5, 0.5, 0.5]},
    "firstperson_lefthand": {"rotation": [0, -15, 0], "translation": [0, 3.6, -1.0], "scale": [0.5, 0.5, 0.5]},
    "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0, 0, 0]},
}
BOTTLE_DISPLAY = {
    "gui": {"rotation": [12, 0, -14], "translation": [0, 0, 0], "scale": [1.15, 1.15, 1.15]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 1.5, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1.1, 1.1, 1.1]},
    "thirdperson_righthand": {"rotation": [75, 0, 0], "translation": [0, 1.2, 2.4], "scale": [0.5, 0.5, 0.5]},
    "thirdperson_lefthand": {"rotation": [75, 0, 0], "translation": [0, 1.2, 2.4], "scale": [0.5, 0.5, 0.5]},
    "firstperson_righthand": {"rotation": [0, -15, 0], "translation": [0, 3.4, -0.6], "scale": [0.55, 0.55, 0.55]},
    "firstperson_lefthand": {"rotation": [0, -15, 0], "translation": [0, 3.4, -0.6], "scale": [0.55, 0.55, 0.55]},
    "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0, 0, 0]},
}
centre = (0.5, 0.5, 0.5)
stats = {"sun_brooch": export("sun_brooch", centre, BROOCH_DISPLAY),
         "poison_bottle": export("poison_bottle", centre, BOTTLE_DISPLAY),
         "poison_bottle_open": export("poison_bottle_open", centre, BOTTLE_DISPLAY)}
for n in ("poison_bottle", "poison_bottle_open"):                     # see-through glass; the open one is an override
    p = os.path.join(ITEM_DIR, n + ".json")
    d = json.load(open(p))
    d["render_type"] = "minecraft:translucent"
    if n == "poison_bottle":
        d["overrides"] = [{"predicate": {"tensuralotm:open": 1}, "model": "tensuralotm:item/poison_bottle_open"}]
    with open(p, "w") as fh:
        json.dump(d, fh, indent=2)
print("EXPORTED", json.dumps(stats))

# ---- flat icons ------------------------------------------------------------------------------------------------
SLOT = ["................", ".......#........", "...#...#...#....", "....#.....#.....", "......###.......", ".#...#####...#..",
        "..##.#####.##...", "...#########....", "....#######.....", "...#.#####.#....", "..#...###...#...", ".....#.#.#......",
        "....#..#..#.....", ".......#........", "................", "................"]
png(os.path.join(ASSETS, "textures", "slot", "empty_sealed_brooch_slot.png"), 16, 16,
    lambda x, y: (85, 85, 85, 160) if SLOT[y][x] == "#" else (0, 0, 0, 0))
EFFECT = ["..................", ".......kkkk.......", ".......kcck.......", ".......kcck.......", "......kkkkkk......", ".......kggk.......",
          ".......kggk.......", "......kglggk......", ".....kglggggk.....", "....kglggggggk....", "....kbbbwwbbbk....", "....kbbbwwbbbk....",
          "....kbwwwwwwbk....", "....kbwwwwwwbk....", "....kbbbwwbbbk....", ".....kbbwwbbk.....", "......kkkkkk......", ".................."]
INKS = {".": (0, 0, 0, 0), "k": (52, 34, 20, 255), "c": (171, 125, 79, 255), "g": (150, 104, 60, 255), "l": (214, 176, 128, 255),
        "b": (184, 162, 90, 255), "w": (250, 246, 226, 255)}
png(os.path.join(ASSETS, "textures", "mob_effect", "prophylaxis.png"), 18, 18, lambda x, y: INKS[EFFECT[y][x]])

# ---- previews --------------------------------------------------------------------------------------------------
mats = []
for i, (r, g, b, a) in enumerate(PALETTE):
    m = bpy.data.materials.new("pal%d" % i)
    m.use_nodes = True
    bsdf = m.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = (r ** 2.2, g ** 2.2, b ** 2.2, 1)
    bsdf.inputs["Metallic"].default_value = 0.6 if i in (GOLD_D, GOLD, GOLD_L, GOLD_B, GOLD_X) else 0.0
    bsdf.inputs["Roughness"].default_value = 0.4
    bsdf.inputs["Alpha"].default_value = a / 255
    if a < 255 and hasattr(m, "surface_render_method"):
        m.surface_render_method = 'BLENDED'
    mats.append(m)
for c in COLLS.values():
    for o in c.objects:
        o.data.materials.append(mats[o["col"]])
world = bpy.data.worlds.new("w")
world.use_nodes = True
world.node_tree.nodes["Background"].inputs[0].default_value = (0.25, 0.28, 0.33, 1)
scene.world = world
for nm, energy, rot in (("key", 4.0, (50, 10, -35)), ("fill", 1.5, (60, 0, 150)), ("rim", 2.5, (-40, 0, 10))):
    l = bpy.data.objects.new(nm, bpy.data.lights.new(nm, 'SUN'))
    l.data.energy = energy
    l.rotation_euler = tuple(math.radians(a) for a in rot)
    scene.collection.objects.link(l)
engines = [e.identifier for e in bpy.types.RenderSettings.bl_rna.properties['engine'].enum_items]
scene.render.engine = 'BLENDER_EEVEE_NEXT' if 'BLENDER_EEVEE_NEXT' in engines else 'BLENDER_EEVEE'
scene.render.resolution_x, scene.render.resolution_y = 700, 700
cam = bpy.data.objects.new("cam", bpy.data.cameras.new("cam"))
scene.collection.objects.link(cam)
scene.camera = cam


def shot(name, path, loc, lens=62):
    for n, c in COLLS.items():
        c.hide_render = n != name
    cam.location = Vector(loc)
    cam.rotation_euler = (-cam.location).to_track_quat('-Z', 'Y').to_euler()
    cam.data.lens = lens
    scene.render.filepath = os.path.join(PREVIEW_DIR, path)
    bpy.ops.render.render(write_still=True)


shot("sun_brooch", "sun_brooch_front.png", (0, -30, 0))
shot("sun_brooch", "sun_brooch_side.png", (16, -24, 7))
shot("poison_bottle", "poison_bottle.png", (6, -29, 5))
shot("poison_bottle_open", "poison_bottle_open.png", (-8, -27, 9))
print("DONE")
