"""
Builds the 3D item models of what the Nighthawks of Tingen carry (the Mutated Sun Sacred Emblem, the Blood Vessel Thief and Saint
Selena's Ashes), with their palette texture, the icon of the Black Threads effect and the textures of the fallen Nighthawks, and
renders preview images.

    "D:/Program Files/Blender/blender.exe" -b --factory-startup --python blender/sealed_artifacts_3.py

Sun Emblem (LOTM wiki): a badge of dark gold engraved with the signs of the sun. Here: a round badge, the sun's face of rays raised on it,
  smaller signs round the rim, and the golden liquid it was filled with showing through a crack.
Blood Vessel Thief (LOTM wiki): a thick blood vessel gone stiff.
Saint Selena's Ashes (LOTM wiki): shining ashes in a small box. Here: a black box with silver edges and the crimson moon on its lid.

The modelling, export and preview helpers are those of the two scripts before it (read from them, so all stay alike).
"""
import sys, os, math, json, random

HERE = os.path.dirname(os.path.abspath(__file__))
SRC2 = open(os.path.join(HERE, "sealed_artifacts_2.py"), encoding="utf8").read()
BAR = "# " + "=" * 113
prelude = SRC2[:SRC2.index(BAR)]
lathe_src = SRC2[SRC2.index("def lathe("):SRC2.index("def bottle(")]
preview_src = SRC2[SRC2.index("# ---- previews"):SRC2.index('shot("sun_brooch"')]
for part in (prelude, lathe_src):
    exec(compile(part.replace("artifact_palette_2", "artifact_palette_3").replace("blender/sealed_artifacts_2.py", "blender/sealed_artifacts_3.py"),
                 "sealed_artifacts_2.py (helpers)", "exec"))

PALETTE = [
    (0.17, 0.11, 0.035, 255), (0.36, 0.24, 0.07, 255), (0.56, 0.38, 0.11, 255), (0.76, 0.55, 0.20, 255),
    (0.98, 0.80, 0.36, 255), (1.00, 0.95, 0.62, 255), (0.15, 0.03, 0.05, 255), (0.36, 0.06, 0.09, 255),
    (0.57, 0.14, 0.15, 255), (0.80, 0.38, 0.33, 255), (0.055, 0.05, 0.085, 255), (0.14, 0.13, 0.21, 255),
    (0.66, 0.69, 0.80, 255), (0.76, 0.10, 0.16, 255), (0.58, 0.70, 0.95, 255), (0.94, 0.97, 1.00, 255),
]
(GOLD_X, GOLD_D, GOLD, GOLD_L, GOLD_B, LIQUID, VEIN_D, VEIN, VEIN_L, VEIN_B, BOX_D, BOX, SILVER, MOON, ASH, ASH_L) = range(16)


def polar(r, deg):
    return r * math.cos(math.radians(deg)), r * math.sin(math.radians(deg))


def turned(points, deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return [(x * c - z * s, x * s + z * c) for x, z in points]


# =================================================================================================================
# THE SUN EMBLEM
# =================================================================================================================
def sun_emblem():
    N = "sun_emblem"
    rod(N, (0, -0.35, 0), (0, 0.55, 0), 6.0, 6.2, GOLD_D, 40)
    rod(N, (0, -0.55, 0), (0, -0.3, 0), 5.35, 5.5, GOLD, 40)
    for R, r, c in ((6.05, 0.34, GOLD_L), (5.0, 0.13, GOLD_L), (3.45, 0.13, GOLD_L)):
        arc(N, R, r, 0, 360, c, T((0, -0.45, 0)) @ Rx(90), seg=40, rseg=6)
    for k in range(40):                                                   # a beaded rim
        x, z = polar(6.05, k * 9)
        sphere(N, 0.2, (x, -0.72, z), GOLD_B if k % 5 == 0 else GOLD_L, sub=1)
    # the signs between the rings: small suns and crescents of rays in turn
    for k in range(8):
        a = 22.5 + k * 45
        x, z = polar(4.25, a)
        if k % 2 == 0:
            rod(N, (x, -0.72, z), (x, -0.5, z), 0.36, 0.4, GOLD_B, 10)
            for j in range(8):
                px, pz = polar(0.62, j * 45)
                box(N, x + px - 0.09, x + px + 0.09, -0.68, -0.5, z + pz - 0.09, z + pz + 0.09, GOLD_L)
        else:
            for d, w in ((-9, 0.32), (0, 0.52), (9, 0.32)):
                dx, dz = polar(1, a + d)
                px, pz = -dz, dx
                prism(N, [(dx * 3.8 - px * 0.12, dz * 3.8 - pz * 0.12), (dx * (4.1 + w), dz * (4.1 + w)), (dx * 3.8 + px * 0.12, dz * 3.8 + pz * 0.12)], -0.7, -0.5, GOLD_L)
    # the sun itself: straight and waving rays round a raised disc with a closed-eyed face
    for k in range(16):
        a = k * 22.5
        if k % 2 == 0:
            pts = [(1.5, -0.42), (3.35, 0), (1.5, 0.42)]
            prism(N, turned(pts, a), -1.0, -0.5, GOLD_B)
        else:
            pts = [(1.5, -0.3), (2.1, -0.02), (2.6, -0.24), (3.1, 0.08), (2.6, 0.12), (2.1, 0.34), (1.5, 0.3)]
            prism(N, turned(pts, a), -0.88, -0.5, GOLD)
    sphere(N, 1.75, (0, -0.55, 0), GOLD_L, scale=(1, 0.5, 1))
    arc(N, 1.72, 0.15, 0, 360, GOLD_B, T((0, -0.75, 0)) @ Rx(90), seg=24, rseg=5)
    for s in (-1, 1):
        arc(N, 0.4, 0.09, 200, 340, GOLD_X, T((s * 0.62, -1.36, 0.42)) @ Rx(90), seg=8, rseg=4)
    prism(N, [(-0.12, 0.35), (0.12, 0.35), (0.2, -0.28), (-0.2, -0.28)], -1.55, -1.3, GOLD_B)
    arc(N, 0.55, 0.08, 215, 325, GOLD_X, T((0, -1.32, -0.3)) @ Rx(90), seg=8, rseg=4)
    # the crack, with what it was filled with
    crack = [(1.0, 1.55), (1.75, 2.35), (1.6, 3.0), (2.5, 3.85), (2.45, 4.5), (3.25, 5.15)]
    for (x0, z0), (x1, z1) in zip(crack, crack[1:]):
        rod(N, (x0, -0.66, z0), (x1, -0.66, z1), 0.2, 0.17, LIQUID, 6)
    for x0, z0, x1, z1 in ((1.6, 3.0, 0.9, 3.6), (2.5, 3.85, 3.3, 3.7)):
        rod(N, (x0, -0.64, z0), (x1, -0.62, z1), 0.14, 0.05, LIQUID, 5)
    for x, z, r in ((1.72, 2.35, 0.34), (2.5, 3.85, 0.3), (3.3, 5.2, 0.36)):
        sphere(N, r, (x, -0.72, z), LIQUID, scale=(1, 0.7, 1.15), sub=1)
    # the pin
    rod(N, (-3.0, 0.9, 1.2), (3.0, 0.9, 1.2), 0.16, 0.12, GOLD_L, 6)
    for x in (-2.8, 2.8):
        box(N, x - 0.35, x + 0.35, 0.5, 1.1, 0.8, 1.6, GOLD_X)


# =================================================================================================================
# THE BLOOD VESSEL THIEF
# =================================================================================================================
def tube(N, path, radii, col, segs=12, ridge=None):
    """A smooth tube along the points, the colour of every third ring another if ridge is given."""
    for i in range(len(path) - 1):
        rod(N, path[i], path[i + 1], radii[i], radii[i + 1], ridge if ridge is not None and i % 4 == 2 else col, segs, smooth=True)


def curve(points, n):
    """A smooth way through the points (Catmull-Rom)."""
    p = [points[0]] + list(points) + [points[-1]]
    out = []
    for i in range(1, len(p) - 2):
        for k in range(n):
            t = k / n
            out.append(tuple(0.5 * (2 * p[i][a] + (p[i + 1][a] - p[i - 1][a]) * t + (2 * p[i - 1][a] - 5 * p[i][a] + 4 * p[i + 1][a] - p[i + 2][a]) * t * t
                                    + (3 * p[i][a] - p[i - 1][a] - 3 * p[i + 1][a] + p[i + 2][a]) * t ** 3) for a in range(3)))
    out.append(tuple(points[-1]))
    return out


def blood_vessel():
    N = "blood_vessel"
    main = curve([(-5.2, 0.2, -5.8), (-2.6, -0.5, -4.2), (-1.9, 0.3, -1.2), (0.9, 0.5, 0.6), (1.7, -0.4, 3.4), (4.6, 0, 5.4)], 8)
    n = len(main) - 1
    radii = [1.15 + 0.22 * math.sin(i * 0.9) + 0.35 * math.exp(-((i - n * 0.45) / 4) ** 2) for i in range(n + 1)]
    tube(N, main, radii, VEIN, 14, VEIN_L)
    for i in range(3, n - 1, 5):                                          # where it has swollen and gone hard
        x, y, z = main[i]
        sphere(N, radii[i] * 1.16, (x, y, z), VEIN_L, scale=(1, 1, 0.8))
    # both ends are cut: a pale wall, and dark inside
    for at, nxt, r in ((main[0], main[1], radii[0]), (main[-1], main[-2], radii[-1])):
        d = [at[a] - nxt[a] for a in range(3)]
        l = math.sqrt(sum(v * v for v in d)) or 1
        d = [v / l for v in d]
        rod(N, at, tuple(at[a] + d[a] * 0.45 for a in range(3)), r * 1.02, r * 1.28, VEIN_B, 14)
        rod(N, tuple(at[a] + d[a] * 0.44 for a in range(3)), tuple(at[a] + d[a] * 0.5 for a in range(3)), r * 0.86, r * 0.86, VEIN_D, 14)
    # fine veins that still cling to it, winding round
    random.seed(2105)
    for s in range(3):
        way = []
        for i in range(2, n - 1):
            x, y, z = main[i]
            a = i * 0.55 + s * 2.1
            r = radii[i] * 1.02
            way.append((x + r * math.cos(a) * 0.8, y + r * math.sin(a), z + r * math.cos(a) * -0.55))
        for p, q in zip(way, way[1:]):
            rod(N, p, q, 0.17, 0.17, VEIN_D if s else VEIN_B, 5, smooth=True)
    # torn branches, each ending in a point that looks for something
    for start, pts, r in ((9, ((-3.4, -1.2, 0.2), (-4.6, -0.8, 1.6), (-4.4, -0.3, 3.0)), 0.55), (24, ((2.2, -1.0, -0.6), (3.6, -1.2, -1.2), (4.8, -0.7, -0.6)), 0.6),
                          (31, ((0.6, 0.6, 4.6), (-0.2, 0.9, 5.7)), 0.5), (15, ((-0.8, -1.2, -2.2), (0.4, -1.5, -3.4), (1.7, -1.0, -3.9)), 0.48)):
        way = curve([main[min(start, n)]] + list(pts), 5)
        m = len(way) - 1
        tube(N, way, [r * (1 - 0.82 * i / m) for i in range(m + 1)], VEIN, 8, VEIN_L)
        sphere(N, r * 0.3, way[-1], VEIN_B, sub=1)
    # one drop that never falls
    x, y, z = main[0]
    sphere(N, 0.42, (x - 0.35, y - 0.1, z - 1.45), VEIN_L, scale=(0.8, 0.8, 1.2))


# =================================================================================================================
# SAINT SELENA'S ASHES
# =================================================================================================================
def moon_sign(N, m):
    """The crimson moon in a silver ring, on the lid; stars about it."""
    rod(N, m @ Vector((0, 0, 0)), m @ Vector((0, 0, 0.24)), 1.55, 1.5, SILVER, 24)
    rod(N, m @ Vector((0, 0, 0.22)), m @ Vector((0, 0, 0.36)), 1.28, 1.2, MOON, 24)
    for sx in (-1, 1):
        for x, y, r in ((2.6, 0.9, 0.2), (3.2, -0.5, 0.15), (2.4, -1.4, 0.17)):
            rod(N, m @ Vector((sx * x, y, 0)), m @ Vector((sx * x, y, 0.2)), r, r * 0.7, SILVER, 6)


def ashes(N, is_open):
    w, d, h = 4.9, 3.4, 4.2                                              # half width, half depth, height of the lower part
    z0 = -4.6
    box(N, -w, w, -d, d, z0, z0 + 0.5, BOX)
    box(N, -w - 0.35, w + 0.35, -d - 0.35, d + 0.35, z0 - 0.35, z0 + 0.1, SILVER)
    top = z0 + h
    for s in (-1, 1):
        box(N, s * w - 0.35, s * w + 0.35, -d, d, z0, top, BOX)
        box(N, -w, w, s * d - 0.35, s * d + 0.35, z0, top, BOX)
        for t in (-1, 1):                                                 # silver corners
            box(N, s * w - 0.5, s * w + 0.5, t * d - 0.5, t * d + 0.5, z0 - 0.1, top + 0.05, SILVER)
    box(N, -w - 0.2, w + 0.2, -d - 0.2, -d + 0.4, top - 0.3, top + 0.1, SILVER)
    box(N, -w - 0.2, w + 0.2, d - 0.4, d + 0.2, top - 0.3, top + 0.1, SILVER)
    # engraved: a row of crescents on the front
    for x, r in ((-3.4, 0.5), (-1.9, 0.72), (0.0, 0.5), (1.9, 0.72), (3.4, 0.5)):
        way = [polar(r, 70 + 220 * i / 14) for i in range(15)]
        for i in range(14):
            t0, t1 = (abs(math.sin(math.pi * j / 14)) * r * 0.36 + 0.02 for j in (i, i + 1))
            rod(N, (x + way[i][0], -d - 0.32, z0 + 1.55 + way[i][1]), (x + way[i + 1][0], -d - 0.32, z0 + 1.55 + way[i + 1][1]), t0, t1, SILVER, 6, smooth=True)
    if is_open:
        lathe_like = [(-w + 0.4, w - 0.4, -d + 0.4, d - 0.4)]
        for x0, x1, y0, y1 in lathe_like:
            box(N, x0, x1, y0, y1, top - 1.5, top - 0.9, ASH)
        random.seed(13)
        for _ in range(26):                                               # a heap of it, shining
            x, y = random.uniform(-3.6, 3.6), random.uniform(-2.2, 2.2)
            sphere(N, random.uniform(0.5, 1.0), (x, y, top - 1.0 - 0.03 * x * x), ASH_L if random.random() < 0.45 else ASH, scale=(1.3, 1.1, 0.6), sub=1)
        for x, y, z, r in ((-1.8, 0.2, 1.7, 0.2), (1.2, -0.4, 2.9, 0.16), (0.1, 0.5, 4.2, 0.22), (2.6, 0.1, 1.4, 0.13), (-0.9, -0.6, 3.5, 0.12), (1.9, 0.6, 5.2, 0.12)):
            sphere(N, r, (x, y, top + z - 1), ASH_L, sub=1)               # what is drawn out of it
        hinge = T((0, d, top + 0.1)) @ Rx(-112)
        lid = hinge @ T((0, -d, 0))
    else:
        lid = T((0, 0, top + 0.1))
    box(N, -w - 0.1, w + 0.1, -d - 0.1, d + 0.1, 0.0, 1.0, BOX, lid)
    box(N, -w + 0.7, w - 0.7, -d + 0.7, d - 0.7, 1.0, 1.7, BOX, lid)
    box(N, -w - 0.35, w + 0.35, -d - 0.35, d + 0.35, 0.05, 0.4, SILVER, lid)
    box(N, -w + 0.5, w - 0.5, -d + 0.5, d - 0.5, 1.0, 1.15, SILVER, lid)
    if is_open:
        box(N, -w + 0.5, w - 0.5, -d + 0.5, d - 0.5, -0.06, 0.02, BOX_D, lid)
    moon_sign(N, lid @ T((0, 0, 1.68)) @ Matrix.Scale(0.95, 4))
    # the clasp
    box(N, -0.55, 0.55, -d - 0.6, -d - 0.2, top - 1.3, top - 0.1, SILVER)
    sphere(N, 0.28, (0, -d - 0.62, top - 0.8), MOON, sub=1)


if "--old-models" not in sys.argv:                                     # they were made anew, after the pictures on the wiki
    sys.exit("The models of this script are now those of remade_artifacts.py. Only its helpers and flat icons are still in use; -- --old-models runs it anyway.")

sun_emblem()
blood_vessel()
ashes("selena_ashes", False)
ashes("selena_ashes_open", True)
png(TEX_PATH, 32, 32, palette_at)


def display(gui, gui_scale, ground=0.45, hand=0.5, tilt=35, at=(0, 2.2, 2.2), first=(0, -15, 0), first_at=(0, 3.6, -1.0), first_scale=0.55, fixed=1.1, spin=0):
    third = {"rotation": [tilt, 0, spin], "translation": list(at), "scale": [hand] * 3}
    view = {"rotation": list(first), "translation": list(first_at), "scale": [first_scale] * 3}
    return {"gui": {"rotation": list(gui), "translation": [0, 0, 0], "scale": [gui_scale] * 3},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [ground] * 3},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [fixed] * 3},
            "thirdperson_righthand": third, "thirdperson_lefthand": third, "firstperson_righthand": view, "firstperson_lefthand": view,
            "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0, 0, 0]}}


centre = (0.5, 0.5, 0.5)
BOX_DISPLAY = display((24, -32, 0), 1.05, hand=0.5, tilt=15, at=(0, 2.4, 1.6), first=(8, -18, 0), first_at=(0, 3.2, -0.8), first_scale=0.55)
stats = {"sun_emblem": export("sun_emblem", centre, display((0, 0, 0), 1.15, ground=0.4, hand=0.55, tilt=-80, spin=180, at=(0, 2.2, 1.4))),
         "blood_vessel": export("blood_vessel", centre, display((0, 0, 0), 1.08, hand=0.6, tilt=60, at=(0, 2.0, 1.6))),
         "selena_ashes": export("selena_ashes", centre, BOX_DISPLAY),
         "selena_ashes_open": export("selena_ashes_open", centre, BOX_DISPLAY)}
p = os.path.join(ITEM_DIR, "selena_ashes.json")
data = json.load(open(p))
data["overrides"] = [{"predicate": {"tensuralotm:open": 1}, "model": "tensuralotm:item/selena_ashes_open"}]
with open(p, "w") as fh:
    json.dump(data, fh, indent=2)
print("EXPORTED", json.dumps(stats))

# ---- flat pictures ---------------------------------------------------------------------------------------------
THREADS = ["..................", "..k......k.....k..", "..kk.....k....kk..", "...k....kk....k...", "...kk...k....kk...", "....kvvvkvvvvk....",
           "...vkkvvkkvvkkv...", "..vvvkvvvkvvkvvv..", "..vkkkkkkkkkkkkv..", "..vvvkvvvkvvkvvv..", "..vvkkvvkkvvkkvv..", "..kkkkkkkkkkkkkk..",
           "..vvkvvvkvvvkvvv..", "...vkkvvkkvvkkv...", "....kvvvvkvvvk....", "...kk....k...kk...", "..kk....kk....kk..", ".................."]
INKS = {".": (0, 0, 0, 0), "k": (12, 9, 22, 255), "v": (98, 92, 150, 255)}
png(os.path.join(ASSETS, "textures", "mob_effect", "black_threads.png"), 18, 18, lambda x, y: INKS[THREADS[y][x]])


def rect(x, y, x0, y0, w, h):
    return x0 <= x < x0 + w and y0 <= y < y0 + h


def grain(x, y):
    return ((x * 7349 + y * 9151 + x * y * 31) % 17) / 17 - 0.5


def nighthawk(x, y):
    """A player skin: a pale face under a hat, red gloves, a long black coat with silver buttons over a white collar."""
    def c(r, g, b, a=255):
        k = 1 + 0.16 * grain(x, y)
        return tuple(int(max(0, min(255, v * k))) for v in (r, g, b)) + (a,)
    if rect(x, y, 0, 0, 32, 16):                                          # head
        if rect(x, y, 8, 8, 8, 8):
            fx, fy = x - 8, y - 8
            if fy == 4 and fx in (1, 2, 5, 6):
                return (240, 246, 255, 255)
            if fy == 3 and fx in (1, 2, 5, 6):
                return c(70, 76, 96)
            if fy == 6 and 2 <= fx <= 5:
                return c(120, 120, 140)
            return c(196, 200, 214) if fy > 1 else c(60, 64, 84)
        return c(60, 64, 84) if y < 13 else c(170, 176, 194)
    if rect(x, y, 32, 0, 32, 16):                                         # hat layer: empty, the hat is a model of its own
        return (0, 0, 0, 0)
    if rect(x, y, 16, 16, 24, 16):                                        # body
        if rect(x, y, 20, 20, 8, 12):
            fx, fy = x - 20, y - 20
            if fy < 4 and 3 <= fx <= 4:
                return c(220, 226, 238) if fy < 2 else c(50, 54, 110)
            if fy < 5 and fx in (2, 5):
                return c(96, 100, 128)
            if fx == 4 and fy % 3 == 2:
                return (206, 214, 232, 255)
            if fy == 8:
                return c(84, 88, 116)
        return c(62, 66, 92)
    if rect(x, y, 40, 16, 16, 16) or rect(x, y, 32, 48, 16, 16):          # arms: the red gloves of the Nighthawks at the ends
        fy = (y - 20) if y < 32 else (y - 52)
        return c(190, 74, 92) if fy >= 9 else c(206, 214, 232) if fy == 8 else c(62, 66, 92)
    if rect(x, y, 0, 16, 16, 16) or rect(x, y, 16, 48, 16, 16):           # legs
        fy = (y - 20) if y < 32 else (y - 52)
        return c(28, 30, 44) if fy >= 9 else c(52, 56, 78)
    if rect(x, y, 0, 32, 16, 16) or rect(x, y, 0, 48, 16, 16):            # over them the skirts of the coat, fading out
        fy = (y - 36) if y < 48 else (y - 52)
        if 0 <= fy < 9:
            return c(62, 66, 92, 235 - fy * 18)
    return (0, 0, 0, 0)


def hat(x, y):
    k = 1 + 0.2 * grain(x, y)
    band = 16 + 9 + 3 <= y <= 16 + 9 + 4
    r, g, b = (130, 136, 168) if band else (44, 47, 68)
    return int(r * k), int(g * k), int(b * k), 255


png(os.path.join(ASSETS, "textures", "entity", "fallen_nighthawk.png"), 64, 64, nighthawk)
png(os.path.join(ASSETS, "textures", "entity", "fallen_nighthawk_hat.png"), 64, 64, hat)

exec(compile(preview_src, "sealed_artifacts_2.py (previews)", "exec"))
shot("sun_emblem", "sun_emblem_front.png", (0, -30, 0))
shot("sun_emblem", "sun_emblem_side.png", (16, -24, 7))
shot("blood_vessel", "blood_vessel_front.png", (0, -30, 0))
shot("blood_vessel", "blood_vessel_side.png", (17, -23, 8))
shot("selena_ashes", "selena_ashes.png", (13, -24, 13))
shot("selena_ashes_open", "selena_ashes_open.png", (10, -25, 16))
print("DONE")
