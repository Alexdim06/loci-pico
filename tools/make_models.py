"""Builds every 3D memory object of the Human Heart room, plus the heart itself, from scratch.
Run: blender -b --factory-startup -P tools/make_models.py -- app/app/src/main/assets/models [preview.png]
Units: each object is scaled so its largest side is 1. Front faces the viewer (-Y in Blender, +Z in glTF)."""
import bpy, math, sys, os
from mathutils import Vector
from math import sin, cos, pi

args = sys.argv[sys.argv.index("--") + 1:]
OUT = os.path.abspath(args[0]); PREVIEW = os.path.abspath(args[1]) if len(args) > 1 else None
os.makedirs(OUT, exist_ok=True)
for o in list(bpy.data.objects): bpy.data.objects.remove(o)

DARK, RED, PINK, SKIN = (.28, .02, .05), (.85, .04, .05), (.95, .35, .42), (.86, .56, .40)
GOLD, WHITE, BLACK, STEEL = (1, .62, .12), (.93, .92, .88), (.03, .03, .05), (.55, .60, .66)
TEAL, BLUE, WOOD, YELLOW = (.05, .45, .45), (.16, .42, .85), (.30, .15, .06), (1, .78, .05)
METAL = {GOLD, STEEL}

def mat(c):
    n = "m_%02x%02x%02x" % tuple(int(x * 255) for x in c)
    m = bpy.data.materials.get(n)
    if m: return m
    m = bpy.data.materials.new(n); m.use_nodes = True
    b = m.node_tree.nodes["Principled BSDF"]
    b.inputs["Base Color"].default_value = (*c, 1)
    b.inputs["Roughness"].default_value = .32 if c in METAL else .5
    b.inputs["Metallic"].default_value = .7 if c in METAL else 0
    return m

def done(c, smooth=True, bevel=0):
    o = bpy.context.object
    if bevel:
        m = o.modifiers.new("b", "BEVEL"); m.width = bevel; m.segments = 3
    bpy.ops.object.convert(target="MESH")
    if smooth: bpy.ops.object.shade_auto_smooth(angle=.7) if hasattr(bpy.ops.object, "shade_auto_smooth") else bpy.ops.object.shade_smooth()
    bpy.ops.object.convert(target="MESH")
    o = bpy.context.object; o.data.materials.clear(); o.data.materials.append(mat(c)); return o

def ball(p, s, c, r=(0, 0, 0)):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=28, ring_count=18, location=p, rotation=r)
    bpy.context.object.scale = s if hasattr(s, "__len__") else (s, s, s); return done(c)
def box(p, s, c, r=(0, 0, 0), bevel=.02):
    bpy.ops.mesh.primitive_cube_add(size=1, location=p, rotation=r); bpy.context.object.scale = s
    bpy.ops.object.transform_apply(location=False, rotation=False); return done(c, bevel=bevel)
def cyl(p, rad, h, c, r=(0, 0, 0), top=None, bevel=.01):
    bpy.ops.mesh.primitive_cone_add(vertices=32, radius1=rad, radius2=rad if top is None else top, depth=h, location=p, rotation=r)
    return done(c, bevel=bevel)
def ring(p, R, r, c, rot=(0, 0, 0)):
    bpy.ops.mesh.primitive_torus_add(major_radius=R, minor_radius=r, major_segments=36, minor_segments=12, location=p, rotation=rot); return done(c)
def tube(pts, rad, c, radii=None):
    cu = bpy.data.curves.new("t", "CURVE"); cu.dimensions = "3D"; cu.bevel_depth = rad; cu.bevel_resolution = 5; cu.resolution_u = 10; cu.use_fill_caps = True
    s = cu.splines.new("NURBS"); s.points.add(len(pts) - 1); s.use_endpoint_u = True; s.order_u = 3
    for i, (q, p) in enumerate(zip(s.points, pts)): q.co = (*p, 1); q.radius = radii[i] if radii else 1
    o = bpy.data.objects.new("t", cu); bpy.context.collection.objects.link(o)
    bpy.ops.object.select_all(action="DESELECT"); o.select_set(True); bpy.context.view_layer.objects.active = o; return done(c)
def slab(poly, th, c, p=(0, 0, 0), rot=(0, 0, 0)):
    """Flat XZ outline with thickness along Y."""
    n = len(poly); me = bpy.data.meshes.new("s")
    v = [(x, -th / 2, z) for x, z in poly] + [(x, th / 2, z) for x, z in poly]
    me.from_pydata(v, [], [tuple(range(n)), tuple(range(2 * n - 1, n - 1, -1))] + [(i, i + n, (i + 1) % n + n, (i + 1) % n) for i in range(n)])
    o = bpy.data.objects.new("s", me); bpy.context.collection.objects.link(o); o.location = p; o.rotation_euler = rot
    bpy.ops.object.select_all(action="DESELECT"); o.select_set(True); bpy.context.view_layer.objects.active = o
    bpy.ops.object.mode_set(mode="EDIT"); bpy.ops.mesh.select_all(action="SELECT"); bpy.ops.mesh.normals_make_consistent(); bpy.ops.object.mode_set(mode="OBJECT")
    return done(c, bevel=.012)

BOLT = [(-.1, 0), (.06, .5), (.28, .5), (.14, .18), (.32, .18), (-.12, -.5), (.0, 0)]

def traveller():
    box((0, .1, .32), (.8, .6, .2), TEAL, bevel=.06); box((0, .42, .62), (.8, .16, .7), TEAL, bevel=.07)
    for s in (-1, 1):
        box((s * .43, .08, .46), (.14, .62, .36), TEAL, bevel=.06); cyl((s * .33, -.1, .11), .035, .22, WOOD)
        tube([(s * .12, 0, .5), (s * .14, -.32, .5), (s * .15, -.42, .1)], .075, BLACK); box((s * .15, -.5, .04), (.12, .24, .08), WOOD, bevel=.03)
    tube([(0, .05, .46), (.02, .16, .72), (.03, .2, .96)], .2, DARK, [1.1, 1.1, .7]); ball((.13, .1, 1.1), .14, SKIN)
    cyl((.18, .09, 1.2), .2, .025, DARK, (0, .5, 0)); cyl((.22, .09, 1.27), .12, .14, DARK, (0, .5, 0), .1)
    tube([(-.16, .12, .88), (-.36, 0, .7), (-.42, -.15, .42)], .065, DARK); tube([(.2, .12, .88), (.38, 0, .72), (.42, -.2, .66)], .065, DARK)
    box((-.72, -.15, .28), (.34, .2, .5), WOOD, bevel=.04); ring((-.72, -.15, .56), .07, .018, GOLD, (pi / 2, 0, 0)); box((-.72, -.15, .28), (.05, .215, .51), GOLD, bevel=.01)

def tricycle():
    for p, R in (((-.55, 0, .3), .28), ((.42, -.3, .22), .2), ((.42, .3, .22), .2)):
        ring(p, R, .05, BLACK, (pi / 2, 0, 0)); cyl(p, .05, .12, GOLD, (pi / 2, 0, 0))
        for k in range(6): a = k * pi / 3; tube([p, (p[0] + R * cos(a), p[1], p[2] + R * sin(a))], .012, STEEL)
    tube([(.42, -.3, .22), (.42, .3, .22)], .03, STEEL); tube([(.42, 0, .24), (.1, 0, .34), (-.3, 0, .62), (-.38, 0, .8)], .045, RED)
    for y in (-.09, .09): tube([(-.55, y, .3), (-.44, y, .72)], .028, RED)
    tube([(-.44, 0, .7), (-.36, 0, 1.02)], .032, STEEL); tube([(-.3, -.3, 1.0), (-.38, -.12, 1.05), (-.38, .12, 1.05), (-.3, .3, 1.0)], .03, STEEL)
    for y in (-.3, .3): ball((-.29, y, 1.0), (.06, .07, .05), RED)
    tube([(.12, 0, .34), (.16, 0, .62)], .03, STEEL); ball((.18, 0, .66), (.2, .14, .06), BLACK)
    for y in (-.13, .13): box((-.55, y, .2 if y < 0 else .4), (.12, .08, .03), GOLD)

def cannon():
    cyl((0, 0, .06), .42, .12, STEEL); cyl((0, 0, .2), .2, .2, DARK); tube([(0, 0, .3), (0, 0, .72)], .13, DARK, [1.25, 1, ]); ring((0, 0, .72), .13, .035, GOLD)
    for s in (-1, 1):
        tube([(0, 0, .72), (s * .02, 0, .95), (s * .13, 0, 1.08)], .035, BLUE); ball((s * .3, 0, 1.36), (.26, .22, .33), PINK); cyl((s * .24, 0, 1.03), .035, .06, PINK, (0, s * .3, 0), .015)
        tube([(s * .24, 0, 1.0), (s * .3, -.05, .8), (s * .24, 0, .62)], .008, WHITE)
        for k in range(3): ball((s * (.07 + .05 * k), -.12 + .1 * k, .86 + .05 * k), .028, BLUE)
    tube([(-.2, 0, .2), (-.5, 0, .1), (-.68, -.12, .1)], .07, DARK)

def fountain():
    cyl((0, 0, .08), .6, .16, STEEL, top=.66); cyl((0, 0, .17), .56, .02, RED); cyl((0, 0, .38), .08, .45, STEEL, top=.06)
    cyl((0, 0, .62), .12, .12, STEEL, top=.36); cyl((0, 0, .685), .33, .02, RED); cyl((0, 0, .8), .04, .22, STEEL)
    for k in range(8):
        a = k * pi / 4; c = DARK if k in (3, 4, 5) else RED
        tube([(0, 0, .9), (.14 * cos(a), .14 * sin(a), 1.06), (.26 * cos(a), .26 * sin(a), .9), (.29 * cos(a), .29 * sin(a), .69)], .022, c)
        tube([(.35 * cos(a + .4), .35 * sin(a + .4), .67), (.46 * cos(a + .4), .46 * sin(a + .4), .5), (.48 * cos(a + .4), .48 * sin(a + .4), .17)], .02, RED)
    for k in range(9): a = k * 2.4; ball((.42 * cos(a), .42 * sin(a), .22 + .03 * (k % 3)), .035 + .012 * (k % 3), WHITE)
    cyl((-.62, -.3, .62), .15, .24, STEEL, (0, 1.9, 0), .15); tube([(-.5, -.28, .58), (-.38, -.22, .45), (-.34, -.2, .18)], .05, DARK)

def mat4():
    box((0, -.1, .03), (1.1, .75, .05), RED, bevel=.02); box((0, -.1, .045), (.98, .63, .05), GOLD, bevel=.01); box((0, -.1, .055), (.92, .57, .05), RED, bevel=.01)
    for s in (-1, 1):
        for q in (0, 1):
            x = s * (.2 + .26 * q); z = .82 + .16 * (1 - q)
            tube([(x, .5, z), (x, .1, z), (x, .02, z - .22)], .075, STEEL); ring((x, .02, z - .22), .075, .022, GOLD)
            tube([(x, .02, z - .24), (x, 0, .4), (x, -.02, .08)], .045, RED); ball((x, -.02, .09), (.12, .1, .03), RED)

def mitre():
    A = [(-.36, 0), (-.42, .5), (-.3, .8), (0, 1.12), (.3, .8), (.42, .5), (.36, 0)]
    slab(A, .06, WHITE, (0, -.17, 0), (.13, 0, 0)); slab(A, .06, WHITE, (0, .17, 0), (-.13, 0, 0))
    for y, r in ((-.21, .13), (.21, -.13)):
        slab([(-.37, .02), (-.385, .16), (.385, .16), (.37, .02)], .03, GOLD, (0, y, 0), (r, 0, 0)); slab([(-.05, .16), (-.05, 1.02), (.05, 1.02), (.05, .16)], .03, GOLD, (0, y, 0), (r, 0, 0)); slab([(-.2, .58), (-.2, .68), (.2, .68), (.2, .58)], .03, GOLD, (0, y, 0), (r, 0, 0))
    bpy.ops.mesh.primitive_cylinder_add(vertices=40, radius=1, depth=.62, location=(0, 0, .31)); bpy.context.object.scale = (.38, .2, 1); done(WHITE)
    ball((0, -.26, .09), .045, RED)
    for s in (-1, 1): slab([(-.06, 0), (-.08, -.42), (.08, -.42), (.06, 0)], .03, GOLD, (s * .16, .24, .06))

def strongman():
    tube([(0, 0, .5), (0, 0, .75), (0, 0, 1.0)], .24, RED, [.75, .95, 1.35]); cyl((0, 0, .47), .17, .1, BLACK)
    for s in (-1, 1):
        ball((s * .14, -.18, .98), (.15, .1, .12), SKIN); tube([(s * .1, 0, .46), (s * .16, -.02, .25), (s * .16, 0, .04)], .1, SKIN, [1.1, .95, .7]); box((s * .16, -.05, .03), (.14, .26, .07), BLACK, bevel=.03)
        ball((s * .33, 0, 1.08), .14, SKIN); tube([(s * .32, 0, 1.08), (s * .5, 0, 1.06), (s * .66, 0, 1.08)], .095, SKIN); ball((s * .5, 0, 1.17), (.15, .12, .13), RED)
        tube([(s * .66, 0, 1.06), (s * .64, 0, 1.25), (s * .55, -.02, 1.42)], .08, SKIN, [1, 1.05, .8]); ball((s * .53, -.02, 1.47), .085, SKIN)
    tube([(0, 0, 1.12), (0, 0, 1.24)], .09, SKIN); ball((0, -.01, 1.36), (.13, .14, .16), SKIN); box((0, -.13, 1.31), (.13, .04, .035), BLACK, bevel=.015)
    tube([(-.75, -.05, 1.5), (-.4, -.1, 1.5), (0, -.05, 1.62), (.4, -.1, 1.5), (.75, -.05, 1.5)], .045, GOLD); cyl((.8, -.05, 1.5), .045, .16, STEEL, (0, pi / 2, 0), .08)

def cane():
    P = [Vector((-.25, 0, z / 10)) for z in range(0, 10)] + [Vector((.05 - .3 * cos(a), 0, .95 + .3 * sin(a))) for a in [i * pi / 9 for i in range(1, 10)]] + [Vector((.35, 0, .85)), Vector((.35, 0, .72))]
    for i in range(len(P) - 1): tube([P[i], (P[i] + P[i + 1]) / 2, P[i + 1]], .1, RED if i % 2 == 0 else WHITE)
    for x, h in ((-.08, .32), (.06, .36), (.2, .32)): tube([(x, 0, 1.2), (x, 0, 1.3), (x + (x - .05) * .5, 0, 1.24 + h)], .038, RED)
    box((-.05, 0, -.03), (.9, .42, .06), BLACK)
    for k in range(5): box((-.4 + k * .18, -.1, .003), (.09, .025, .01), YELLOW, bevel=.001)

def conductor():
    for s in (-1, 1): tube([(s * .09, 0, .5), (s * .1, 0, .08)], .07, BLACK); box((s * .1, -.05, .04), (.12, .24, .07), BLACK, bevel=.03)
    tube([(0, 0, .46), (0, 0, .7), (0, 0, .92)], .17, BLACK, [1, 1.05, 1.1]); slab([(-.07, .56), (-.09, .95), (.09, .95), (.07, .56)], .03, WHITE, (0, -.18, 0))
    for s in (-1, 1): slab([(0, 0), (s * .09, .05), (s * .09, -.05)], .03, RED, (0, -.21, .95))
    ball((0, 0, 1.13), (.13, .13, .15), SKIN); ball((0, .04, 1.2), (.15, .14, .12), WHITE); tube([(-.17, 0, .9), (-.36, -.12, .8), (-.42, -.24, 1.0)], .055, BLACK); ball((-.42, -.25, 1.04), .055, SKIN)
    tube([(.17, 0, .9), (.36, -.08, 1.0), (.44, -.14, 1.2)], .055, BLACK); ball((.45, -.15, 1.24), .055, SKIN)
    slab([(x * .95, z * .95) for x, z in BOLT], .07, YELLOW, (.52, -.16, 1.62), (0, .15, 0)); box((0, 0, -.06), (.8, .6, .12), WOOD, bevel=.03)

def blob(parts, c):
    """Fuse balls and tubes into one organic volume."""
    os_ = [ball(*p[1:], c) if p[0] == "b" else tube(p[1], p[2], c, p[3] if len(p) > 3 else None) for p in parts]
    bpy.ops.object.select_all(action="DESELECT")
    for o in os_: o.select_set(True)
    bpy.context.view_layer.objects.active = os_[0]; bpy.ops.object.join(); o = bpy.context.object
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
    r = o.modifiers.new("r", "REMESH"); r.mode = "VOXEL"; r.voxel_size = .022
    s = o.modifiers.new("s", "SMOOTH"); s.iterations = 8; s.factor = .5
    d = o.modifiers.new("d", "DECIMATE"); d.ratio = .35
    return done(c)

BLUEV, DEEP = (.20, .16, .48), (.30, .10, .42)
# Simplified heart, seen from the front: the patient's right side is on the viewer's left.
HEART = {
    "right_atrium": lambda: blob([("b", (-.34, -.02, .22), (.21, .2, .26)), ("b", (-.2, -.16, .38), (.14, .08, .1)), ("t", [(-.36, .06, .3), (-.34, .08, .62), (-.33, .08, .92)], .085), ("t", [(-.36, .06, .1), (-.35, .08, -.2), (-.34, .08, -.46)], .085)], BLUEV),
    "right_ventricle": lambda: blob([("b", (-.1, -.2, -.12), (.29, .2, .3)), ("b", (.08, -.18, -.36), (.2, .16, .22)), ("b", (-.02, -.2, .16), (.15, .13, .16))], DEEP),
    "left_atrium": lambda: blob([("b", (.16, .22, .28), (.26, .18, .19)), ("b", (.3, .02, .32), (.11, .1, .08)), ("t", [(.3, .24, .34), (.62, .26, .4)], .055), ("t", [(.3, .26, .22), (.62, .3, .22)], .055), ("t", [(.02, .3, .34), (-.2, .4, .38)], .055), ("t", [(.02, .3, .22), (-.2, .4, .2)], .055)], RED),
    "left_ventricle": lambda: blob([("b", (.26, .0, -.1), (.27, .26, .34), (0, -.25, 0)), ("b", (.3, -.02, -.42), (.18, .17, .26), (0, -.3, 0))], RED),
    "aorta": lambda: blob([("t", [(.04, .02, .2), (-.06, -.0, .5), (-.02, .04, .82), (.16, .12, .92), (.3, .22, .8), (.32, .28, .5), (.32, .32, .3)], .095)] + [("t", [(x, y, .84), (x + dx, y, 1.12)], .042) for x, y, dx in ((-.02, .06, -.05), (.1, .1, 0), (.2, .14, .06))], RED),
    "lungs": lambda: blob([("t", [(-.02, -.22, .2), (.06, -.2, .42), (.12, -.06, .6), (.1, .1, .64)], .09), ("t", [(.1, .02, .62), (.34, .06, .62), (.56, .1, .58)], .065), ("t", [(.1, .1, .62), (-.14, .22, .6), (-.52, .24, .56)], .065)], BLUEV),
    "tricuspid": lambda: ring((-.3, -.24, .04), .09, .026, GOLD, (pi / 2, 0, -.5)),
    "mitral": lambda: ring((.4, -.2, .14), .085, .026, GOLD, (pi / 2, 0, .6)),
    "sa_node": lambda: ball((-.36, -.17, .46), .05, YELLOW),
}

def meshes(): return [o for o in bpy.data.objects if o.type == "MESH"]
def join(name):
    bpy.ops.object.select_all(action="DESELECT")
    ms = [o for o in meshes() if not o.get("keep")]
    for o in ms: o.select_set(True)
    bpy.context.view_layer.objects.active = ms[0]
    if len(ms) > 1: bpy.ops.object.join()
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)
    o = bpy.context.object; o.name = name; o["keep"] = 1; return o
def move(o, s, c):
    for v in o.data.vertices: v.co = (v.co - c) * s
def export(o):
    bpy.ops.object.select_all(action="DESELECT"); o.select_set(True); bpy.context.view_layer.objects.active = o
    bpy.ops.export_scene.gltf(filepath=os.path.join(OUT, o.name + ".glb"), export_format="GLB", use_selection=True, export_yup=True)

objs = []
for name, f in {"right_atrium": traveller, "tricuspid": tricycle, "right_ventricle": cannon, "lungs": fountain, "left_atrium": mat4, "mitral": mitre, "left_ventricle": strongman, "aorta": cane, "sa_node": conductor}.items():
    f(); o = join("human_heart_" + name)
    lo = Vector(map(min, zip(*[v.co for v in o.data.vertices]))); hi = Vector(map(max, zip(*[v.co for v in o.data.vertices])))
    move(o, 1 / max(hi - lo), (lo + hi) / 2); export(o); objs.append(o)
parts = []
for name, f in HEART.items():
    f(); o = join("heart_" + name); move(o, 1 / 1.7, Vector((0, 0, .28))); export(o); parts.append(o)
print("TRIS", {o.name: sum(len(p.vertices) - 2 for p in o.data.polygons) for o in objs + parts})

if PREVIEW:
    for i, o in enumerate(objs): o.location = ((i % 5) * 1.25, 0, -(i // 5) * 1.3)
    for o in parts: o.location = (4 * 1.25, 0, -1.3); o.scale = (1.15,) * 3
    sc = bpy.context.scene; cam = bpy.data.objects.new("c", bpy.data.cameras.new("c")); sc.collection.objects.link(cam); sc.camera = cam
    cam.location = (2.5, -9, .8); cam.rotation_euler = (Vector((2.5, 0, -.65)) - cam.location).to_track_quat("-Z", "Y").to_euler(); cam.data.lens = 48
    for p, e in (((-2, -6, 6), 900), ((8, -5, 2), 400)):
        l = bpy.data.objects.new("l", bpy.data.lights.new("l", "AREA")); l.data.energy = e; l.data.size = 4; l.location = p; sc.collection.objects.link(l); l.rotation_euler = (Vector((2.5, 0, -.5)) - l.location).to_track_quat("-Z", "Y").to_euler()
    sc.world = sc.world or bpy.data.worlds.new("w"); sc.world.use_nodes = True; sc.world.node_tree.nodes["Background"].inputs[0].default_value = (.25, .28, .34, 1)
    sc.render.engine = "BLENDER_EEVEE" if "BLENDER_EEVEE" in [e.identifier for e in bpy.types.RenderSettings.bl_rna.properties["engine"].enum_items] else "BLENDER_EEVEE_NEXT"
    sc.render.resolution_x, sc.render.resolution_y = 1600, 760; sc.render.filepath = PREVIEW; sc.view_settings.view_transform = "Standard"; bpy.ops.render.render(write_still=True)
