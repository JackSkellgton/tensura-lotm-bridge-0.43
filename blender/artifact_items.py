"""
Builds the 3D item models of two of Klein's Sealed Artifacts, exports them as OBJ models for NeoForge's OBJ loader
(item models with display transforms), writes their palette texture and renders preview images.

    "D:/Program Files/Blender/blender.exe" -b --factory-startup --python blender/artifact_items.py

Death Knell (LOTM wiki): an iron black revolver, a little longer than an ordinary one. After the card art: a long
  octagonal barrel with a flared crown, engraved silver scrollwork on the frame, a curled spur hammer, a fluted
  six-round cylinder and a grip wrapped in brown cloth bands over the iron, with an iron butt cap.
"Magic Mirror" Arrodes (LOTM wiki): a silver mirror 22 centimetres tall with ancient patterns on the back and an
  eye-like pattern on each side of the front. After the card art: a gothic silver frame with points at the top,
  bottom and sides, the mirror glass in front with an eye on each side, and on the back a rosette of radiating
  ridges in concentric rings with a cross and an eye at its centre, ringed by a lattice of small diamonds.

Modelling units are Minecraft pixels; Blender Z up. Both are modelled flat in the Blender XZ plane like an item
sprite (the gun's barrel points +X, the mirror's glass faces -Y), so they take sprite-like hand transforms.
On export a point (x, y, z) becomes item model space (x, z, -y) / 16 + the anchor (block centre, in blocks).
"""
import bpy, bmesh, math, os, struct, zlib, json
from mathutils import Vector, Matrix

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "tensuralotm")
MODEL_DIR = os.path.join(ASSETS, "models", "artifact")
ITEM_DIR = os.path.join(ASSETS, "models", "item")
TEX_PATH = os.path.join(ASSETS, "textures", "item", "artifact_palette.png")
PREVIEW_DIR = os.path.join(ROOT, "blender", "previews")
for d in (MODEL_DIR, ITEM_DIR, os.path.dirname(TEX_PATH), PREVIEW_DIR):
    os.makedirs(d, exist_ok=True)

PALETTE = [
    (0.165, 0.168, 0.185), (0.085, 0.087, 0.098), (0.33, 0.34, 0.37), (0.66, 0.67, 0.70),   # 0 iron 1 iron dark 2 iron light 3 engraving
    (0.44, 0.28, 0.15), (0.29, 0.18, 0.095), (0.025, 0.025, 0.03), (0.88, 0.89, 0.92),      # 4 wrap 5 wrap dark 6 bore 7 silver
    (0.56, 0.57, 0.63), (0.74, 0.76, 0.79), (0.58, 0.60, 0.64), (0.94, 0.94, 0.96),         # 8 silver dark 9 glass 10 glass dark 11 eye white
    (0.10, 0.10, 0.14), (1.00, 1.00, 1.00), (0.40, 0.41, 0.47), (0.80, 0.62, 0.28),         # 12 iris 13 glint 14 ridge 15 brass
]
(IRON, IRON_D, IRON_L, ENGRAVE, WRAP, WRAP_D, BORE, SILVER, SILVER_D, GLASS, GLASS_D, EYE_W, IRIS, GLINT, RIDGE,
 BRASS) = range(16)


def write_palette():
    w = h = 32
    rows = []
    for y in range(h):
        row = bytearray([0])
        for x in range(w):
            i = (y // 8) * 4 + x // 8
            r, g, b = PALETTE[i] if i < len(PALETTE) else (1, 0, 1)
            row += bytes([int(r * 255), int(g * 255), int(b * 255), 255])
        rows.append(bytes(row))

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) \
        + chunk(b"IDAT", zlib.compress(b"".join(rows), 9)) + chunk(b"IEND", b"")
    with open(TEX_PATH, "wb") as f:
        f.write(png)


def uv_of(col):
    return ((col % 4) * 8 + 4) / 32.0, 1.0 - ((col // 4) * 8 + 4) / 32.0


bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
COLLS = {}


def coll(name):
    if name not in COLLS:
        c = bpy.data.collections.new(name)
        scene.collection.children.link(c)
        COLLS[name] = c
    return COLLS[name]


def finish(bm, name, col, smooth=False, m=None):
    if m is not None:
        bmesh.ops.transform(bm, matrix=m, verts=bm.verts)
    bm.normal_update()
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    for p in me.polygons:
        p.use_smooth = smooth
    o = bpy.data.objects.new(name, me)
    coll(name).objects.link(o)
    o["col"] = col
    o["smooth"] = smooth
    return o


def box(name, x0, x1, y0, y1, z0, z1, col, m=None, bevel=0.0):
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1.0)
    for v in bm.verts:
        v.co = Vector(((v.co.x + .5) * (x1 - x0) + x0, (v.co.y + .5) * (y1 - y0) + y0, (v.co.z + .5) * (z1 - z0) + z0))
    if bevel > 0:
        bmesh.ops.bevel(bm, geom=list(bm.edges), offset=bevel, segments=1, affect='EDGES', profile=0.5, clamp_overlap=True)
    return finish(bm, name, col, m=m)


def rod(name, a, b, r1, r2, col, segs=8, smooth=False, twist=0.0):
    """A tapered rod from point a (radius r1) to point b (radius r2)."""
    a, b = Vector(a), Vector(b)
    d = b - a
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=True, cap_tris=False, segments=segs, radius1=r1, radius2=r2, depth=d.length)
    rot = d.to_track_quat('Z', 'Y').to_matrix().to_4x4()
    return finish(bm, name, col, smooth, Matrix.Translation((a + b) / 2) @ rot @ Matrix.Rotation(twist, 4, 'Z'))


def sphere(name, r, at, col, scale=(1, 1, 1), sub=2, m=None):
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=sub, radius=r)
    mm = Matrix.Translation(at) @ Matrix.Diagonal((*scale, 1))
    return finish(bm, name, col, True, (m @ mm) if m is not None else mm)


def arc(name, R, r, a0, a1, col, m, seg=16, rseg=6, sx=1.0, sy=1.0):
    """Part of a torus in its XY plane (angles in degrees), placed by m; sx/sy stretch it into an ellipse."""
    bm = bmesh.new()
    rings = []
    full = abs(a1 - a0) >= 360
    n = seg if full else seg + 1
    for i in range(n):
        a = math.radians(a0 + (a1 - a0) * i / seg)
        c = Vector((R * math.cos(a) * sx, R * math.sin(a) * sy, 0))
        out = Vector((math.cos(a), math.sin(a), 0))
        ring = []
        for j in range(rseg):
            b = 2 * math.pi * j / rseg
            ring.append(bm.verts.new(c + out * (r * math.cos(b)) + Vector((0, 0, r * math.sin(b)))))
        rings.append(ring)
    for i in range(n if full else n - 1):
        k = (i + 1) % n
        for j in range(rseg):
            bm.faces.new((rings[i][j], rings[k][j], rings[k][(j + 1) % rseg], rings[i][(j + 1) % rseg]))
    if not full:
        bm.faces.new(list(reversed(rings[0])))
        bm.faces.new(rings[-1])
    return finish(bm, name, col, True, m)


def speck(name, at, size, col, facing=-1):
    """A four-pointed glint in the XZ plane, facing -Y (front) or +Y (back)."""
    bm = bmesh.new()
    p = Vector(at)
    vs = [bm.verts.new(p + Vector(o)) for o in ((0, 0, size), (size * .4, 0, 0), (0, 0, -size), (-size * .4, 0, 0))]
    bm.faces.new(vs if facing < 0 else list(reversed(vs)))
    vs = [bm.verts.new(p + Vector(o)) for o in ((size, 0, 0), (0, 0, -size * .4), (-size, 0, 0), (0, 0, size * .4))]
    bm.faces.new(vs if facing < 0 else list(reversed(vs)))
    return finish(bm, name, col)


def prism(name, pts, y0, y1, col):
    """Extrudes a polygon of (x, z) points between y0 and y1."""
    bm = bmesh.new()
    lo = [bm.verts.new((x, y0, z)) for x, z in pts]
    hi = [bm.verts.new((x, y1, z)) for x, z in pts]
    bm.faces.new(lo)
    bm.faces.new(list(reversed(hi)))
    n = len(pts)
    for i in range(n):
        k = (i + 1) % n
        bm.faces.new((lo[i], hi[i], hi[k], lo[k]))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    return finish(bm, name, col)


def frame_ring(name, outer, inner, y0, y1, col):
    """The band between two polygons with the same number of points, extruded between y0 and y1."""
    bm = bmesh.new()
    ol = [bm.verts.new((x, y0, z)) for x, z in outer]
    oh = [bm.verts.new((x, y1, z)) for x, z in outer]
    il = [bm.verts.new((x, y0, z)) for x, z in inner]
    ih = [bm.verts.new((x, y1, z)) for x, z in inner]
    n = len(outer)
    for i in range(n):
        k = (i + 1) % n
        bm.faces.new((ol[i], ol[k], il[k], il[i]))
        bm.faces.new((oh[i], ih[i], ih[k], oh[k]))
        bm.faces.new((ol[i], oh[i], oh[k], ol[k]))
        bm.faces.new((il[i], il[k], ih[k], ih[i]))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    return finish(bm, name, col)


T = Matrix.Translation


def Ry(deg):
    return Matrix.Rotation(math.radians(deg), 4, 'Y')


def Rx(deg):
    return Matrix.Rotation(math.radians(deg), 4, 'X')


# =================================================================================================================
# DEATH KNELL - the long iron black revolver
# =================================================================================================================
def death_knell():
    N = "death_knell"
    ax = 2.2                                                                      # barrel axis height
    rod(N, (-0.5, 0, ax), (8.0, 0, ax), 0.74, 0.7, IRON, 8, twist=math.radians(22.5))   # octagonal barrel
    rod(N, (8.0, 0, ax), (8.75, 0, ax), 0.72, 0.88, IRON_L, 8, twist=math.radians(22.5))  # flared crown
    rod(N, (8.7, 0, ax), (8.8, 0, ax), 0.36, 0.36, BORE, 10)                               # the bore
    box(N, -0.4, 8.2, -0.2, 0.2, ax + 0.55, ax + 0.82, IRON_D)                             # sighting rib
    box(N, 7.85, 8.35, -0.11, 0.11, ax + 0.75, ax + 1.2, IRON_L)                           # blade front sight
    for x in (0.5, 7.55):                                                                  # engraved barrel bands
        arc(N, 0.75, 0.07, 0, 360, ENGRAVE, T((x, 0, ax)) @ Ry(90), seg=12, rseg=4)
    for k in range(3):                                                                      # leaf engraving along the barrel
        x = 1.6 + k * 1.9
        for s in (-1, 1):
            arc(N, 0.42, 0.05, 200, 340, ENGRAVE, T((x, s * 0.7, ax + 0.05)) @ Rx(90), seg=6, rseg=4)
    rod(N, (-0.3, 0, 1.2), (4.7, 0, 1.2), 0.33, 0.3, IRON_D, 8)                             # ejector rod housing
    rod(N, (4.7, 0, 1.2), (5.05, 0, 1.2), 0.36, 0.36, IRON_L, 8)                            # ejector head

    # frame
    box(N, -4.4, -0.15, -0.62, 0.62, -0.15, 0.45, IRON)                                     # lower frame
    box(N, -3.95, -0.45, -0.52, 0.52, 2.62, 3.1, IRON)                                      # top strap
    box(N, -0.75, 0.25, -0.66, 0.66, 0.3, 3.08, IRON)                                       # barrel seat
    box(N, -4.65, -3.55, -0.68, 0.68, -0.15, 3.05, IRON)                                    # recoil shield
    for s in (-1, 1):                                                                       # engraved silver scrollwork
        y = s * 0.7
        for (x, z, k) in ((-4.1, 2.05, 1.0), (-4.1, 0.75, 0.8), (-2.9, 0.2, 0.7), (-1.5, 0.2, 0.7)):
            arc(N, 0.22 * k, 0.05, 90, 330, ENGRAVE, T((x, y, z + 0.2 * k)) @ Rx(90), seg=8, rseg=4)   # an S scroll
            arc(N, 0.22 * k, 0.05, -90, 150, ENGRAVE, T((x, y, z - 0.2 * k)) @ Rx(90), seg=8, rseg=4)
        speck(N, (-3.5, y * 1.01, 0.2), 0.2, ENGRAVE, facing=s)
        box(N, -0.7, 0.2, y * 0.98 - 0.02, y * 0.98 + 0.02, 2.75, 2.95, ENGRAVE)

    # cylinder: six chambers about z = 1.35
    cz = 1.35
    rod(N, (-3.5, 0, cz), (-0.8, 0, cz), 1.3, 1.3, IRON_L, 12, smooth=True)
    for k in range(6):                                                                      # flutes
        a = 30 + 60 * k
        m = T((-2.15, 0, cz)) @ Rx(a) @ T((0, 1.22, 0))
        box(N, -0.85, 0.85, -0.12, 0.12, -0.2, 0.2, IRON_D, m)
    for k in range(6):                                                                      # chamber mouths
        a = math.radians(60 * k)
        y, z = 0.86 * math.cos(a), cz + 0.86 * math.sin(a)
        rod(N, (-0.83, y, z), (-0.76, y, z), 0.26, 0.26, BORE, 8)
    rod(N, (-0.85, 0, cz), (-0.7, 0, cz), 0.3, 0.3, IRON_D, 8)                              # cylinder pin

    # hammer: a body leaning back and a spur curling up behind it
    box(N, -0.28, 0.28, -0.24, 0.24, 0, 1.45, IRON_L, T((-4.45, 0, 2.55)) @ Ry(-18))
    box(N, -0.95, 0.1, -0.27, 0.27, -0.17, 0.17, IRON_L, T((-4.88, 0, 3.82)) @ Ry(16))
    arc(N, 0.24, 0.13, 100, 250, IRON_L, T((-5.72, 0, 4.25)) @ Rx(90), seg=6, rseg=5)
    for i in range(3):                                                                      # chequering on the spur
        box(N, -0.05, 0.05, -0.29, 0.29, -0.19, 0.19, IRON_D, T((-5.0 - i * 0.25, 0, 3.98 + i * 0.07)) @ Ry(16))

    # trigger guard and trigger
    arc(N, 1.05, 0.16, 180, 360, IRON, T((-2.35, 0, -0.15)) @ Rx(90), seg=12, rseg=6, sx=1.0, sy=0.9)
    arc(N, 0.75, 0.12, 200, 290, IRON_L, T((-1.85, 0, 0.35)) @ Rx(90), seg=6, rseg=5)

    # grip: three segments curving back, iron under cloth bands, butt cap
    g = T((-3.55, 0, -0.05))
    band = 0
    for (ang, length) in ((16, 1.9), (26, 1.8), (37, 1.7)):
        g = g @ Ry(ang - (0 if band == 0 else prev))
        prev = ang
        box(N, -0.88, 0.84, -0.55, 0.55, -length - 0.08, 0.08, IRON, g)
        for c in (-0.45, -1.3) if length > 1.75 else (-0.45, -1.25):
            tilt = 9 if band % 2 == 0 else -9
            box(N, -0.93, 0.89, -0.61, 0.61, c - 0.3, c + 0.3, WRAP if band % 2 == 0 else WRAP_D,
                g @ T((0, 0, c)) @ Rx(tilt) @ T((0, 0, -c)))
            band += 1
        g = g @ T((0, 0, -length))
    box(N, -0.98, 0.92, -0.6, 0.6, -0.45, 0.05, IRON_L, g)                                  # butt cap
    rod(N, (g @ Vector((0, 0, -0.45))), (g @ Vector((0, 0, -0.7))), 0.3, 0.22, IRON_D, 8)   # lanyard stud
    box(N, -0.14, 0.14, -0.2, 0.2, -0.9, 0, WRAP, g @ T((-0.86, 0, 1.6)) @ Ry(-28))         # a loose cloth tail


# =================================================================================================================
# "MAGIC MIRROR" ARRODES - the silver mirror
# =================================================================================================================
def outline(k=1.0, side=1.0):
    half = [(0, 6.3), (0.55, 5.85), (1.4, 5.55), (2.7, 5.6), (3.5, 5.0), (3.75, 4.0), (3.55, 3.2),
            (4.05 * side, 2.55), (4.6 * side, 1.15), (4.75 * side, 0), (4.6 * side, -1.15), (4.05 * side, -2.55),
            (3.55, -3.2), (3.75, -4.0), (3.5, -5.0), (2.7, -5.6), (1.4, -5.55), (0.55, -5.85), (0, -6.3)]
    right = [(x * k, z * k) for x, z in half]
    left = [(-x, z) for x, z in reversed(right[1:-1])]
    return right + left


def arrodes():
    N = "arrodes"
    outer = outline(1.0)
    rim_in = outline(0.86)
    glass = outline(0.80, side=0.86)
    prism(N, outer, -0.32, 0.42, SILVER_D)                                                  # body
    frame_ring(N, outer, rim_in, -0.55, -0.3, SILVER)                                       # front rim
    frame_ring(N, outer, rim_in, 0.38, 0.6, SILVER)                                         # back rim
    prism(N, glass, -0.46, -0.3, GLASS)                                                     # the mirror
    for (x, z, l, a) in ((-1.4, 2.6, 1.6, 35), (1.2, -1.6, 1.2, -50), (-0.8, -3.3, 0.9, 20), (1.8, 3.2, 0.8, -30),
                         (-2.0, -0.6, 0.7, 60)):                                            # faint scratches
        box(N, -l / 2, l / 2, -0.475, -0.46, -0.03, 0.03, GLASS_D, T((x, 0, z)) @ Ry(a))
    for x, z in ((0, 6.25), (0, -6.25)):                                                    # top and bottom points
        s = 1 if z > 0 else -1
        rod(N, (x, 0, z - s * 0.2), (x, 0, z + s * 1.25), 0.42, 0.02, SILVER, 6)
        sphere(N, 0.3, (x, 0, z + s * 0.25), SILVER)
    for sx in (-1, 1):                                                                      # side points
        rod(N, (sx * 4.6, 0, 0), (sx * 5.75, 0, 0), 0.34, 0.02, SILVER, 6)
        for z in (2.7, -2.7):                                                               # corner fleurons
            rod(N, (sx * 3.75, 0, z * 1.55), (sx * 4.5, 0, z * 1.72), 0.25, 0.02, SILVER, 6)
        # an eye on each side of the front
        ex = sx * 4.05
        arc(N, 0.62, 0.09, 0, 360, SILVER, T((ex, -0.62, 0)) @ Rx(90), seg=16, rseg=4, sx=1.0, sy=0.55)
        sphere(N, 0.6, (ex, -0.52, 0), EYE_W, scale=(1.0, 0.25, 0.5))
        sphere(N, 0.24, (ex, -0.68, 0), IRIS, scale=(1, 0.4, 1))
        speck(N, (ex + 0.07, -0.79, 0.08), 0.13, GLINT)
        arc(N, 0.95, 0.06, 20, 160, SILVER, T((ex, -0.6, -0.05)) @ Rx(90), seg=8, rseg=4, sx=1.0, sy=0.7)
        arc(N, 0.95, 0.06, 200, 340, SILVER, T((ex, -0.6, 0.05)) @ Rx(90), seg=8, rseg=4, sx=1.0, sy=0.7)
    for (x, z) in ((-2.75, 4.5), (2.75, 4.5), (-2.75, -4.5), (2.75, -4.5)):                 # diamond studs on the rim
        arc(N, 0.32, 0.07, 0, 360, SILVER, T((x, -0.62, z)) @ Rx(90), seg=4, rseg=4)

    # the back: a rosette of radiating ridges, rings, a cross and an eye
    rod(N, (0, 0.55, 0), (0, 0.68, 0), 3.15, 3.15, SILVER_D, 32)
    for k in range(28):
        a = 360 * k / 28
        box(N, -0.07, 0.07, 0.66, 0.8, 1.35, 2.95, RIDGE, Matrix.Rotation(math.radians(a), 4, 'Y'))
    for R in (3.2, 1.3):
        arc(N, R, 0.12, 0, 360, SILVER, T((0, 0.75, 0)) @ Rx(90), seg=32, rseg=5)
    arc(N, 2.25, 0.07, 0, 360, SILVER, T((0, 0.78, 0)) @ Rx(90), seg=28, rseg=4)
    for k in range(12):                                                                     # diamond lattice ring
        a = math.radians(360 * k / 12 + 15)
        arc(N, 0.42, 0.07, 0, 360, SILVER, T((3.75 * math.cos(a), 0.62, 3.75 * math.sin(a) * 1.15)) @ Rx(90), seg=4, rseg=4)
    box(N, -0.42, 0.42, 0.7, 0.92, -2.9, 2.9, SILVER)                                       # the cross
    box(N, -1.9, 1.9, 0.7, 0.92, -0.38, 0.38, SILVER)
    sphere(N, 0.95, (0, 0.95, 0), EYE_W, scale=(1.0, 0.28, 0.55))                           # the eye
    sphere(N, 0.36, (0, 1.12, 0), IRIS, scale=(1, 0.4, 1))
    speck(N, (0.12, 1.27, 0.12), 0.18, GLINT, facing=1)
    arc(N, 1.0, 0.09, 0, 360, SILVER, T((0, 1.0, 0)) @ Rx(90), seg=20, rseg=4, sx=1.0, sy=0.58)


# ---- export ----------------------------------------------------------------------------------------------------
def export(name, anchor, display):
    """Writes <name>.obj (+ .mtl) into models/artifact and the item model models/item/<name>.json."""
    verts, uvs, norms, faces = [], [], [], []
    vi, ti, ni = {}, {}, {}

    def idx(table, lst, key):
        if key not in table:
            table[key] = len(lst) + 1
            lst.append(key)
        return table[key]
    ax, ay, az = anchor
    for o in coll(name).objects:
        bm = bmesh.new()
        bm.from_mesh(o.data)
        bmesh.ops.triangulate(bm, faces=[f for f in bm.faces if len(f.verts) > 4])
        bm.normal_update()
        u, v = uv_of(o["col"])
        t = idx(ti, uvs, (round(u, 5), round(v, 5)))
        for f in bm.faces:
            corner = []
            for vert in f.verts:
                x, y, z = vert.co
                p = (round(x / 16 + ax, 5), round(z / 16 + ay, 5), round(-y / 16 + az, 5))
                n = vert.normal if o["smooth"] else f.normal
                corner.append((idx(vi, verts, p), t, idx(ni, norms, (round(n.x, 4), round(n.z, 4), round(-n.y, 4)))))
            faces.append(corner)
        bm.free()
    with open(os.path.join(MODEL_DIR, name + ".obj"), "w") as fh:
        fh.write("# tensuralotm Sealed Artifact model, generated by blender/artifact_items.py\n")
        fh.write("mtllib %s.mtl\nusemtl palette\n" % name)
        for p in verts:
            fh.write("v %.5f %.5f %.5f\n" % p)
        for t in uvs:
            fh.write("vt %.5f %.5f\n" % t)
        for n in norms:
            fh.write("vn %.4f %.4f %.4f\n" % n)
        for f in faces:
            fh.write("f " + " ".join("%d/%d/%d" % c for c in f) + "\n")
    with open(os.path.join(MODEL_DIR, name + ".mtl"), "w") as fh:
        fh.write("newmtl palette\nmap_Kd tensuralotm:item/artifact_palette\n")
    with open(os.path.join(ITEM_DIR, name + ".json"), "w") as fh:
        json.dump({"loader": "neoforge:obj", "model": "tensuralotm:models/artifact/%s.obj" % name, "flip_v": True,
                   "automatic_culling": False, "shade_quads": True, "gui_light": "front",
                   "textures": {"particle": "tensuralotm:item/artifact_palette"}, "display": display}, fh, indent=2)
    return len(faces)


death_knell()
arrodes()
write_palette()

# Display transforms. The gun is anchored at its trigger (the hand), the mirror at its centre.
GUN_DISPLAY = {
    "gui": {"rotation": [0, 0, -18], "translation": [-1.6, -0.2, 0], "scale": [0.92, 0.92, 0.92]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.55, 0.55, 0.55]},
    "fixed": {"rotation": [0, 180, 0], "translation": [-1.4, 0, 0], "scale": [1, 1, 1]},
    # The game negates y/z rotation for the left hand, so these negate it back: the barrel points forward in both.
    "thirdperson_righthand": {"rotation": [75, 90, 0], "translation": [0, 1.0, 3.2], "scale": [0.85, 0.85, 0.85]},
    "thirdperson_lefthand": {"rotation": [75, -90, 0], "translation": [0, 1.0, 3.2], "scale": [0.85, 0.85, 0.85]},
    "firstperson_righthand": {"rotation": [0, 90, 4], "translation": [1.0, 4.2, 0.0], "scale": [0.7, 0.7, 0.7]},
    "firstperson_lefthand": {"rotation": [0, -90, -4], "translation": [1.0, 4.2, 0.0], "scale": [0.7, 0.7, 0.7]},
    "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0, 0, 0]},
}
MIRROR_DISPLAY = {
    "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1.12, 1.12, 1.12]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [1.2, 1.2, 1.2]},
    # Upright in the fist, her face turned to the one who asks and her patterned back to the witnesses.
    "thirdperson_righthand": {"rotation": [55, 0, 0], "translation": [0, 0.5, 4.9], "scale": [0.6, 0.6, 0.6]},
    "thirdperson_lefthand": {"rotation": [55, 0, 0], "translation": [0, 0.5, 4.9], "scale": [0.6, 0.6, 0.6]},
    "firstperson_righthand": {"rotation": [0, -20, 0], "translation": [0, 4.4, -1.0], "scale": [0.56, 0.56, 0.56]},
    "firstperson_lefthand": {"rotation": [0, -20, 0], "translation": [0, 4.4, -1.0], "scale": [0.56, 0.56, 0.56]},
    "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0, 0, 0]},
}
GUN_ANCHOR = (0.5 + 2.4 / 16, 0.5 + 0.3 / 16, 0.5)        # the trigger sits at the block centre
stats = {"death_knell": export("death_knell", GUN_ANCHOR, GUN_DISPLAY),
         "arrodes": export("arrodes", (0.5, 0.5, 0.5), MIRROR_DISPLAY)}
print("EXPORTED", json.dumps(stats))

# ---- previews --------------------------------------------------------------------------------------------------
mats = []
for i, (r, g, b) in enumerate(PALETTE):
    m = bpy.data.materials.new("pal%d" % i)
    m.use_nodes = True
    bsdf = m.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = (r, g, b, 1)
    metal = i in (IRON, IRON_D, IRON_L, ENGRAVE, SILVER, SILVER_D, GLASS, GLASS_D, RIDGE, BRASS)
    bsdf.inputs["Metallic"].default_value = 0.85 if metal else 0.0
    bsdf.inputs["Roughness"].default_value = 0.18 if i in (GLASS, GLASS_D) else (0.38 if metal else 0.75)
    if i == GLINT:
        bsdf.inputs["Emission Color"].default_value = (1, 1, 1, 1)
        bsdf.inputs["Emission Strength"].default_value = 4.0
    mats.append(m)
for c in COLLS.values():
    for o in c.objects:
        o.data.materials.append(mats[o["col"]])
for o in coll("arrodes").objects:
    o.matrix_world = Matrix.Translation((30, 0, 0)) @ o.matrix_world
world = bpy.data.worlds.new("w")
world.use_nodes = True
world.node_tree.nodes["Background"].inputs[0].default_value = (0.035, 0.05, 0.09, 1)
world.node_tree.nodes["Background"].inputs[1].default_value = 1.0
scene.world = world
for nm, energy, rot in (("key", 4.0, (50, 10, -35)), ("fill", 1.5, (60, 0, 150)), ("rim", 2.5, (-40, 0, 10))):
    l = bpy.data.objects.new(nm, bpy.data.lights.new(nm, 'SUN'))
    l.data.energy = energy
    l.rotation_euler = tuple(math.radians(a) for a in rot)
    scene.collection.objects.link(l)
engines = [e.identifier for e in bpy.types.RenderSettings.bl_rna.properties['engine'].enum_items]
scene.render.engine = 'BLENDER_EEVEE_NEXT' if 'BLENDER_EEVEE_NEXT' in engines else 'BLENDER_EEVEE'
scene.render.resolution_x, scene.render.resolution_y = 1000, 700
cam = bpy.data.objects.new("cam", bpy.data.cameras.new("cam"))
scene.collection.objects.link(cam)
scene.camera = cam


def shot(path, loc, target, lens=50):
    cam.location = Vector(loc)
    cam.rotation_euler = (Vector(target) - cam.location).to_track_quat('-Z', 'Y').to_euler()
    cam.data.lens = lens
    scene.render.filepath = os.path.join(PREVIEW_DIR, path)
    bpy.ops.render.render(write_still=True)


def only(name):
    for n, c in COLLS.items():
        c.hide_render = n != name


only("death_knell")
shot("death_knell_side.png", (1.2, -30, 0), (1.2, 0, -0.5))
shot("death_knell_three_quarter.png", (-12, -20, 8), (1.5, 0, 0))
only("arrodes")
shot("arrodes_front.png", (30, -30, 0), (30, 0, 0))
shot("arrodes_back.png", (30, 30, 0), (30, 0, 0))
shot("arrodes_three_quarter.png", (44, -22, 8), (30, 0, 0))
print("DONE")
