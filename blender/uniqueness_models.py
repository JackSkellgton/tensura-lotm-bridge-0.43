"""
Builds the 3D models of the 13 pathway Uniquenesses (their physical forms as the LOTM wiki lists them), exports them as
OBJ models for NeoForge's OBJ loader, writes the shared palette texture, and renders preview images.

Run headless from the tensura-lotm-bridge folder:
    "D:/Program Files/Blender/blender.exe" -b --factory-startup --python blender/uniqueness_models.py
It also saves blender/uniquenesses.blend for hand tweaking.

Modelling units are Minecraft pixels (1/16 block), Blender Z up, the front of the player is -Y.
Worn pieces are modelled relative to the player model part they follow (body, arms, legs: same pivots as vanilla),
everything else around its own origin. On export a point (x, y, z) becomes model space (x, -z, y) / 16
(Minecraft entity models are Y-down).

Forms (LOTM wiki, Uniquenesses):
  Fool             black trench coat                       worn: body, sleeves, coat tails on the legs, a long cloak
                                                           and a yellow-lined hood edged in gold (after the user's
                                                           reference art of the Fool)
  Error            a pair of black gloves                  worn: hands
  Door             a cane inlaid with star speckles        held in the right hand, or at the hip
  Darkness         a black, night-like scythe              on the back
  Red Priest       charred, bloodstained banner, iron pole on the back (above the head)
  Sun              a radiant miniature golden sun          floating
  Wheel of Fortune a white six-sided die with red pips     floating
  Tyrant           a raging storm wreathed in lightning    floating
  Visionary        a grey-white fusion of brain and mind   floating
  Abyss            a dense black abyss of endless layers   floating
  Mother           brown soil sprouting grass, trees, mushrooms and grain   floating
  Demoness         a female statue of white bones          floating
  Justiciar        a book bound by thin brass sheets       floating

Lord of Mysteries (not a Uniqueness): the bluish-black Door of Light that shows deep within the shadows of the Fool's
coat when the Lord uses their full power (wiki: Lord of Mysteries, Embodiment of Sefirah Castle). Drawn inside
LOTMCraft's own Fool mythical-creature form, at its chest, with the star cane held by a tentacle.
"""
import bpy, bmesh, math, os, random, struct, zlib, json
from mathutils import Vector, Matrix

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "tensuralotm")
MODEL_DIR = os.path.join(ASSETS, "models", "uniqueness")
TEX_PATH = os.path.join(ASSETS, "textures", "item", "uniqueness_palette.png")
PREVIEW_DIR = os.path.join(ROOT, "blender", "previews")
for d in (MODEL_DIR, os.path.dirname(TEX_PATH), PREVIEW_DIR):
    os.makedirs(d, exist_ok=True)

random.seed(1387)
RIG_PATH = os.path.join(ASSETS, "rigs", "uniqueness_rigs.json")
RIGS = {"tentacles": []}          # animated in game (client/UniquenessRigs): tentacle paths and the Fool's cloak grid


def mc(p):
    """Blender pixels -> Minecraft model space (blocks, Y down), as on export."""
    return [round(p[0] / 16, 5), round(-p[2] / 16, 5), round(p[1] / 16, 5)]

# ---- palette: 8x8 swatches of 8px in a 64x64 texture ------------------------------------------------------------
PALETTE = [
    (0.055, 0.055, 0.065), (0.10, 0.095, 0.115), (0.28, 0.13, 0.40), (0.80, 0.62, 0.28),   # 0 coat 1 coat2 2 lining 3 brass
    (0.80, 0.82, 0.86), (0.035, 0.035, 0.05), (0.08, 0.16, 0.62), (0.85, 0.97, 1.00),      # 4 silver 5 leather 6 stitch 7 star*
    (1.00, 0.72, 0.15), (1.00, 0.96, 0.75), (0.90, 0.87, 0.80), (0.78, 0.06, 0.07),        # 8 gold* 9 core* 10 bone 11 red
    (0.32, 0.34, 0.40), (0.17, 0.18, 0.23), (0.72, 0.88, 1.00), (0.08, 0.05, 0.04),        # 12 storm 13 storm2 14 lightning* 15 char
    (0.52, 0.05, 0.04), (0.36, 0.23, 0.12), (0.32, 0.62, 0.20), (0.18, 0.45, 0.15),        # 16 blood 17 soil 18 grass 19 leaf
    (0.30, 0.20, 0.12), (0.88, 0.84, 0.72), (0.74, 0.16, 0.10), (0.90, 0.75, 0.30),        # 20 bark 21 stem 22 cap 23 grain
    (0.03, 0.01, 0.05), (0.16, 0.04, 0.22), (0.70, 0.08, 0.14), (0.84, 0.81, 0.85),        # 24 void 25 abyss 26 rim* 27 brain
    (0.64, 0.60, 0.69), (0.75, 0.65, 1.00), (0.13, 0.13, 0.15), (0.92, 0.88, 0.76),        # 28 brain2 29 mind* 30 iron 31 page
    (0.06, 0.05, 0.10), (0.55, 0.58, 0.75), (0.75, 0.80, 1.00), (0.04, 0.05, 0.11),        # 32 scythe 33 edge 34 nightstar* 35 cane
    (0.50, 0.36, 0.15), (0.12, 0.10, 0.09), (0.96, 0.95, 0.91), (0.95, 0.35, 0.65),        # 36 brass2 37 button 38 die 39 eye*
    (0.85, 0.65, 0.50), (0.70, 0.70, 0.74), (0.22, 0.22, 0.26), (0.20, 0.13, 0.08),        # 40-43 preview only: skin shirt trousers hair
    (0.36, 0.36, 0.40), (0.06, 0.06, 0.075),                                               # 44 fog 45 fog shadow
    (0.30, 0.42, 0.95), (0.012, 0.016, 0.045), (0.14, 0.20, 0.55),                         # 46 door light* 47 door void* 48 door glow*
    (0.86, 0.64, 0.20), (0.96, 0.78, 0.16), (0.23, 0.25, 0.32), (0.58, 0.60, 0.70),        # 49 gilt 50 hood yellow 51 tentacle 52 sucker
    (0.95, 0.95, 0.97), (0.30, 0.50, 0.82), (0.93, 0.93, 0.95),                            # 53 eye white 54 iris 55 shirt
]
(COAT, COAT2, LINING, BRASS, SILVER, LEATHER, STITCH, STAR, GOLD, CORE, BONE, RED, STORM, STORM2, LIGHTNING, CHAR,
 BLOOD, SOIL, GRASS, LEAF, BARK, STEM, CAP, GRAIN, VOID, ABYSS, RIM, BRAIN, BRAIN2, MIND, IRON, PAGE, SCYTHE, EDGE,
 NIGHTSTAR, CANE, BRASS2, BUTTON, DIE, EYE, SKIN, SHIRT, TROUSERS, HAIR, FOG, FOG_SHADOW, DOOR_LIGHT, DOOR_VOID,
 DOOR_GLOW, GILT, HOOD_YELLOW, TENTACLE, SUCKER, EYE_WHITE, IRIS, SHIRT_W) = range(56)
GLOW = {STAR, GOLD, CORE, LIGHTNING, RIM, MIND, NIGHTSTAR, EYE, DOOR_LIGHT, DOOR_VOID, DOOR_GLOW}


def write_palette():
    w = h = 64
    rows = []
    for y in range(h):
        row = bytearray([0])
        for x in range(w):
            i = (y // 8) * 8 + x // 8
            r, g, b = PALETTE[i] if i < len(PALETTE) else (1, 0, 1)
            row += bytes([int(r * 255), int(g * 255), int(b * 255), 255])
        rows.append(bytes(row))
    raw = b"".join(rows)

    def chunk(t, d):
        c = struct.pack(">I", len(d)) + t + d
        return c + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0)) \
        + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b"")
    with open(TEX_PATH, "wb") as f:
        f.write(png)


def uv_of(col):
    px = (col % 8) * 8 + 4
    py = (col // 8) * 8 + 4
    return px / 64.0, 1.0 - py / 64.0  # Blender-style V (bottom-up); the model json sets flip_v


# ---- scene -----------------------------------------------------------------------------------------------------
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
COLLS = {}


def coll(name):
    if name not in COLLS:
        c = bpy.data.collections.new(name)
        scene.collection.children.link(c)
        COLLS[name] = c
    return COLLS[name]


def finish(bm, name, col, smooth=False):
    """bmesh -> object in collection `name`; `col` is the palette index (None when a face layer 'col' is set)."""
    bm.normal_update()
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    if smooth:
        for p in me.polygons:
            p.use_smooth = True
    o = bpy.data.objects.new(name, me)
    coll(name).objects.link(o)
    o["col"] = -1 if col is None else col
    o["smooth"] = smooth
    return o


def xf(bm, m):
    bmesh.ops.transform(bm, matrix=m, verts=bm.verts)


def box(name, x0, x1, y0, y1, z0, z1, col, bevel=0.0, drop=None):
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1.0)
    for v in bm.verts:
        v.co = Vector(((v.co.x + .5) * (x1 - x0) + x0, (v.co.y + .5) * (y1 - y0) + y0, (v.co.z + .5) * (z1 - z0) + z0))
    if drop:  # remove faces facing a direction: open panels
        bm.normal_update()
        bmesh.ops.delete(bm, geom=[f for f in bm.faces if f.normal.dot(Vector(drop)) > 0.9], context='FACES_ONLY')
    if bevel > 0:
        bmesh.ops.bevel(bm, geom=list(bm.edges), offset=bevel, segments=2, affect='EDGES', profile=0.5, clamp_overlap=True)
    return finish(bm, name, col)


def cyl(name, r1, r2, depth, col, m=Matrix(), segs=12, smooth=True):
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=True, cap_tris=False, segments=segs, radius1=r1, radius2=r2, depth=depth)
    xf(bm, m)
    return finish(bm, name, col, smooth)


def between(name, a, b, r, col, segs=8):
    """A rod from point a to point b."""
    a, b = Vector(a), Vector(b)
    d = b - a
    rot = d.to_track_quat('Z', 'Y').to_matrix().to_4x4()
    return cyl(name, r, r, d.length, col, Matrix.Translation((a + b) / 2) @ rot, segs)


def sphere(name, r, at, col, sub=2, scale=(1, 1, 1), smooth=True):
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=sub, radius=r)
    xf(bm, Matrix.Translation(at) @ Matrix.Diagonal((*scale, 1)))
    return finish(bm, name, col, smooth)


def torus(name, R, r, col, m=Matrix(), seg=24, rseg=8, smooth=True):
    bm = bmesh.new()
    rings = []
    for i in range(seg):
        a = 2 * math.pi * i / seg
        ring = []
        for j in range(rseg):
            b = 2 * math.pi * j / rseg
            ring.append(bm.verts.new(((R + r * math.cos(b)) * math.cos(a), (R + r * math.cos(b)) * math.sin(a), r * math.sin(b))))
        rings.append(ring)
    for i in range(seg):
        for j in range(rseg):
            bm.faces.new((rings[i][j], rings[(i + 1) % seg][j], rings[(i + 1) % seg][(j + 1) % rseg], rings[i][(j + 1) % rseg]))
    xf(bm, m)
    return finish(bm, name, col, smooth)


def speck(name, at, size, col):
    """A tiny four-pointed glint (two crossed flat diamonds)."""
    bm = bmesh.new()
    s = size
    for axis in ((1, 0, 0), (0, 1, 0)):
        ax = Vector(axis)
        up = Vector((0, 0, 1))
        vs = [bm.verts.new(Vector(at) + up * s), bm.verts.new(Vector(at) + ax * s * .45),
              bm.verts.new(Vector(at) - up * s), bm.verts.new(Vector(at) - ax * s * .45)]
        bm.faces.new(vs)
    return finish(bm, name, col)


def flare(o, z_top, z_bot, s_bot, cx=0.0, cy=0.0):
    for v in o.data.vertices:
        t = min(1, max(0, (z_top - v.co.z) / (z_top - z_bot)))
        k = 1 + (s_bot - 1) * t
        v.co.x = cx + (v.co.x - cx) * k
        v.co.y = cy + (v.co.y - cy) * k


# =================================================================================================================
# FOOL - black trench coat
# =================================================================================================================
def fool():
    """After the user's reference art: a long black hooded cloak over a black coat, the hood lined in yellow and edged
    in gold embroidery (the King of Yellow and Black), gold coin buttons, a white shirt and black tie at the collar,
    and a ragged hem."""
    B = "fool_body"
    box(B, -4.9, 4.9, -2.9, 2.9, -12.3, 0.5, COAT, bevel=.35)
    # white shirt and black tie in the V of the coat
    bm = bmesh.new()
    vs = [bm.verts.new(p) for p in ((-2.2, -2.97, 0.4), (2.2, -2.97, 0.4), (0, -2.97, -5.6))]
    bm.faces.new(vs)
    finish(bm, B, SHIRT_W)
    box(B, -0.35, 0.35, -3.05, -2.98, -1.3, 0.2, COAT2)                         # knot
    bm = bmesh.new()
    vs = [bm.verts.new(p) for p in ((-0.3, -3.03, -1.3), (0.3, -3.03, -1.3), (0.55, -3.03, -4.6), (0, -3.03, -5.3), (-0.55, -3.03, -4.6))]
    bm.faces.new(vs)
    finish(bm, B, COAT2)
    # lapels (notched), raised on the chest, piped in gold
    for sx in (-1, 1):
        pts = [(-2.2, .4), (-3.9, .25), (-4.3, -1.7), (-3.2, -2.3), (-0.2, -5.8)]
        bm = bmesh.new()
        front = [bm.verts.new((sx * x, -3.22, z)) for x, z in pts]
        back = [bm.verts.new((sx * x, -2.9, z)) for x, z in pts]
        bm.faces.new(front if sx > 0 else front[::-1])
        bm.faces.new(back[::-1] if sx > 0 else back)
        n = len(pts)
        for i in range(n):
            j = (i + 1) % n
            q = (front[i], back[i], back[j], front[j])
            bm.faces.new(q if sx < 0 else q[::-1])
        bmesh.ops.triangulate(bm, faces=[f for f in bm.faces if len(f.verts) > 4])
        finish(bm, B, COAT2)
        between(B, (sx * 2.2, -3.27, .4), (sx * 0.2, -3.27, -5.8), .09, GILT, 6)     # gold piping on the lapel edge
        between(B, (sx * 0.2, -3.0, -5.8), (sx * 0.2, -3.0, -12.3), .09, GILT, 6)   # and down the front opening
    # gold coin buttons
    for sx in (-1.6, 1.6):
        for z in (-6.6, -8.6, -10.6):
            cyl(B, .62, .62, .22, GILT, Matrix.Translation((sx, -3.0, z)) @ Matrix.Rotation(math.radians(90), 4, 'X'), 14)
    box(B, -5.0, 5.0, -3.0, 3.0, -12.3, -11.9, GILT)                            # gold hem piping
    # high collar
    bm = bmesh.new()
    lo, hi = [], []
    steps = 22
    for i in range(steps + 1):
        a = math.radians(-58 + i * (296 / steps))
        c, sn = math.cos(a), math.sin(a)
        k = 1 / max(abs(c), abs(sn)) ** 0.35
        lo.append(bm.verts.new((4.55 * c * k, 4.4 * sn * k, 0.2)))
        hi.append(bm.verts.new((5.15 * c * k, 5.0 * sn * k, 1.6)))
    for i in range(steps):
        bm.faces.new((lo[i], lo[i + 1], hi[i + 1], hi[i]))
    bmesh.ops.solidify(bm, geom=list(bm.faces), thickness=0.45)
    finish(bm, B, COAT2)

    # the long cloak, from the shoulders to the ankles, its hem torn into ragged tatters
    rng = random.Random(1408)
    cols, rows = 16, 18
    C = "fool_cloak"                     # static fallback; in game the cloak is rebuilt each frame from RIGS["cloak"]
    bm = bmesh.new()
    lay = bm.faces.layers.int.new("col")
    grid = []
    for r in range(rows + 1):
        t = r / rows
        row = []
        for c in range(cols + 1):
            u = c / cols * 2 - 1
            w = 5.6 + 2.6 * t ** 1.2
            x = u * w
            y = 3.15 + 2.4 * t ** 1.4 + 0.5 * (1 - u * u) * t + 0.25 * math.sin(c * 1.7 + t * 4) * t   # folds
            z = 0.7 - 23.0 * t
            if r == rows:                                              # tatters
                z -= rng.uniform(0, 1.6) if c % 2 else rng.uniform(-0.6, 0.2)
            row.append(bm.verts.new((x, y, z)))
        grid.append(row)
    for r in range(rows):
        for c in range(cols):
            f = bm.faces.new((grid[r][c], grid[r][c + 1], grid[r + 1][c + 1], grid[r + 1][c]))
            f[lay] = COAT
    edges = {sx: [grid[r][0 if sx < 0 else cols].co.copy() for r in range(rows + 1)] for sx in (-1, 1)}
    RIGS["cloak"] = {"rows": rows + 1, "cols": cols + 1, "thickness": 0.35 / 16,
                     "points": [mc(v.co) for row in grid for v in row]}
    bmesh.ops.solidify(bm, geom=list(bm.faces), thickness=0.35)
    finish(bm, C, None)
    # gold piping down the cloak's edges and a gilt clasp on each shoulder
    for sx in (-1, 1):
        prev = None
        for r in range(0, rows):
            v = edges[sx][r]
            p = (v.x + sx * 0.05, v.y + 0.17, v.z)
            if prev is not None:
                between(C, prev, p, .1, GILT, 6)
            prev = p
        cyl(B, .7, .7, .25, GILT, Matrix.Translation((sx * 4.4, 2.2, 0.2)) @ Matrix.Rotation(math.radians(90), 4, 'Y'), 14)
    between(B, (-4.4, 2.0, 0.3), (4.4, 2.0, 0.3), .08, GILT, 6)                  # the chain between the clasps (at the back)

    # the hood: lined in yellow, its opening edged in a broad band of gold embroidery; the face stays visible
    H = "fool_head"
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1.0)
    for v in bm.verts:
        x, y, z = v.co.x + .5, v.co.y + .5, v.co.z + .5
        X = -5.05 + 10.1 * x
        Y = -4.9 + 10.2 * y
        Z = -0.6 + 10.0 * z
        if z > .5:
            X *= 0.9
        if z > .5 and y > .5:
            Y += 1.6; Z += 1.0                                    # the crown sweeps back into a soft peak
        if z > .5 and y < .5:
            Y -= 1.2; Z -= 0.2                                    # the brim comes forward over the brow
        v.co = Vector((X, Y, Z))
    bm.normal_update()
    bmesh.ops.delete(bm, geom=[f for f in bm.faces if f.normal.y < -0.9 or f.normal.z < -0.9], context='FACES_ONLY')
    bmesh.ops.subdivide_edges(bm, edges=list(bm.edges), cuts=4, use_grid_fill=True)
    c = Vector((0, 0.4, 3.9))
    half = Vector((5.2, 5.6, 5.9))
    for v in bm.verts:                                 # round the box into soft cloth (a superellipsoid)
        d = v.co - c
        q = Vector((d.x / half.x, d.y / half.y, max(0.0, d.z) / half.z))
        n = 2.4
        norm = (abs(q.x) ** n + abs(q.y) ** n + abs(q.z) ** n) ** (1 / n)
        if norm > 1e-4:
            k = 0.55 + 0.45 / norm
            v.co = c + Vector((d.x * k, d.y * k, d.z * k if d.z > 0 else d.z))
    bm.normal_update()
    # rings from the face opening: 0 = the rim, 1 = next row... (the neck edge stays plain black)
    level = {v: (0 if v.is_boundary and v.co.y < -3.4 else 99) for v in bm.verts}
    for lv in range(1, 4):
        for v in bm.verts:
            if level[v] == 99 and any(level[e.other_vert(v)] == lv - 1 for e in v.link_edges):
                level[v] = lv
    out = bmesh.new()
    lay = out.faces.layers.int.new("col")
    ov = {v: out.verts.new(v.co + v.normal * 0.15) for v in bm.verts}
    iv = {v: out.verts.new(v.co - v.normal * 0.3) for v in bm.verts}
    for f in bm.faces:
        lv = min(level[v] for v in f.verts)
        o = out.faces.new([ov[v] for v in f.verts])
        m = f.calc_center_median()
        if lv == 0:
            o[lay] = GILT                                                 # the broad gold band
        else:
            o[lay] = COAT
        i = out.faces.new([iv[v] for v in reversed(f.verts)])
        i[lay] = HOOD_YELLOW
    for e in bm.edges:
        if e.is_boundary:
            a, b = e.verts
            r = out.faces.new((ov[a], ov[b], iv[b], iv[a]))
            r[lay] = GILT if level[a] == 0 and level[b] == 0 else COAT
    bm.free()
    finish(out, H, None, smooth=True)

    for side, sx in (("right", -1), ("left", 1)):
        A = "fool_%s_arm" % side
        x0, x1 = (-3.7, 1.7) if sx < 0 else (-1.7, 3.7)
        box(A, x0, x1, -2.7, 2.7, -8.6, 2.75, COAT, bevel=.3)
        c0, c1 = (-3.95, 1.95) if sx < 0 else (-1.95, 3.95)
        box(A, c0, c1, -2.95, 2.95, -8.75, -7.25, COAT2, bevel=.2)
        box(A, c0 - .02, c1 + .02, -2.97, 2.97, -7.45, -7.2, GILT)                # gold piping on the cuff
        ox = c0 - 0.05 if sx < 0 else c1 + 0.05
        cyl(A, .45, .45, .2, GILT, Matrix.Translation((ox, 0, -8.0)) @ Matrix.Rotation(math.radians(90), 4, 'Y'), 12)

        L = "fool_%s_leg" % side
        inner = (1, 0, 0) if sx < 0 else (-1, 0, 0)
        o = box(L, -2.85, 2.85, -2.85, 2.85, -10.6, 0.3, COAT, drop=inner)
        flare(o, 0.3, -10.6, 1.18)
        o = box(L, -2.95, 2.95, -2.95, 2.95, -10.8, -10.1, HOOD_YELLOW, drop=inner)   # hem, the yellow lining showing
        flare(o, 0.3, -10.6, 1.18)
        o = box(L, -2.97, 2.97, -2.97, 2.97, -10.1, -9.85, GILT, drop=inner)
        flare(o, 0.3, -10.6, 1.18)


def tube(name, pts, r0, r1, col, sucker=None, per=5, segs=7, rig=None):
    """A tapering tentacle through `pts` (Catmull-Rom); `sucker` adds pale rings along its underside."""
    P = [Vector(p) for p in pts]
    P = [P[0] * 2 - P[1]] + P + [P[-1] * 2 - P[-2]]
    path = []
    for i in range(1, len(P) - 2):
        p0, p1, p2, p3 = P[i - 1], P[i], P[i + 1], P[i + 2]
        for k in range(per):
            t = k / per
            path.append(0.5 * ((2 * p1) + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * t ** 3))
    path.append(P[-2])
    n = len(path)
    if rig is not None:
        rig["points"] = [mc(p) for p in path]
        rig["radii"] = [round((r0 + (r1 - r0) * (i / (n - 1)) ** 0.8) / 16, 5) for i in range(n)]
        RIGS["tentacles"].append(rig)
    bm = bmesh.new()
    rings = []
    normal = None
    for i, p in enumerate(path):
        tan = (path[min(i + 1, n - 1)] - path[max(i - 1, 0)]).normalized()
        if normal is None:
            normal = tan.orthogonal().normalized()
        normal = (normal - tan * normal.dot(tan)).normalized()
        bi = tan.cross(normal)
        r = r0 + (r1 - r0) * (i / (n - 1)) ** 0.8
        ring = [bm.verts.new(p + (normal * math.cos(a) + bi * math.sin(a)) * r) for a in (2 * math.pi * j / segs for j in range(segs))]
        rings.append((ring, p, tan, r))
    for i in range(n - 1):
        a, b = rings[i][0], rings[i + 1][0]
        for j in range(segs):
            bm.faces.new((a[j], a[(j + 1) % segs], b[(j + 1) % segs], b[j]))
    bm.faces.new(rings[0][0][::-1])
    finish(bm, name, col, smooth=True)
    if sucker is not None:
        for i in range(2, n - 3, 3):
            ring, p, tan, r = rings[i]
            down = Vector((0, 0, -1))
            under = (down - tan * down.dot(tan))
            if under.length < 1e-3:
                under = Vector((0, 1, 0)) - tan * tan.y
            under.normalize()
            side = tan.cross(under)
            for s in (-0.45, 0.45):
                at = p + under * r * 0.88 + side * r * s
                m = Matrix.Translation(at) @ under.to_track_quat('Z', 'Y').to_matrix().to_4x4()
                torus(name, r * 0.32, r * 0.1, sucker, m, 7, 3, smooth=False)


# =================================================================================================================
# LORD OF MYSTERIES (worn) - dark, glassy tentacles pouring out from under the cloak (after the official Fool art)
# =================================================================================================================
def lom_worn():
    T = "lom_tentacles"
    rng = random.Random(2077)
    # cascading: out from under the cloak at the hips, down its sides, pooling and curling on the ground
    for k, d in enumerate((-2.6, -2.0, -1.4, -0.8, -0.25, 0.25, 0.8, 1.4, 2.0, 2.6)):
        a = math.pi / 2 + d + rng.uniform(-.1, .1)              # all around, the back (+Y) the thickest
        ca, sa = math.cos(a), math.sin(a)
        reach = rng.uniform(9.5, 13)
        curl = 1 if k % 2 else -1
        side = Vector((-sa, ca, 0)) * curl
        drop = rng.uniform(0, 2)
        pts = []
        for r, z, sw in ((3.0, -9.5 - drop, 0), (5.0, -13 - drop, 0.4), (6.4, -18.5, 0.9), (7.4, -22.6, 1.3),
                         (reach * .8, -23.5, 1.8), (reach, -22.6, 1.6), (reach + .9, -20.6, 0.4), (reach + .2, -19.2, -0.9),
                         (reach - .9, -19.8, -1.4)):
            pts.append(Vector((ca * r, 3.4 + sa * r * 0.9, z)) + side * sw)
        tube(T, pts, rng.uniform(1.35, 1.7), .14, TENTACLE, SUCKER, rig={"phase": round(k * 2.39, 3), "rising": False})
    # and two rising, as if reaching out from the Lord's sides
    for sx in (-1, 1):
        pts = [(sx * 4.2, 2.4, -9.5), (sx * 7.2, 1.0, -8.0), (sx * 9.6, -0.6, -4.6), (sx * 10.6, -1.2, -1.0), (sx * 9.4, -1.0, 1.2), (sx * 8.4, -0.6, 0.0)]
        tube(T, pts, 1.15, .12, TENTACLE, SUCKER, rig={"phase": round(1.1 + sx * 0.8, 3), "rising": True})


# =================================================================================================================
# ERROR - black gloves
# =================================================================================================================
def error():
    for side, sx in (("right", -1), ("left", 1)):
        A = "error_%s_arm" % side
        x0, x1 = (-3.45, 1.45) if sx < 0 else (-1.45, 3.45)
        box(A, x0, x1, -2.45, 2.45, -10.45, -6.6, LEATHER, bevel=.3)
        c0, c1 = (-3.75, 1.75) if sx < 0 else (-1.75, 3.75)
        o = box(A, c0, c1, -2.75, 2.75, -6.95, -5.5, LEATHER, bevel=.25)
        flare(o, -6.95, -5.5, 1.08, cx=(c0 + c1) / 2)
        box(A, c0 - .03, c1 + .03, -2.78, 2.78, -6.85, -6.6, STITCH)            # Error-blue stitched seam
        back = x0 - 0.03 if sx < 0 else x1 + 0.03                                # back of the hand faces outwards
        for y in (-1.25, 0, 1.25):                                               # three-point stitching
            box(A, *sorted((back, back - sx * 0.09)), y - .08, y + .08, -8.4, -6.95, STITCH)
        for y in (-1.8, -0.6, 0.6, 1.8):                                         # knuckles
            box(A, *sorted((back, back + sx * 0.3)), y - .42, y + .42, -9.7, -8.8, LEATHER, bevel=.1)


# =================================================================================================================
# DOOR - a cane inlaid with star speckles (origin = grip, shaft down -Z)
# =================================================================================================================
def door():
    C = "door_cane"
    cyl(C, .40, .34, 12.6, CANE, Matrix.Translation((0, 0, -5.8)), 12)
    cyl(C, .36, .26, 1.3, SILVER, Matrix.Translation((0, 0, -12.75)), 12)
    cyl(C, .55, .55, .5, SILVER, Matrix.Translation((0, 0, 0.75)), 12)
    cyl(C, .35, .55, .6, SILVER, Matrix.Translation((0, 0, 1.25)), 12)
    torus(C, 1.05, .16, SILVER, Matrix.Translation((0, 0, 2.55)) @ Matrix.Rotation(math.radians(90), 4, 'X'), 20, 6)
    S = "door_cane_star"                                           # the crest turns on its own in game (UniquenessLayer)
    for k in range(4):                                             # four-pointed star crest through the ring
        ang = k * math.pi / 2
        tip = Vector((math.sin(ang) * 2.0, 0, 2.55 + math.cos(ang) * 2.0))
        base = Vector((0, 0, 2.55))
        bm = bmesh.new()
        perp = Vector((math.cos(ang), 0, -math.sin(ang))) * .35
        vs = [bm.verts.new(base + perp), bm.verts.new(base + Vector((0, -.22, 0))), bm.verts.new(base - perp),
              bm.verts.new(base + Vector((0, .22, 0))), bm.verts.new(tip)]
        for i in range(4):
            bm.faces.new((vs[i], vs[(i + 1) % 4], vs[4]))
        finish(bm, S, SILVER)
        speck(S, tip * 0.82 + base * 0.18 + Vector((0, -.25, 0)), .16, STAR)   # light along each point
    sphere(S, .42, (0, 0, 2.55), SILVER, sub=2)
    speck(S, (0, -.45, 2.55), .5, STAR)
    cyl(C, .5, .5, .18, SILVER, Matrix.Translation((0, 0, -3.0)), 12)          # silver bands down the shaft
    cyl(C, .47, .47, .18, SILVER, Matrix.Translation((0, 0, -8.0)), 12)
    G = "door_cane_glow"
    for i in range(34):
        z = -11.8 + i * 0.36 + random.uniform(-.15, .15)
        a = i * 2.39996 + random.uniform(-.3, .3)                     # golden-angle spiral
        r = 0.41 if z > -6 else 0.38
        speck(G, (r * math.cos(a), r * math.sin(a), z), random.choice((.12, .14, .2)), STAR)


# =================================================================================================================
# DARKNESS - black night scythe (origin = shaft centre)
# =================================================================================================================
def blade_spine(t):
    return -0.4 - 15.5 * t, 15.6 + 2.2 * math.sin(math.pi * t * .9) - 6.5 * t * t


def darkness():
    S = "darkness_scythe"
    cyl(S, .45, .42, 30, SCYTHE, Matrix(), 10)
    for z in (-6, 4.5):
        cyl(S, .56, .56, 1.0, EDGE, Matrix.Translation((0, 0, z)), 10)
    cyl(S, .5, .3, 1.2, EDGE, Matrix.Translation((0, 0, -15.6)), 10)
    box(S, -0.75, 0.75, -0.65, 0.65, 13.4, 15.9, EDGE, bevel=.15)
    bm = bmesh.new()
    lay = bm.faces.layers.int.new("col")
    n = 20
    sf, sb, ed, e2 = [], [], [], []
    for i in range(n + 1):
        t = i / n
        x, zs = blade_spine(t)
        w = 3.4 * (1 - t) ** 0.75 + 0.05
        th = 0.38 * (1 - t) + 0.04
        sf.append(bm.verts.new((x, -th, zs)))
        sb.append(bm.verts.new((x, th, zs)))
        e2.append(bm.verts.new((x, 0, zs - w * 0.82)))
        ed.append(bm.verts.new((x, 0, zs - w)))

    def face(vs, c):
        f = bm.faces.new(vs)
        f[lay] = c
    for i in range(n):
        face((sf[i], e2[i], e2[i + 1], sf[i + 1]), SCYTHE)
        face((sb[i + 1], e2[i + 1], e2[i], sb[i]), SCYTHE)
        face((e2[i], ed[i], ed[i + 1], e2[i + 1]), EDGE)
        face((sf[i], sf[i + 1], sb[i + 1], sb[i]), SCYTHE)
    face((sf[0], sb[0], e2[0]), SCYTHE)
    face((e2[0], ed[0], sf[0]), EDGE)
    finish(bm, S, None)
    G = "darkness_scythe_glow"
    for i in range(12):
        t = random.uniform(.05, .8)
        x, zs = blade_spine(t)
        w = 3.4 * (1 - t) ** 0.75
        z = zs - random.uniform(.15, .7) * w
        th = 0.38 * (1 - t) * (1 - (zs - z) / w) + 0.06
        speck(G, (x, random.choice((-th, th)), z), random.choice((.14, .2, .28)), NIGHTSTAR)
    # a thin crescent moon on the collar
    torus(G, .9, .08, NIGHTSTAR, Matrix.Translation((0, -0.7, 14.7)) @ Matrix.Rotation(math.radians(90), 4, 'X'), 16, 4)


# =================================================================================================================
# RED PRIEST - a charred, bloodstained banner on an iron-black pole (origin = pole centre)
# =================================================================================================================
def red_priest():
    R = "red_priest_banner"
    cyl(R, .45, .42, 32, IRON, Matrix(), 10)
    cyl(R, .7, 0.0, 3.2, IRON, Matrix.Translation((0, 0, 17.6)), 8)       # spear finial
    cyl(R, .65, .65, .5, BRASS2, Matrix.Translation((0, 0, 16.1)), 10)
    cyl(R, .3, .3, 11.6, IRON, Matrix.Translation((0, -0.2, 14.6)) @ Matrix.Rotation(math.radians(90), 4, 'Y'), 8)
    for sx in (-1, 1):
        sphere(R, .42, (sx * 5.95, -0.2, 14.6), IRON, sub=1)
    cyl(R, .55, .4, .8, IRON, Matrix.Translation((0, 0, -16.2)), 10)
    bm = bmesh.new()
    lay = bm.faces.layers.int.new("col")
    nx, nz = 12, 16
    grid = {}
    for i in range(nx + 1):
        for j in range(nz + 1):
            x = -5.3 + 10.6 * i / nx
            z = 14.3 - 14.5 * j / nz
            if j == nz:
                z += random.uniform(-1.6, 1.4)                                # ragged, burnt bottom
            y = -0.75 + 0.45 * math.sin(x * 0.7 + z * 0.35) * (j / nz)
            grid[i, j] = bm.verts.new((x, y, z))
    for i in range(nx):
        for j in range(nz):
            edge = min(i, nx - 1 - i, nz - 1 - j)
            hole = j > 3 and edge >= 1 and random.random() < 0.035
            if hole or (j == nz - 1 and random.random() < 0.3):
                continue
            f = bm.faces.new((grid[i, j], grid[i, j + 1], grid[i + 1, j + 1], grid[i + 1, j]))
            charred = (edge == 0 and random.random() < 0.75) or j >= nz - 2 or random.random() < 0.12
            f[lay] = CHAR if charred else BLOOD
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if not v.link_faces], context='VERTS')
    bmesh.ops.solidify(bm, geom=list(bm.faces), thickness=0.12)
    finish(bm, R, None)


# =================================================================================================================
# FLOATING RELICS (origin = centre)
# =================================================================================================================
def sun():
    S = "sun"
    sphere(S, 2.0, (0, 0, 0), CORE, sub=3)
    torus(S, 2.75, .16, GOLD, Matrix.Rotation(math.radians(90), 4, 'X'), 32, 6)
    torus(S, 2.95, .1, GOLD, Matrix.Rotation(math.radians(30), 4, 'Y') @ Matrix.Rotation(math.radians(90), 4, 'X'), 32, 4)
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=1, radius=1)
    dirs = [v.co.copy().normalized() for v in bm.verts]
    bm.free()
    for k, d in enumerate(dirs):
        long = 2.2 if k % 2 == 0 else 1.4
        rot = d.to_track_quat('Z', 'Y').to_matrix().to_4x4()
        cyl(S, .42, 0.0, long, GOLD, Matrix.Translation(d * (1.9 + long / 2)) @ rot, 6, smooth=False)


def wheel():
    D = "wheel_of_fortune_die"
    s = 2.6
    o = box(D, -s, s, -s, s, -s, s, DIE, bevel=.75)
    o["smooth"] = True
    for p in o.data.polygons:
        p.use_smooth = True
    layouts = {1: [(0, 0)], 2: [(-1, -1), (1, 1)], 3: [(-1, -1), (0, 0), (1, 1)], 4: [(-1, -1), (1, -1), (-1, 1), (1, 1)],
               5: [(-1, -1), (1, -1), (0, 0), (-1, 1), (1, 1)], 6: [(-1, -1), (-1, 0), (-1, 1), (1, -1), (1, 0), (1, 1)]}
    faces = {1: (0, 0, 1), 6: (0, 0, -1), 2: (0, -1, 0), 5: (0, 1, 0), 3: (1, 0, 0), 4: (-1, 0, 0)}
    for n, normal in faces.items():
        nv = Vector(normal)
        rot = nv.to_track_quat('Z', 'Y').to_matrix().to_4x4()
        for u, v in layouts[n]:
            pos = rot @ Vector((u * 1.25, v * 1.25, 0)) + nv * (s + 0.02)
            r = .62 if n == 1 else .48
            cyl(D, r, r, .16, RED, Matrix.Translation(pos) @ rot, 12)


def tyrant():
    T = "tyrant_storm"
    for (x, y, z, r) in ((0, 0, .5, 2.3), (1.9, .3, 0, 1.8), (-2.0, -.2, .1, 1.9), (.6, 1.4, .9, 1.6), (-.7, -1.3, .8, 1.5),
                         (.2, 0, 1.9, 1.4), (1.2, -1.1, -.4, 1.3), (-1.3, 1.2, -.3, 1.3)):
        sphere(T, r, (x, y, z), STORM if z > 0.2 else STORM2, sub=2, scale=(1, 1, .8))
    for k, (x0, y0) in enumerate(((-1.2, -.3), (.9, .4), (.1, -.9))):
        pts = [Vector((x0, y0, -.6))]
        for i in range(5):
            pts.append(pts[-1] + Vector((random.uniform(-.9, .9), random.uniform(-.5, .5), -random.uniform(.9, 1.4))))
        for a, b in zip(pts, pts[1:]):
            between(T, a, b, .16 if k == 0 else .11, LIGHTNING, 4)
    for i in range(5):
        speck(T, (random.uniform(-2.5, 2.5), random.uniform(-2, 2), random.uniform(-1, 2.5)), .3, LIGHTNING)


def visionary():
    V = "visionary_mind"
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=40, v_segments=24, radius=2.4)
    lay = bm.faces.layers.int.new("col")
    disp = {}
    for v in bm.verts:
        x, y, z = v.co
        d = 0.24 * math.sin(3.3 * x + 1.7 * z) * math.sin(2.9 * y + 0.9 * x) + 0.12 * math.sin(6.5 * y + 2 * z)
        if abs(x) < 0.45 and z > -0.8:
            d -= 0.45                                                         # longitudinal fissure
        disp[v] = d
        v.co = v.co * (1 + d / 2.4)
        v.co.y *= 1.25
        v.co.z *= 0.85
    for f in bm.faces:
        avg = sum(disp[v] for v in f.verts) / len(f.verts)
        f[lay] = BRAIN2 if avg < -0.08 else BRAIN
    finish(bm, V, None, smooth=True)
    torus(V, 3.5, .07, MIND, Matrix.Rotation(math.radians(70), 4, 'X'), 40, 4)
    torus(V, 3.9, .06, MIND, Matrix.Rotation(math.radians(-55), 4, 'Y') @ Matrix.Rotation(math.radians(80), 4, 'X'), 40, 4)
    for i in range(6):
        a = i * 1.05
        speck(V, (3.5 * math.cos(a), 3.5 * math.sin(a) * .34, 3.5 * math.sin(a) * .94), .3, MIND)


def abyss():
    A = "abyss_void"
    for i in range(6):
        R = 3.2 - 0.46 * i
        m = Matrix.Translation((0, 0, 1.0 - 0.75 * i)) @ Matrix.Rotation(math.radians(6 * i), 4, 'X') @ Matrix.Rotation(math.radians(9 * i), 4, 'Z')
        torus(A, R, .36 - .03 * i, VOID if i % 2 == 0 else ABYSS, m, 28, 8)
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=False, cap_tris=False, segments=24, radius1=0.25, radius2=3.0, depth=4.8)
    xf(bm, Matrix.Translation((0, 0, -1.4)))
    bmesh.ops.reverse_faces(bm, faces=list(bm.faces))
    finish(bm, A, VOID, smooth=True)
    sphere(A, .55, (0, 0, -3.9), VOID, sub=2)
    torus(A, 3.2, .07, RIM, Matrix.Translation((0, 0, 1.38)), 40, 4)
    for i in range(7):
        a = i * 0.9
        speck(A, (2.2 * math.cos(a), 2.2 * math.sin(a), random.uniform(-2.2, 0.2)), .18, RIM)


def mother():
    M = "mother_soil"
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=3, radius=2.7)
    lay = bm.faces.layers.int.new("col")
    for v in bm.verts:
        x, y, z = v.co
        v.co *= 1 + 0.12 * math.sin(2.7 * x + 1.3 * y) * math.cos(2.1 * z + 0.7 * x)
        v.co.z *= 0.62
    bm.normal_update()
    for f in bm.faces:
        f[lay] = GRASS if f.normal.z > 0.62 else SOIL
    finish(bm, M, None, smooth=True)
    top = 1.62
    for i in range(30):                                                    # grass blades
        a, r = random.uniform(0, 6.28), random.uniform(0, 2.1)
        x, y = r * math.cos(a), r * math.sin(a)
        h = random.uniform(.6, 1.3)
        bm = bmesh.new()
        lean = Vector((random.uniform(-.3, .3), random.uniform(-.3, .3), 0))
        base = Vector((x, y, top - r * r * 0.12))
        vs = [bm.verts.new(base + Vector((-.12, 0, 0))), bm.verts.new(base + Vector((.12, 0, 0))), bm.verts.new(base + Vector((0, 0, h)) + lean)]
        bm.faces.new(vs)
        xf(bm, Matrix.Translation(base) @ Matrix.Rotation(random.uniform(0, 3.14), 4, 'Z') @ Matrix.Translation(-base))
        finish(bm, M, random.choice((GRASS, LEAF)))
    cyl(M, .26, .2, 2.0, BARK, Matrix.Translation((.6, .3, top + .9)), 8)                      # small tree
    sphere(M, 1.05, (.6, .3, top + 2.3), LEAF, sub=2)
    sphere(M, .75, (1.25, .1, top + 1.85), LEAF, sub=1)
    sphere(M, .7, (.05, .55, top + 1.95), LEAF, sub=1)
    for (x, y) in ((-1.2, .7), (-.6, -1.2)):                                                    # mushrooms
        cyl(M, .14, .12, .8, STEM, Matrix.Translation((x, y, top + .25)), 8)
        bm = bmesh.new()
        bmesh.ops.create_uvsphere(bm, u_segments=12, v_segments=6, radius=.5)
        bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.z < -0.01], context='VERTS')
        xf(bm, Matrix.Translation((x, y, top + .6)) @ Matrix.Diagonal((1, 1, .7, 1)))
        finish(bm, M, CAP, smooth=True)
    for (x, y) in ((1.4, -.9), (1.7, -.4), (1.1, -1.3), (-1.7, -.3)):                           # grain
        cyl(M, .05, .05, 1.4, GRAIN, Matrix.Translation((x, y, top + .45)), 4)
        sphere(M, .17, (x, y, top + 1.25), GRAIN, sub=1, scale=(1, 1, 2.2))
    for i in range(5):                                                                          # dangling roots
        a = i * 1.25
        p0 = Vector((1.3 * math.cos(a), 1.3 * math.sin(a), -1.2))
        p1 = p0 + Vector((random.uniform(-.4, .4), random.uniform(-.4, .4), -1.2))
        p2 = p1 + Vector((random.uniform(-.3, .3), random.uniform(-.3, .3), -.8))
        between(M, p0, p1, .1, BARK, 5)
        between(M, p1, p2, .07, BARK, 5)


def demoness():
    D = "demoness_statue"
    cyl(D, 1.7, 1.8, .5, BONE, Matrix.Translation((0, 0, -4.6)), 16)
    cyl(D, 1.45, 1.5, .25, BONE, Matrix.Translation((0, 0, -4.25)), 16)
    sphere(D, .72, (0, 0, 3.7), BONE, sub=2, scale=(.9, 1, 1.1))                       # skull
    for i in range(7):                                                                 # hair of bone strands
        a = math.radians(110 + i * 20)
        p0 = Vector((.62 * math.cos(a), .62 * math.sin(a) + .05, 3.9))
        between(D, p0, p0 + Vector((.35 * math.cos(a), .45 * math.sin(a) + .5, -2.1)), .1, BONE, 5)
    for i in range(9):                                                                 # spine
        cyl(D, .17, .17, .24, BONE, Matrix.Translation((0, .25, 2.95 - i * .38)), 6)
    for k, z in enumerate((2.45, 2.05, 1.65, 1.3)):                                    # ribs
        torus(D, .82 - .07 * k, .07, BONE, Matrix.Translation((0, 0, z)) @ Matrix.Diagonal((1, .75, 1, 1)), 18, 4)
    torus(D, .62, .17, BONE, Matrix.Translation((0, .05, -.25)) @ Matrix.Diagonal((1, .7, .55, 1)), 16, 6)  # pelvis
    for sx in (-1, 1):                                                                 # arms crossed over the chest
        sh = Vector((sx * .95, .1, 2.75))
        el = Vector((sx * 1.25, -.2, 1.45))
        ha = Vector((-sx * .35, -.75, 2.15))
        between(D, sh, el, .11, BONE, 6)
        between(D, el, ha, .1, BONE, 6)
        for p in (sh, el, ha):
            sphere(D, .17, p, BONE, sub=1)
    for i in range(12):                                                                # a gown of long bones
        a = 2 * math.pi * i / 12
        between(D, (.55 * math.cos(a), .45 * math.sin(a), -.35), (1.35 * math.cos(a), 1.2 * math.sin(a), -4.1), .1, BONE, 5)
    torus(D, 1.32, .1, BONE, Matrix.Translation((0, 0, -4.05)) @ Matrix.Diagonal((1, .9, 1, 1)), 24, 4)
    torus(D, .95, .08, BONE, Matrix.Translation((0, 0, -2.2)) @ Matrix.Diagonal((1, .9, 1, 1)), 20, 4)
    for sx in (-1, 1):
        sphere(D, .14, (sx * .27, -.6, 3.72), EYE, sub=1)


def justiciar():
    J = "justiciar_book"
    box(J, -3.0, 3.1, -1.58, -1.2, -4.1, 4.1, BRASS, bevel=.12)                         # brass covers
    box(J, -3.0, 3.1, 1.2, 1.58, -4.1, 4.1, BRASS, bevel=.12)
    box(J, -2.8, 2.95, -1.02, 1.02, -3.85, 3.85, PAGE)
    cyl(J, 1.35, 1.35, 8.2, BRASS2, Matrix.Translation((-3.0, 0, 0)), 14)               # rounded spine
    for z in (-2.6, 0, 2.6):                                                            # brass sheet bands
        box(J, -3.25, 3.2, -1.66, 1.66, z - .3, z + .3, BRASS2, bevel=.05)
    for z0, z1 in ((3.5, 4.15), (-4.15, -3.5)):                                         # corner protectors
        box(J, 2.55, 3.2, -1.68, -1.52, z0, z1, BRASS2)
        box(J, 2.55, 3.2, 1.52, 1.68, z0, z1, BRASS2)
    box(J, 3.05, 3.55, -1.7, 1.7, -.55, .55, BRASS2, bevel=.06)                         # clasp
    y = -1.66                                                                           # the scales of law, glowing gold
    box(J, -.08, .08, y - .1, y, -1.6, 1.4, GOLD)
    box(J, -1.6, 1.6, y - .1, y, 1.3, 1.45, GOLD)
    for sx in (-1, 1):
        box(J, sx * 1.5 - .05, sx * 1.5 + .05, y - .1, y, .2, 1.3, GOLD)
        box(J, sx * 1.5 - .6, sx * 1.5 + .6, y - .1, y, .1, .25, GOLD)
    box(J, -.7, .7, y - .1, y, -1.75, -1.55, GOLD)


# =================================================================================================================
# LORD OF MYSTERIES - the bluish-black Door of Light within the coat (origin = centre of the door, faces -Y)
# =================================================================================================================
def lom_door():
    D = "lom_door"
    w, h, r = 3.4, 5.8, 1.7                          # width, height, arch radius (pixels of LOTM's form model)
    rng = random.Random(4242)                        # own seed: the other relics stay as they were

    def outline(scale, z_off=0.0, segs=14):
        pts = [(-w / 2 * scale, -h / 2 * scale), (w / 2 * scale, -h / 2 * scale)]
        top = h / 2 * scale - r * scale
        for i in range(segs + 1):                    # round arch over the top
            a = math.pi * i / segs
            pts.append((r * scale * math.cos(a), top + r * scale * math.sin(a)))
        return pts

    # the abyss behind the door: a universe inside the coat
    bm = bmesh.new()
    vs = [bm.verts.new((x, 0.25, z)) for x, z in outline(0.97)]
    bm.faces.new(vs[::-1])
    finish(bm, D, DOOR_VOID)
    # a faint blue haze rising from the threshold into the dark
    bm = bmesh.new()
    vs = [bm.verts.new((x, 0.15, z)) for x, z in ((-w / 2 * .82, -h / 2 * .95), (w / 2 * .82, -h / 2 * .95), (w / 2 * .6, -h / 2 * .35), (-w / 2 * .6, -h / 2 * .35))]
    bm.faces.new(vs[::-1])
    finish(bm, D, DOOR_GLOW)
    # the frame of light: a band around the arch
    outer, inner = outline(1.0), outline(0.86)
    bm = bmesh.new()
    vo = [bm.verts.new((x, 0.0, z)) for x, z in outer]
    vi = [bm.verts.new((x, 0.0, z * 0.98)) for x, z in inner]
    n = len(outer)
    order = [0] + list(range(2, n)) + [1]             # walk the outline: bottom-left, arch, bottom-right
    for i in range(len(order) - 1):
        a, b = order[i], order[i + 1]
        bm.faces.new((vo[a], vo[b], vi[b], vi[a]))
    bmesh.ops.solidify(bm, geom=list(bm.faces), thickness=0.22)
    finish(bm, D, DOOR_LIGHT)
    # the two leaves, standing open: thin glowing outlines swung inwards
    for sx in (-1, 1):
        x0 = sx * w / 2 * 0.86
        box(D, *sorted((x0, x0 - sx * 0.14)), 0.05, 0.9, -h / 2 * 0.86, h / 2 * 0.86 - r * 0.6, DOOR_LIGHT)
    # threshold of light and the stars of the abyss
    box(D, -w / 2, w / 2, -0.25, 0.3, -h / 2 - 0.18, -h / 2, DOOR_LIGHT)
    for i in range(26):
        x = rng.uniform(-w / 2 * 0.75, w / 2 * 0.75)
        z = rng.uniform(-h / 2 * 0.8, h / 2 * 0.8 - (r * 0.4 if abs(x) > w * 0.3 else 0))
        speck(D, (x, 0.18, z), rng.choice((.07, .09, .12)), STAR)


# ---- build everything ------------------------------------------------------------------------------------------
for f in (fool, error, door, darkness, red_priest, sun, wheel, tyrant, visionary, abyss, mother, demoness, justiciar, lom_door, lom_worn):
    f()

# merge the "_glow" collections (door, darkness) into their models: glow is split by colour on export instead
for name in [n for n in COLLS if n.endswith("_glow")]:
    for o in list(COLLS[name].objects):
        COLLS[name].objects.unlink(o)
        coll(name[:-5]).objects.link(o)
    bpy.data.collections.remove(COLLS.pop(name))


# ---- export: <name>.obj (lit normally) and <name>_glow.obj (glowing palette colours, drawn full-bright) ----------
def export(name, objs, glow):
    verts, uvs, norms, faces = [], [], [], []
    vi, ti, ni = {}, {}, {}

    def idx(table, lst, key):
        if key not in table:
            table[key] = len(lst) + 1
            lst.append(key)
        return table[key]
    for o in objs:
        bm = bmesh.new()
        bm.from_mesh(o.data)
        bmesh.ops.triangulate(bm, faces=[f for f in bm.faces if len(f.verts) > 4])
        bm.transform(o.matrix_world)
        bm.normal_update()
        lay = bm.faces.layers.int.get("col")
        smooth = bool(o["smooth"])
        for f in bm.faces:
            col = f[lay] if lay is not None else o["col"]
            if (col in GLOW) != glow:
                continue
            u, v = uv_of(col)
            t = idx(ti, uvs, (round(u, 5), round(v, 5)))
            corner = []
            for vert in f.verts:
                x, y, z = vert.co
                p = (round(x / 16, 5), round(-z / 16, 5), round(y / 16, 5))
                n = vert.normal if smooth else f.normal
                nn = (round(n.x, 4), round(-n.z, 4), round(n.y, 4))
                corner.append((idx(vi, verts, p), t, idx(ni, norms, nn)))
            faces.append(corner)
        bm.free()
    if not faces:
        return 0
    out = name + ("_glow" if glow else "")
    with open(os.path.join(MODEL_DIR, out + ".obj"), "w") as fh:
        fh.write("# tensuralotm Uniqueness model, generated by blender/uniqueness_models.py\n")
        fh.write("mtllib %s.mtl\nusemtl palette\n" % out)
        for p in verts:
            fh.write("v %.5f %.5f %.5f\n" % p)
        for t in uvs:
            fh.write("vt %.5f %.5f\n" % t)
        for n in norms:
            fh.write("vn %.4f %.4f %.4f\n" % n)
        for f in faces:
            fh.write("f " + " ".join("%d/%d/%d" % c for c in f) + "\n")
    with open(os.path.join(MODEL_DIR, out + ".mtl"), "w") as fh:
        fh.write("newmtl palette\nmap_Kd tensuralotm:item/uniqueness_palette\n")
    with open(os.path.join(MODEL_DIR, out + ".json"), "w") as fh:
        json.dump({"loader": "neoforge:obj", "model": "tensuralotm:models/uniqueness/%s.obj" % out, "flip_v": True,
                   "automatic_culling": False, "shade_quads": True,
                   "textures": {"particle": "tensuralotm:item/uniqueness_palette"}}, fh, indent=2)
    return len(faces)


write_palette()
for fn in os.listdir(MODEL_DIR):
    os.remove(os.path.join(MODEL_DIR, fn))
stats = {}
for name, c in sorted(COLLS.items()):
    for glow in (False, True):
        n = export(name, list(c.objects), glow)
        if n:
            stats[name + ("_glow" if glow else "")] = n
print("EXPORTED", json.dumps(stats))
os.makedirs(os.path.dirname(RIG_PATH), exist_ok=True)
RIGS["palette"] = {n: [round((c % 8) * 8 / 64 + 4 / 64, 5), round((c // 8) * 8 / 64 + 4 / 64, 5)]
                   for n, c in (("coat", COAT), ("gilt", GILT), ("tentacle", TENTACLE), ("sucker", SUCKER))}
with open(RIG_PATH, "w") as fh:
    json.dump(RIGS, fh, separators=(",", ":"))
print("RIGS", len(RIGS["tentacles"]), "tentacles,", RIGS["cloak"]["rows"], "x", RIGS["cloak"]["cols"], "cloak")

# ---- preview renders -------------------------------------------------------------------------------------------
mats = []
for i, (r, g, b) in enumerate(PALETTE):
    m = bpy.data.materials.new("pal%d" % i)
    m.use_nodes = True
    bsdf = m.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = (r, g, b, 1)
    bsdf.inputs["Roughness"].default_value = 0.35 if i in (BRASS, BRASS2, SILVER, GOLD, EDGE) else 0.7
    bsdf.inputs["Metallic"].default_value = 0.8 if i in (BRASS, BRASS2, SILVER, IRON) else 0.0
    if i in GLOW:
        bsdf.inputs["Emission Color"].default_value = (r, g, b, 1)
        bsdf.inputs["Emission Strength"].default_value = 3.0
    mats.append(m)


def paint(o):
    me = o.data
    me.materials.clear()
    for m in mats:
        me.materials.append(m)
    attr = me.attributes.get("col")
    for i, p in enumerate(me.polygons):
        p.material_index = attr.data[i].value if attr is not None else o["col"]


for c in COLLS.values():
    for o in c.objects:
        paint(o)


def place(name, loc, rot=None):
    for o in coll(name).objects:
        m = Matrix.Translation(loc)
        if rot is not None:
            m = m @ rot
        o.matrix_world = m @ o.matrix_world


def mannequin(offset, name):
    ox = Vector(offset)
    parts = [(-4, 4, -4, 4, 24, 32, SKIN), (-4.2, 4.2, -4.2, 4.2, 30.5, 32.3, HAIR), (-4, 4, -2, 2, 12, 24, SHIRT),
             (-8, -4, -2, 2, 12, 24, SKIN), (4, 8, -2, 2, 12, 24, SKIN), (-4, 0, -2, 2, 0, 12, TROUSERS), (0, 4, -2, 2, 0, 12, TROUSERS)]
    for (x0, x1, y0, y1, z0, z1, col) in parts:
        paint(box(name, x0 + ox.x, x1 + ox.x, y0 + ox.y, y1 + ox.y, z0 + ox.z, z1 + ox.z, col))
    for sx in (-1.6, 1.6):
        paint(box(name, sx - .6 + ox.x, sx + .6 + ox.x, -4.05 + ox.y, -4.0 + ox.y, 27.5 + ox.z, 28.5 + ox.z, HAIR))


P = Vector((0, 0, 0))                 # worn set: Fool coat + Error gloves + Door cane in hand
mannequin(P, "preview_mannequin_a")
place("fool_body", P + Vector((0, 0, 24)))
place("fool_head", P + Vector((0, 0, 24)))
place("fool_cloak", P + Vector((0, 0, 24)))
for side, sx in (("right", -1), ("left", 1)):
    place("fool_%s_arm" % side, P + Vector((sx * 5, 0, 22)))
    place("error_%s_arm" % side, P + Vector((sx * 5, 0, 22)))
    place("fool_%s_leg" % side, P + Vector((sx * 1.9, 0, 12)))
place("door_cane", P + Vector((-6.0, -4.0, 12.0)), Matrix.Rotation(math.radians(-8), 4, "X"))
place("door_cane_star", P + Vector((-6.0, -4.0, 12.0)), Matrix.Rotation(math.radians(-8), 4, "X"))
Q = Vector((40, 0, 0))                # back: scythe
mannequin(Q, "preview_mannequin_b")
place("darkness_scythe", Q + Vector((0, 4.8, 17)), Matrix.Rotation(math.radians(35), 4, 'Y'))
Q2 = Vector((70, 0, 0))               # back: banner
mannequin(Q2, "preview_mannequin_c")
place("red_priest_banner", Q2 + Vector((0, 4.9, 27)))
floats = ["sun", "wheel_of_fortune_die", "tyrant_storm", "visionary_mind", "abyss_void", "mother_soil",
          "demoness_statue", "justiciar_book"]
for k, n in enumerate(floats):
    place(n, Vector((130 + (k % 4) * 11, 0, 26 - (k // 4) * 12)))
place("lom_door", Vector((200, 0, 20)), Matrix.Diagonal((2, 2, 2, 1)))

world = bpy.data.worlds.new("w")
world.use_nodes = True
world.node_tree.nodes["Background"].inputs[0].default_value = (0.05, 0.055, 0.07, 1)
world.node_tree.nodes["Background"].inputs[1].default_value = 0.6
scene.world = world
for nm, energy, rot in (("key", 3.5, (50, 10, -35)), ("fill", 1.2, (60, 0, 150)), ("rim", 2.0, (-40, 0, 10))):
    l = bpy.data.objects.new(nm, bpy.data.lights.new(nm, 'SUN'))
    l.data.energy = energy
    l.rotation_euler = tuple(math.radians(a) for a in rot)
    scene.collection.objects.link(l)
scene.render.engine = 'BLENDER_EEVEE'
scene.render.resolution_x = 1100
scene.render.resolution_y = 900
cam = bpy.data.objects.new("cam", bpy.data.cameras.new("cam"))
scene.collection.objects.link(cam)
scene.camera = cam


def shot(path, loc, target, lens=50):
    cam.location = Vector(loc)
    cam.rotation_euler = (Vector(target) - cam.location).to_track_quat('-Z', 'Y').to_euler()
    cam.data.lens = lens
    scene.render.filepath = os.path.join(PREVIEW_DIR, path)
    bpy.ops.render.render(write_still=True)


def only(prefixes):
    for name, c in COLLS.items():
        c.hide_render = not any(name.startswith(p) for p in prefixes)


only(["preview_mannequin_a", "fool", "error", "door"])
shot("worn_front.png", (-30, -62, 26), (0, 0, 15))
shot("worn_closeup.png", (-14, -24, 20), (-3, 0, 17), 45)
shot("worn_back.png", (28, 60, 24), (0, 0, 15))
shot("worn_side.png", (-62, 6, 22), (0, 0, 15))
only(["preview_mannequin_a", "fool", "error", "door", "lom_tentacles"])
place("lom_tentacles", P + Vector((0, 0, 24)))
shot("lord_worn.png", (-38, -78, 30), (0, 0, 13))
only(["preview_mannequin_b", "preview_mannequin_c", "darkness", "red_priest"])
shot("back.png", (90, 75, 34), (55, 0, 22))
only(floats)
shot("relics.png", (146.5, -70, 24), (146.5, 0, 20), 55)
only(["lom_door"])
shot("lom_door.png", (200, -40, 20), (200, 0, 20), 60)
bpy.ops.wm.save_as_mainfile(filepath=os.path.join(ROOT, "blender", "uniquenesses.blend"))
print("DONE")
