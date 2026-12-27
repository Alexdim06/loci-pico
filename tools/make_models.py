"""Builds every bundled 3D memory object of all six rooms, eight spare ones for rooms the AI builds, plus the heart itself, from scratch.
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

def ball(p, s, c, r=(0, 0, 0), n=0):
    big = max(s) if hasattr(s, "__len__") else s; n = n or 28 if n or big > .16 else 18 if big > .08 else 10  # small parts stay cheap on a headset
    bpy.ops.mesh.primitive_uv_sphere_add(segments=n, ring_count=n * 2 // 3, location=p, rotation=r)
    bpy.context.object.scale = s if hasattr(s, "__len__") else (s, s, s); return done(c)
def box(p, s, c, r=(0, 0, 0), bevel=.02):
    bpy.ops.mesh.primitive_cube_add(size=1, location=p, rotation=r); bpy.context.object.scale = s
    bpy.ops.object.transform_apply(location=False, rotation=False); return done(c, bevel=bevel)
def cyl(p, rad, h, c, r=(0, 0, 0), top=None, bevel=.01):
    bpy.ops.mesh.primitive_cone_add(vertices=32 if max(rad, top or 0) > .1 else 14, radius1=rad, radius2=rad if top is None else top, depth=h, location=p, rotation=r)
    return done(c, bevel=bevel)
def ring(p, R, r, c, rot=(0, 0, 0)):
    bpy.ops.mesh.primitive_torus_add(major_radius=R, minor_radius=r, major_segments=36, minor_segments=12, location=p, rotation=rot); return done(c)
def tube(pts, rad, c, radii=None):
    cu = bpy.data.curves.new("t", "CURVE"); cu.dimensions = "3D"; cu.bevel_depth = rad; cu.bevel_resolution = 5 if rad > .05 else 2; cu.resolution_u = 10 if len(pts) > 2 and rad > .03 else 5; cu.use_fill_caps = True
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

GREEN, LEAF, LIME, SKY = (.10, .50, .12), (.05, .30, .08), (.42, .78, .16), (.45, .72, .95)
CREAM, PAPER, GREY = (.90, .68, .36), (.90, .80, .58), (.40, .43, .48)

def cone(p, rad, h, c, r=(0, 0, 0)): return cyl(p, rad, h, c, r, 0, 0)
def text(t, p, size, c, th=.02):
    bpy.ops.object.text_add(location=p, rotation=(pi / 2, 0, 0)); d = bpy.context.object.data
    d.body = t; d.size = size; d.extrude = th; d.align_x = "CENTER"; d.align_y = "CENTER"; return done(c, smooth=False)
def drop(p, s, c): ball(p, (s, s, s), c); cone((p[0], p[1], p[2] + s * 1.05), s * .82, s * 1.35, c)
def eyes(p, d, r, angry=True):
    """Two eyes looking at the viewer, centred on p."""
    for s in (-1, 1):
        ball((p[0] + s * d, p[1], p[2]), r, WHITE); ball((p[0] + s * d * .85, p[1] - r * .8, p[2] - r * .1), r * .5, BLACK)
        if angry: box((p[0] + s * d, p[1] - r * .6, p[2] + r * 1.05), (r * 2.4, r * .8, r * .55), BLACK, (0, s * -.45, 0), bevel=.005)
def person(x, y, k, coat, legs, l, r, z=0):
    """Standing figure of height ~1.3k; l and r are hand positions relative to the feet, for unit k."""
    P = lambda a, b, c: (x + a * k, y + b * k, z + c * k)
    for s in (-1, 1): tube([P(s * .1, 0, .5), P(s * .11, 0, .08)], .075 * k, legs); box(P(s * .11, -.05, .04), (.13 * k, .25 * k, .08 * k), BLACK, bevel=.02 * k)
    tube([P(0, 0, .46), P(0, 0, .7), P(0, 0, .93)], .19 * k, coat, [1, 1.05, 1]); ball(P(0, 0, 1.15), (.14 * k, .14 * k, .16 * k), SKIN)
    for s, h in ((-1, l), (1, r)):
        tube([P(s * .18, 0, .9), P((s * .34 + h[0]) / 2, h[1] / 2, (.72 + h[2]) / 2), P(*h)], .06 * k, coat); ball(P(*h), .065 * k, SKIN)
    for s in (-1, 1): ball(P(s * .05, -.13, 1.17), .018 * k, BLACK)
    return P
def germ(p, R, n=22, face=True):
    ball(p, R, LIME)
    for i in range(n):
        z = 1 - 2 * (i + .5) / n; a = i * 2.39996; q = (1 - z * z) ** .5; v = Vector((q * cos(a), q * sin(a), z))
        if face and v.y < -.55 and abs(v.z) < .6: continue
        c = Vector(p); tube([c + v * R * .9, c + v * R * 1.15, c + v * R * 1.3], R * .07, GREEN); ball(c + v * R * 1.34, R * .13, GREEN)
    if face:
        eyes((p[0], p[1] - R * .86, p[2] + R * .22), R * .33, R * .2)
        tube([(p[0] - R * .4, p[1] - R * .88, p[2] - R * .3), (p[0], p[1] - R * 1.02, p[2] - R * .5), (p[0] + R * .4, p[1] - R * .88, p[2] - R * .3)], R * .06, BLACK)
def stack(x, y, z, n, r=.2):
    for i in range(n): cyl((x + .012 * (-1) ** i, y, z + i * .075), r, .06, GREEN if i % 2 else LIME, bevel=.02)
def sun(p, R, n=12):
    ball(p, (R, R * .45, R), YELLOW)
    for i in range(n): a = i * 2 * pi / n; cone((p[0] + R * 1.4 * cos(a), p[1], p[2] + R * 1.4 * sin(a)), R * .17, R * .5, GOLD, (0, pi / 2 - a, 0))

# Photosynthesis
def chef():
    person(-.3, .1, 1, WHITE, GREY, (-.42, -.25, .95), (.4, -.25, .72)); cyl((-.3, .1, 1.36), .13, .14, WHITE)
    for k in range(6): ball((-.3 + .1 * cos(k), .1 + .1 * sin(k), 1.47), .1, WHITE)
    box((.45, 0, .3), (.85, .6, .08), WOOD); [box((.45 + s * .34, q * .2, .13), (.07, .07, .27), WOOD) for s in (-1, 1) for q in (-1, 1)]
    cyl((.45, 0, .45), .3, .22, PINK); cyl((.45, 0, .57), .31, .05, WHITE, bevel=.02); cyl((.45, 0, .67), .2, .16, PINK); cyl((.45, 0, .76), .21, .05, WHITE, bevel=.02)
    for k in range(8): a = k * pi / 4; box((.45 + .25 * cos(a), .25 * sin(a), .62), (.06, .06, .06), WHITE, (0, 0, a), bevel=.008)
    sun((.55, .1, 1.45), .17); [tube([(.55 + x, .1, 1.18), (.5 + x * .6, .03, .84)], .018, YELLOW) for x in (-.1, 0, .1)]
    drop((-.72, -.15, 1.05), .1, BLUE)
def chloro_factory():
    cyl((0, 0, .1), .62, .2, GREEN, top=.7); cyl((0, 0, .21), .64, .03, LIME); ring((0, 0, .2), .68, .05, LEAF)
    stack(-.36, -.2, .27, 5); stack(.08, -.36, .27, 4); stack(.42, -.08, .27, 6, .18)
    box((-.05, .25, .5), (.8, .4, .6), GREEN); [slab([(0, 0), (0, .2), (.26, 0)], .4, LEAF, (-.45 + k * .27, .25, .79)) for k in range(3)]
    cyl((.5, .3, .75), .07, 1.1, STEEL); [ball((.5 + .07 * k, .3, 1.38 + .12 * k), .08 + .025 * k, WHITE) for k in range(3)]
    box((-.1, .08, 1.12), (.8, .04, .42), BLUE, (-.6, 0, 0)); [box((-.1 + x, .055, 1.115), (.012, .04, .42), WHITE, (-.6, 0, 0), .002) for x in (-.2, 0, .2)]; tube([(-.1, .15, .8), (-.1, .13, 1.1)], .03, STEEL)
def green_mirror():
    cyl((0, 0, .75), .44, .06, GREEN, (pi / 2, 0, 0)); ring((0, 0, .75), .46, .055, LEAF, (pi / 2, 0, 0)); tube([(0, 0, .28), (0, 0, -.2)], .06, LEAF, [.8, 1.2]); eyes((0, -.06, .92), .15, .075, False)
    cyl((0, -.05, .6), .17, .05, BLACK, (pi / 2, 0, 0)); ball((0, -.07, .52), (.1, .04, .06), RED)
    for p, c in (((-.07, -.16, .62), RED), ((.08, -.18, .63), BLUE), ((-.3, -.3, .42), BLUE), ((-.46, -.38, .3), RED), ((-.62, -.4, .2), BLUE)):
        ball(p, .07, c); [cone((p[0] + s * .1, p[1], p[2]), .05, .07, c, (0, s * -pi / 2, 0)) for s in (-1, 1)]
    for z in (.95, .72): tube([(.3, -.08, z), (.62, -.3, z + .16)], .03, LIME); cone((.68, -.34, z + .19), .08, .16, LIME, (.3, 1.1, -.5))
def batteries():
    for i in range(3): cyl((0, 0, .06 + i * .12), .72 - .02 * i, .1, (GREEN, LIME, GREEN)[i], bevel=.04)
    for k, x in enumerate((-.42, -.14, .14, .42)):
        cyl((x, -.1, .58), .115, .4, BLACK); cyl((x, -.1, .74), .118, .14, YELLOW); cyl((x, -.1, .8), .05, .06, STEEL); slab([(a * .24, b * .24) for a, b in BOLT], .02, YELLOW, (x, -.225, .54))
    sun((0, .2, 1.45), .2); [tube([(x * .4, .15, 1.18), (x, -.05, .9)], .022, YELLOW) for x in (-.42, -.14, .14, .42)]
def chop():
    for s in (-1, 1):
        o = ball((0, 0, 0), .3, BLUE); [setattr(v.co, "x", max(v.co.x * s, 0) * s) for v in o.data.vertices]; o.location = (s * .16, 0, .32); o.rotation_euler = (0, s * .25, 0)
        for k in range(3): ball((s * (.3 + .13 * k), -.12, .62 + .1 * k), .035, SKY)
    box((0, 0, .86), (.1, .34, .36), SKIN, bevel=.045); [tube([(0, -.13 + .085 * k, .72), (0, -.14 + .09 * k, .5)], .045, SKIN) for k in range(4)]; tube([(0, .05, 1), (.02, .1, 1.35)], .1, WHITE, [.9, 1.3]); ring((.0, .06, 1.03), .1, .03, BLACK)
    ball((.55, 0, 1.2), (.24, .22, .28), RED); cone((.55, 0, .92), .05, .07, RED); tube([(.55, 0, .9), (.5, 0, .7), (.58, 0, .5)], .01, WHITE); text("O2", (.55, -.24, 1.2), .25, WHITE)
def carousel():
    cyl((0, 0, .06), .68, .12, GREEN, bevel=.03); cyl((0, 0, .6), .07, 1.0, GOLD); cone((0, 0, 1.26), .74, .36, RED); ring((0, 0, 1.08), .72, .04, GOLD); ball((0, 0, 1.47), .06, GOLD)
    for k in range(8):
        a = k * pi / 4 + .2; x, y = .52 * cos(a), .52 * sin(a); z = .55 + .12 * (k % 2); cyl((x, y, .6), .018, .98, GOLD); ball((.72 * cos(a), .72 * sin(a), 1.02), .05, WHITE)
        if k % 2: box((x, y, z), (.2, .2, .2), WHITE, (0, 0, a))
        else: ball((x, y, z), .11, GREY); [ball((x + s * .13, y, z), .075, RED) for s in (-1, 1)]
def claw():
    box((0, 0, .25), (.9, .7, .5), RED, bevel=.04); box((0, 0, 1.5), (.9, .7, .16), RED, bevel=.04); [box((s * .41, q * .31, .98), (.05, .05, .95), GOLD) for s in (-1, 1) for q in (-1, 1)]
    box((0, -.36, .25), (.35, .03, .24), BLACK); box((-.28, -.42, .44), (.24, .14, .04), STEEL); tube([(-.3, -.43, .45), (-.3, -.43, .58)], .015, BLACK); ball((-.3, -.43, .6), .04, YELLOW)
    cyl((0, 0, 1.33), .03, .22, STEEL); ball((0, 0, 1.2), .08, STEEL)
    for k in range(3): a = k * 2 * pi / 3 - pi / 2; tube([(.05 * cos(a), .05 * sin(a), 1.18), (.24 * cos(a), .24 * sin(a), 1.03), (.13 * cos(a), .13 * sin(a), .82)], .028, STEEL)
    for p in ((0, 0, .95), (-.24, .1, .6), (.22, -.1, .6), (0, .12, .6), (-.05, -.18, .59)): ball(p, .085, GREY); [ball((p[0] + s * .1, p[1], p[2]), .06, RED) for s in (-1, 1)]
    text("CO2", (0, -.36, 1.5), .14, WHITE)
def leaf_mouths():
    L = [(-.8, .1), (-.55, .42), (-.1, .56), (.35, .42), (.8, .1), (.35, -.16), (-.1, -.26), (-.55, -.14)]; slab([(x, z + .55) for x, z in L], .07, GREEN, (0, .15, 0)); tube([(-1, .1, .62), (-.3, .1, .72), (.8, .1, .66)], .025, LIME)
    for x, z in ((-.42, .86), (.1, .92), (.42, .8), (-.05, .5), (.34, .55)): ring((x, .08, z), .07, .032, PINK, (pi / 2, 0, 0)); cyl((x, .1, z), .06, .02, BLACK, (pi / 2, 0, 0))
    ring((-.35, .05, .52), .13, .055, RED, (pi / 2, 0, 0)); cyl((-.35, .09, .52), .11, .03, BLACK, (pi / 2, 0, 0)); box((-.35, .04, .6), (.14, .03, .04), WHITE, bevel=.01)
    for x in (-.68, -.02): P = person(x, -.18, .62, BLACK, BLACK, (-.16, -.2, .72), (.16, -.2, .66)); box(P(0, -.14, 1.18), (.17, .03, .04), BLACK, bevel=.005); slab([(-.03, .3), (0, .56), (.03, .3)], .02, RED, (x, -.31, .02))

# How Vaccines Work
def villain():
    box((0, .2, .75), (1.1, .1, 1.5), WOOD); box((0, .16, .72), (.78, .08, 1.3), BLACK); box((-.6, -.12, .72), (.07, .7, 1.3), RED, (0, 0, -.35)); ball((-.71, -.38, .7), .045, GOLD)
    germ((.05, -.2, .68), .34); [tube([(.05 + s * .13, -.2, .38), (.05 + s * .16, -.24, .06)], .05, GREEN) for s in (-1, 1)]; [box((.05 + s * .16, -.32, .04), (.13, .24, .07), GREEN, bevel=.03) for s in (-1, 1)]; box((0, -.35, -.01), (1.2, .75, .04), GREY)
def poster():
    box((0, 0, .7), (1, .05, 1.35), PAPER, (0, .04, 0), .015); text("WANTED", (.02, -.04, 1.2), .23, DARK); box((0, -.02, .7), (.74, .04, .7), WHITE, bevel=.01); germ((0, -.05, .7), .21, 18); text("REWARD", (-.08, -.04, .22), .16, DARK)
    ball((0, -.05, 1.4), .055, RED); [box((x, .01, z), (.12, .06, .04), GOLD) for x, z in ((-.46, .05), (.44, .05))]; cyl((.47, -.08, .12), .19, .05, GOLD, (pi / 2, 0, 0)); ring((.47, -.11, .12), .14, .015, WHITE, (pi / 2, 0, 0)); germ((.47, -.12, .12), .07, 10, False)
def dummy():
    cyl((0, 0, .05), .36, .1, WOOD, bevel=.03); cyl((0, 0, .35), .05, .6, STEEL); tube([(0, 0, .5), (0, 0, .8), (0, 0, 1.05)], .23, CREAM, [.8, 1, 1.05]); [ring((0, 0, z), .235, .012, WOOD) for z in (.65, .85)]
    [tube([(s * .2, 0, 1), (s * .45, 0, 1.0), (s * .66, -.03, 1)], .075, CREAM) for s in (-1, 1)]; ring((0, -.23, .8), .11, .022, RED, (pi / 2, 0, 0)); ball((0, -.24, .8), .035, RED)
    cyl((0, 0, 1.14), .07, .2, CREAM); ball((0, .05, 1.34), .19, CREAM); germ((0, -.04, 1.35), .19, 20); tube([(-.2, 0, 1.42), (0, .22, 1.42), (.2, 0, 1.42)], .015, BLACK)
    cyl((.72, -.2, .5), .07, .4, SKY); cyl((.72, -.2, .24), .012, .2, STEEL); cyl((.72, -.2, .76), .02, .16, STEEL); cyl((.72, -.2, .85), .07, .02, STEEL); cyl((.72, -.2, .7), .1, .02, WHITE)
def bouncer():
    [tube([(s * .2, 0, .4), (s * .22, 0, .08)], .13, BLACK) for s in (-1, 1)]; [box((s * .22, -.07, .05), (.2, .34, .1), BLACK, bevel=.03) for s in (-1, 1)]
    ball((0, 0, .72), (.48, .4, .46), GREY); ball((0, -.02, 1.22), (.33, .3, .33), SKIN); cyl((0, -.27, 1.12), .2, .1, BLACK, (pi / 2, 0, 0)); ring((0, -.3, 1.12), .2, .04, RED, (pi / 2, 0, 0)); germ((0, -.42, 1.12), .14, 16, False)
    eyes((0, -.27, 1.38), .1, .05); tube([(-.42, 0, .9), (-.62, -.15, .7), (-.4, -.42, .85)], .1, GREY); ball((-.36, -.45, .88), .1, SKIN); text("STAFF", (0, -.42, .72), .17, YELLOW)
    tube([(.42, 0, .9), (.66, -.05, 1.1), (.68, -.1, 1.38)], .1, GREY); ball((.68, -.1, 1.42), .1, SKIN); cyl((.68, -.12, 1.52), .025, .16, WOOD); cyl((.68, -.12, 1.68), .17, .2, GOLD, top=.07); ball((.68, -.12, 1.57), .04, DARK)
def hooks():
    germ((0, 0, .75), .33, 16)
    for a, y in ((.35, 0), (1.25, 0), (1.9, 0), (2.8, 0), (3.75, 0), (4.71, 0), (5.7, 0)):
        d = Vector((cos(a), y, sin(a))); t = Vector((-sin(a), 0, cos(a))); c = Vector((0, -.05, .75)); m = c + d * .62
        tube([c + d * .95, (c + d * .95 + m) / 2, m], .045, BLUE)
        for s in (-1, 1): e = c + d * .42 + t * s * .17; tube([m, (m + e) / 2 + t * s * .04, e], .04, SKY); ball(e, .05, GOLD)
def general_ninja():
    P = person(-.4, 0, 1, GREEN, GREEN, (-.3, -.15, .75), (.24, -.3, 1.08)); cyl(P(0, 0, 1.31), .15, .08, GREEN, top=.19); box(P(0, -.14, 1.27), (.24, .14, .02), BLACK, bevel=.005); ball(P(0, -.17, 1.32), .03, GOLD); [ball(P(-.08, -.19, .8 - k * .1), .02, GOLD) for k in range(3)]; [box(P(s * .18, 0, .97), (.14, .16, .03), GOLD) for s in (-1, 1)]
    cyl(P(.36, -.36, 1.14), .05, .3, RED, (pi / 2, 0, 1.15), .16)
    P = person(.45, 0, .95, BLACK, BLACK, (-.32, -.2, .85), (.38, -.15, 1.05)); ball(P(0, .01, 1.16), (.16, .15, .18), BLACK); box(P(0, -.12, 1.19), (.2, .06, .07), SKIN, bevel=.02); [ball(P(s * .05, -.16, 1.19), .02, BLACK) for s in (-1, 1)]; ring(P(0, 0, 1.24), .155, .02, RED); tube([P(.1, .12, 1.24), P(.28, .18, 1.2), P(.4, .2, 1.05)], .02, RED); ring(P(0, 0, .55), .18, .025, RED)
    tube([P(.38, -.17, 1.0), P(.4, -.17, 1.15)], .025, RED); box(P(.42, -.17, 1.16), (.14, .06, .025), GOLD); slab([(-.03, 0), (-.02, .55), (.03, .64), (.03, 0)], .015, STEEL, P(.42, -.17, 1.18), (0, .12, 0))
def librarian():
    box((.32, .25, .75), (.95, .3, 1.5), WOOD); [box((.32, .14, .25 + .46 * k), (.85, .12, .38), BLACK, bevel=.01) for k in range(3)]
    for k in range(3):
        for i in range(8):
            if k == 1 and 2 < i < 6: continue
            box((-.03 + i * .1, .08, .22 + .46 * k), (.075, .16, .27 + .04 * (i * 3 % 3)), (RED, BLUE, GOLD, TEAL, LEAF)[(i + k) % 5], bevel=.006)
    box((.37, .04, .72), (.32, .05, .36), GOLD); box((.37, .02, .72), (.26, .05, .3), WHITE); germ((.37, -.02, .72), .085, 14); [cone((.37 + .27 * cos(a), .02, .72 + .27 * sin(a)), .02, .09, YELLOW, (0, pi / 2 - a, 0)) for a in [i * pi / 4 for i in range(8)]]
    P = person(-.4, -.15, 1, BLUE, GREY, (-.25, -.25, .72), (.45, -.05, .8)); ball(P(0, .04, 1.22), (.16, .15, .14), WHITE); ball(P(0, .05, 1.4), .075, WHITE); [ring(P(s * .06, -.15, 1.17), .045, .01, BLACK, (pi / 2, 0, 0)) for s in (-1, 1)]; box(P(-.25, -.3, .76), (.24, .06, .3), RED)
def rocket():
    cyl((0, 0, 1.0), .15, .6, WHITE); cone((0, 0, 1.45), .15, .32, RED); cyl((0, -.13, 1.12), .06, .06, SKY, (pi / 2, 0, 0)); ring((0, -.155, 1.12), .06, .015, STEEL, (pi / 2, 0, 0)); cyl((0, 0, .68), .1, .06, STEEL)
    cyl((0, 0, .42), .19, .42, RED); text("2", (0, -.2, .42), .28, WHITE); [slab([(0, 0), (0, .3), (.2, -.12)], .03, STEEL, (.17 * cos(a), .17 * sin(a), .22), (0, 0, a)) for a in (0, pi / 2, pi, -pi / 2)]
    cyl((0, 0, .18), .1, .08, BLACK, top=.07); cone((0, 0, -.08), .13, .46, GOLD, (pi, 0, 0)); cone((0, 0, -.02), .08, .3, YELLOW, (pi, 0, 0)); [ball((.2 * cos(a), .15 * sin(a), -.3), .13, WHITE) for a in range(6)]
    S = [(-.3, .34), (0, .42), (.3, .34), (.28, 0), (0, -.36), (-.28, 0)]; slab(S, .07, GOLD, (.0, -.02, 1.98)); slab([(x * .82, z * .82) for x, z in S], .09, BLUE, (0, -.02, 1.98)); box((0, -.075, 1.99), (.08, .04, .38), WHITE); box((0, -.075, 2.03), (.32, .04, .08), WHITE)
def sheep(x, y, k, a, z=0):
    d = Vector((cos(a), sin(a), 0)); c = Vector((x, y, z + .3 * k)); n = Vector((-d.y, d.x, 0))
    ball(c, (.2 * k, .2 * k, .17 * k), WHITE); [ball(c + d * .13 * k * cos(q) + n * .13 * k * sin(q) + Vector((0, 0, .06 * k * (1 + i % 2))), .1 * k, WHITE, n=9) for i, q in enumerate([j * pi / 4 for j in range(8)])]
    h = c + d * .27 * k + Vector((0, 0, .13 * k)); ball(h, .095 * k, BLACK); ball(h + Vector((0, 0, .07 * k)), .07 * k, WHITE)
    for s in (-1, 1): ball(h + n * s * .1 * k, .035 * k, BLACK); ball(h + d * .08 * k + n * s * .04 * k, .02 * k, WHITE); [cyl(c + d * q * .1 * k + n * s * .09 * k - Vector((0, 0, .2 * k)), .028 * k, .2 * k, BLACK) for q in (-1, 1)]
def herd():
    cyl((0, 0, -.03), .95, .06, GREEN, bevel=.02)
    for i in range(7):
        a = i * 2 * pi / 7 + pi / 2; b = a + 2 * pi / 7; sheep(.66 * cos(a), .66 * sin(a), 1, a); tube([(.66 * cos(a), .66 * sin(a), .24), (.7 * cos((a + b) / 2), .7 * sin((a + b) / 2), .2), (.66 * cos(b), .66 * sin(b), .24)], .03, BLACK)
    cyl((0, 0, .1), .22, .2, GOLD, bevel=.03); sheep(0, 0, .8, -pi / 2, .2)

# History of Computing. No year, name or number that answers a question is written on an object.
BRASS, GLOW, SCREEN = (.72, .42, .10), (1, .85, .35), (.10, .75, .80)
METAL.add(BRASS)
def gear(p, R, th=.06, c=BRASS, n=12):
    ring(p, R, R * .16, c, (pi / 2, 0, 0)); cyl(p, R * .22, th * 1.4, c, (pi / 2, 0, 0))
    for k in range(4): a = k * pi / 4; box(p, (R * 1.9, th * .6, R * .13), c, (0, a, 0), bevel=.004)
    for k in range(n): a = k * 2 * pi / n; box((p[0] + R * 1.17 * cos(a), p[1], p[2] + R * 1.17 * sin(a)), (R * .24, th, R * .24), c, (0, -a, 0), bevel=.006)
def abacus():
    for s in (-1, 1): box((s * .62, 0, .5), (.1, .16, 1.1), WOOD, bevel=.03)
    for z in (0, 1.02): box((0, 0, z), (1.34, .16, .1), WOOD, bevel=.03)
    for r, k in enumerate((3, 5, 2, 4)):
        z = .2 + r * .22; cyl((0, 0, z), .018, 1.2, STEEL, (0, pi / 2, 0))
        for i in range(6): ball((-.48 + i * .15 if i < k else .48 - (5 - i) * .15, 0, z), (.066, .1, .1), (RED, YELLOW, BLUE, GREEN)[r])
def engine():
    box((0, 0, .1), (1.3, .6, .2), WOOD, bevel=.03); box((-.1, .05, .55), (.9, .4, .75), BRASS, bevel=.03); [cyl((-.38 + .19 * i, -.17, .55), .06, .66, STEEL) for i in range(4)]; [ring((-.38 + .19 * i, -.17, .3 + .125 * j), .063, .014, GOLD) for i in range(4) for j in range(5)]
    gear((.42, -.22, .72), .2); gear((.52, -.22, .36), .13, n=9); cyl((-.35, .1, 1.1), .08, .4, DARK, top=.11); [ball((-.35 + .06 * k, .1, 1.4 + .13 * k), .08 + .03 * k, WHITE) for k in range(3)]
    for k in range(4): box((.72 + .06 * k, -.05, .52 - .05 * k), (.02, .3, .2), PAPER, (0, .35, 0), bevel=.004); [cyl((.735 + .06 * k, -.13 + .08 * j, .53 - .05 * k), .017, .03, BLACK, (0, pi / 2 + .35, 0)) for j in range(3)]
def countess():
    person(-.25, 0, 1, TEAL, TEAL, (-.3, -.15, .75), (.38, -.2, .95)); cone((-.25, 0, .38), .42, .86, TEAL); ring((-.25, 0, .06), .4, .05, WHITE); ball((-.25, .05, 1.21), (.16, .15, .14), WOOD); ball((-.25, .1, 1.37), .09, WOOD); [ball((-.25 + s * .15, 0, 1.1), .045, WOOD) for s in (-1, 1)]; ring((-.25, 0, .97), .1, .03, WHITE)
    box((.5, .1, .7), (.7, .1, .95), BRASS, bevel=.03); [box((.5 + dx, .03, z), (w, .03, .045), GLOW, bevel=.01) for dx, z, w in ((-.1, 1.05, .35), (0, .93, .4), (.05, .81, .3), (-.02, .69, .45), (-.12, .57, .22), (.05, .45, .4))]; tube([(.13, -.2, .97), (.2, -.12, 1.1), (.3, -.02, 1.24)], .022, WHITE, [.4, 1.5, .5])
def tape():
    box((0, .05, .38), (.42, .3, .34), STEEL, bevel=.05); eyes((0, -.1, .44), .09, .06, False); cone((0, -.1, .22), .05, .12, RED, (pi, 0, 0)); [cyl((s * .72, 0, .72), .26, .1, PAPER, (pi / 2, 0, 0)) for s in (-1, 1)]; [ring((s * .72, 0, .72), .27, .03, RED, (pi / 2, 0, 0)) for s in (-1, 1)]; [cyl((s * .72, -.04, .72), .06, .08, BLACK, (pi / 2, 0, 0)) for s in (-1, 1)]
    for i in range(9): box((-.64 + i * .16, -.08, .1), (.15, .16, .025), PAPER, bevel=.004); text("10110101"[i % 8], (-.64 + i * .16, -.165, .16), .13, BLACK)
    [tube([(s * .97, 0, .7), (s * .95, -.04, .3), (s * .7, -.08, .1)], .018, PAPER) for s in (-1, 1)]
def tube_wall():
    box((0, .12, .6), (1.5, .16, 1.2), GREY, bevel=.02); [box((x, .02, .6), (.02, .06, 1.15), STEEL, bevel=.003) for x in (-.5, 0, .5)]
    for i in range(12):
        for j in range(5): ball((-.68 + i * .124, -.02, .28 + j * .2), (.04, .04, .06), GLOW if (i * 3 + j * 5) % 7 else RED); cyl((-.68 + i * .124, .02, .2 + j * .2), .03, .05, BLACK)
    for k in range(4): tube([(-.6 + k * .4, -.03, .1), (-.4 + k * .4, -.16, .02), (-.2 + k * .4, -.03, .1)], .016, (RED, BLUE, YELLOW, BLACK)[k])
def rice_switch():
    box((0, 0, .03), (1.3, .5, .06), WOOD); box((-.12, .1, .42), (.36, .08, .56), WHITE, bevel=.03); box((-.12, .02, .46), (.1, .16, .1), STEEL, (.5, 0, 0)); cyl((-.12, .05, .46), .1, .04, GREY, (pi / 2, 0, 0))
    ball((-.42, -.02, .42), (.1, .09, .2), WHITE); eyes((-.42, -.1, .48), .04, .03); [tube([(-.42 + s * .04, 0, .25), (-.42 + s * .07, 0, .08)], .022, BLACK) for s in (-1, 1)]; tube([(-.34, -.05, .42), (-.24, -.08, .52), (-.14, -.07, .5)], .025, WHITE)
    cyl((.45, 0, .22), .13, .42, SKY, (0, 1.2, 0)); ball((.65, 0, .3), .13, SKY); cyl((.24, 0, .14), .14, .08, BLACK, (0, 1.2, 0)); [tube([(.2, y, .13), (.1, y, .08)], .012, STEEL) for y in (-.07, 0, .07)]; tube([(.32, -.13, .2), (.48, -.14, .27), (.6, -.13, .3)], .02, RED)
def chip_city():
    box((0, 0, .04), (1.1, 1.1, .08), PAPER, bevel=.01); [cyl((-.5 + .125 * i, y, .04), .035, .1, WHITE) for i in range(9) for y in (-.56, .56)]; [cyl((x, -.5 + .125 * i, .04), .035, .1, WHITE) for i in range(9) for x in (-.56, .56)]
    box((0, 0, .11), (.78, .78, .08), BLACK); [box((-.3 + .12 * i, s * .43, .1), (.05, .1, .03), GOLD, bevel=.004) for i in range(6) for s in (-1, 1)]; [box((s * .43, -.3 + .12 * i, .1), (.1, .05, .03), GOLD, bevel=.004) for i in range(6) for s in (-1, 1)]
    for i in range(5):
        for j in range(5): h = .14 + .13 * ((i * 7 + j * 3) % 5) * (1.5 if i == j == 2 else 1); box((-.28 + .14 * i, -.28 + .14 * j, .15 + h / 2), (.1, .1, h), (SCREEN, BLUE, GREY, TEAL)[(i + j * 2) % 4], bevel=.008); box((-.28 + .14 * i, -.335 + .14 * j, .15 + h * .65), (.05, .02, h * .4), GLOW, bevel=.002)
def web():
    c = (0, 0, .7)
    for k in range(8): a = k * pi / 4 + .2; tube([c, (.35 * cos(a), 0, .7 + .35 * sin(a)), (.72 * cos(a), 0, .7 + .72 * sin(a))], .012, SCREEN)
    for R in (.22, .4, .58):
        P = [(R * cos(k * pi / 4 + .2), 0, .7 + R * sin(k * pi / 4 + .2)) for k in range(8)]
        for k in range(8): a, b = P[k], P[(k + 1) % 8]; tube([a, ((a[0] + b[0]) * .46, 0, .7 + (a[2] + b[2] - 1.4) * .46), b], .01, SCREEN)
    for k in range(5):
        a = k * 2 * pi / 5 + pi / 2; x, z = .66 * cos(a), .7 + .66 * sin(a); box((x, -.05, z), (.3, .03, .36), WHITE, bevel=.015); box((x, -.07, z + .13), (.26, .02, .05), (RED, BLUE, GOLD, GREEN, PINK)[k]); [box((x - .02, -.07, z + .05 - .06 * i), (.2, .015, .018), GREY, bevel=.002) for i in range(4)]
    ball((0, -.08, .7), (.1, .08, .12), BLACK); ball((0, -.1, .56), .065, BLACK); [tube([(s * .06, -.08, .7 + dz), (s * .2, -.16, .74 + dz * 2), (s * .28, -.03, .66 + dz * 2.6)], .012, BLACK) for s in (-1, 1) for dz in (-.06, -.02, .03, .07)]
def hungry_phone():
    box((0, 0, .7), (.72, .1, 1.35), BLACK, bevel=.05); box((0, -.045, .7), (.64, .03, 1.2), SCREEN, bevel=.02); eyes((0, -.08, 1.08), .13, .075, False); ball((0, -.05, .6), (.24, .06, .24), BLACK); ring((0, -.07, .6), .235, .025, RED, (pi / 2, 0, 0)); [box((-.1 + .1 * i, -.1, .78), (.08, .03, .08), WHITE, bevel=.01) for i in range(3)]
    box((-.05, -.2, .56), (.2, .14, .16), PAPER, (0, .3, .3)); box((-.05, -.28, .56), (.14, .02, .1), BLACK, (0, .3, .3)); box((.2, -.35, .42), (.24, .13, .15), BLACK, (0, -.4, 0)); cyl((.2, -.43, .42), .05, .05, STEEL, (pi / 2, 0, 0)); gear((-.3, -.38, .34), .12, n=8); box((.42, -.4, .15), (.2, .1, .3), RED, (0, .3, 0)); cyl((.42, -.46, .2), .05, .03, WHITE, (pi / 2, 0, 0))

# The First 10 Elements
def baby_sun(): sun((0, 0, .5), .36, 14); eyes((0, -.15, .58), .12, .065, False); tube([(-.14, -.17, .4), (0, -.2, .32), (.14, -.17, .4)], .022, RED); [ball((s * .24, -.13, .44), .05, PINK) for s in (-1, 1)]
def squeaky():
    for i, (x, z, c) in enumerate(((-.36, 1.15, RED), (0, 1.38, YELLOW), (.36, 1.15, BLUE), (-.16, .95, GREEN), (.18, .92, PINK))):
        ball((x, .05 * (i % 2), z), (.2, .2, .25), c); cone((x, .05 * (i % 2), z - .25), .04, .06, c); tube([(x, .05 * (i % 2), z - .27), (x * .5, 0, .6), (0, 0, .3)], .009, WHITE); eyes((x, .05 * (i % 2) - .18, z + .05), .06, .04, False); ball((x, .05 * (i % 2) - .19, z - .07), (.05, .03, .06), BLACK)
    ball((0, 0, .18), (.15, .13, .16), WOOD); ball((0, -.03, .38), .12, WOOD); eyes((0, -.12, .41), .05, .03, False); [ball((s * .09, 0, .48), .04, WOOD) for s in (-1, 1)]; box((0, -.15, .32), (.05, .02, .05), WHITE, bevel=.005)
def feather_battery():
    box((0, 0, .75), (.42, .12, .7), BLACK, (0, .25, 0), .04); box((.09, 0, 1.12), (.16, .08, .06), STEEL, (0, .25, 0)); box((-.02, -.055, .68), (.34, .03, .46), LIME, (0, .25, 0), .02); slab([(a * .34, b * .34) for a, b in BOLT], .02, WHITE, (-.02, -.08, .68), (0, .25, 0))
    for s in (-1, 1):
        for k in range(5): tube([(s * .2, .02, .75), (s * (.5 - .03 * k), .05, 1.0 - .1 * k), (s * (.82 - .08 * k), .05, 1.12 - .2 * k)], .05, WHITE, [.7, 1.2, .4])
    tube([(-.35, -.1, .12), (0, -.12, .2), (.4, -.1, .1)], .05, SKY, [.3, 1.4, .3]); tube([(-.45, -.1, .1), (0, -.13, .2), (.5, -.1, .08)], .01, BLUE)
def telescope():
    for q, r in [(q, r) for q in range(-2, 3) for r in range(-2, 3) if abs(q + r) <= 2 and (q, r) != (0, 0)]:
        bpy.ops.mesh.primitive_cylinder_add(vertices=6, radius=.155, depth=.05, location=(.24 * (q + r / 2) * 1.12, 0, .9 + .235 * r), rotation=(pi / 2, 0, 0)); done(GOLD, smooth=False, bevel=.01)
    ball((0, -.02, .9), .07, BLACK); [tube([(x, 0, z), (x * .5, -.3, .9 + (z - .9) * .5), (0, -.6, .9)], .016, BLACK) for x, z in ((0, 1.45), (-.45, .5), (.45, .5))]; cyl((0, -.6, .9), .09, .04, GOLD, (pi / 2, 0, 0))
    for k in range(4): slab([(-.75 + .05 * k, 0), (0, .14), (.75 - .05 * k, 0), (0, -.14)], .015, (PINK, STEEL)[k % 2], (0, 0, .2 - .05 * k), (pi / 2 - .3, 0, 0))
    tube([(0, .05, .24), (0, .08, .6)], .05, STEEL)
def oven():
    box((0, .2, .6), (1.1, .5, 1.2), STEEL, bevel=.03); box((0, -.04, .55), (.86, .04, .6), BLACK); [cone((-.32 + .16 * i, -.05, .42 + .04 * (i % 2)), .09, .34 + .1 * (i % 2), (RED, GOLD, YELLOW)[i % 3]) for i in range(5)]; [cyl((-.36 + .18 * i, -.06, 1.05), .045, .05, RED, (pi / 2, 0, 0)) for i in range(5)]; box((0, -.3, .2), (.9, .5, .05), STEEL)
    box((0, -.36, .34), (.62, .32, .2), SKY, bevel=.05); box((0, -.36, .44), (.54, .24, .04), YELLOW, bevel=.015); [box((s * .36, -.36, .4), (.14, .16, .04), SKY, bevel=.015) for s in (-1, 1)]; [ball((x, -.36 + y, .47), .035, RED) for x, y in ((-.15, .03), (0, -.05), (.16, .04))]
def pencil():
    d = .5; r = (0, -d, 0); D = Vector((-sin(d), 0, cos(d)))
    at = lambda t: tuple(Vector((.1, 0, .7)) + D * t)
    bpy.ops.mesh.primitive_cylinder_add(vertices=6, radius=.12, depth=.9, location=at(.1), rotation=r); done(YELLOW, smooth=False, bevel=.01); cyl(at(.6), .125, .1, STEEL, r); cyl(at(.7), .12, .13, PINK, r); cyl(at(-.45), .05, .22, CREAM, r, .12); cyl(at(-.6), .02, .1, BLACK, r, .05)
    x, y, z = at(-.72); bpy.ops.mesh.primitive_cone_add(vertices=8, radius1=0, radius2=.27, depth=.3, location=(x, y, z - .12)); done(SKY, smooth=False); bpy.ops.mesh.primitive_cone_add(vertices=8, radius1=.27, radius2=.16, depth=.1, location=(x, y, z + .08)); done(WHITE, smooth=False)
    for dx, dz in ((-.4, .1), (.38, -.12), (-.3, -.35)): [box((x + dx, -.1, z + dz), (.16, .02, .02) if k else (.02, .02, .16), GLOW, bevel=.004) for k in (0, 1)]
def cauldron():
    ball((0, 0, .42), (.42, .4, .36), BLACK); ring((0, 0, .7), .33, .05, GREY); [tube([(.25 * cos(a), .25 * sin(a), .2), (.32 * cos(a), .32 * sin(a), 0)], .045, BLACK) for a in (.5, 2.6, 4.7)]
    [ball((.2 * cos(k * 2.4), .16 * sin(k * 2.4), .76 + .035 * k), .15 - .006 * k, WHITE if k % 3 else SKY) for k in range(10)]; [ball((s * (.4 + .05 * k), -.22, .62 - .2 * k), .12 + .02 * k, SKY if k % 2 else WHITE) for s in (-1, 1) for k in range(3)]
    for x, z in ((-.55, 1.05), (.55, 1.15), (.0, 1.4)): [tube([(x - .1 * cos(a), -.1, z - .1 * sin(a)), (x + .1 * cos(a), -.1, z + .1 * sin(a))], .012, SCREEN) for a in (0, pi / 3, 2 * pi / 3)]
def candle():
    cyl((0, 0, .04), .36, .06, GOLD, bevel=.02); ring((.4, 0, .06), .08, .02, GOLD, (pi / 2, 0, 0)); cyl((0, 0, .32), .15, .52, WHITE); tube([(.12, -.08, .56), (.15, -.1, .45), (.15, -.1, .36)], .035, WHITE); cyl((0, 0, .61), .012, .1, BLACK)
    ball((0, 0, .8), (.13, .1, .15), GOLD); cone((0, 0, 1.0), .11, .3, GOLD); ball((0, -.06, .76), (.07, .06, .09), YELLOW)
    for s in (-1, 1): ball((s * .26, 0, .88), (.14, .1, .22), PINK); ball((s * .3, -.02, .74), (.16, .1, .14), PINK); tube([(0, 0, 1.18), (s * .1, 0, 1.12), (s * .22, 0, .98)], .025, SKY)
    [tube([(s * .5, -.05, .8 + .14 * k), (s * .6, -.05, .84 + .14 * k), (s * .72, -.05, .8 + .14 * k)], .016, SKY) for s in (-1, 1) for k in range(2)]
def toothpaste():
    slab([(-.6, -.2), (-.6, .2), (.15, .15), (.15, -.15)], .22, WHITE, (0, 0, .35), (0, -.35, 0)); box((-.59, 0, .15), (.08, .3, .46), BLUE, (0, -.35, 0)); box((-.2, -.12, .29), (.4, .03, .12), BLUE, (0, -.35, 0)); cyl((.2, 0, .43), .08, .14, RED, (0, pi / 2 - .35, 0)); tube([(.28, 0, .45), (.36, 0, .5), (.42, 0, .56)], .045, SKY)
    for x, z, R, c in ((.62, 1.0, .24, RED), (.3, 1.2, .17, YELLOW), (.95, .75, .17, PINK)): [tube([(x + R * .3 * cos(k * pi / 5), 0, z + R * .3 * sin(k * pi / 5)), (x + R * cos(k * pi / 5), 0, z + R * sin(k * pi / 5))], .014, c) for k in range(10)]; [ball((x + R * 1.1 * cos(k * pi / 5), 0, z + R * 1.1 * sin(k * pi / 5)), .025, GLOW) for k in range(10)]
def neon_sign():
    NEON = (1, .22, .04); box((0, .06, .5), (1.4, .06, .64), BLACK, bevel=.05); text("OPEN", (0, -.02, .5), .42, NEON, .03)
    tube([(-.6, 0, .25), (.6, 0, .25)], .02, NEON); tube([(-.6, 0, .75), (.6, 0, .75)], .02, NEON); [tube([(s * .6, 0, .25), (s * .66, 0, .5), (s * .6, 0, .75)], .02, NEON) for s in (-1, 1)]; [tube([(s * .5, .06, .8), (s * .3, .06, 1.02), (0, .06, 1.15)], .012, STEEL) for s in (-1, 1)]; ball((0, .06, 1.16), .035, STEEL)

# Basic Spanish Greetings. No Spanish answer is written on an object.
def hand(p, k, c, fingers=4, cuff=BLUE):
    P = lambda x, z: (p[0] + x * k, p[1], p[2] + z * k); box(P(0, 0), (.46 * k, .16 * k, .46 * k), c, bevel=.08 * k)
    for i in range(fingers): x = -.17 + .115 * i; h = (.44, .52, .49, .38)[i]; tube([P(x, .15), P(x * 1.25, .2 + h / 2), P(x * 1.5, .2 + h)], .06 * k, c)
    tube([P(.18, -.1), P(.36, .05), P(.42, .22)], .065 * k, c); cyl(P(0, -.32), .2 * k, .22 * k, cuff)
def wave():
    hand((0, 0, .5), 1, SKIN); [tube([(s * .62, 0, .75), (s * .72, 0, .95), (s * .66, 0, 1.15)], .022, YELLOW) for s in (-1, 1)]
    text("H", (0, -.1, .5), .3, WHITE); tube([(-.15, -.14, .38), (.15, -.14, .62)], .025, RED)
def rooster():
    ball((0, .12, .2), (.5, .3, .5), GOLD); [cone((.68 * cos(a), .12, .2 + .68 * sin(a)), .06, .2, YELLOW, (0, pi / 2 - a, 0)) for a in [pi * k / 8 for k in range(1, 8)]]; box((0, 0, .02), (1.4, .7, .34), GREEN, bevel=.08)
    [tube([(s * .06, -.1, .85), (s * .07, -.12, .66)], .02, YELLOW) for s in (-1, 1)]; ball((0, -.1, 1.0), (.26, .17, .2), WHITE); tube([(.14, -.1, 1.05), (.22, -.1, 1.22), (.24, -.1, 1.36)], .1, WHITE, [1.3, 1, .9]); ball((.25, -.1, 1.4), .1, WHITE); cone((.38, -.1, 1.44), .05, .16, YELLOW, (0, 1.2, 0)); cone((.37, -.1, 1.36), .035, .12, YELLOW, (0, 1.9, 0)); ball((.29, -.19, 1.43), .02, BLACK)
    [ball((.17 + .06 * k, -.1, 1.51 + .015 * (k % 2)), .045, RED) for k in range(3)]; ball((.31, -.12, 1.29), (.03, .03, .06), RED); [tube([(-.2, -.1, 1.02), (-.4, -.1, 1.3 - .1 * k), (-.5 - .02 * k, -.1, 1.08 - .12 * k)], .04, (RED, TEAL, DARK)[k]) for k in range(3)]; ball((-.02, -.25, 1.0), (.15, .05, .1), RED)
def siesta():
    sun((0, 0, .85), .32, 12); [box((s * .13, -.16, .9), (.21, .05, .13), BLACK, bevel=.03) for s in (-1, 1)]; box((0, -.16, .94), (.12, .04, .03), BLACK, bevel=.008); tube([(-.1, -.17, .73), (0, -.2, .69), (.12, -.17, .75)], .02, RED)
    tube([(-.85, 0, .7), (-.4, -.05, .33), (0, -.05, .25), (.4, -.05, .33), (.85, 0, .7)], .13, RED, [.3, 1, 1.2, 1, .3]); tube([(-.8, -.1, .64), (0, -.18, .27), (.8, -.1, .64)], .025, WHITE)
    [tube([(s * .85, 0, .7), (s * .92, 0, .95)], .012, WHITE) for s in (-1, 1)]; [tube([(s * .95, .05, 0), (s * .92, .05, .6), (s * .96, .05, 1.2)], .05, WOOD) for s in (-1, 1)]; [tube([(s * .96, .05, 1.2), (s * (.96 + .17 * cos(a)), .05 + .1 * sin(a), 1.32), (s * .96 + .3 * cos(a), .05 + .2 * sin(a), 1.15)], .035, GREEN) for s in (-1, 1) for a in [k * 2 * pi / 6 for k in range(6)]]
def moon():
    N = 20; A = [(.5 * cos(a), .5 * sin(a)) for a in [pi / 2 + .25 + k * (pi + .9) / N - .7 for k in range(N + 1)]]; B = [(.2 + .42 * cos(a), .42 * sin(a)) for a in [pi / 2 + .25 + k * (pi + .55) / N - .5 for k in range(N + 1)]]
    slab(A + B[::-1], .22, GLOW, (0, 0, .7)); ball((-.26, -.12, .78), (.045, .02, .012), BLACK); tube([(-.3, -.12, .52), (-.2, -.13, .48), (-.13, -.12, .53)], .015, RED); ball((-.2, -.11, .64), .04, GOLD)
    tube([(-.18, 0, 1.12), (.1, 0, 1.42), (.42, 0, 1.2)], .17, BLUE, [1.35, .9, .25]); ball((.44, 0, 1.17), .065, WHITE); ring((-.2, 0, 1.1), .22, .045, WHITE, (0, .45, 0)); box((-.2, 0, .24), (.5, .3, .3), BLUE, bevel=.1); [ball((-.35 + .15 * k, -.15, .27 + .05 * (k % 2)), .025, YELLOW) for k in range(3)]
    for x, z, k in ((.45, .85, 1), (.55, .45, .7), (.3, .6, .5)): slab([(.09 * k * (1 if i % 2 == 0 else .42) * cos(i * pi / 5 + pi / 2), .09 * k * (1 if i % 2 == 0 else .42) * sin(i * pi / 5 + pi / 2)) for i in range(10)], .03, YELLOW, (x, -.03, z))
def comedian():
    person(-.3, 0, 1, RED, BLUE, (-.36, -.15, .72), (.34, -.12, .85)); ball((-.3, 0, 1.33), (.16, .15, .06), YELLOW); cyl((-.3, 0, 1.4), .11, .12, YELLOW); ball((-.3, -.15, 1.12), .035, RED); [slab([(0, 0), (s * .1, .06), (s * .1, -.06)], .03, YELLOW, (-.3, -.21, .92)) for s in (-1, 1)]
    cyl((-.66, -.15, .8), .02, .2, BLACK); ball((-.66, -.15, .93), .05, STEEL)
    tube([(.1, -.1, 1.3), (.16, -.1, 1.58), (.42, -.1, 1.62), (.62, -.1, 1.38), (.4, -.1, 1.12), (.37, -.1, .82)], .085, GOLD); ball((.37, -.1, .56), .1, GOLD)
def thumb_statue():
    box((0, 0, .1), (.8, .55, .2), STEEL, bevel=.03); box((0, 0, .24), (.62, .42, .1), GREY, bevel=.02); cyl((0, 0, .4), .17, .26, GOLD); box((0, 0, .72), (.5, .32, .44), GOLD, bevel=.1); [tube([(.22, -.17, .87 - .1 * i), (.02, -.21, .87 - .1 * i), (-.16, -.17, .87 - .1 * i)], .056, GOLD) for i in range(4)]; tube([(-.16, 0, .88), (-.14, 0, 1.1), (-.18, 0, 1.36)], .1, GOLD, [1.2, 1, .95])
    tube([(-.27, -.2, .95), (0, -.29, .7), (.29, -.2, .48)], .05, RED); [slab([(0, 0), (s * .14, .08), (s * .14, -.08)], .03, RED, (.2, -.3, .55), (0, .4, 0)) for s in (-1, 1)]
def llama():
    [cyl((x, y, .24), .055, .46, CREAM) for x in (-.3, .2) for y in (-.13, .13)]; ball((-.05, 0, .62), (.44, .24, .25), WHITE); [ball((-.35 + .15 * k, y, .72 - abs(y) * .6), .13, WHITE) for k in range(5) for y in (-.12, .12)]; tube([(.28, 0, .68), (.36, 0, 1.0), (.38, 0, 1.3)], .12, WHITE, [1.2, .95, .9])
    ball((.42, -.02, 1.38), (.17, .13, .13), CREAM); ball((.57, -.02, 1.34), (.09, .08, .07), CREAM); ball((.36, 0, 1.49), .09, WHITE); [tube([(.34, s * .07, 1.47), (.33, s * .09, 1.6), (.36, s * .08, 1.7)], .035, CREAM) for s in (-1, 1)]; ball((.45, -.13, 1.42), .025, BLACK); ball((.64, -.06, 1.37), .014, BLACK)
    box((-.08, 0, .76), (.42, .5, .22), RED, bevel=.05); [box((-.08 + x, 0, .76), (.05, .51, .225), c, bevel=.02) for x, c in ((-.12, YELLOW), (0, TEAL), (.12, YELLOW))]; ring((.36, 0, 1.02), .12, .015, BLUE); box((.36, -.17, .88), (.32, .03, .22), WHITE); text("ME", (.36, -.19, .88), .17, BLUE)
def goose():
    ball((-.2, 0, .55), (.42, .28, .3), WHITE); cone((-.62, 0, .68), .13, .3, WHITE, (0, -1.1, 0)); tube([(.08, 0, .65), (.24, 0, .95), (.16, 0, 1.3)], .1, WHITE, [1.5, .9, .9]); ball((.2, 0, 1.36), .13, WHITE); cone((.4, 0, 1.33), .06, .24, GOLD, (0, pi / 2, 0)); eyes((.24, -.1, 1.41), .045, .03, False)
    [tube([(-.25 + s * .1, 0, .3), (-.24 + s * .1, -.03, .06)], .03, GOLD) for s in (-1, 1)]; [slab([(0, 0), (-.09, -.16), (.09, -.16)], .03, GOLD, (-.24 + s * .13, -.02, .03), (pi / 2 - pi, 0, 0)) for s in (-1, 1)]
    tube([(-.05, -.2, .62), (.25, -.28, .5), (.48, -.25, .55)], .08, WHITE, [1.4, 1, .8]); tube([(1.0, -.25, .62), (.75, -.26, .58), (.56, -.25, .56)], .07, SKIN); [tube([(.6, -.33 + .05 * k, .62), (.5, -.35 + .05 * k, .6), (.46, -.33 + .05 * k, .5)], .024, SKIN) for k in range(4)]; cyl((.98, -.25, .62), .1, .2, BLUE, (0, pi / 2 + .15, 0)); slab([(0, 0), (.1, .06), (.1, -.06)], .03, RED, (.18, -.12, 1.12)); slab([(0, 0), (-.1, .06), (-.1, -.06)], .03, RED, (.18, -.12, 1.12))
def closing_door():
    [box((x, .1, .72), (.09, .14, 1.5), WHITE) for x in (-.6, .2)]; box((-.2, .1, 1.47), (.9, .14, .09), WHITE); box((-.2, .14, .72), (.72, .03, 1.42), BLACK); box((-.1, -.06, .72), (.62, .06, 1.38), RED, (0, 0, .38)); ball((-.33, -.2, .7), .04, GOLD); hand((-.42, .02, .98), .42, SKIN); box((-.2, -.02, -.01), (1.0, .5, .04), WOOD)
    box((.62, .1, .95), (.52, .05, .62), WHITE, bevel=.015); box((.62, .07, 1.19), (.52, .05, .14), RED, bevel=.015); [ring((.62 + x, .06, 1.28), .035, .01, STEEL, (0, pi / 2, 0)) for x in (-.15, .15)]; [box((.44 + .12 * i, .07, 1.02 - .12 * j), (.075, .03, .075), GREY if i + 4 * j != 6 else GOLD, bevel=.008) for i in range(4) for j in range(4)]
    tube([(.52, .03, .78), (.68, .02, .8), (.9, .02, .82)], .02, BLUE); cone((.95, .02, .825), .05, .1, BLUE, (0, pi / 2, 0))

# Objects for rooms the AI builds: actions many subjects share (pressure, a chain, layers, time, melting, bursting, attraction, a secret).
def soda():
    cyl((0, 0, .38), .21, .62, (.05, .35, .12)); cyl((0, 0, .8), .21, .24, (.05, .35, .12), top=.08); cyl((0, 0, .95), .075, .1, (.05, .35, .12)); cyl((0, 0, .4), .217, .24, RED); text("FIZZ", (0, -.225, .4), .15, WHITE); cyl((.32, -.05, 1.42), .09, .05, RED, (.6, .7, 0))
    tube([(0, 0, .98), (0, 0, 1.2), (.02, 0, 1.36)], .08, WHITE, [.8, 1.3, 1.8])
    for k in range(12): a = k * 2.4; ball((.24 * cos(a) * (.4 + .05 * k), .16 * sin(a), 1.36 + .02 * k), .1 - .004 * k, WHITE if k % 3 else SKY)
    for s in (-1, 1): tube([(s * .1, -.05, 1.3), (s * .34, -.08, 1.36), (s * .42, -.08, 1.1)], .035, WHITE); [ball((s * (.44 + .03 * k), -.08, .98 - .16 * k), .04 - .006 * k, WHITE) for k in range(3)]; tube([(s * .3, -.05, .62), (s * .36, -.05, .4), (s * .3, -.05, .18)], .014, YELLOW)
def dominoes():
    for k in range(6):
        a = max(0, 1.05 - .24 * k); x = -.75 + .27 * k; c = (RED, GOLD, LIME, SKY, BLUE, PINK)[k]
        box((x + .27 * sin(a), 0, .27 * cos(a) + .05), (.07, .3, .54), c, (0, a, 0), .02); [ball((x + .27 * sin(a) + d * sin(a) - .036 * cos(a), y, .27 * cos(a) + .05 + d * cos(a) + .036 * sin(a)), .028, WHITE) for d in (-.14, .14) for y in (-.07, .07)]
    box((0, 0, 0), (1.9, .5, .06), WOOD); ball((-.95, -.02, .5), .1, SKIN); tube([(-.95, -.02, .5), (-1.12, -.02, .5)], .06, SKIN); cyl((-1.18, -.02, .5), .09, .1, BLUE, (0, pi / 2, 0))
def layer_cake():
    cyl((0, 0, .03), .62, .05, STEEL); z = .06
    for c, h in ((WOOD, .16), (CREAM, .07), (RED, .14), (CREAM, .07), (YELLOW, .16), (CREAM, .07), (DARK, .14)): cyl((0, 0, z + h / 2), .5 if c != CREAM else .515, h, c, bevel=.015); z += h
    [ball((.5 * cos(a), .5 * sin(a), z - .03), (.07, .07, .1), PINK) for a in [k * pi / 7 for k in range(14)]]; cyl((0, 0, z), .5, .05, PINK, bevel=.02); [ball((.36 * cos(k * pi / 3), .36 * sin(k * pi / 3), z + .07), .07, RED) for k in range(6)]
    box((.38, -.42, .62), (.1, .02, .7), STEEL, (0, .15, .7)); cyl((.44, -.43, 1.06), .045, .24, WOOD, (0, .15, .7))
def hourglass():
    for z in (.05, 1.25): cyl((0, 0, z), .4, .09, WOOD, bevel=.03)
    [cyl((.32 * cos(a), .32 * sin(a), .65), .03, 1.15, GOLD) for a in (.6, 2.55, 3.75, 5.7)]
    cyl((0, 0, .94), .035, .5, SKY, top=.27); cyl((0, 0, .36), .27, .5, SKY, top=.035); cone((0, 0, .27), .275, .3, GOLD); cyl((0, 0, .98), .04, .34, GOLD, top=.225); cyl((0, 0, .55), .014, .3, YELLOW); ring((0, 0, .65), .05, .025, GOLD); eyes((0, -.24, .98), .09, .05, False)
def padlock():
    box((0, 0, .36), (.86, .34, .7), GOLD, bevel=.08); tube([(-.28, 0, .68), (-.28, 0, 1.12), (0, 0, 1.36), (.28, 0, 1.12), (.28, 0, .68)], .075, STEEL); cyl((0, -.18, .42), .09, .04, BLACK, (pi / 2, 0, 0)); box((0, -.18, .28), (.07, .04, .2), BLACK, bevel=.01); [cyl((x, -.18, z), .035, .03, STEEL, (pi / 2, 0, 0)) for x in (-.33, .33) for z in (.12, .6)]
    ring((.62, -.3, .62), .13, .035, RED, (pi / 2, 0, 0)); tube([(.62, -.3, .48), (.62, -.3, .06)], .035, RED); [box((.7, -.3, z), (.13, .05, .06), RED, bevel=.01) for z in (.08, .2)]
def magnet():
    tube([(-.36, 0, .42), (-.36, 0, .95), (0, 0, 1.32), (.36, 0, .95), (.36, 0, .42)], .15, RED); [cyl((s * .36, 0, .34), .152, .2, STEEL) for s in (-1, 1)]
    for k, (x, z) in enumerate(((-.5, .08), (-.3, .14), (-.12, .04), (.14, .05), (.32, .13), (.52, .07))): cyl((x, -.05 * (k % 2), z), .028, .24, GREY, (0, x * .9, 0)); cyl((x + .12 * sin(x * .9), -.05 * (k % 2), z + .12 * cos(x * .9)), .07, .025, GREY, (0, x * .9, 0))
    for s in (-1, 1): tube([(s * .62, -.02, .3), (s * .74, -.02, .5), (s * .62, -.02, .7)], .02, YELLOW); tube([(s * .74, -.02, .2), (s * .9, -.02, .5), (s * .74, -.02, .8)], .02, YELLOW)
def ice_cream():
    bpy.ops.mesh.primitive_cone_add(vertices=20, radius1=.03, radius2=.3, depth=.75, location=(0, 0, .42)); done((.72, .42, .16)); ring((0, 0, .8), .29, .045, (.72, .42, .16))
    ball((-.14, 0, .95), .24, PINK); ball((.15, 0, .97), .24, CREAM); ball((0, 0, 1.24), .24, (.30, .15, .06)); ball((0, 0, 1.5), .07, RED); eyes((0, -.2, 1.28), .08, .05); tube([(-.07, -.22, 1.14), (0, -.24, 1.18), (.07, -.22, 1.14)], .014, BLACK)
    for x, z, h, c in ((-.3, .78, .4, PINK), (-.12, .74, .3, PINK), (.08, .76, .5, CREAM), (.27, .78, .34, CREAM)): tube([(x, -.2, z + .1), (x * .9, -.26, z - h * .5), (x * .8, -.22, z - h)], .05, c, [1.2, .7, 1.2])
    ball((0, -.02, .03), (.5, .38, .05), PINK); ball((.26, -.1, .04), (.3, .22, .05), CREAM)
def popcorn():
    for k in range(12): a = k * pi / 6; box((.3 * cos(a), .3 * sin(a), .35), (.05, .16, .7), RED if k % 2 else WHITE, (0, .12, a), .01)
    cyl((0, 0, .06), .27, .08, WHITE)
    for k in range(26): a = k * 2.4; r = .3 * (k / 26) ** .5; ball((r * cos(a), r * sin(a), .84 - r * .4), .09, (CREAM, WHITE, YELLOW)[k % 3])
    for k in range(11): a = k * 2.4; r = .2 + .05 * k; ball((r * cos(a) * 1.1, -.05, 1.05 + .28 * abs(sin(k * 1.7)) + .03 * (k % 4)), .075, (WHITE, CREAM, YELLOW)[k % 3]); ball((r * cos(a) * 1.1 + .06, -.08, 1.09 + .28 * abs(sin(k * 1.7)) + .03 * (k % 4)), .05, CREAM)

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
    "sa_node": lambda: ball((-.36, -.17, .46), .05, YELLOW, n=24),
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
ROOMS = {
    "human_heart": {"right_atrium": traveller, "tricuspid": tricycle, "right_ventricle": cannon, "lungs": fountain, "left_atrium": mat4, "mitral": mitre, "left_ventricle": strongman, "aorta": cane, "sa_node": conductor},
    "photosynthesis": {"equation": chef, "chloroplast": chloro_factory, "chlorophyll": green_mirror, "light_reactions": batteries, "photolysis": chop, "calvin": carousel, "rubisco": claw, "stomata": leaf_mouths},
    "how_vaccines_work": {"pathogen": villain, "antigen": poster, "vaccine": dummy, "innate": bouncer, "b_cells": hooks, "t_cells": general_ninja, "memory": librarian, "booster": rocket, "herd": herd},
    "history_of_computing": {"abacus": abacus, "analytical_engine": engine, "ada": countess, "turing": tape, "eniac": tube_wall, "transistor": rice_switch, "microprocessor": chip_city, "www": web, "smartphone": hungry_phone},
    "first_ten_elements": {"hydrogen": baby_sun, "helium": squeaky, "lithium": feather_battery, "beryllium": telescope, "boron": oven, "carbon": pencil, "nitrogen": cauldron, "oxygen": candle, "fluorine": toothpaste, "neon": neon_sign},
    "spanish_greetings": {"hola": wave, "buenos_dias": rooster, "buenas_tardes": siesta, "buenas_noches": moon, "como_estas": comedian, "muy_bien": thumb_statue, "me_llamo": llama, "mucho_gusto": goose, "adios": closing_door},
    "spare": {"soda": soda, "dominoes": dominoes, "layer_cake": layer_cake, "hourglass": hourglass, "padlock": padlock, "magnet": magnet, "ice_cream": ice_cream, "popcorn": popcorn},
}
for name, f in {f"{r}_{c}": f for r, d in ROOMS.items() for c, f in d.items()}.items():
    f(); o = join(name)
    lo = Vector(map(min, zip(*[v.co for v in o.data.vertices]))); hi = Vector(map(max, zip(*[v.co for v in o.data.vertices])))
    move(o, 1 / max(hi - lo), (lo + hi) / 2); export(o); objs.append(o)
parts = []
for name, f in HEART.items():
    f(); o = join("heart_" + name); move(o, 1 / 1.7, Vector((0, 0, .28))); export(o); parts.append(o)
print("TRIS", {o.name: sum(len(p.vertices) - 2 for p in o.data.polygons) for o in objs + parts})

if PREVIEW:
    for i, o in enumerate(objs): o.location = ((i % 9) * 1.25, 0, -(i // 9) * 1.25)
    for o in parts: o.location = (10 * 1.25, 0, -3.1); o.scale = (1.15,) * 3
    sc = bpy.context.scene; cam = bpy.data.objects.new("c", bpy.data.cameras.new("c")); sc.collection.objects.link(cam); sc.camera = cam
    cam.location = (5, -20, 0); cam.rotation_euler = (Vector((5, 0, -3.1)) - cam.location).to_track_quat("-Z", "Y").to_euler(); cam.data.lens = 48
    for p, e in (((-3, -12, 6), 2600), ((14, -8, 2), 1200)):
        l = bpy.data.objects.new("l", bpy.data.lights.new("l", "AREA")); l.data.energy = e; l.data.size = 4; l.location = p; sc.collection.objects.link(l); l.rotation_euler = (Vector((5, 0, -3)) - l.location).to_track_quat("-Z", "Y").to_euler()
    sc.world = sc.world or bpy.data.worlds.new("w"); sc.world.use_nodes = True; sc.world.node_tree.nodes["Background"].inputs[0].default_value = (.25, .28, .34, 1)
    sc.render.engine = "BLENDER_EEVEE" if "BLENDER_EEVEE" in [e.identifier for e in bpy.types.RenderSettings.bl_rna.properties["engine"].enum_items] else "BLENDER_EEVEE_NEXT"
    sc.render.resolution_x, sc.render.resolution_y = 2000, 1240; sc.render.filepath = PREVIEW; sc.view_settings.view_transform = "Standard"; bpy.ops.render.render(write_still=True)
