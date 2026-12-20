"""Preview only (not exported): renders LOTMCraft's Fool mythical-creature model (read from the LOTMCraft
sources in _reference, never copied into the bridge) so the Lord of Mysteries additions can be placed on it.
Usage: blender -b --factory-startup --python lotm_form_preview.py -- <fool.json> <texture.png> <out.png> [door]"""
import bpy, json, sys, math
from mathutils import Vector
argv = sys.argv[sys.argv.index("--") + 1:]
src, tex, out = argv[0], argv[1], argv[2]
with_door = len(argv) > 3
bpy.ops.wm.read_factory_settings(use_empty=True)
d = json.load(open(src))
verts, faces, uvs = [], [], []
origins = [b["origin"] for b in d["bones"]]
for q in d["quads"]:
    bone = q[0]; ox, oy, oz = origins[bone]
    base = len(verts)
    for i in range(4):
        x, y, z, u, v = q[2 + i * 5: 7 + i * 5]
        x, y, z = x + ox, y + oy, z + oz
        verts.append((x, -z, y))
        uvs.append((u, 1 - v))
    faces.append(tuple(range(base, base + 4)))
me = bpy.data.meshes.new("form"); me.from_pydata(verts, [], faces); me.update()
uvl = me.uv_layers.new()
for poly in me.polygons:
    for li in poly.loop_indices:
        uvl.data[li].uv = uvs[me.loops[li].vertex_index]
ob = bpy.data.objects.new("form", me); bpy.context.collection.objects.link(ob)
mat = bpy.data.materials.new("m"); mat.use_nodes = True
nt = mat.node_tree; bsdf = nt.nodes["Principled BSDF"]
img = nt.nodes.new("ShaderNodeTexImage"); img.image = bpy.data.images.load(tex); img.interpolation = "Closest"
nt.links.new(img.outputs["Color"], bsdf.inputs["Base Color"]); nt.links.new(img.outputs["Alpha"], bsdf.inputs["Alpha"])
mat.blend_method = "BLEND" if hasattr(mat, "blend_method") else None
me.materials.append(mat)
lo = Vector((min(v[0] for v in verts), min(v[1] for v in verts), min(v[2] for v in verts)))
hi = Vector((max(v[0] for v in verts), max(v[1] for v in verts), max(v[2] for v in verts)))
print("BOUNDS", tuple(round(c, 2) for c in lo), tuple(round(c, 2) for c in hi))
for b in d["bones"]:
    if b["name"] in ("body", "head", "hood_mist", "torso_shell", "left_forearm", "right_forearm", "tentacles", "spirit_worms"):
        print("BONE", b["name"], b["origin"])
def add_obj(path, at, color, strength=4.0, cane_tilt=0.0):
    """One of the bridge's exported OBJs, placed in the form's (Blockbench) space at `at` (pixels, y up)."""
    vs, fs = [], []
    for line in open(path):
        t = line.split()
        if not t: continue
        if t[0] == "v":
            X, Y, Z = map(float, t[1:4])
            bx, by, bz = X * 16, Z * 16, -Y * 16                     # back to authoring space (front -Y, Z up)
            if cane_tilt:
                c, s_ = math.cos(cane_tilt), math.sin(cane_tilt)
                by, bz = by * c - bz * s_, by * s_ + bz * c
            vs.append((bx + at[0], -(by + at[2]), bz + at[1]))     # Blockbench (x, y, z=by) -> preview (x, -z, y)
        elif t[0] == "f":
            fs.append([int(c.split("/")[0]) - 1 for c in t[1:]])
    m = bpy.data.meshes.new(os.path.basename(path)); m.from_pydata(vs, [], fs); m.update()
    o = bpy.data.objects.new(m.name, m); bpy.context.collection.objects.link(o)
    mat = bpy.data.materials.new(m.name); mat.use_nodes = True
    e = mat.node_tree.nodes.new("ShaderNodeEmission"); e.inputs["Color"].default_value = color + (1,); e.inputs["Strength"].default_value = strength
    mat.node_tree.links.new(e.outputs[0], mat.node_tree.nodes["Material Output"].inputs[0]); m.materials.append(mat)

import os
if with_door:
    models = argv[3]
    add_obj(os.path.join(models, "lom_door_glow.obj"), (0, 30.6, -2.15), (0.25, 0.36, 0.9))
    add_obj(os.path.join(models, "door_cane.obj"), (-3.4, 25.2, -2.2), (0.02, 0.03, 0.08), 1.0, math.radians(-10))
    add_obj(os.path.join(models, "door_cane_glow.obj"), (-3.4, 25.2, -2.2), (0.85, 0.95, 1.0), 3.0, math.radians(-10))
c = (lo + hi) / 2; size = max(hi - lo)
for name, off in (("front", Vector((0, -1, 0))), ("side", Vector((1, -0.25, 0)))):
    pass
scene = bpy.context.scene; scene.render.engine = "BLENDER_EEVEE_NEXT" if "BLENDER_EEVEE_NEXT" in [e.identifier for e in bpy.types.RenderSettings.bl_rna.properties["engine"].enum_items] else "BLENDER_EEVEE"
scene.render.resolution_x = 900; scene.render.resolution_y = 900; scene.render.film_transparent = False
world = bpy.data.worlds.new("w"); scene.world = world; world.use_nodes = True
world.node_tree.nodes["Background"].inputs[0].default_value = (0.55, 0.57, 0.62, 1); world.node_tree.nodes["Background"].inputs[1].default_value = 1.2
sun = bpy.data.objects.new("sun", bpy.data.lights.new("sun", "SUN")); sun.data.energy = 3; sun.rotation_euler = (math.radians(50), 0, math.radians(-30)); scene.collection.objects.link(sun)
cam = bpy.data.objects.new("cam", bpy.data.cameras.new("cam")); scene.collection.objects.link(cam); scene.camera = cam
cam.data.type = "ORTHO"; cam.data.ortho_scale = size * 1.15
import os
for name, direction in (("front", Vector((0, 1, 0.15))), ("side", Vector((1, 0.6, 0.15)))):
    cam.location = c + direction.normalized() * size * 3
    cam.rotation_euler = (c - cam.location).to_track_quat("-Z", "Y").to_euler()
    scene.render.filepath = out.replace(".png", "_" + name + ".png")
    bpy.ops.render.render(write_still=True)
print("DONE")
