"""
Builds the item models of seven Sealed Artifacts after the pictures on the LOTM wiki, each with a painted texture of its own: every part has
a real material (metal, bone, glass, skin), and Cycles bakes materials, light and shade into one picture per model.

    "D:/Program Files/Blender/blender.exe" -b --factory-startup --python blender/remade_artifacts.py -- [names]

3-0782 Mutated Sun Sacred Emblem, after its card: eight forked golden rays over eight folded points of dark steel, a ring of plates and a
  polished dome that both sit off the middle, writing engraved beside the dome.
2-105 Blood Vessel Thief, after the donghua and the Hong Kong edition: a pale tube wrapped in torn grey membrane, bloody, one end cut, the
  other torn open. On an arm (blood_vessel_worn) it grows tendrils that go round it and into the skin.
Saint Selena's Ashes, after the donghua: a silver casket with bones for edges and scrollwork on its sides, dark inside; open, the scrollwork
  burns blue; once a heart was given, that lies in it.
Sun Brooch, after the Hong Kong edition: a sunbird in profile, a long curved beak, the wing folded, a long straight tail.
Biological Poison Bottle, after the Hong Kong edition: brown glass, a cork on a string, white fumes curling inside.
2-049 Antigonus Family Puppet, after the donghua: a clown's mask, a jester's cap with bells, a jointed doll wound in oily cloth.
3-0217 Spirit Medium's Mirror, after its card: a dark pointed pane with three cracks in pale acanthus; mirror_shade and pale_hand come out of it.

The modelling helpers are those of artifact_items.py and sealed_artifacts_2.py (read from them). Units are Minecraft pixels, Blender Z up,
the front is -Y; (x, y, z) becomes (x, z, -y) / 16 + half a block.
"""
import os, sys, math, json, random
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
SRC2 = open(os.path.join(HERE, "sealed_artifacts_2.py"), encoding="utf8").read()
exec(compile(SRC2[:SRC2.index("\n# " + "=" * 20)], "sealed_artifacts_2.py (helpers)", "exec"))
exec(compile(SRC2[SRC2.index("def lathe("):SRC2.index("def bottle(")], "sealed_artifacts_2.py (lathe)", "exec"))
from mathutils import noise as mnoise
from mathutils.geometry import delaunay_2d_cdt

ONLY = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
SIZE = 512
TEXTURES = os.path.join(ASSETS, "textures", "item")
I = Matrix.Identity(4)

# ---- materials ------------------------------------------------------------------------------------------------
MATS = {}
GLOW = {"glow_blue": 0, "glow_white": 1, "glow_gold": 2, "glow_red": 3}                # shining parts: a cell of artifact_glow.png each
GLOWS = [(0.36, 0.60, 1.00), (0.86, 0.94, 1.00), (1.00, 0.84, 0.45), (0.95, 0.16, 0.20)]


def mat(key, c, c2=None, metal=0.0, rough=0.45, scale=0.5, spread=(0.35, 0.65), bump=0.15, bscale=2.5, dirt=0.7, reach=0.7, scratch=0.0, emit=0.0, coat=0.0):
    """A material whose colour wanders between c and c2, darker where little light comes to."""
    m = bpy.data.materials.new(key)
    m.use_nodes = True
    t = m.node_tree
    n, l = t.nodes, t.links
    b = n.get("Principled BSDF")
    co = n.new("ShaderNodeTexCoord")
    no = n.new("ShaderNodeTexNoise")
    no.inputs["Scale"].default_value = scale
    no.inputs["Detail"].default_value = 7
    l.new(co.outputs["Object"], no.inputs["Vector"])
    ramp = n.new("ShaderNodeValToRGB")
    ramp.color_ramp.elements[0].position, ramp.color_ramp.elements[1].position = spread
    ramp.color_ramp.elements[0].color = (*c, 1)
    ramp.color_ramp.elements[1].color = (*(c2 or c), 1)
    l.new(no.outputs[0], ramp.inputs[0])
    ao = n.new("ShaderNodeAmbientOcclusion")
    ao.inputs["Distance"].default_value = reach
    ao.samples = 12
    power = n.new("ShaderNodeMath")
    power.operation = "POWER"
    power.inputs[1].default_value = 1.6
    l.new(ao.outputs["AO"], power.inputs[0])
    dark = n.new("ShaderNodeMix")
    dark.data_type = "RGBA"
    dark.inputs["A"].default_value = (*[v * (1 - dirt) for v in c], 1)
    l.new(power.outputs[0], dark.inputs["Factor"])
    l.new(ramp.outputs["Color"], dark.inputs["B"])
    l.new(dark.outputs["Result"], b.inputs["Base Color"])
    b.inputs["Metallic"].default_value = metal
    b.inputs["Roughness"].default_value = rough
    if coat:
        b.inputs["Coat Weight"].default_value = coat
        b.inputs["Coat Roughness"].default_value = 0.12
    fine = n.new("ShaderNodeTexNoise")
    fine.inputs["Scale"].default_value = bscale
    fine.inputs["Detail"].default_value = 8
    l.new(co.outputs["Object"], fine.inputs["Vector"])
    height = fine.outputs[0]
    if scratch:
        mp = n.new("ShaderNodeMapping")
        mp.inputs["Rotation"].default_value = (0, 0.7, 0)
        mp.inputs["Scale"].default_value = (0.25, 1, 9)
        sc = n.new("ShaderNodeTexNoise")
        sc.inputs["Scale"].default_value = 2.2
        sc.inputs["Detail"].default_value = 3
        l.new(co.outputs["Object"], mp.inputs["Vector"])
        l.new(mp.outputs["Vector"], sc.inputs["Vector"])
        add = n.new("ShaderNodeMath")
        add.operation = "MULTIPLY_ADD"
        add.inputs[1].default_value = scratch
        l.new(sc.outputs[0], add.inputs[0])
        l.new(height, add.inputs[2])
        height = add.outputs[0]
    bu = n.new("ShaderNodeBump")
    bu.inputs["Strength"].default_value = bump
    bu.inputs["Distance"].default_value = 0.3
    l.new(height, bu.inputs["Height"])
    l.new(bu.outputs["Normal"], b.inputs["Normal"])
    if emit:
        b.inputs["Emission Color"].default_value = (*c, 1)
        b.inputs["Emission Strength"].default_value = emit
    MATS[key] = m
    return m


def flesh(key, skin, membrane, blood, wrapped=0.5, bleed=0.62, open_side=0.0):
    """The Blood Vessel Thief: skin-coloured, long torn strips of grey membrane round it, blood on both."""
    m = mat(key, skin, tuple(min(1, v * 1.25) for v in skin), rough=0.42, scale=0.5, bump=0.1, coat=0.5, dirt=0.6)
    t = m.node_tree
    n, l = t.nodes, t.links
    b = n.get("Principled BSDF")
    base = b.inputs["Base Color"].links[0].from_socket
    uv = n.new("ShaderNodeUVMap")
    uv.uv_map = "flow"
    mp = n.new("ShaderNodeMapping")
    mp.inputs["Scale"].default_value = (3.2, 0.34, 1)
    mp.inputs["Rotation"].default_value = (0, 0, 0.42)
    l.new(uv.outputs["UV"], mp.inputs["Vector"])
    strips = n.new("ShaderNodeTexNoise")
    strips.inputs["Scale"].default_value = 1.15
    strips.inputs["Detail"].default_value = 5
    strips.inputs["Distortion"].default_value = 0.9
    l.new(mp.outputs["Vector"], strips.inputs["Vector"])

    def step(source, lo, hi):
        r = n.new("ShaderNodeMapRange")
        r.inputs["From Min"].default_value, r.inputs["From Max"].default_value = lo, hi
        l.new(source, r.inputs["Value"])
        return r.outputs["Result"]

    def mix(factor, a, c):
        x = n.new("ShaderNodeMix")
        x.data_type = "RGBA"
        l.new(factor, x.inputs["Factor"])
        for key, value in (("A", a), ("B", c)):
            if isinstance(value, tuple):
                x.inputs[key].default_value = (*value, 1)
            else:
                l.new(value, x.inputs[key])
        return x.outputs["Result"]
    turn = n.new("ShaderNodeSeparateXYZ")                                                # the membrane leaves the side that looks at you open
    l.new(uv.outputs["UV"], turn.inputs[0])
    wave = n.new("ShaderNodeMath")
    wave.operation = "MULTIPLY"
    wave.inputs[1].default_value = 2 * math.pi
    l.new(turn.outputs[0], wave.inputs[0])
    cos = n.new("ShaderNodeMath")
    cos.operation = "COSINE"
    l.new(wave.outputs[0], cos.inputs[0])
    less = n.new("ShaderNodeMath")
    less.operation = "MULTIPLY_ADD"
    less.inputs[1].default_value = -open_side
    l.new(cos.outputs[0], less.inputs[0])
    l.new(strips.outputs[0], less.inputs[2])
    covered = step(less.outputs[0], 1 - wrapped - 0.012, 1 - wrapped + 0.012)
    edge = step(less.outputs[0], 1 - wrapped - 0.05, 1 - wrapped - 0.01)                # its shadow on the skin
    folds = n.new("ShaderNodeTexNoise")
    folds.inputs["Scale"].default_value = 4.5
    folds.inputs["Detail"].default_value = 4
    l.new(mp.outputs["Vector"], folds.inputs["Vector"])
    grey = mix(step(folds.outputs[0], 0.35, 0.65), tuple(v * 0.45 for v in membrane), membrane)
    skinned = mix(edge, base, tuple(v * 0.28 for v in skin))
    out = mix(covered, skinned, grey)
    co = n.new("ShaderNodeTexCoord")
    spots = n.new("ShaderNodeTexNoise")
    spots.inputs["Scale"].default_value = 0.42
    spots.inputs["Detail"].default_value = 6
    spots.inputs["Distortion"].default_value = 1.2
    l.new(co.outputs["Object"], spots.inputs["Vector"])
    out = mix(step(spots.outputs[0], bleed - 0.02, bleed + 0.03), out, blood)
    l.new(out, b.inputs["Base Color"])
    add = n.new("ShaderNodeMath")
    add.operation = "MULTIPLY_ADD"
    add.inputs[1].default_value = 0.5
    l.new(folds.outputs[0], add.inputs[0])
    l.new(covered, add.inputs[2])
    bump = [x for x in n if x.type == "BUMP"][0]
    bump.inputs["Strength"].default_value = 0.8
    l.new(add.outputs[0], bump.inputs["Height"])


mat("gold", (0.36, 0.245, 0.115), (0.56, 0.41, 0.215), metal=1, rough=0.34, scratch=0.5, bump=0.14, dirt=0.85)
mat("gold_bright", (0.78, 0.58, 0.28), (0.92, 0.72, 0.40), metal=1, rough=0.26, scratch=0.4, bump=0.10, dirt=0.8)
mat("gold_dark", (0.12, 0.070, 0.025), (0.20, 0.12, 0.045), metal=1, rough=0.5, dirt=0.6)
mat("dome", (0.60, 0.44, 0.24), (0.72, 0.55, 0.32), metal=1, rough=0.17, scratch=0.25, bump=0.06, dirt=0.5)
mat("steel", (0.030, 0.036, 0.050), (0.17, 0.20, 0.27), metal=1, rough=0.22, scale=0.4, scratch=0.9, bump=0.08)
mat("band", (0.012, 0.013, 0.017), (0.028, 0.030, 0.038), metal=1, rough=0.28, bump=0.08)
mat("bird", (0.27, 0.165, 0.055), (0.46, 0.30, 0.11), metal=1, rough=0.32, scratch=0.4, bump=0.10, dirt=0.85)
mat("bird_bright", (0.58, 0.40, 0.16), (0.74, 0.54, 0.25), metal=1, rough=0.26, scratch=0.3, bump=0.08, dirt=0.85)
mat("membrane", (0.075, 0.058, 0.042), (0.22, 0.175, 0.125), rough=0.5, scale=1.1, spread=(0.4, 0.6), bump=0.7, bscale=3.0, coat=0.3, dirt=0.85)
mat("ink", (0.030, 0.018, 0.008), rough=0.7, dirt=0.2)
mat("eye", (0.02, 0.012, 0.006), rough=0.08, dirt=0.1, coat=1)
mat("silver", (0.085, 0.090, 0.080), (0.20, 0.205, 0.175), metal=0.75, rough=0.42, scale=0.35, scratch=0.9, bump=0.35, dirt=0.9, reach=1.0)
mat("scroll", (0.15, 0.155, 0.135), (0.26, 0.265, 0.23), metal=0.7, rough=0.36, scale=0.8, bump=0.2, dirt=0.9, reach=0.6)
mat("bone", (0.22, 0.225, 0.195), (0.42, 0.42, 0.36), metal=0.35, rough=0.36, scale=0.8, bump=0.2, dirt=0.9, reach=0.6)
mat("black", (0.010, 0.010, 0.014), (0.022, 0.022, 0.030), rough=0.5, dirt=0.3)
mat("night_silver", (0.010, 0.014, 0.032), (0.026, 0.038, 0.080), metal=0.6, rough=0.34, scale=0.35, scratch=0.6, bump=0.25, dirt=0.8)
mat("night_bone", (0.085, 0.135, 0.29), (0.20, 0.31, 0.58), metal=0.5, rough=0.26, scale=0.8, bump=0.15, dirt=0.9)
mat("sand", (0.34, 0.46, 0.78), (0.86, 0.93, 1.0), rough=0.5, scale=3.0, spread=(0.45, 0.6), bump=0.9, bscale=6, dirt=0.4, emit=0.10)
mat("heart", (0.15, 0.008, 0.014), (0.34, 0.025, 0.032), rough=0.24, scale=0.7, bump=0.35, bscale=1.6, coat=1, dirt=0.7)
mat("heart_vein", (0.12, 0.006, 0.030), (0.22, 0.015, 0.05), rough=0.28, coat=1)
mat("fat", (0.62, 0.34, 0.20), (0.74, 0.46, 0.28), rough=0.35, coat=0.6)
mat("gore", (0.065, 0.004, 0.006), (0.17, 0.012, 0.014), rough=0.20, scale=0.8, bump=0.5, coat=1, dirt=0.8)
mat("vein", (0.26, 0.030, 0.026), (0.42, 0.075, 0.055), rough=0.34, scale=0.9, bump=0.5, bscale=2.0, coat=0.6, dirt=0.8)
flesh("vessel", (0.74, 0.50, 0.27), (0.21, 0.165, 0.115), (0.15, 0.007, 0.007), wrapped=0.67, bleed=0.60, open_side=0.25)
flesh("vessel_alive", (0.60, 0.33, 0.20), (0.30, 0.11, 0.09), (0.20, 0.010, 0.010), wrapped=0.42, bleed=0.60)
mat("cork", (0.36, 0.20, 0.09), (0.56, 0.36, 0.19), rough=0.8, scale=2.2, spread=(0.4, 0.6), bump=0.8, bscale=5, dirt=0.8)
mat("string", (0.50, 0.40, 0.25), (0.68, 0.57, 0.39), rough=0.9, bump=0.9, bscale=7, dirt=0.8)
mat("fume", (0.74, 0.76, 0.66), (1.0, 1.0, 0.92), rough=0.8, scale=0.9, bump=0.5, bscale=1.2, dirt=0.6, reach=0.9, emit=0.30)
# 2-049 and 3-0217
mat("mask", (0.70, 0.71, 0.72), (0.84, 0.84, 0.84), rough=0.30, scale=0.35, bump=0.04, dirt=0.55, coat=0.35, reach=0.9)
mat("paint_red", (0.50, 0.012, 0.012), (0.66, 0.025, 0.02), rough=0.35, coat=0.5, dirt=0.4)
mat("nose", (0.46, 0.008, 0.010), (0.60, 0.015, 0.015), rough=0.16, bump=0.02, coat=1, dirt=0.5)
mat("paint_blue", (0.025, 0.085, 0.42), (0.04, 0.12, 0.52), rough=0.4, dirt=0.3)
mat("paint_orange", (0.72, 0.25, 0.025), (0.82, 0.32, 0.04), rough=0.4, dirt=0.3)
mat("paint_yellow", (0.80, 0.60, 0.02), (0.90, 0.70, 0.05), rough=0.4, dirt=0.3)
mat("pit", (0.006, 0.006, 0.007), (0.012, 0.012, 0.012), rough=0.6, dirt=0.2)
MATS["pit"].node_tree.nodes["Principled BSDF"].inputs["Specular IOR Level"].default_value = 0
mat("hat_red", (0.28, 0.018, 0.026), (0.44, 0.040, 0.050), rough=0.75, scale=0.5, bump=0.25, bscale=4, dirt=0.75, reach=1.0)
mat("hat_blue", (0.010, 0.030, 0.12), (0.022, 0.065, 0.21), rough=0.75, scale=0.5, bump=0.25, bscale=4, dirt=0.75, reach=1.0)
mat("doll_wood", (0.085, 0.034, 0.015), (0.17, 0.075, 0.034), rough=0.45, scale=0.6, scratch=0.8, bump=0.3, coat=0.3, dirt=0.8)
mat("cloth", (0.25, 0.185, 0.085), (0.53, 0.435, 0.245), rough=0.9, scale=0.42, spread=(0.36, 0.56), bump=0.55, bscale=6, dirt=0.88, reach=0.55)
mat("cloth_old", (0.10, 0.060, 0.022), (0.40, 0.31, 0.16), rough=0.85, scale=0.55, spread=(0.42, 0.58), bump=0.55, bscale=6, dirt=0.88, reach=0.55)
mat("argent", (0.42, 0.42, 0.40), (0.70, 0.70, 0.67), metal=0.45, rough=0.34, scale=0.5, scratch=0.4, bump=0.15, dirt=0.93, reach=0.75)
mat("argent_dark", (0.10, 0.10, 0.10), (0.20, 0.20, 0.195), metal=0.6, rough=0.4, dirt=0.8)
mat("mercury", (0.42, 0.45, 0.48), (0.66, 0.69, 0.72), metal=1, rough=0.12, scale=0.3, bump=0.10, bscale=0.8, dirt=0.5)
mat("dark_glass", (0.006, 0.008, 0.012), (0.022, 0.026, 0.034), metal=0.3, rough=0.10, scale=0.22, spread=(0.42, 0.66), bump=0.0, dirt=0.5, coat=1)
mat("lit_glass", (0.40, 0.42, 0.44), (0.66, 0.68, 0.69), metal=0.3, rough=0.2, scale=0.5, bump=0.05, dirt=0.4)
mat("crack", (0.62, 0.66, 0.70), rough=0.5, dirt=0.1, emit=0.25)
mat("shroud", (0.060, 0.006, 0.008), (0.20, 0.016, 0.018), rough=0.85, scale=0.30, spread=(0.36, 0.62), bump=0.5, bscale=2.5, dirt=0.93, reach=1.6)
mat("dead_skin", (0.30, 0.31, 0.29), (0.50, 0.51, 0.46), rough=0.5, scale=0.7, bump=0.3, dirt=0.8, coat=0.2)
mat("dead_nail", (0.035, 0.025, 0.028), rough=0.3, coat=0.6)
for k, i in GLOW.items():
    mat(k, GLOWS[i], rough=1, emit=2.2 if k != "glow_red" else 1.0)


# ---- shapes ---------------------------------------------------------------------------------------------------
def smooth(points, n):
    """A soft way through the points (Catmull-Rom)."""
    p = [Vector(v) for v in points]
    p = [p[0] * 2 - p[1]] + p + [p[-1] * 2 - p[-2]]
    out = []
    for i in range(1, len(p) - 2):
        for k in range(n):
            t = k / n
            out.append(0.5 * (2 * p[i] + (p[i + 1] - p[i - 1]) * t + (2 * p[i - 1] - 5 * p[i] + 4 * p[i + 1] - p[i + 2]) * t * t
                              + (3 * p[i] - p[i - 1] - 3 * p[i + 1] + p[i + 2]) * t ** 3))
    out.append(p[-2])
    return out


def tube(N, path, radii, col, segs=10, caps=(True, True), flat=None, rough=0.0, seed=0, face=None):
    """A tube along the points. flat: (direction, how much is left of its thickness that way). Its "flow" map runs round it and along it."""
    path = [Vector(p) for p in path]
    radii = list(radii) + [radii[-1]] * (len(path) - len(radii))
    bm = bmesh.new()
    uv = bm.loops.layers.uv.new("flow")
    rings, along, side, gone = [], None, None, 0.0
    lengths = []
    for i, p in enumerate(path):
        d = (path[min(len(path) - 1, i + 1)] - path[max(0, i - 1)]).normalized()
        if side is None:
            side = (face - d * face.dot(d)).normalized() if face else d.orthogonal().normalized()
        else:
            side = along.rotation_difference(d) @ side
            side = (side - d * side.dot(d)).normalized()
            gone += (p - path[i - 1]).length
        along = d
        up = d.cross(side)
        lengths.append(gone)
        ring = []
        for k in range(segs):
            a = 2 * math.pi * k / segs
            o = (side * math.cos(a) + up * math.sin(a)) * radii[i]
            if flat:
                o -= flat[0] * o.dot(flat[0]) * (1 - flat[1])
            if rough:
                o *= 1 + rough * mnoise.noise(p * 0.9 + o * 1.4 + Vector((seed, 0, 0)))
            ring.append(bm.verts.new(p + o))
        rings.append(ring)
    for i in range(len(rings) - 1):
        for k in range(segs):
            f = bm.faces.new((rings[i][k], rings[i][(k + 1) % segs], rings[i + 1][(k + 1) % segs], rings[i + 1][k]))
            for loop, (u, v) in zip(f.loops, ((k, i), (k + 1, i), (k + 1, i + 1), (k, i + 1))):
                loop[uv].uv = (u / segs, lengths[v])
    if caps[0]:
        bm.faces.new(list(reversed(rings[0])))
    if caps[1]:
        bm.faces.new(rings[-1])
    return finish(bm, N, col, True)


def spiral(cx, cz, size, start, turns, n=16, inner=0.12):
    """A volute: from its outer end to its eye, as (x, z)."""
    out = []
    for i in range(n + 1):
        t = i / n
        a = math.radians(start) + turns * 2 * math.pi * t
        r = size * ((1 - t) ** 0.9 * (1 - inner) + inner)
        out.append((cx + r * math.cos(a), cz + r * math.sin(a)))
    return out


def drawn(N, line, r, col, m, y=0.0, taper=(0.35, 1.0, 0.45), segs=5, flat=0.6, n=0):
    """A line of (x, z) on the panel m as a raised, swelling stroke."""
    pts = [Vector((x, y, z)) for x, z in line]
    if n:
        pts = smooth(pts, n)
    k = len(pts) - 1
    radii = []
    for i in range(k + 1):
        t = i / k
        end = taper[0] if t < 0.5 else taper[2]
        radii.append(r * (end + (taper[1] - end) * math.sin(min(1, 2 * min(t, 1 - t)) * math.pi / 2)))
    normal = (m.to_3x3() @ Vector((0, 1, 0))).normalized()
    if col == "glow_blue":
        tube(N, [m @ (p + Vector((0, -0.07, 0))) for p in pts], [v * 0.62 for v in radii], "glow_white", 4, flat=(normal, flat))
        segs = 4
    return tube(N, [m @ p for p in pts], radii, col, segs, flat=(normal, flat))


def applied(o):
    """Makes what its modifiers do to a part the part itself."""
    me = bpy.data.meshes.new_from_object(o.evaluated_get(bpy.context.evaluated_depsgraph_get()))
    o.modifiers.clear()
    o.data = me
    return o


def bevelled(o, width, segments=1, angle=35):
    """Takes the edges off a part, so they catch the light."""
    b = o.modifiers.new("b", "BEVEL")
    b.width, b.segments, b.limit_method, b.angle_limit = width, segments, "ANGLE", math.radians(angle)
    return applied(o)


def place(o, m):
    o.data.transform(m)
    return o


def flower(points, deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return [(x * c - z * s, x * s + z * c) for x, z in points]


def edge_of(points, x, z):
    """How far it is from here to the outline."""
    best = 1e9
    for (x0, z0), (x1, z1) in zip(points, points[1:] + points[:1]):
        dx, dz = x1 - x0, z1 - z0
        t = max(0, min(1, ((x - x0) * dx + (z - z0) * dz) / (dx * dx + dz * dz + 1e-12)))
        best = min(best, math.hypot(x - x0 - dx * t, z - z0 - dz * t))
    return best


def inside(points, x, z):
    hit = False
    for (x0, z0), (x1, z1) in zip(points, points[1:] + points[:1]):
        if (z0 > z) != (z1 > z) and x < (x1 - x0) * (z - z0) / (z1 - z0) + x0:
            hit = not hit
    return hit


def rise(points, x, z, high, over):
    """The height of a shape that swells from its outline, round within this distance of it."""
    if not inside(points, x, z):
        return 0.0
    t = min(1, edge_of(points, x, z) / over)
    return high * math.sqrt(max(0, 1 - (1 - t) ** 2))


def relief(N, points, y, col, height, step=0.4, back=None):
    """A shape that stands out of the plane y towards the viewer by height(x, z); with a back (a y) it is closed there."""
    outline = []
    for (x0, z0), (x1, z1) in zip(points, points[1:] + points[:1]):
        n = max(1, round(math.hypot(x1 - x0, z1 - z0) / step))
        outline += [(x0 + (x1 - x0) * i / n, z0 + (z1 - z0) * i / n) for i in range(n)]
    xs, zs = [p[0] for p in points], [p[1] for p in points]
    pts, row = list(outline), 0
    z = min(zs)
    while z < max(zs):
        x = min(xs) + (row % 2) * step / 2
        while x < max(xs):
            if inside(points, x, z) and edge_of(points, x, z) > step * 0.45:
                pts.append((x, z))
            x += step
        z += step * 0.87
        row += 1
    n = len(outline)
    verts, _, faces, *_ = delaunay_2d_cdt([Vector(p) for p in pts], [(i, (i + 1) % n) for i in range(n)], [], 1, 1e-5)
    bm = bmesh.new()
    front = [bm.verts.new((v.x, y - height(v.x, v.y), v.y)) for v in verts]
    for f in faces:
        bm.faces.new([front[i] for i in f])
    if back is not None:
        low = [bm.verts.new((x, back, z)) for x, z in outline]
        for i in range(n):
            k = (i + 1) % n
            bm.faces.new((front[i], low[i], low[k], front[k]))
        bm.faces.new(low)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    if back is None:
        bm.normal_update()
        if sum(f.normal.y * f.calc_area() for f in bm.faces) > 0:
            bmesh.ops.reverse_faces(bm, faces=bm.faces)
    return finish(bm, N, col, True)


# ---- 3-0782 ----------------------------------------------------------------------------------------------------
def sun_emblem():
    N = "sun_emblem"
    for k in range(8):
        # dark steel, folded along its middle
        bm = bmesh.new()
        a = 22.5 + 45 * k
        pts = {}
        for name, (x, z), y in (("in", (3.6, 0), -0.10), ("tip", (7.95, 0), 0.10), ("l0", (3.6, 1.45), 0.42), ("l1", (6.55, 1.95), 0.42),
                                ("r0", (3.6, -1.45), 0.42), ("r1", (6.55, -1.95), 0.42), ("fold", (6.4, 0), -0.34), ("bin", (3.6, 0), 0.62), ("btip", (7.95, 0), 0.62)):
            (px, pz), = flower([(x, z)], a)
            pts[name] = bm.verts.new((px, y, pz))
        for f in (("in", "fold", "l1", "l0"), ("fold", "tip", "l1"), ("in", "r0", "r1", "fold"), ("fold", "r1", "tip"),
                  ("bin", "l0", "l1", "btip"), ("bin", "btip", "r1", "r0"), ("tip", "btip", "l1"), ("tip", "r1", "btip")):
            bm.faces.new([pts[i] for i in f])
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
        finish(bm, N, "steel")
        # gold, its end forked twice
        half = [(4.4, 0.74), (6.70, 0.86), (6.98, 1.10), (7.35, 1.02), (8.0, 1.14), (7.78, 0.66), (7.56, 0.52), (7.50, 0.30), (7.06, 0.0)]
        shape = half + [(x, -z) for x, z in reversed(half[:-1])]
        bevelled(prism(N, flower(shape, 45 * k), -0.42, 0.45, "gold"), 0.09)
        for s in (-1, 1):
            line = flower([(5.75, s * 0.50), (6.9, s * 0.60)], 45 * k)
            rod(N, (line[0][0], -0.42, line[0][1]), (line[1][0], -0.42, line[1][1]), 0.035, 0.035, "ink", 4)
        # a plate where two of them meet the ring
        house = [(4.95, 0.50), (5.72, 0.50), (6.02, 0.0), (5.72, -0.50), (4.95, -0.50)]
        bevelled(prism(N, flower(house, 22.5 + 45 * k), -0.74, 0.0, "gold"), 0.06)

    def ring(r, n=64, c=(0, 0)):
        return [(c[0] + r * math.cos(2 * math.pi * i / n), c[1] + r * math.sin(2 * math.pi * i / n)) for i in range(n)]
    bevelled(frame_ring(N, ring(5.68), ring(4.6), -0.64, 0.3, "gold"), 0.07)
    for k in range(8):                                                                          # ovals pressed into the ring
        for j in (-12.5, -4.2, 4.2, 12.5):
            (x, z), = flower([(5.36, 0)], 45 * k + j)
            arc(N, 0.15, 0.035, 0, 360, "ink", T((x, -0.645, z)) @ Ry(-(45 * k + j)) @ Rx(90), seg=8, rseg=3, sx=0.8, sy=1.25)
    bevelled(frame_ring(N, ring(5.14), ring(4.66), -1.00, 0.0, "band"), 0.12, 2)
    # the ring of plates: round outside, its hole off the middle
    c1, r1, r0 = (0.92, 0.74), 3.30, 4.66

    def cone(x, z):
        return -0.72 - 0.42 * max(0, min(1, 1 - (math.hypot(x - c1[0], z - c1[1]) - r1) / 1.7))
    rod(N, (0, -0.55, 0), (0, 0.5, 0), 4.7, 4.7, "gold_dark", 48)
    plates = 26
    for k in range(plates):
        bm = bmesh.new()
        rows = []
        for a in (k + 0.04, k + 0.5, k + 0.96):
            t = 2 * math.pi * a / plates
            dx, dz = math.cos(t), math.sin(t)
            b = c1[0] * dx + c1[1] * dz                                                           # from the hole's middle out to the rim
            far = -b + math.sqrt(b * b - (c1[0] ** 2 + c1[1] ** 2) + r0 * r0)
            near = min(r1 - 0.1, far - 0.02)
            rows.append([(c1[0] + dx * r, c1[1] + dz * r) for r in (near, (near + far) / 2, far)])
        v = [[(bm.verts.new((x, cone(x, z), z)), bm.verts.new((x, -0.4, z))) for x, z in row] for row in rows]
        for i in range(2):
            for j in range(2):
                bm.faces.new((v[i][j][0], v[i][j + 1][0], v[i + 1][j + 1][0], v[i + 1][j][0]))
        for i in (0, 2):
            for j in range(2):
                bm.faces.new((v[i][j][0], v[i][j][1], v[i][j + 1][1], v[i][j + 1][0]))
        bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
        finish(bm, N, "gold")
    # the smooth ring, the dome, and the writing beside it
    c2 = (1.06, 1.04)
    bevelled(frame_ring(N, ring(r1, 64, c1), ring(2.45, 64, c2), -1.42, -0.4, "gold"), 0.16, 2)
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=40, v_segments=20, radius=1)
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.z < -0.05], context="VERTS")
    finish(bm, N, "dome", True, T((c2[0], -1.15, c2[1])) @ Rx(90) @ Matrix.Diagonal((2.48, 2.48, 1.35, 1)))
    random.seed(782)
    a = 172.0
    while a < 292:                                                                                # letters of a running hand
        r, size = 2.92 + 0.02 * random.random(), random.uniform(0.10, 0.19)
        pts = []
        for i in range(7):
            t = i / 6
            rr = r + size * math.sin(t * math.pi * 2 * random.choice((1, 1.5))) + (0.16 if random.random() < 0.16 else 0)
            aa = math.radians(a + t * 7.5 + 1.8 * math.sin(t * 9))
            pts.append((c1[0] + 0.02 + rr * math.cos(aa), -1.425, c1[1] + 0.05 + rr * math.sin(aa)))
        tube(N, smooth(pts, 2), [0.045] * 13, "ink", 3)
        a += 8.2
    # the back, and its pin
    rod(N, (0, 0.45, 0), (0, 0.8, 0), 5.2, 4.9, "gold_dark", 40)
    rod(N, (-3.0, 1.2, 1.2), (3.0, 1.2, 1.2), 0.17, 0.12, "steel", 6)
    for x in (-2.8, 2.8):
        box(N, x - 0.35, x + 0.35, 0.75, 1.4, 0.8, 1.6, "gold_dark")


# ---- the Sun Brooch ----------------------------------------------------------------------------------------------
def sun_brooch():
    N = "sun_brooch"

    def P(*pts):                                                                                    # from the picture's pixels
        return [((x - 528) / 31.5, (484 - y) / 31.5) for x, y in pts]

    def S(pts, n=3):
        return [(v.x, v.y) for v in smooth([Vector((x, z, 0)) for x, z in pts], n)]
    back = P((384, 308), (405, 305), (436, 315), (456, 345), (467, 384), (505, 428), (548, 482), (592, 538), (626, 560))
    belly = P((606, 590), (575, 592), (545, 601), (500, 594), (442, 568), (392, 522), (358, 466), (347, 418), (361, 378), (367, 352), (364, 332), (368, 316))
    body = S(back, 3) + S(belly, 3)

    def swell(x, z):
        return rise(body, x, z, 1.75, 2.1)

    def at(x, z):
        return 0.35 - swell(x, z)
    relief(N, body, 0.35, "bird", swell, step=0.40, back=0.75)
    # the beak: long, thin and curved
    line = smooth([Vector((x, y, z)) for (x, z), y in zip(P((392, 334), (366, 324), (338, 314), (312, 309), (287, 310)), (-0.5, -0.30, -0.15, -0.05, 0.0))], 4)
    tube(N, line, [0.56 - 0.0325 * i for i in range(len(line))], "bird_bright", 8, flat=(Vector((0, 1, 0)), 0.9))
    (x0, z0), (x1, z1) = P((358, 322), (304, 311))
    rod(N, (x0, -0.66, z0), (x1, -0.20, z1), 0.045, 0.02, "ink", 4)
    # the tail: three long straight feathers
    ax, az = (765 - 600) / 31.5, (560 - 650) / 31.5
    l = math.hypot(ax, az)
    ux, uz = ax / l, az / l
    (tx, tz), = P((588, 562))
    for i, (o, long, y) in enumerate(((0.44, 6.0, -0.05), (-0.42, 5.75, 0.0), (0.02, 6.35, -0.22))):
        sx, sz = tx - uz * o, tz + ux * o
        w = 0.42
        q = [(0, -w * 0.7), (long - 0.5, -w), (long, -w * 0.75), (long + 0.12, w * 0.7), (long - 0.3, w), (0, w * 0.7)]
        pts = [(sx + ux * t - uz * s, sz + uz * t + ux * s) for t, s in q]
        bevelled(prism(N, pts, y - 0.22, 0.55, "bird_bright" if i == 2 else "bird"), 0.10)
        rod(N, (sx + ux * 0.8, y - 0.23, sz + uz * 0.8), (sx + ux * (long - 0.15), y - 0.23, sz + uz * (long - 0.15)), 0.05, 0.04, "ink", 4)
        for k in range(9):
            t = 1.9 + k * 0.42
            for s in (-1, 1):
                rod(N, (sx + ux * t, y - 0.225, sz + uz * t), (sx + ux * (t + 0.3) - uz * s * 0.34, y - 0.21, sz + uz * (t + 0.3) + ux * s * 0.34), 0.025, 0.02, "ink", 3)
    # the wing lies folded along the body: its edge, then rows of feathers
    wing = S(P((372, 398), (392, 396), (440, 402), (494, 446), (535, 496), (556, 540), (569, 582)), 3) + S(P((548, 572), (505, 548), (455, 512), (412, 466), (384, 428)), 3)
    relief(N, wing, 0, "bird", lambda x, z: -at(x, z) + rise(wing, x, z, 0.42, 0.55), step=0.42)
    edge = S(P((376, 402), (388, 440), (424, 488), (474, 530), (528, 562), (567, 581)), 4)
    tube(N, [(x, at(x, z) - 0.30, z) for x, z in edge], [0.15 + 0.17 * math.sin(math.pi * (0.12 + 0.88 * i / (len(edge) - 1))) for i in range(len(edge))], "bird_bright", 8)

    def plume(x, z, deg, long, wide, lift, col):
        a = math.radians(deg)
        dx, dz = math.cos(a), math.sin(a)
        half = [(0, 0.18), (0.3, 0.46), (0.65, 0.5), (0.9, 0.3), (1, 0)]
        shape = [(x + dx * long * t - dz * wide * s, z + dz * long * t + dx * wide * s) for t, s in half + [(t, -s) for t, s in reversed(half[:-1])]]
        relief(N, shape, 0, col, lambda px, pz: -at(px, pz) + lift + rise(shape, px, pz, 0.17, 0.26), step=0.26)
        mid = [(x + dx * long * t, z + dz * long * t) for t in (0.08, 0.35, 0.65, 0.93)]
        tube(N, [(px, at(px, pz) - lift - 0.19, pz) for px, pz in mid], [0.045, 0.04, 0.035, 0.02], "ink", 4)
    for i in range(5):                                                                              # flight feathers, the longest nearest the back
        (x, z), = P((462 - 8 * i, 450 + 3 * i))
        plume(x, z, -47 - 2.0 * i, 4.7 - 0.22 * i, 0.95, 0.46 + 0.06 * i, "bird_bright" if i % 2 else "bird")
    for i in range(4):                                                                              # then two rows of coverts over them
        (x, z), = P((470 - 17 * i, 436 - 1 * i))
        plume(x, z, -44 - 7 * i, 2.5, 1.05, 0.80 + 0.06 * i, "bird" if i % 2 else "bird_bright")
    (x, z), = P((398, 402))
    plume(x, z, -42, 2.9, 1.9, 0.62, "bird")

    def engraved(pts, r, margin):
        pts = [(px, pz) for px, pz in pts if inside(body, px, pz) and not inside(wing, px, pz) and edge_of(body, px, pz) > margin]
        if len(pts) > 2:
            tube(N, [(px, at(px, pz) - 0.005, pz) for px, pz in pts], [r] * len(pts), "ink", 3)
    for k in range(34):                                                                              # the breast and belly
        t = k / 33
        (x, z), = P((368 + 190 * t ** 1.25, 452 + 138 * t ** 0.8))
        engraved([(x - 0.10 * j + 0.25 * t * j, z + 0.27 * j) for j in range(-2, 5)], 0.022, 0.12)
    for k in range(16):                                                                              # the back
        (x, z), = P((452 + 10.5 * k, 384 + 11.8 * k))
        engraved([(x - 0.16 * j, z - 0.22 * j) for j in range(0, 4)], 0.022, 0.10)
    collar = [(x, z) for x, z in S(P((364, 388), (400, 396), (440, 392), (470, 388)), 4) if inside(body, x, z)]
    tube(N, [(x, at(x, z) - 0.02, z) for x, z in collar], [0.075] * len(collar), "bird_bright", 5)
    (ex, ez), = P((410, 343))                                                                        # the eye, in its drop-shaped setting
    drop = []
    for i in range(19):
        t = 2 * math.pi * i / 18
        k = max(0, math.cos(t - 0.9))
        drop.append((ex + 0.78 * math.cos(t) * (1 + 0.22 * k), ez + 0.56 * math.sin(t) * (1 + 0.22 * k)))
    tube(N, [(x, at(x, z) - 0.04, z) for x, z in drop], [0.08] * 19, "bird_bright", 6)
    sphere(N, 0.43, (ex, at(ex, ez) + 0.02, ez), "eye", scale=(1, 0.65, 1))
    # the pin
    rod(N, (-3.2, 1.15, 2.7), (1.3, 1.15, -1.9), 0.14, 0.1, "bird", 6)
    for x, z in ((-3.1, 2.6), (1.2, -1.8)):
        box(N, x - 0.28, x + 0.28, 0.6, 1.35, z - 0.28, z + 0.28, "gold_dark")


# ---- the Biological Poison Bottle -----------------------------------------------------------------------------------
def poison_bottle(N, is_open):
    random.seed(349)
    # fumes: broad soft ribbons curling up out of one point at the bottom
    for k, (turn, wide, way) in enumerate(((0, 0.95, 1), (2.1, 0.85, -1), (4.0, 0.75, 1), (5.2, 0.55, -1), (1.0, 0.45, 1))):
        pts, radii = [], []
        top = (3.4, 2.0, 0.6, 2.9, -0.6)[k]
        for i in range(37):
            t = i / 36
            r = 0.15 + 1.75 * math.sin(min(1, t * 1.12) * math.pi) ** 0.9 * (0.72 + 0.28 * math.sin(t * 9 + k * 2))
            a = turn + way * (t * 6.6 + 0.9 * math.sin(t * 8 + k))
            pts.append(Vector((r * math.cos(a), r * math.sin(a), -5.0 + (top + 5.0) * t + 0.45 * math.sin(t * 10 + k))))
            radii.append(wide * (0.10 + math.sin(math.pi * min(1, t * 1.02)) ** 0.8) * (0.62 + 0.45 * math.sin(t * 14 + k * 2)) + 0.03)
        if is_open and k in (0, 3):                                                                # and out of it
            end = pts[-1].copy()
            for i in range(1, 25):                                                                  # two wisps that wind round each other
                t = i / 24
                a, r = t * 8.5 + (math.pi if k else 0), 0.10 + 0.95 * t
                pts.append(Vector((r * math.cos(a) + end.x * (1 - t) ** 3 * 0.3, r * math.sin(a) * 0.7 + end.y * (1 - t) ** 3 * 0.3, end.z + ((6.4 if k else 8.0) - end.z) * t)))
                radii.append((0.22 + 0.34 * t) * (1 - t ** 5) * (0.75 + 0.3 * math.sin(t * 9 + k)) + 0.02)
        tube(N, pts, radii, "fume", 7, flat=(Vector((math.cos(turn), math.sin(turn), 0.2)).normalized(), 0.26))
    for k in range(4):
        sphere(N, 0.16 + 0.1 * random.random(), (random.uniform(-1.5, 1.5), random.uniform(-1.3, 1.3), random.uniform(-4.4, 0)), "fume", sub=1)
    # cork and string
    m = I if not is_open else T((3.05, -0.9, -0.6)) @ Ry(152) @ Rx(12) @ T((0, 0, -5.6))
    place(bevelled(lathe(N, [(1.02, 3.9), (1.12, 4.9), (1.34, 5.1), (1.46, 7.0)], "cork", segs=18, smooth=False), 0.12, 2), m)
    for z, r in ((2.62, 1.62), (2.92, 1.60)):
        arc(N, r, 0.17, 0, 360, "string", T((0, 0, z)) @ Rx(2 if z > 2.8 else -3), seg=22, rseg=6)
    sphere(N, 0.36, (-0.15, -1.72, 2.75), "string", scale=(1.1, 0.8, 0.9), sub=1)
    tube(N, smooth([(-0.2, -1.75, 2.7), (-0.55, -2.35, 1.3), (-0.85, -2.98, -0.6), (-0.65, -3.02, -2.4), (-1.0, -3.0, -3.9)], 5), [0.15] * 20 + [0.22], "string", 6)
    for k in range(5):                                                                                  # its frayed end
        rod(N, (-1.0, -3.0, -3.85), (-1.0 + 0.14 * (k - 2), -3.02 - 0.04 * (k % 2), -4.4 - 0.1 * (k % 3)), 0.06, 0.02, "string", 4)
    arc(N, 2.05, 0.16, 0, 360, "string", T((0.35, -0.25, 2.35)) @ Ry(20) @ Rx(14), seg=24, rseg=6)      # a loose turn of it
    # the glass, in a picture of its own, for it is seen through
    glass = [(0.0, -5.35), (2.2, -5.45), (2.75, -5.7), (2.98, -5.35), (3.0, -4.7), (3.0, 0.1), (2.86, 0.85), (2.4, 1.6), (1.75, 2.15), (1.46, 2.6), (1.44, 3.5), (1.85, 3.7),
             (1.95, 4.05), (1.8, 4.4), (1.28, 4.42)]
    segs = 28
    bm = bmesh.new()
    uv = bm.loops.layers.uv.new("flow")
    rings = []
    for r, z in glass:
        rings.append([bm.verts.new((r * math.sin(2 * math.pi * i / segs), r * math.cos(2 * math.pi * i / segs), z)) for i in range(segs)] if r > 0 else [bm.verts.new((0, 0, z))] * segs)
    for j in range(len(glass) - 1):
        for i in range(segs):
            k = (i + 1) % segs
            v, uvs = (rings[j][i], rings[j + 1][i], rings[j + 1][k], rings[j][k]), ((i, j), (i, j + 1), (i + 1, j + 1), (i + 1, j))
            if j == 0:
                v, uvs = v[:3], uvs[:3]
            f = bm.faces.new(v)
            for loop, (a, b) in zip(f.loops, uvs):
                loop[uv].uv = (a / segs, (glass[b][1] + 5.7) / 10.2)
    finish(bm, N, "glass", True)


def glass_at(x, y):
    """The brown glass, unrolled: left to right round it (the front in the middle), bottom to top."""
    u, v = (x + 0.5) / 128, 1 - (y + 0.5) / 128
    side = u * 2 * math.pi
    n = 0.5 + 0.5 * mnoise.noise(Vector((math.cos(side) * 1.5, math.sin(side) * 1.5, v * 3)))
    r, g, b, a = 0.30 + 0.10 * n, 0.155 + 0.06 * n, 0.045 + 0.03 * n, 0.64
    thick = max(0, 1 - v / 0.085) + (0.8 if 0.885 < v < 0.96 else 0) + 0.35 * max(0, 1 - abs(v - 0.60) / 0.06)
    a += 0.38 * min(1, thick)
    for where, wide, lo, hi, strong in ((0.385, 0.022, 0.10, 0.56, 0.95), (0.425, 0.010, 0.18, 0.50, 0.6), (0.640, 0.014, 0.08, 0.54, 0.55), (0.10, 0.03, 0.10, 0.54, 0.5),
                                        (0.42, 0.05, 0.60, 0.74, 0.7), (0.44, 0.06, 0.885, 0.955, 0.9), (0.5, 0.5, 0.045, 0.085, 0.25)):         # where it shines
        d = min(abs(u - where), 1 - abs(u - where))
        s = max(0, 1 - d / wide) ** 1.5 * max(0, min(1, (v - lo) / 0.06, (hi - v) / 0.06)) * strong
        r, g, b, a = r + (1.0 - r) * s, g + (0.93 - g) * s, b + (0.80 - b) * s, a + max(0, 0.92 - a) * s
    return tuple(int(255 * max(0, min(1, q))) for q in (r, g, b, a))


# ---- 2-105 ---------------------------------------------------------------------------------------------------------
def torn_end(N, at, way, r, col, seed, n=6, long=(1.2, 2.6), spread=0.5):
    """Tongues of the wall standing out from a torn end, bloody inside."""
    random.seed(seed)
    way = Vector(way).normalized()
    side = way.orthogonal().normalized()
    up = way.cross(side)
    for k in range(n):
        a = 2 * math.pi * (k + random.uniform(-0.2, 0.2)) / n
        l, w = random.uniform(*long), 2 * math.pi / n * random.uniform(0.46, 0.60)
        out = random.uniform(0.1, spread)
        for inner in (0, 1):
            bm = bmesh.new()
            uv = bm.loops.layers.uv.new("flow")
            rows = []
            for i in range(6):
                t = i / 5
                row = []
                for j in range(5):
                    b = a + (j / 2 - 1) * w * (1 - t ** 1.6 * 0.94)
                    rr = (r - 0.13 * inner) * (1 + out * t * t - 0.10 * math.sin(t * math.pi))
                    jag = 0.16 * mnoise.noise(Vector((k * 3 + j, t * 4, seed)))
                    row.append(bm.verts.new(Vector(at) + way * (l * t + jag * t) + (side * math.cos(b) + up * math.sin(b)) * rr))
                rows.append(row)
            for i in range(5):
                for j in range(4):
                    v = (rows[i][j], rows[i][j + 1], rows[i + 1][j + 1], rows[i + 1][j])
                    f = bm.faces.new(v if not inner else tuple(reversed(v)))
                    for loop in f.loops:
                        loop[uv].uv = (a / 6.283 + (loop.vert.co - Vector(at)).dot(side) * 0.1, (loop.vert.co - Vector(at)).dot(way))
            finish(bm, N, "gore" if inner else col, True)


def blood_vessel():
    N = "blood_vessel"
    way = smooth([(-6.3, 0, -3.5), (-3.6, -0.25, -2.5), (-0.6, 0.1, -0.7), (2.4, 0.2, 1.7), (5.0, 0, 2.9)], 11)
    n = len(way) - 1
    radii = [1.62 - 0.10 * math.sin(i / n * math.pi) + 0.16 * math.sin(i * 0.5) * math.sin(i / n * 3) + 0.18 * max(0, i / n - 0.75) for i in range(n + 1)]
    tube(N, way, radii, "vessel", 26, caps=(False, False), rough=0.10, face=Vector((0.1, -1, 0.15)))
    # strips of membrane that stand away from it
    random.seed(2105)
    for k in range(9):
        i0, l, a = random.randrange(0, n - 14), random.randrange(13, 22), random.uniform(0.9, 5.4) + math.pi / 2
        pts = []
        for i in range(i0, min(n, i0 + l)):
            d = (way[i + 1] - way[i - 1]).normalized()
            s = Vector((0, 1, 0)).cross(d).normalized()
            b = a + (i - i0) * 0.10
            pts.append(way[i] + (s * math.cos(b) + d.cross(s) * math.sin(b)) * radii[i] * (1.02 + 0.03 * math.sin(i * 0.9 + k) + 0.10 * (abs(i - i0 - l / 2) / l * 2) ** 3))
        m = len(pts) - 1
        tube(N, pts, [0.04 + 0.46 * abs(math.sin(math.pi * i / m)) ** 0.7 * (0.8 + 0.2 * math.sin(i * 1.3 + k)) for i in range(m + 1)], "membrane", 8,
             flat=((pts[m // 2] - way[min(n, i0 + m // 2)]).normalized(), 0.24))
    # the cut end: its wall, and dark inside
    d = (way[0] - way[1]).normalized()
    q = d.to_track_quat("Z", "Y").to_matrix().to_4x4()
    r = radii[0]
    place(lathe(N, [(r * 0.98, -0.1), (r * 1.06, 0.22), (r * 0.94, 0.42), (r * 0.70, 0.30), (r * 0.62, -0.9), (0.02, -1.1)], "gore", segs=26, cap=False), T(way[0]) @ q)
    # the torn end
    d = (way[-1] - way[-2]).normalized()
    torn_end(N, way[-1] - d * 0.15, d, radii[-1], "membrane", 13, n=9, long=(0.7, 2.6), spread=0.30)
    q = d.to_track_quat("Z", "Y").to_matrix().to_4x4()
    place(lathe(N, [(radii[-1] * 0.93, 0.0), (radii[-1] * 0.6, -0.7), (0.02, -1.2)], "gore", segs=20, cap=False), T(way[-1]) @ q)
    for i, a, l in ((8, 1.2, 0.5), (20, -1.1, 0.7), (33, 0.4, 0.45)):                                # blood run over it
        s = (way[i] - way[0]).cross(Vector((0, 1, 0))).normalized()
        sphere(N, l, way[i] + Vector((0, -radii[i] * 0.94 * math.cos(a * 0.6), 0)) + s * radii[i] * 0.35 * a, "gore", scale=(1.2, 0.3, 0.6), sub=2)


def worn(N):
    """On an arm of 4 by 4 pixels: its axis is Z, the hand at -6, the shoulder at +6; the vessel lies along the outside (-X)."""
    def on(deg, z, off):
        a = math.radians(deg)
        c, s = math.cos(a), math.sin(a)
        r = 2.27 / (abs(c) ** 5 + abs(s) ** 5) ** 0.2 + off
        return Vector((c * r, s * r, z))
    way = smooth([on(200, 3.2, 0.25), on(196, 1.6, 0.62), on(204, -0.6, 0.72), on(212, -2.8, 0.68), on(216, -4.7, 0.62), on(218, -6.0, 0.75)], 8)
    n = len(way) - 1
    radii = [0.72 + 0.34 * math.sin(math.pi * min(1, i / n * 1.1)) + 0.07 * math.sin(i * 0.8) + 0.16 * max(0, i / n - 0.8) / 0.2 for i in range(n + 1)]
    tube(N, way, radii, "vessel_alive", 18, caps=(True, False), rough=0.12)
    d = (way[-1] - way[-2]).normalized()
    torn_end(N, way[-1] - d * 0.1, d, radii[-1], "vessel_alive", 21, n=6, long=(0.9, 1.7), spread=0.75)
    q = d.to_track_quat("Z", "Y").to_matrix().to_4x4()
    place(lathe(N, [(radii[-1] * 0.94, 0.0), (radii[-1] * 0.6, -0.5), (0.02, -0.8)], "gore", segs=16, cap=False), T(way[-1]) @ q)
    # tendrils round the arm and into it: start (on the vessel), degrees round, where they go in
    for k, (i, a0, turn, z1, r, wave) in enumerate(((2, 200, 250, 4.9, 0.46, 0.5), (3, 200, -300, 4.1, 0.44, 0.45), (1, 200, 120, 5.6, 0.36, 0.3), (1, 200, -90, 5.5, 0.34, 0.4),
                                                  (10, 205, 340, -1.6, 0.40, 0.6), (18, 208, -350, 2.4, 0.42, 0.6), (25, 212, 320, -4.6, 0.36, 0.5), (31, 214, -300, -0.9, 0.34, 0.5),
                                                  (36, 216, 130, -5.6, 0.26, 0.2), (36, 216, -110, -5.4, 0.26, 0.25))):
        z0, pts, radius = way[i].z, [], []
        m = max(10, abs(turn) // 12)
        for j in range(m + 1):
            t = j / m
            pts.append(on(a0 + turn * t, z0 + (z1 - z0) * t + wave * math.sin(t * 8 + k * 2) * math.sin(math.pi * t), 0.28 * (1 - t) + 0.10 if t < 0.93 else -0.25))
            radius.append(r * (1 - 0.62 * t) * (1 + 0.14 * math.sin(j * 1.9 + k)))
        tube(N, pts, radius, "vein", 7, rough=0.15, seed=k)
        sphere(N, r * 0.95, on(a0 + turn * 0.94, z1, 0.0), "vein", scale=(1, 1, 0.75), sub=1)                      # the skin swells where they go in


# ---- Saint Selena's Ashes ---------------------------------------------------------------------------------------------
def bone(N, a, b, r, col, joints=1):
    """Bones end to end from a to b, knuckles between them."""
    a, b = Vector(a), Vector(b)
    d = b - a
    s = d.orthogonal().normalized()
    for k in range(joints):
        p, q = a + d * k / joints, a + d * (k + 1) / joints
        tube(N, [p.lerp(q, t) for t in (0, 0.1, 0.28, 0.5, 0.72, 0.9, 1)], [r * v for v in (1.25, 1.15, 0.80, 0.70, 0.80, 1.15, 1.25)], col, 8)
    for k in range(joints + 1):
        p = a + d * k / joints
        for o in (-1, 1):
            sphere(N, r * 1.05, p + s * r * 0.55 * o, col, sub=1)


def volutes(N, m, w, h, col, r, y=0.0):
    """Scrollwork for a panel w by h: branches that end in curls, the two halves alike."""
    for side in (-1, 1):
        def X(pts):
            return [(side * x, z) for x, z in pts]
        # the great curl, its stem, and the leaf that leaves it
        drawn(N, X(spiral(w * 0.29, -h * 0.02, h * 0.27, -95, 1.35)), r * 1.15, col, m, y)
        drawn(N, X([(w * 0.02, -h * 0.40), (w * 0.12, -h * 0.40), (w * 0.20, -h * 0.34), (w * 0.285, -h * 0.29)]), r * 1.1, col, m, y, n=4)
        drawn(N, X([(w * 0.06, h * 0.10), (w * 0.10, h * 0.28), (w * 0.17, h * 0.40), (w * 0.24, h * 0.37)] + spiral(w * 0.235, h * 0.31, h * 0.075, 60, 1.0, 8)), r, col, m, y, n=2)
        drawn(N, X([(w * 0.44, h * 0.38), (w * 0.40, h * 0.18), (w * 0.43, -h * 0.02), (w * 0.455, -h * 0.20)] + spiral(w * 0.415, -h * 0.25, h * 0.10, 20, -1.1, 8)), r, col, m, y, n=2)
        drawn(N, X(spiral(w * 0.055, -h * 0.25, h * 0.11, 200, -1.15, 10)), r * 0.9, col, m, y)
        drawn(N, X([(w * 0.33, h * 0.42), (w * 0.37, h * 0.33), (w * 0.36, h * 0.25)]), r * 0.8, col, m, y, n=4)
        drawn(N, X([(w * 0.30, -h * 0.41), (w * 0.36, -h * 0.37), (w * 0.40, -h * 0.42)]), r * 0.8, col, m, y, n=4)
    drawn(N, [(0, -h * 0.36), (0, -h * 0.12), (0, h * 0.14)], r * 1.5, col, m, y, taper=(0.2, 1, 0.1), n=4)


def casket(N, is_open, heart=False):
    w, d, z0, top = 6.1, 3.9, -4.6, 0.9                                                                          # half width, half depth, floor, rim
    panel, rib, scroll = ("night_silver", "night_bone", "glow_blue") if is_open else ("silver", "bone", "scroll")
    for s in (-1, 1):
        bevelled(box(N, s * w - 0.28, s * w + 0.28, -d, d, z0, top, panel), 0.05)
        bevelled(box(N, -w, w, s * d - 0.28, s * d + 0.28, z0, top, panel), 0.05)
    box(N, -w, w, -d, d, z0 - 0.3, z0 + 0.3, "black" if is_open else panel)
    # bones for its edges, claws for its feet
    for sx in (-1, 1):
        for sy in (-1, 1):
            x, y = sx * (w + 0.12), sy * (d + 0.12)
            bone(N, (x, y, z0 + 0.2), (x, y, top - 0.1), 0.42, rib, 2)
            tube(N, smooth([(x, y, z0 + 0.3), (x + sx * 0.15, y + sy * 0.15, z0 - 0.5), (x + sx * 0.05, y + sy * 0.05, z0 - 1.5)], 4),
                 [0.55, 0.60, 0.60, 0.55, 0.46, 0.36, 0.25, 0.14, 0.03], rib, 8)
    for s in (-1, 1):
        bone(N, (-w, s * (d + 0.15), top - 0.05), (w, s * (d + 0.15), top - 0.05), 0.33, rib, 3)
        bone(N, (s * (w + 0.15), -d, top - 0.05), (s * (w + 0.15), d, top - 0.05), 0.33, rib, 2)
        bone(N, (-w, s * (d + 0.12), z0 + 0.1), (w, s * (d + 0.12), z0 + 0.1), 0.28, rib, 3)
        bone(N, (s * (w + 0.12), -d, z0 + 0.1), (s * (w + 0.12), d, z0 + 0.1), 0.28, rib, 2)
    mid = (z0 + top) / 2

    def facing(x, y, deg):
        return T((x, y, mid)) @ Matrix.Rotation(math.radians(deg), 4, "Z")
    for m, pw in ((facing(0, -d - 0.30, 0), 2 * w - 1.1), (facing(0, d + 0.30, 180), 2 * w - 1.1), (facing(-w - 0.30, 0, -90), 2 * d - 1.0), (facing(w + 0.30, 0, 90), 2 * d - 1.0)):
        volutes(N, m, pw, 4.5, scroll, 0.15 if is_open else 0.17)
        if not is_open:                                                                                             # the long black inlays
            for x, lean in ((-pw * 0.36, 0.25), (pw * 0.34, -0.2), (pw * 0.41, -0.2)):
                pts = [(x - 0.30, -2.3), (x - 0.07, -0.9), (x - 0.06 + lean * 0.5, 0.9), (x - 0.34 + lean, 2.3), (x + 0.36 + lean, 2.3), (x + 0.07 + lean * 0.5, 0.9),
                       (x + 0.08, -0.9), (x + 0.22, -2.3)]
                place(prism(N, pts, -0.03, 0.04, "black"), m)
    # the clasp: two small horns and a pendant blade
    hook = T((0, -d - 0.42, top - 0.35))
    for s in (-1, 1):
        drawn(N, [(s * x, z) for x, z in [(0, -0.15), (0.45, 0.10), (0.95, -0.05)] + spiral(1.05, 0.18, 0.24, -100, 0.8, 8)], 0.20, rib, hook, n=2, flat=0.9)
    tube(N, [hook @ Vector((0, -0.05, z)) for z in (0.5, 0.2, -0.2, -0.7, -1.2, -1.8)], [0.20, 0.36, 0.30, 0.42, 0.30, 0.02], rib, 8, flat=(Vector((0, 1, 0)), 0.6))

    lid = T((0, 0, top + 0.28)) if not is_open else T((0, d + 0.1, top + 0.25)) @ Rx(-104) @ T((0, -d - 0.1, 0))
    v = [(-w - 0.35, -d - 0.35, 0), (w + 0.35, -d - 0.35, 0), (w + 0.35, d + 0.35, 0), (-w - 0.35, d + 0.35, 0)]
    v += [(x, y, 0.95) for x, y, _ in v] + [(-w + 0.85, -d + 0.85, 2.25), (w - 0.85, -d + 0.85, 2.25), (w - 0.85, d - 0.85, 2.25), (-w + 0.85, d - 0.85, 2.25)]
    bm = bmesh.new()
    b = [bm.verts.new(p) for p in v]
    for lo in (0, 4):
        for i in range(4):
            k = (i + 1) % 4
            bm.faces.new((b[lo + i], b[lo + k], b[lo + 4 + k], b[lo + 4 + i]))
    bm.faces.new(b[8:12])
    bm.faces.new(list(reversed(b[:4])))
    place(bevelled(finish(bm, N, panel), 0.10), lid)
    if is_open:
        place(box(N, -w + 0.2, w - 0.2, -d + 0.2, d - 0.2, -0.05, 0.02, "black"), lid)

    def L(*p):
        return lid @ Vector(p)
    for s in (-1, 1):
        bone(N, L(-w - 0.2, s * (d + 0.3), 0.45), L(w + 0.2, s * (d + 0.3), 0.45), 0.34, rib, 3)
        bone(N, L(s * (w + 0.3), -d - 0.2, 0.45), L(s * (w + 0.3), d + 0.2, 0.45), 0.34, rib, 2)
        bone(N, L(-w + 0.85, s * (d - 0.85), 2.2), L(w - 0.85, s * (d - 0.85), 2.2), 0.22, rib, 3)
        bone(N, L(s * (w - 0.85), -d + 0.85, 2.2), L(s * (w - 0.85), d - 0.85, 2.2), 0.22, rib, 1)
        for t in (-1, 1):
            bone(N, L(s * (w + 0.25), t * (d + 0.25), 0.9), L(s * (w - 0.85), t * (d - 0.85), 2.2), 0.26, rib, 1)
    volutes(N, lid @ T((0, 0, 2.28)) @ Rx(-90), 2 * w - 2.6, 2 * d - 2.4, scroll, 0.14)
    if not is_open:
        return
    # inside: darkness, and what is left of a saint, shining
    random.seed(208)
    bm = bmesh.new()
    nx, ny = 26, 17
    grid = []
    for j in range(ny + 1):
        row = []
        for i in range(nx + 1):
            x, y = -w + 0.3 + (2 * w - 0.6) * i / nx, -d + 0.3 + (2 * d - 0.6) * j / ny
            z = -1.35 + 1.15 * math.exp(-(x * x / 11 + y * y / 5)) + 0.28 * mnoise.noise(Vector((x * 0.9, y * 0.9, 3))) + 0.12 * mnoise.noise(Vector((x * 3, y * 3, 9)))
            row.append(bm.verts.new((x, y, z)))
        grid.append(row)
    for j in range(ny):
        for i in range(nx):
            bm.faces.new((grid[j][i], grid[j][i + 1], grid[j + 1][i + 1], grid[j + 1][i]))
    finish(bm, N, "sand", True)
    for k in range(60):
        x, y = random.uniform(-w + 0.6, w - 0.6), random.uniform(-d + 0.5, d - 0.5)
        up = random.random() ** 2.2 * 5.5
        sphere(N, random.uniform(0.05, 0.13), (x * (1 - up * 0.06), y * (1 - up * 0.08), -0.45 + up), "glow_white" if k % 3 else "glow_blue", sub=1)
    if heart:
        had = set(coll(N).objects)
        bm = bmesh.new()
        for r, at, sc in ((1.85, (0.15, 0, 1.15), (1.0, 0.85, 1.0)), (1.45, (0.75, -0.15, 0.15), (1.0, 0.9, 1.1)), (0.8, (1.15, -0.2, -0.95), (0.9, 0.9, 1.0)),
                          (1.05, (-1.15, 0.1, 2.15), (1.0, 0.9, 1.0)), (0.95, (1.15, 0.2, 2.35), (1.0, 0.9, 0.9))):
            bmesh.ops.create_icosphere(bm, subdivisions=3, radius=r, matrix=T(at) @ Matrix.Diagonal((*sc, 1)))
        o = finish(bm, N, "heart", True)
        r = o.modifiers.new("r", "REMESH")
        r.mode, r.voxel_size, r.use_smooth_shade = "VOXEL", 0.24, True
        sm = o.modifiers.new("s", "SMOOTH")
        sm.iterations = 7
        applied(o)
        tube(N, smooth([(0.1, 0, 2.4), (0.0, 0.1, 3.5), (0.6, 0.1, 4.3), (1.5, 0.15, 4.1)], 4), [0.62] * 8 + [0.56, 0.54, 0.52, 0.50, 0.50], "heart", 12)
        tube(N, smooth([(-0.7, -0.1, 2.5), (-0.8, 0, 3.5), (-1.3, 0.1, 4.2)], 4), [0.46] * 9, "heart_vein", 10)
        tube(N, [(1.2, 0.1, 2.8), (1.6, 0.1, 3.3)], [0.38, 0.36], "heart_vein", 9)
        for k, pts in enumerate((((-0.6, -1.55, 2.0), (0.0, -1.72, 1.2), (0.45, -1.62, 0.2), (0.95, -1.15, -0.9)), ((0.0, -1.72, 1.2), (-0.65, -1.62, 0.7), (-0.9, -1.2, -0.1)),
                                 ((0.3, -1.68, 0.6), (1.1, -1.5, 0.5), (1.8, -0.9, 0.2)), ((0.6, -1.5, 2.1), (1.2, -1.45, 1.4), (1.75, -0.9, 1.1)))):
            line = smooth(pts, 4)
            tube(N, line, [0.14 * (1 - 0.6 * i / (len(line) - 1)) for i in range(len(line))], "fat" if k % 2 else "heart_vein", 5)
        for o in set(coll(N).objects) - had:                                                               # it hangs over the ashes
            place(o, T((0, 0, 1.5)))


# ---- 2-049 --------------------------------------------------------------------------------------------------------------
def wound(N, path, radii, turns, wide, col, off=0.03, lift=0.15, start=0.0, seed=0, squash=1.0):
    """A bandage wound round a limb: every turn lies a little over the last."""
    path = [Vector(p) for p in path]
    lengths = [0.0]
    for a, b in zip(path, path[1:]):
        lengths.append(lengths[-1] + (b - a).length)

    def at(l):
        l = max(0, min(lengths[-1] - 1e-5, l))
        i = max(0, min(len(path) - 2, next(k for k in range(len(lengths)) if lengths[k] > l) - 1))
        t = (l - lengths[i]) / (lengths[i + 1] - lengths[i])
        return path[i].lerp(path[i + 1], t), (path[i + 1] - path[i]).normalized(), radii[i] + (radii[i + 1] - radii[i]) * t
    bm = bmesh.new()
    n = int(turns * 16)
    rows = []
    for i in range(n + 1):
        a = start + i / n * turns * 2 * math.pi
        l = i / n * (lengths[-1] - wide)
        l += 0.10 * wide * math.sin(a * 0.5 + seed) + 0.16 * wide * math.sin(a * 1.0 + seed * 3)
        row = []
        for w, o in ((0, off), (0.5, off + lift * 0.45), (1.0, off + lift), (1.0, off - 0.02)):
            p, d, r = at(l + wide * w)
            s = Vector((0, -1, 0)) - d * d.dot(Vector((0, -1, 0)))
            s = s.normalized() if s.length > 0.2 else d.orthogonal().normalized()
            q = (s * math.cos(a) + d.cross(s) * math.sin(a)) * (r + o)
            q.y *= squash
            row.append(bm.verts.new(p + q))
        rows.append(row)
    for a, b in zip(rows, rows[1:]):
        for k in range(3):
            bm.faces.new((a[k], a[k + 1], b[k + 1], b[k]))
    bm.normal_update()
    if sum(f.normal.dot(f.calc_center_median() - min(path, key=lambda p: (p - f.calc_center_median()).length)) for f in bm.faces) < 0:
        bmesh.ops.reverse_faces(bm, faces=bm.faces)
    return finish(bm, N, col, True)


def antigonus_puppet():
    """After the donghua: a white mask with a clown's paint, a jester's cap of red and blue, a wooden doll in strips of oily cloth. It sits."""
    N = "antigonus_puppet"
    random.seed(2049)

    def limb(points, radii, turns, wide, col="cloth", seed=0):
        pts = smooth(points, 4)
        r = [radii[0] + (radii[1] - radii[0]) * i / (len(pts) - 1) + 0.10 * math.sin(math.pi * i / (len(pts) - 1)) for i in range(len(pts))]
        tube(N, pts, r, "cloth_old", 12)
        wound(N, pts, r, turns, wide, col, seed=seed, start=seed * 1.7)
    # the body, to the neck
    spine = [(0, 0.5, -7.9), (0, 0.5, -6.6), (0, 0.4, -5.2), (0, 0.3, -3.9), (0, 0.25, -2.9), (0, 0.2, -2.1), (0, 0.15, -1.3)]
    wide = [2.15, 2.45, 2.25, 2.35, 2.45, 1.95, 1.15]
    body = smooth(spine, 3)
    r = [wide[min(6, i // 3)] + (wide[min(6, i // 3 + 1)] - wide[min(6, i // 3)]) * (i % 3) / 3 for i in range(len(body))]
    o = tube(N, body, r, "cloth_old", 20)
    for v in o.data.vertices:
        v.co.y = 0.3 + (v.co.y - 0.3) * 0.82
    wound(N, body, r, 5.2, 1.75, "cloth", start=0.6, seed=1, lift=0.20, squash=0.82)
    rod(N, (0, 0.2, -1.9), (0, 0.2, 0.6), 1.15, 1.2, "doll_wood", 16)
    for k in range(2):                                                                                         # the folds of its collar
        arc(N, 1.62 - 0.3 * k, 0.34, 0, 360, "cloth", T((0, 0.15, -1.75 + 0.42 * k)) @ Rx(7 - 9 * k) @ Ry(5 * (1 - 2 * k)), seg=26, rseg=7, sy=0.86)
    # arms and legs, a ball for every joint
    for s in (-1, 1):
        sh, el, wr = Vector((s * 2.55, 0.2, -2.9)), Vector((s * 3.75, -0.5, -5.0)), Vector((s * 2.75, -3.0, -5.15))
        sphere(N, 1.02, sh, "cloth", sub=2)
        limb([sh, sh.lerp(el, 0.5) + Vector((s * 0.1, 0, 0)), el.lerp(sh, 0.22)], (0.86, 0.70), 2.6, 0.85, seed=2 + s)
        sphere(N, 0.70, el, "doll_wood", sub=2)
        limb([el.lerp(wr, 0.20), el.lerp(wr, 0.55), wr], (0.74, 0.58), 2.6, 0.8, "cloth_old" if s > 0 else "cloth", seed=5 + s)
        sphere(N, 0.46, wr.lerp(el, -0.10), "doll_wood", sub=2)
        palm = wr + Vector((-s * 0.20, -0.62, -0.08))
        sphere(N, 0.62, palm, "doll_wood", scale=(0.95, 1.0, 0.55), sub=2)
        for k in range(4):
            a, p = math.radians(-8 + 18 * (k - 1.5)), palm + Vector((0.28 * (k - 1.5), -0.45, 0.02))
            for j, (l, drop) in enumerate(((0.52, -0.06), (0.46, -0.30), (0.34, -0.42))):
                q = p + Vector((math.sin(a) * l, -math.cos(a) * l * (0.95 if j == 0 else 0.72), drop))
                tube(N, [p, p.lerp(q, 0.5), q], [0.17, 0.155, 0.15], "doll_wood", 6)
                sphere(N, 0.185, q, "doll_wood", sub=1)
                p = q
        tube(N, [palm + Vector((-s * 0.45, -0.1, 0)), palm + Vector((-s * 0.85, -0.5, 0.02)), palm + Vector((-s * 0.92, -0.95, -0.12))], [0.2, 0.18, 0.13], "doll_wood", 6)
        hip, knee, foot = Vector((s * 1.35, -0.8, -7.0)), Vector((s * 2.15, -4.1, -5.75)), Vector((s * 2.35, -6.7, -7.0))
        limb([hip, hip.lerp(knee, 0.5), knee.lerp(hip, 0.16)], (1.08, 0.86), 2.6, 1.0, seed=8 + s)
        sphere(N, 0.86, knee, "doll_wood", sub=2)
        limb([knee.lerp(foot, 0.18), knee.lerp(foot, 0.55), foot], (0.84, 0.64), 2.8, 0.9, "cloth" if s > 0 else "cloth_old", seed=11 + s)
        sphere(N, 0.60, foot, "doll_wood", sub=2)
        sphere(N, 0.95, foot + Vector((s * 0.12, -0.55, 0.15)), "doll_wood", scale=(0.78, 0.72, 1.25), sub=2)
    for x, y, z, l in ((1.5, -1.75, -4.6, 1.6), (-1.1, -1.8, -5.9, 1.2), (3.6, -0.9, -3.9, 1.3)):               # ends that came loose
        pts = smooth([(x, y, z), (x + 0.25, y - 0.35, z - l * 0.4), (x - 0.1, y - 0.25, z - l)], 4)
        tube(N, pts, [0.34, 0.36, 0.36, 0.34, 0.34, 0.32, 0.30, 0.22, 0.10], "cloth", 6, flat=(Vector((0, 1, 0)), 0.2))

    had = set(coll(N).objects)
    # ---- the head
    z0 = 2.2
    sphere(N, 2.72, (0, 0.5, z0 + 0.15), "doll_wood", scale=(1.0, 1.0, 1.10), sub=4)
    for s in (-1, 1):
        sphere(N, 0.62, (s * 2.72, 0.45, z0 - 0.55), "doll_wood", scale=(0.55, 0.8, 1.2), sub=2)

    def width(z):
        return 2.82 * (1 + 0.10 * min(0, (z - z0 - 0.35) / 3.45))
    egg = []
    for i in range(48):
        x, v = math.cos(2 * math.pi * i / 48), math.sin(2 * math.pi * i / 48)
        z = z0 + 0.35 + (3.45 if v < 0 else 3.1) * v
        egg.append((width(z) * x, z))

    def deep(x, z):
        u, v = x / width(z), (z - z0 - 0.35) / (3.45 if z < z0 + 0.35 else 3.1)
        return 2.35 * math.sqrt(max(0, 1 - u * u - v * v)) ** 0.92
    front = -0.35

    def at(x, z):
        return front - deep(x, z)
    relief(N, egg, front, "mask", deep, step=0.30, back=front + 0.35)

    def painted_on(pts, col, up, step=0.2):
        return relief(N, pts, 0, col, lambda x, z: -at(x, z) + up, step=step, back=None)

    def oval(cx, cz, a, b, n=18, tilt=0):
        c, s = math.cos(math.radians(tilt)), math.sin(math.radians(tilt))
        return [(cx + a * math.cos(t) * c - b * math.sin(t) * s, cz + a * math.cos(t) * s + b * math.sin(t) * c) for t in (2 * math.pi * i / n for i in range(n))]
    eye = z0 + 0.62
    for s, col in ((-1, "paint_blue"), (1, "paint_orange")):
        x = 1.18 * s
        lozenge = [(x + 0.06 * s, eye + 1.30), (x - 0.66, eye + 0.10), (x - 0.10 * s, eye - 1.18), (x + 0.66, eye - 0.05)]
        edge = []
        for a, b in zip(lozenge, lozenge[1:] + lozenge[:1]):                                                    # its sides bend in a little
            for t in (0, 0.25, 0.5, 0.75):
                k = 1 - 0.10 * math.sin(math.pi * t)
                px, pz = a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t
                edge.append((x + (px - x) * k, eye + (pz - eye) * k))
        painted_on(edge, col, 0.05)
        painted_on(oval(x - 0.10 * s, eye - 1.28, 0.16, 0.17, 12), col, 0.055, 0.1)
        painted_on(oval(x, eye + 0.02, 0.43, 0.62, 20, 8 * -s), "pit", 0.09, 0.16)
        brow = smooth([(x - 0.78 * s, 0, eye + 1.42), (x - 0.15 * s, 0, eye + 1.86), (x + 0.62 * s, 0, eye + 1.50)], 5)
        tube(N, [(p.x, at(p.x, p.z) - 0.02, p.z) for p in brow], [0.22] + [0.29] * 9 + [0.22], "paint_yellow", 8, flat=(Vector((0, 1, 0)), 0.35))
    sphere(N, 0.80, (0, at(0, eye - 1.05) - 0.30, eye - 1.05), "nose", scale=(0.94, 0.95, 1.10), sub=4)
    top = smooth([(-1.72, eye - 1.72, 0), (-1.15, eye - 2.22, 0), (-0.42, eye - 2.46, 0), (-0.20, eye - 2.34, 0), (0, eye - 2.46, 0), (0.20, eye - 2.34, 0), (0.42, eye - 2.46, 0),
                  (1.15, eye - 2.22, 0), (1.72, eye - 1.72, 0)], 3)
    low = smooth([(1.72, eye - 1.72, 0), (1.18, eye - 2.42, 0), (0.45, eye - 2.88, 0), (0, eye - 3.02, 0), (-0.45, eye - 2.88, 0), (-1.18, eye - 2.42, 0), (-1.72, eye - 1.72, 0)], 3)
    painted_on([(p.x, p.y) for p in top[:-1]] + [(p.x, p.y) for p in low[:-1]], "paint_red", 0.06, 0.16)
    line = smooth([(-1.60, 0, eye - 1.86), (-0.7, 0, eye - 2.52), (0, 0, eye - 2.66), (0.7, 0, eye - 2.52), (1.60, 0, eye - 1.86)], 4)
    tube(N, [(p.x, at(p.x, p.z) - 0.065, p.z) for p in line], [0.035] * len(line), "pit", 4)
    # the cap: six points come down over the brow, red and blue, edged with gold
    ax, ay, az = 3.02, 3.0, 3.35
    teeth, per = 6, 12

    def brim(a):
        t = (a / (2 * math.pi) * teeth + 0.5) % 1
        return 0.77 + 0.26 * abs(t - 0.5) * 2 - 0.30 * (1 - math.cos(a))

    def cap(a, e, o=0.0):
        return Vector(((ax + o) * math.cos(e) * math.sin(a), 0.15 - (ay + o) * math.cos(e) * math.cos(a), z0 + 0.35 + (az + o) * math.sin(e)))
    for k in range(teeth):
        angles = [2 * math.pi * (k - 0.5 + i / per) / teeth for i in range(per + 1)]
        bm = bmesh.new()
        grid = [[bm.verts.new(cap(a, brim(a) + (math.pi / 2 - brim(a)) * j / 8)) for j in range(9)] for a in angles]
        for i in range(per):
            for j in range(8):
                bm.faces.new((grid[i][j], grid[i + 1][j], grid[i + 1][j + 1], grid[i][j + 1]))
        bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4)
        finish(bm, N, "hat_red" if k % 2 == 0 else "hat_blue", True)
        tube(N, [cap(a, brim(a), 0.10) for a in angles], [0.17] * (per + 1), "gold_bright", 6)
    # its horns, one colour above and the other below, and their bells
    for path, r0, over, under in (([(-0.6, 0.1, 5.1), (-1.8, -0.4, 6.35), (-3.7, -0.9, 6.15), (-5.0, -1.2, 4.2), (-5.2, -1.25, 2.95)], 1.75, "hat_blue", "hat_red"),
                                  ([(0.7, 0.2, 5.1), (2.1, -0.3, 6.25), (4.1, -0.7, 5.8), (5.4, -0.9, 3.7), (5.5, -0.95, 2.5)], 1.75, "hat_red", "hat_blue"),
                                  ([(-0.4, 1.2, 4.7), (-1.3, 2.4, 5.4), (-2.8, 3.6, 4.9), (-3.5, 4.1, 3.0)], 1.45, "hat_red", "hat_blue"),
                                  ([(0.5, 1.2, 4.7), (1.5, 2.5, 5.5), (3.1, 3.5, 4.9), (3.9, 4.0, 3.0)], 1.45, "hat_blue", "hat_red")):
        pts = smooth([(x, y, z + z0 - 1.9) for x, y, z in path], 6)
        m = len(pts) - 1
        rad = [r0 * (1 - 0.80 * (i / m) ** 0.85) for i in range(m + 1)]
        tube(N, pts, rad, over, 14)
        mid = Vector((path[1][0] * 0.4, path[1][1], z0 + 1.6))
        tube(N, [p + (mid - p).normalized() * rad[i] * 0.30 for i, p in enumerate(pts)], [v * 0.90 for v in rad], under, 14)
        bell = pts[-1] + (pts[-1] - pts[-2]).normalized() * 0.30
        sphere(N, 0.52, bell, "gold_bright", sub=3)
        arc(N, 0.50, 0.07, 0, 360, "gold", T(bell), seg=14, rseg=5)
        rod(N, bell + Vector((-0.28, -0.46, -0.16)), bell + Vector((0.28, -0.46, -0.16)), 0.05, 0.05, "pit", 4)
    # a red curl on one side, a blue ribbon on the other
    tube(N, smooth([(-2.5, -0.5, z0 + 1.0), (-3.4, -0.85, z0 + 0.75), (-4.2, -0.95, z0 + 1.15), (-4.35, -0.95, z0 + 2.2)], 5), [0.50 - 0.0325 * i for i in range(16)], "hat_red", 10)
    for k, (col, dz) in enumerate((("hat_blue", 0.0), ("paint_blue", 0.22))):
        pts = smooth([(2.6, 0.1, z0 - 0.2), (3.4, -0.25, z0 + 0.05), (4.3, -0.2, z0 - 0.75), (5.0, -0.1, z0 - 1.65), (5.9, -0.2, z0 - 1.75)], 5)
        m = len(pts) - 1
        tube(N, [p + Vector((0, -0.10 * k, dz)) for p in pts], [(0.62 if k == 0 else 0.20) * (1 - 0.55 * (i / m) ** 2) for i in range(m)] + [0.05], col, 8,
             flat=(Vector((0.1, 1, 0.1)).normalized(), 0.30))
    for o in set(coll(N).objects) - had:
        o.data.attributes.new("head", "FLOAT", "POINT")
        o.data.attributes["head"].data.foreach_set("value", [1.0] * len(o.data.vertices))
        place(o, T((0, 0, -1)) @ Ry(5) @ T((0, 0, 1)))


# ---- 3-0217 --------------------------------------------------------------------------------------------------------------
def spirit_mirror():
    """After the Hong Kong edition: a tall pointed pane like a shard, dark but for one side, three cracks, a frame of pale acanthus, a draped head at its top."""
    N = "spirit_mirror"
    random.seed(217)
    top, right, corner, foot, left, high = (0.55, 6.1), (2.55, 0.6), (3.95, -3.35), (-0.75, -7.1), (-2.75, -3.9), (-1.75, 3.4)
    pane = [top, (1.55, 3.4), right, corner, (1.8, -5.1), foot, left, (-2.35, 0.2), high]
    prism(N, pane, -0.06, 0.30, "dark_glass")
    prism(N, [(x * 0.99, z * 0.99) for x, z in pane], 0.31, 0.45, "mercury")                                                  # its back
    prism(N, [(0.45, 5.75), (0.95, 4.3), (0.55, 2.6), (-0.65, 0.9), (-1.75, -1.4), (-2.15, 0.2), (-1.65, 3.3)], -0.085, -0.05, "lit_glass")
    for pts in (((2.0, 1.1), (1.15, 0.2), (0.65, 0.45), (0.15, -0.35)), ((-0.35, -6.3), (-0.65, -4.9), (0.35, -3.9), (0.9, -2.4), (0.75, -2.0), (1.25, -0.9)),
                ((-1.75, 3.0), (-0.75, 2.75), (-0.35, 3.3), (0.75, 3.65))):                                                    # three small cracks
        m = len(pts) - 1
        for i in range(m):
            rod(N, (pts[i][0], -0.09, pts[i][1]), (pts[i + 1][0], -0.09, pts[i + 1][1]), 0.055 * (1 - 0.6 * i / m), 0.055 * (1 - 0.6 * (i + 1) / m), "crack", 4)
        x, z = pts[m // 2]
        rod(N, (x, -0.09, z), (x + 0.55, -0.09, z - 0.12), 0.03, 0.01, "crack", 3)
    # the frame: a plain rail along the glass, leaves and curls outside it
    n = len(pane)
    middle = Vector((sum(p[0] for p in pane) / n, 0, sum(p[1] for p in pane) / n))
    for i in range(n):
        a, b = Vector((pane[i][0], 0, pane[i][1])), Vector((pane[(i + 1) % n][0], 0, pane[(i + 1) % n][1]))
        thin = i >= 6                                                                                                        # on the far side there is little of it
        rod(N, a + Vector((0, -0.06, 0)), b + Vector((0, -0.06, 0)), 0.15 if thin else 0.21, 0.15 if thin else 0.21, "argent", 8)
        rod(N, a + Vector((0, 0.16, 0)), b + Vector((0, 0.16, 0)), 0.26 if thin else 0.36, 0.26 if thin else 0.36, "argent_dark", 8)
        sphere(N, 0.20 if thin else 0.30, a + Vector((0, -0.04, 0)), "argent", sub=2)

    def leafy(a, b, r, count, flip=1):
        a, b = Vector((a[0], 0, a[1])), Vector((b[0], 0, b[1]))
        l, d = (b - a).length, (b - a).normalized()
        o = Vector((-d.z, 0, d.x))
        if o.dot(a - middle) < 0:
            o = -o
        m = Matrix(((d.x, 0, o.x, 0), (0, 1, 0, 0), (d.z, 0, o.z, 0), (0, 0, 0, 1)))
        s = l / count
        for k in range(count):
            q = T(a + d * l * ((k + 0.12) / count) + o * 0.16) @ m
            if flip < 0:
                q = q @ T((s * 0.76, 0, 0)) @ Matrix.Diagonal((-1, 1, 1, 1))
            drawn(N, [(0, 0), (s * 0.28, r * 0.42), (s * 0.60, r * 0.66)] + spiral(s * 0.68, r * 0.38, r * 0.30, 80, -1.15, 9), 0.27, "argent", q, y=-0.16, n=2, flat=0.8, segs=7)
            for pts, wide, y, end in (([(s * 0.10, r * 0.05), (s * 0.16, r * 0.62), (s * 0.02, r * 1.10)], 0.29, -0.02, 0.5), ([(s * 0.36, r * 0.40), (s * 0.48, r * 0.92), (s * 0.40, r * 1.30)], 0.26, 0.04, 0.5),
                                      ([(s * 0.88, r * 0.10), (s * 0.96, r * 0.45), (s * 0.84, r * 0.92)], 0.23, 0.0, 0.6)):
                drawn(N, pts, wide, "argent", q, y=y, n=4, flat=0.6, taper=(end, 1.0, 0.05), segs=7)
            sphere(N, 0.19, q @ Vector((s * 0.68, -0.24, r * 0.38)), "argent", sub=1)
            drawn(N, [(s * 0.05, -0.06), (s * 0.30, -0.30), (s * 0.62, -0.24), (s * 0.78, 0.02)], 0.17, "argent", q, y=-0.20, n=3, flat=0.7, taper=(0.3, 1.0, 0.1), segs=7)      # a leaf that lies over the rail
    leafy((1.55, 3.4), right, 1.10, 2)
    leafy(right, corner, 1.30, 2)
    leafy(corner, (1.8, -5.1), 1.45, 1)
    leafy((1.8, -5.1), foot, 1.50, 1, -1)
    leafy(left, foot, 1.20, 2, -1)
    leafy(high, (-2.35, 0.2), 0.62, 3)
    leafy((-2.35, 0.2), left, 0.72, 3)
    leafy(top, (1.55, 3.4), 0.85, 2)
    # the corner's plume, the curl that stands free on the other side, the foot
    for pts, r in (([(3.8, -3.2), (4.5, -2.6), (4.35, -1.6)], 0.32), ([(3.9, -3.3), (5.0, -3.0), (5.5, -3.7)], 0.34), ([(3.8, -3.5), (4.6, -4.1), (4.4, -4.9)], 0.28),
                   ([(-2.7, -4.0), (-3.15, -3.0), (-3.05, -2.2)] + spiral(-3.45, -2.15, 0.42, 10, 1.2, 10), 0.34), ([(-2.75, -3.8), (-3.5, -4.0), (-3.75, -4.7)], 0.25),
                   ([(-0.75, -7.0), (-0.1, -7.5), (0.5, -7.3)] + spiral(0.55, -7.65, 0.36, 80, -1.2, 10), 0.32),
                   ([(-0.8, -7.0), (-1.35, -7.45), (-1.9, -7.3)] + spiral(-1.95, -7.6, 0.32, 100, 1.2, 10), 0.28), ([(-0.75, -6.9), (-0.85, -7.6), (-0.65, -8.2)], 0.36)):
        drawn(N, pts, r, "argent", I, y=-0.10, n=2, flat=0.85, segs=8, taper=(0.8, 1.0, 0.30))
    # the head that leans over it, hair and veil running down behind
    hx, hz = 0.95, 6.85
    sphere(N, 0.74, (hx, -0.20, hz), "argent", scale=(0.95, 0.82, 1.10), sub=3)
    sphere(N, 0.46, (hx + 0.34, -0.20, hz - 0.52), "argent", scale=(0.95, 0.85, 1.05), sub=2)
    tube(N, [(hx + 0.62, -0.20, hz + 0.18), (hx + 0.80, -0.20, hz - 0.08), (hx + 0.90, -0.20, hz - 0.24), (hx + 0.74, -0.20, hz - 0.32)], [0.08, 0.11, 0.13, 0.06], "argent", 7)
    rod(N, (hx + 0.64, -0.45, hz - 0.62), (hx + 0.80, -0.20, hz - 0.60), 0.05, 0.06, "argent_dark", 5)
    for y in (-0.62, 0.22):
        tube(N, [(hx + 0.36, y * 1.02, hz + 0.02), (hx + 0.52, y * 0.95, hz - 0.06), (hx + 0.64, y * 0.8, hz - 0.04)], [0.03, 0.07, 0.03], "argent_dark", 5)
    rod(N, (hx - 0.05, -0.15, hz - 0.5), (0.5, 0.0, 5.6), 0.40, 0.66, "argent", 10)
    for k in range(19):
        a = k / 18
        y = -0.92 + 1.75 * a
        low = math.sin(math.pi * a)
        start = Vector((hx + 0.52 - 0.10 * (k % 3), y * 0.72 - 0.08, hz + 0.02 + 0.78 * low))
        end = Vector((-1.2 - 1.1 * ((k * 5) % 7) / 7, y * 1.15, hz - 1.7 - 1.9 * ((k * 3) % 5) / 5))
        line = smooth([start, start.lerp(end, 0.28) + Vector((-0.10, y * 0.28, 0.62)), start.lerp(end, 0.66) + Vector((-0.20, 0, 0.35 + 0.22 * (k % 2))), end], 4)
        tube(N, line, [0.10, 0.24, 0.30, 0.31, 0.30, 0.28, 0.26, 0.24, 0.21, 0.17, 0.13, 0.08, 0.02], "argent", 7)
    drawn(N, [(1.55, 5.2), (0.6, 5.55), (-0.5, 5.15), (-1.35, 4.6)] + spiral(-1.5, 4.15, 0.42, 80, 1.1, 9), 0.30, "argent", I, y=-0.28, n=2, flat=0.9, segs=8)


def hand(N, m, side, size, arm, curl=0.45):
    """A dead hand, its fingers along +Z of m, its palm to -Y; arm: where the arm below it runs."""
    q = m @ Matrix.Diagonal((size, size, size, 1))
    line = smooth([q @ Vector(p) for p in arm] + [q @ Vector((0, 0, 0))], 4)
    tube(N, line, [size * (0.66 + 0.30 * abs(i / (len(line) - 1) - 0.82)) for i in range(len(line))], "dead_skin", 10, rough=0.12)
    sphere(N, size, q @ Vector((0, 0, 0.85)), "dead_skin", scale=(0.98, 0.5, 1.15), sub=2)
    for k in range(4):
        x, long = 0.48 * (k - 1.5), (0.82, 1.0, 1.05, 0.9)[k]
        p, a = Vector((x, 0, 1.75)), 0.10
        for j, l in enumerate((1.05, 0.85, 0.65)):
            a += curl * (0.5 + 0.5 * j)
            d = Vector((x * 0.28, -math.sin(a), math.cos(a))).normalized() * l * long
            tube(N, [q @ p, q @ (p + d * 0.5), q @ (p + d)], [size * v for v in (0.25 - 0.03 * j, 0.20 - 0.025 * j, 0.23 - 0.04 * j)], "dead_skin", 7)
            sphere(N, size * (0.27 - 0.035 * j), q @ p, "dead_skin", sub=1)
            p = p + d
        rod(N, q @ (p - d * 0.35), q @ (p + d * 0.45), size * 0.15, size * 0.03, "dead_nail", 5)
    p = Vector((-side * 0.75, -0.1, 0.55))
    for j, d in enumerate((Vector((-side * 0.75, -0.35, 0.75)), Vector((-side * 0.25, -0.45, 0.80)))):
        tube(N, [q @ p, q @ (p + d)], [size * (0.30 - 0.05 * j), size * (0.24 - 0.05 * j)], "dead_skin", 7)
        sphere(N, size * 0.25, q @ (p + d), "dead_skin", sub=1)
        p = p + d
    rod(N, q @ p, q @ (p + d * 0.5), size * 0.15, size * 0.03, "dead_nail", 5)


def mirror_shade():
    """What stands behind the mirror on its card: a tall thing under a dark red shroud, nothing in the hood. Half its size in the world."""
    N = "mirror_shade"
    random.seed(21)

    def cloth(rows, closed=False):
        bm = bmesh.new()
        grid = [[bm.verts.new(p) for p in row] for row in rows]
        for a, b in zip(grid, grid[1:]):
            for i in range(len(a) if closed else len(a) - 1):
                k = (i + 1) % len(a)
                bm.faces.new((a[i], a[k], b[k], b[i]))
        finish(bm, N, "shroud", True)
    rows, segs = [], 56
    for j in range(27):
        t = j / 26
        row = []
        for i in range(segs):
            a = 2 * math.pi * i / segs
            n = mnoise.noise(Vector((math.cos(a) * 1.3, math.sin(a) * 1.3, t * 1.6)))
            base = 2.75 - 1.05 * t ** 0.8 + 0.85 * math.exp(-((t - 0.86) / 0.11) ** 2) - 1.2 * max(0, t - 0.93) / 0.07
            wide = base + (math.sin(a * 9 + n * 5 + t * 1.5) * 0.30 + math.sin(a * 17 + n * 9) * 0.12) * (1 - t) ** 0.6 + 0.35 * n * (1 - t)
            hem = (0.9 * mnoise.noise(Vector((math.cos(a) * 3, math.sin(a) * 3, 5))) + 0.55 * math.sin(a * 13)) * max(0, 1 - t * 6)
            row.append((wide * math.sin(a) * 1.12, -wide * math.cos(a) * 0.78 + 0.5 * (1 - t) ** 2, -8 + 13.0 * t + hem))
        rows.append(row)
    cloth(rows, True)
    # the hood, bent forward, and the dark in it

    def hood(deg, e, r=1.75):
        a, c = math.radians(deg), math.cos(e) ** 0.7
        return (r * c * math.sin(a) * 0.94, 0.15 - r * c * math.cos(a) * 1.14 - 0.35 * math.sin(e), 5.75 + 2.0 * math.sin(e) + 0.35 * math.exp(-((deg - 180) / 60) ** 2) * max(0, e))
    levels = [-1.25 + 2.80 * j / 14 for j in range(15)]
    cloth([[hood(46 + 268 * i / 32, e, 1.75 * (1 + 0.06 * math.sin(i * 1.4 + j * 0.6) * math.sin(math.pi * i / 32))) for i in range(33)] for j, e in enumerate(levels)])
    for deg in (46, 314):
        tube(N, [hood(deg, e) for e in levels], [0.19] * 15, "shroud", 7)
    sphere(N, 1.45, (0, 0.05, 5.75), "pit", scale=(0.98, 0.95, 1.22), sub=3)
    for s in (-1, 1):                                                                                                    # cloth hangs from arms that reach out
        sh, el, wr = Vector((s * 2.1, 0.1, 3.6)), Vector((s * 3.7, -1.2, 2.0)), Vector((s * 3.0, -4.2, 2.7))
        line = smooth([sh, el, wr], 6)
        tube(N, line, [1.15, 1.10, 1.05, 1.0, 0.95, 0.95, 0.98, 1.02, 1.05, 1.1, 1.15, 1.2, 1.25], "shroud", 14, caps=(True, False), rough=0.25, seed=s)
        cloth([[p + Vector((0.25 * math.sin(i * 1.7 + j), 0.22 * math.sin(i * 2.3 + j * 0.8), -0.55 - (1.2 + 4.6 * (i / 12) ** 1.2 + 0.7 * math.sin(i * 2.1)) * j / 6)) for j in range(7)]
               for i, p in enumerate(line)])
        hand(N, T(wr + Vector((0, -0.2, 0.1))) @ Rx(82) @ Ry(s * -8), s, 0.62, [(0, 0, -1.6), (0, 0, -0.6)])


def pale_hand():
    """An arm that comes out of the ground and holds on."""
    N = "pale_hand"
    hand(N, T((0.2, -0.4, 1.2)) @ Rx(14) @ Ry(-5), 1, 1.35, [(0.7, 1.6, -7.2), (0.5, 1.2, -5.2), (0.1, 0.5, -2.6)], curl=0.62)


# ---- painting and export --------------------------------------------------------------------------------------------------
def studio():
    """What the metal mirrors while its picture is painted: lit panels in a dim room."""
    world = bpy.data.worlds.new("w")
    world.use_nodes = True
    world.node_tree.nodes["Background"].inputs[0].default_value = (0.30, 0.33, 0.40, 1)
    world.node_tree.nodes["Background"].inputs[1].default_value = 0.75
    scene.world = world
    for nm, at, size, energy, color in (("key", (-14, -26, 24), 16, 9500, (1, 0.96, 0.90)), ("fill", (24, -22, 2), 14, 3200, (0.80, 0.88, 1)),
                                        ("top", (2, 4, 30), 18, 4200, (1, 1, 1)), ("back", (6, 28, 10), 18, 3600, (0.9, 0.95, 1))):
        l = bpy.data.objects.new(nm, bpy.data.lights.new(nm, "AREA"))
        l.data.energy, l.data.size, l.data.color = energy, size, color
        l.location = at
        l.rotation_euler = (-Vector(at)).to_track_quat("-Z", "Y").to_euler()
        scene.collection.objects.link(l)
    scene.render.engine = "CYCLES"
    scene.cycles.device = "CPU"
    scene.cycles.samples = 96
    scene.cycles.use_denoising = False
    scene.view_settings.view_transform = "Standard"


def paint(name):
    """Joins the model's parts into one mesh, lays it out flat and bakes its picture."""
    for n, c in COLLS.items():
        for o in c.objects:
            o.hide_render = n != name
    parts = [o for o in coll(name).objects if o["col"] in MATS and o["col"] not in GLOW]
    rest = [o for o in coll(name).objects if o not in parts]
    for o in coll(name).objects:
        o.data.materials.clear()
        if o["col"] in MATS:
            o.data.materials.append(MATS[o["col"]])
        else:
            o.hide_render = True                                                                  # glass would only take the light away
        if "flow" not in o.data.uv_layers:
            o.data.uv_layers.new(name="flow")
    bpy.ops.object.select_all(action="DESELECT")
    for o in parts:
        o.select_set(True)
    bpy.context.view_layer.objects.active = parts[0]
    bpy.ops.object.join()
    o = bpy.context.view_layer.objects.active
    me = o.data
    me.uv_layers.new(name="bake")
    me.uv_layers.active = me.uv_layers["bake"]
    bpy.ops.object.mode_set(mode="EDIT")
    bpy.ops.mesh.select_all(action="SELECT")
    bpy.ops.uv.smart_project(angle_limit=math.radians(60), island_margin=0.004, area_weight=0.2)
    bpy.ops.uv.select_all(action="SELECT")
    bpy.ops.uv.average_islands_scale()
    bpy.ops.uv.pack_islands(margin=0.005, rotate=True)
    bpy.ops.object.mode_set(mode="OBJECT")
    img = bpy.data.images.new(name, SIZE * 2, SIZE * 2, alpha=False)
    for m in {s.material for s in o.material_slots}:
        t = m.node_tree.nodes.get("target") or m.node_tree.nodes.new("ShaderNodeTexImage")
        t.name = "target"
        t.image = img
        m.node_tree.nodes.active = t
    bpy.ops.object.bake(type="COMBINED", margin=8, margin_type="EXTEND", use_clear=True)
    px = np.array(img.pixels[:], dtype=np.float32).reshape(SIZE * 2, SIZE * 2, 4)[::-1]
    px = px.reshape(SIZE, 2, SIZE, 2, 4).mean(axis=(1, 3))                                          # painted at twice the size, for soft edges
    out = (np.clip(px[:, :, :3], 0, 1) * 255 + 0.5).astype(np.uint8)
    png(os.path.join(TEXTURES, name + ".png"), SIZE, SIZE, lambda x, y: (int(out[y, x, 0]), int(out[y, x, 1]), int(out[y, x, 2]), 255))
    return o, rest


def write(name, painted, rest, shown, extra=None, texture=None, only=None):
    """only: (a number every point has, whether it is set), for a part of a model that shares its picture."""
    verts, uvs, norms, vi, ti, ni, groups = [], [], [], {}, {}, {}, {}

    def idx(table, lst, key):
        if key not in table:
            table[key] = len(lst) + 1
            lst.append(key)
        return table[key]
    for o in [painted] + rest:
        me, col = o.data, o["col"] if o is not painted else None
        me.calc_loop_triangles()
        layer = me.uv_layers["bake" if o is painted else "flow"]
        kind = "painted" if o is painted else "glow" if col in GLOW else "glass"
        quads = groups.setdefault(kind, [])
        loops = []
        for l in me.loops:
            co, n = me.vertices[l.vertex_index].co, me.corner_normals[l.index].vector
            u, v = layer.uv[l.index].vector
            if kind == "glow":
                u, v = (GLOW[col] % 2) * 0.5 + 0.25, 0.75 - (GLOW[col] // 2) * 0.5
            loops.append((idx(vi, verts, (round(co.x / 16 + 0.5, 5), round(co.z / 16 + 0.5, 5), round(-co.y / 16 + 0.5, 5))), idx(ti, uvs, (round(u, 5), round(v, 5))),
                          idx(ni, norms, (round(n.x, 3), round(n.z, 3), round(-n.y, 3)))))
        tris = {}
        for t in me.loop_triangles:
            tris.setdefault(t.polygon_index, []).append(t.loops[:])
        for p in me.polygons:
            if p.area < 1e-6 or only and (me.attributes[only[0]].data[p.vertices[0]].value > 0.5) != only[1]:
                continue
            for f in [list(p.loop_indices)] if p.loop_total <= 4 else tris[p.index]:
                quads.append([loops[i] for i in f])
    with open(os.path.join(MODEL_DIR, name + ".obj"), "w") as fh:
        fh.write("# tensuralotm Sealed Artifact model, generated by blender/remade_artifacts.py\nmtllib %s.mtl\n" % name)
        for p in verts:
            fh.write("v %.5f %.5f %.5f\n" % p)
        for t in uvs:
            fh.write("vt %.5f %.5f\n" % t)
        for n in norms:
            fh.write("vn %.3f %.3f %.3f\n" % n)
        for kind in ("painted", "glow", "glass"):
            if kind in groups:
                fh.write("o %s\nusemtl %s\n" % (kind, kind))
                for f in groups[kind]:
                    fh.write("f " + " ".join("%d/%d/%d" % c for c in f) + "\n")
    with open(os.path.join(MODEL_DIR, name + ".mtl"), "w") as fh:
        for kind, ka, tex in (("painted", 0, texture or name), ("glow", 1, "artifact_glow"), ("glass", 0, "poison_bottle_glass")):
            if kind in groups:
                fh.write("newmtl %s\nKa %d %d %d\nmap_Kd tensuralotm:item/%s\n" % (kind, ka, ka, ka, tex))
    data = {"loader": "neoforge:obj", "model": "tensuralotm:models/artifact/%s.obj" % name, "flip_v": True, "automatic_culling": False, "shade_quads": True,
            "gui_light": "front", "textures": {"particle": "tensuralotm:item/" + (texture or name)}, "display": shown}
    data.update(extra or {})
    with open(os.path.join(ITEM_DIR, name + ".json"), "w") as fh:
        json.dump(data, fh, indent=2)
    return sum(len(g) for g in groups.values())


def preview(name, painted, rest):
    """As the game will show it: the painted picture, lit no further."""
    for o in [painted] + rest:
        kind = "painted" if o is painted else o["col"]
        m = bpy.data.materials.new("p")
        m.use_nodes = True
        t = m.node_tree
        t.nodes.clear()
        out, em = t.nodes.new("ShaderNodeOutputMaterial"), t.nodes.new("ShaderNodeEmission")
        if kind in GLOW:
            em.inputs[0].default_value = (*[v ** 2.2 for v in GLOWS[GLOW[kind]]], 1)
            t.links.new(em.outputs[0], out.inputs[0])
        else:
            tx, uv = t.nodes.new("ShaderNodeTexImage"), t.nodes.new("ShaderNodeUVMap")
            uv.uv_map = "bake" if kind == "painted" else "flow"
            tx.image = bpy.data.images.load(os.path.join(TEXTURES, (name if kind == "painted" else "poison_bottle_glass") + ".png"))
            t.links.new(uv.outputs[0], tx.inputs[0])
            t.links.new(tx.outputs[0], em.inputs[0])
            mx, tr = t.nodes.new("ShaderNodeMixShader"), t.nodes.new("ShaderNodeBsdfTransparent")
            t.links.new(tx.outputs[1], mx.inputs[0])
            t.links.new(tr.outputs[0], mx.inputs[1])
            t.links.new(em.outputs[0], mx.inputs[2])
            t.links.new(mx.outputs[0], out.inputs[0])
        o.data.materials.clear()
        o.data.materials.append(m)
        for p in o.data.polygons:
            p.material_index = 0
        o.hide_render = False
    scene.cycles.samples = 16
    scene.render.resolution_x, scene.render.resolution_y = 700, 700
    for suffix, at in (("", (0, -32, 0)), ("_side", (15, -24, 13))):
        cam.location = Vector(at)
        cam.rotation_euler = (-cam.location).to_track_quat("-Z", "Y").to_euler()
        scene.render.filepath = os.path.join(PREVIEW_DIR, "remade_" + name + suffix + ".png")
        bpy.ops.render.render(write_still=True)
    scene.cycles.samples = 96


def display(gui=(0, 0, 0), gui_scale=1.0, ground=0.45, third=None, first=None, fixed=1.0, gui_at=(0, 0, 0)):
    tr, ta, ts = third or ((35, 0, 0), (0, 2.2, 2.2), 0.5)
    fr, fa, fs = first or ((0, -15, 0), (0, 3.6, -1.0), 0.55)
    t = {"rotation": list(tr), "translation": list(ta), "scale": [ts] * 3}
    f = {"rotation": list(fr), "translation": list(fa), "scale": [fs] * 3}
    return {"gui": {"rotation": list(gui), "translation": list(gui_at), "scale": [gui_scale] * 3}, "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [ground] * 3},
            "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [fixed] * 3}, "thirdperson_righthand": t, "thirdperson_lefthand": t,
            "firstperson_righthand": f, "firstperson_lefthand": f, "head": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0, 0, 0]}}


studio()
cam = bpy.data.objects.new("cam", bpy.data.cameras.new("cam"))
scene.collection.objects.link(cam)
scene.camera = cam
cam.data.lens = 62
png(os.path.join(TEXTURES, "artifact_glow.png"), 16, 16, lambda x, y: tuple(int(255 * v) for v in GLOWS[(y // 8) * 2 + x // 8]) + (255,))
png(os.path.join(TEXTURES, "poison_bottle_glass.png"), 128, 128, glass_at)
CASKET = display((24, -32, 0), 0.92, third=((15, 0, 0), (0, 2.4, 1.6), 0.5), first=((8, -18, 0), (0, 3.2, -0.8), 0.55))
SEEN_THROUGH = {"render_type": "minecraft:translucent"}
BOTTLE = display((12, 0, -24), 1.05, third=((75, 0, 0), (0, 1.2, 2.4), 0.5), first=((0, -15, 0), (0, 3.4, -0.6), 0.55), gui_at=(0.3, -0.4, 0))
NO_HAND = ((0, 0, 0), (0, 0, 0), 0.0)                                                                  # it is drawn on the arm instead
WORK = {
    "sun_emblem": (sun_emblem, display(gui_scale=0.98, ground=0.4, third=((-80, 0, 180), (0, 2.2, 1.4), 0.5), first=((0, -15, 0), (0, 3.6, -1.0), 0.5)), None),
    "sun_brooch": (sun_brooch, display(gui_scale=1.02, ground=0.4, third=((-80, 0, 180), (0, 2.2, 1.4), 0.42), first=((0, -15, 0), (0, 3.6, -1.0), 0.5)), None),
    "poison_bottle": (lambda: poison_bottle("poison_bottle", False), BOTTLE,
                      {**SEEN_THROUGH, "overrides": [{"predicate": {"tensuralotm:open": 1}, "model": "tensuralotm:item/poison_bottle_open"}]}),
    "poison_bottle_open": (lambda: poison_bottle("poison_bottle_open", True), BOTTLE, SEEN_THROUGH),
    "blood_vessel": (blood_vessel, display(gui_scale=1.0), {"overrides": [{"predicate": {"tensuralotm:worn": 1}, "model": "tensuralotm:item/blood_vessel_joined"}]}),
    "blood_vessel_worn": (lambda: worn("blood_vessel_worn"), display(), None),
    "selena_ashes": (lambda: casket("selena_ashes", False), CASKET,
                     {"overrides": [{"predicate": {"tensuralotm:open": 1}, "model": "tensuralotm:item/selena_ashes_open"},
                                    {"predicate": {"tensuralotm:open": 2}, "model": "tensuralotm:item/selena_ashes_heart"}]}),
    "selena_ashes_open": (lambda: casket("selena_ashes_open", True), CASKET, None),
    "selena_ashes_heart": (lambda: casket("selena_ashes_heart", True, True), CASKET, None),
    "antigonus_puppet": (antigonus_puppet, display((8, -20, 0), 0.86, third=((80, 180, 0), (0, 2.2, 3.2), 0.55), first=((0, -22, 0), (0, 3.6, -1.0), 0.55), gui_at=(0, 0.2, 0)), None),
    "spirit_mirror": (spirit_mirror, display((0, 0, -14), 0.95, third=((80, 180, 0), (0, 1.6, 4.4), 0.72), first=((0, -12, 0), (0, 4.4, -1.0), 0.62)), None),
    "mirror_shade": (mirror_shade, display(), None),
    "pale_hand": (pale_hand, display(), None),
}
for name, (build, shown, extra) in WORK.items():
    if ONLY and name not in ONLY:
        continue
    build()
    painted, rest = paint(name)
    print("EXPORTED", name, write(name, painted, rest, shown, extra))
    if name == "antigonus_puppet":                                                                     # set down, its head turns
        for part, head in (("head", True), ("body", False)):
            write(name + "_" + part, painted, rest, shown, texture=name, only=("head", head))
    preview(name, painted, rest)
with open(os.path.join(ITEM_DIR, "blood_vessel.json")) as fh:                                          # grown into an arm, it is not in the hand
    joined = json.load(fh)
joined.pop("overrides")
joined["display"] = display(gui_scale=1.0, third=NO_HAND, first=NO_HAND)
with open(os.path.join(ITEM_DIR, "blood_vessel_joined.json"), "w") as fh:
    json.dump(joined, fh, indent=2)
print("DONE")
