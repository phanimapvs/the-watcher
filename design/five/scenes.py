import bpy, sys, math, random
from mathutils import noise, Vector
name, out = sys.argv[sys.argv.index("--")+1:][:2]
random.seed(7)
bpy.ops.wm.read_factory_settings(use_empty=True)
S = bpy.context.scene
S.render.engine = "CYCLES"; S.cycles.device = "CPU"; S.cycles.samples = 40; S.cycles.use_denoising = True
S.render.resolution_x, S.render.resolution_y = 600, 900
S.render.threads_mode = "FIXED"; S.render.threads = 4
S.view_settings.view_transform = "AgX"
def lin(h): return tuple(((int(h[i:i+2],16)/255)**2.2) for i in (1,3,5))+(1,)
FOG = None  # (hex, start, end, strength, max)
def mat(col, rough=.7, metal=0, emit=0, fog=True):
    m = bpy.data.materials.new("m"); m.use_nodes = True; t = m.node_tree; N, L = t.nodes, t.links
    b = next(n for n in N if n.type == "BSDF_PRINCIPLED"); o = next(n for n in N if n.type == "OUTPUT_MATERIAL")
    b.inputs["Base Color"].default_value = lin(col); b.inputs["Roughness"].default_value = rough; b.inputs["Metallic"].default_value = metal
    if emit: b.inputs["Emission Color"].default_value = lin(col); b.inputs["Emission Strength"].default_value = emit
    if fog and FOG:
        c, a, z, s, mx = FOG
        cd = N.new("ShaderNodeCameraData"); mr = N.new("ShaderNodeMapRange"); e = N.new("ShaderNodeEmission"); x = N.new("ShaderNodeMixShader")
        mr.inputs["From Min"].default_value = a; mr.inputs["From Max"].default_value = z; mr.inputs["To Max"].default_value = mx
        e.inputs["Color"].default_value = lin(c); e.inputs["Strength"].default_value = s
        L.new(cd.outputs["View Distance"], mr.inputs["Value"]); L.new(mr.outputs["Result"], x.inputs[0])
        L.new(b.outputs[0], x.inputs[1]); L.new(e.outputs[0], x.inputs[2]); L.new(x.outputs[0], o.inputs["Surface"])
    return m
def world(stops, amb, strength=1, k=1):
    w = bpy.data.worlds.new("w"); S.world = w; w.use_nodes = True; t = w.node_tree; N, L = t.nodes, t.links; N.clear()
    tc = N.new("ShaderNodeTexCoord"); sp = N.new("ShaderNodeSeparateXYZ"); r = N.new("ShaderNodeValToRGB")
    e = r.color_ramp.elements
    while len(e) < len(stops): e.new(.5)
    for el, (p, c) in zip(e, stops): el.position = p; el.color = lin(c)
    b1, b2 = N.new("ShaderNodeBackground"), N.new("ShaderNodeBackground"); lp = N.new("ShaderNodeLightPath"); mx = N.new("ShaderNodeMixShader"); o = N.new("ShaderNodeOutputWorld")
    L.new(tc.outputs["Window"], sp.inputs[0]); L.new(sp.outputs["Y"], r.inputs[0]); L.new(r.outputs["Color"], b1.inputs[0]); b1.inputs[1].default_value = k
    b2.inputs[0].default_value = lin(amb); b2.inputs[1].default_value = strength
    L.new(lp.outputs["Is Camera Ray"], mx.inputs[0]); L.new(b2.outputs[0], mx.inputs[1]); L.new(b1.outputs[0], mx.inputs[2]); L.new(mx.outputs[0], o.inputs[0])
def put(m, smooth=False):
    o = bpy.context.object; o.data.materials.append(m)
    if smooth: bpy.ops.object.shade_smooth()
    return o
CUBE = {}
def box(x, y, z, sx, sy, sz, m, rz=0):
    if m not in CUBE:
        me = bpy.data.meshes.new("b"); me.from_pydata([(a,b,c) for a in (-.5,.5) for b in (-.5,.5) for c in (-.5,.5)], [], [(0,1,3,2),(4,6,7,5),(0,4,5,1),(2,3,7,6),(0,2,6,4),(1,5,7,3)]); me.materials.append(m); CUBE[m] = me
    o = bpy.data.objects.new("b", CUBE[m]); S.collection.objects.link(o); o.location = (x,y,z); o.rotation_euler = (0,0,rz); o.scale = (sx,sy,sz); return o
def ball(x, y, z, r, m, sc=(1,1,1)): bpy.ops.mesh.primitive_uv_sphere_add(segments=96, ring_count=48, radius=r, location=(x,y,z)); o = put(m, True); o.scale = sc; return o
from mathutils import Euler, Matrix
def cone(x, y, z, r1, r2, h, m, rot=(0,0,0), n=20):
    vs = [(r*math.cos(k*math.tau/n), r*math.sin(k*math.tau/n), zz) for r, zz in ((max(r1,.001),-h/2),(max(r2,.001),h/2)) for k in range(n)]
    me = bpy.data.meshes.new("c"); me.from_pydata(vs, [], [(k,(k+1)%n,n+(k+1)%n,n+k) for k in range(n)]+[tuple(range(n-1,-1,-1)),tuple(range(n,2*n))]); me.materials.append(m)
    me.polygons.foreach_set("use_smooth", [True]*n+[False]*2); o = bpy.data.objects.new("c", me); S.collection.objects.link(o); o.location = (x,y,z); o.rotation_euler = rot; return o
def terrain(sx, sy, n, f, m, y0=0):
    vs = [((i/n-.5)*sx, y0+(j/n)*sy) for j in range(n+1) for i in range(n+1)]
    me = bpy.data.meshes.new("t"); me.from_pydata([(x,y,f(x,y)) for x,y in vs], [], [(j*(n+1)+i, j*(n+1)+i+1, (j+1)*(n+1)+i+1, (j+1)*(n+1)+i) for j in range(n) for i in range(n)])
    o = bpy.data.objects.new("t", me); S.collection.objects.link(o); me.materials.append(m)
    me.polygons.foreach_set("use_smooth", [True]*len(me.polygons)); return o
def figure(x, y, z, h, m, coat=True):
    u = h/1.8
    for s in (-.1,.1): cone(x+s*u, y, z+.42*u, .06*u, .09*u, .84*u, m)
    cone(x, y, z+(.95 if coat else 1.1)*u, (.33 if coat else .2)*u, .2*u, (1.0 if coat else .7)*u, m); ball(x, y, z+1.42*u, .22*u, m, (1.05,.6,.42))
    for s in (-1,1): cone(x+s*.26*u, y, z+1.1*u, .05*u, .075*u, .72*u, m, (0, s*-.16, 0))
    ball(x, y, z+1.68*u, .125*u, m, (.88,1,1.1)); cone(x, y, z+1.53*u, .06*u, .06*u, .14*u, m)
def cam(loc, to, lens):
    c = bpy.data.cameras.new("c"); c.lens = lens; c.clip_end = 5000; o = bpy.data.objects.new("c", c); S.collection.objects.link(o)
    o.location = loc; o.rotation_euler = (Vector(to)-Vector(loc)).to_track_quat("-Z","Y").to_euler(); S.camera = o
def light(kind, loc, col, e, size=1, to=(0,0,0)):
    l = bpy.data.lights.new("l", kind); l.color = lin(col)[:3]; l.energy = e
    if kind == "SUN": l.angle = size
    elif kind == "AREA": l.size = size
    else: l.shadow_soft_size = size
    o = bpy.data.objects.new("l", l); S.collection.objects.link(o); o.location = loc; o.rotation_euler = (Vector(to)-Vector(loc)).to_track_quat("-Z","Y").to_euler()
fb = lambda x, y, s, o=5: noise.fractal(Vector((x*s, y*s, 3.1)), 1, 2, o)

if name == "meridian":
    FOG = ("#f0a060", 20, 260, 1.0, .93)
    world([(0,"#f3b070"),(.42,"#f6b878"),(.6,"#d9764a"),(1,"#4a1f33")], "#d98a5a", .7)
    d = lambda x, y: 3.2*abs(noise.noise(Vector((x*.035+y*.012, y*.02, 0))))*2 + fb(x,y,.02)*1.5 + .05*math.sin(x*3+fb(x,y,.1)*8) - (2.2 if abs(x) < 5 and y < 30 else 0)
    terrain(240, 300, 380, d, mat("#b5622f", .9), -8)
    m = mat("#0c0a0d", .28, .6); bpy.ops.mesh.primitive_torus_add(major_radius=34, minor_radius=3.4, major_segments=160, minor_segments=32, location=(4,120,24), rotation=(math.pi/2,0,.25)); put(m, True)
    ball(4, 420, 34, 24, mat("#fff0cc", 1, 0, 9, False))
    figure(-1.2, 17, d(-1.2,17)-.05, 1.8, mat("#120b10", .8)); light("SUN", (30,120,46), "#ffb070", 4.5, .02)
    cam((0,-6,4.0), (1,60,13), 30)
elif name == "district":
    FOG = ("#1f4e78", 12, 110, .55, .95)
    world([(0,"#0b1a33"),(.5,"#23507e"),(1,"#070b1c")], "#1b3a66", .35)
    fl = box(0,40,-.05,60,140,.1, mat("#0a0d14", .09, 0)); 
    dk = [mat(c,.6) for c in ("#10141f","#161a28","#0d1220")]; win = [mat(c,.5,0,e) for c,e in (("#ffb45e",5),("#5fd4ff",5),("#ff3d7f",7),("#fff1d0",4))]
    for s in (-1,1):
        y = 2
        while y < 110:
            w = random.uniform(6,11); h = random.uniform(16,46); x = s*(9.5+random.uniform(0,2)); box(x,y+w/2,h/2,9,w*.96,h,random.choice(dk)); fx = x-s*4.55
            for a in range(int(w/1.3)):
                for b in range(int(h/1.9)):
                    if random.random() < .26: box(fx, y+.8+a*1.3, 3.4+b*1.9, .1, .75, 1.05, random.choice(win[:2]+win[3:]))
            if random.random() < .85: box(fx-s*.8, y+random.uniform(1,w-1), random.uniform(5,14), 1.4, .25, random.uniform(2.5,7), random.choice(win))
            box(fx, y+w/2, 2.2, .15, w*.7, .22, random.choice(win)); y += w
    bk = mat("#05070d",.6); figure(.4, 11, 0, 1.8, bk); cone(.55,11,2.3,.95,.02,.38,bk); cone(.55,11,1.8,.02,.02,1,bk)
    light("AREA", (0,70,14), "#7fd0ff", 9000, 14, (0,0,2)); light("AREA", (-4,24,9), "#ff3d7f", 1100, 3, (0,8,0)); cam((0,-2.5,1.5), (0,30,7.5), 27)
elif name == "perigee":
    world([(0,"#02030a"),(1,"#070a1a")], "#0a1030", .05)
    m = mat("#c97b5a", .9, 0, 0, False); t = m.node_tree; N, L = t.nodes, t.links; b = next(n for n in N if n.type == "BSDF_PRINCIPLED")
    tc = N.new("ShaderNodeTexCoord"); mp = N.new("ShaderNodeMapping"); mp.inputs["Scale"].default_value = (.5,.5,5); nz = N.new("ShaderNodeTexNoise"); nz.inputs["Scale"].default_value = 1.6; nz.inputs["Detail"].default_value = 12; nz.inputs["Distortion"].default_value = .6
    r = N.new("ShaderNodeValToRGB"); e = r.color_ramp.elements; e.new(.5); e.new(.62)
    for el,(p,c) in zip(e, ((.3,"#5a2a3a"),(.47,"#c4704e"),(.56,"#f0c08c"),(.7,"#8a3f3f"))): el.position = p; el.color = lin(c)
    L.new(tc.outputs["Object"], mp.inputs[0]); L.new(mp.outputs[0], nz.inputs["Vector"]); L.new(nz.outputs[0], r.inputs[0]); L.new(r.outputs[0], b.inputs["Base Color"])
    p = ball(8, 90, 12, 26, m); p.rotation_euler = (.35,.3,0)
    for i in range(26):
        rr = 34+i*.95; bpy.ops.mesh.primitive_torus_add(major_radius=rr, minor_radius=.36 if i%7 else .08, major_segments=240, minor_segments=6, location=(8,90,12), rotation=(.35,.3,0)); o = put(mat(random.choice(("#d9b79a","#a98472","#e8d3bd","#7b5a55")),.8,0,0,False)); o.scale = (1,1,.06)
    st = mat("#ffffff",1,0,14,False)
    for _ in range(330): ball_x, ball_z = random.uniform(-260,260), random.uniform(-330,360); bpy.ops.mesh.primitive_ico_sphere_add(radius=random.choice((.35,.5,.8)), subdivisions=1, location=(ball_x,560,ball_z)); put(st)
    h = mat("#c9ced8",.35,.8,0,False); dk = mat("#2b2f3a",.4,.8,0,False); g = mat("#62d0ff",1,0,30,False)
    ox, oy, oz = -2.4, 20, -3.4
    for x,y,z,a,b2,c,mm in ((0,0,0,1,4,.7,h),(0,1.4,.55,.7,1.5,.5,dk),(1.4,-.8,0,2,1.2,.1,h),(-1.4,-.8,0,2,1.2,.1,h),(2.4,-1,0,.5,2,.5,dk),(-2.4,-1,0,.5,2,.5,dk)): box(ox+x,oy+y,oz+z,a,b2,c,mm)
    for x in (-2.4,0,2.4): ball(ox+x, oy-2.05, oz, .2, g)
    light("SUN", (-60,10,40), "#ffe6cc", 5, .01); light("POINT", (ox,oy-3.4,oz), "#62d0ff", 90, .3); cam((0,0,0), (1,60,3), 34)
elif name == "beacon":
    FOG = ("#26404f", 30, 330, .5, .97)
    world([(0,"#1a2c38"),(.38,"#4d7384"),(.55,"#2a4454"),(1,"#080f18")], "#38576a", .55)
    bpy.ops.mesh.primitive_plane_add(size=1, location=(0,60,0)); o = put(mat("#06151c",.12)); md = o.modifiers.new("o","OCEAN"); md.geometry_mode = "GENERATE"; md.repeat_x = md.repeat_y = 5; md.resolution = md.viewport_resolution = 13; md.spatial_size = 60; md.wave_scale = 3.6; md.choppiness = 1.3; md.wind_velocity = 17; md.time = 3; o.location = (-120,-20,0)
    rk = mat("#0d1216",.6)
    for _ in range(46):
        a = random.uniform(0,6.28); q = random.uniform(0,11); bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=2, radius=random.uniform(2.2,4.6), location=(6+math.cos(a)*q, 62+math.sin(a)*q*.6, 1.4-q*.12+random.uniform(-1,1.4)), rotation=(a,q,a)); o = put(rk); o.scale = (1.2,1,.75)
    cone(6,62,14,2.7,1.7,20,mat("#c9c6bd",.6)); cone(6,62,12,2.62,2.2,4,mat("#8e2222",.6)); cone(6,62,24.3,2.5,2.5,.4,rk); cone(6,62,25.9,1.3,1.3,2.8,mat("#ffe2a0",1,0,26,False)); cone(6,62,28.1,2,.1,1.8,rk)
    bm = bpy.data.materials.new("beam"); bm.use_nodes = True; N, L = bm.node_tree.nodes, bm.node_tree.links; N.clear(); e, tr, a, o2 = N.new("ShaderNodeEmission"), N.new("ShaderNodeBsdfTransparent"), N.new("ShaderNodeAddShader"), N.new("ShaderNodeOutputMaterial"); e.inputs[0].default_value = lin("#ffdf9c"); e.inputs[1].default_value = .02; L.new(e.outputs[0],a.inputs[0]); L.new(tr.outputs[0],a.inputs[1]); L.new(a.outputs[0],o2.inputs[0])
    for k in range(1,15): cone(-29,50,27.5,9*k/14,.6*k/14,72,bm,(0,math.pi/2+.03,.33))
    light("POINT",(6,59,26),"#ffd890",60000,1); light("SUN",(-30,60,50),"#9cc4d8",1.6,.1); cam((0,-8,4.6),(0,60,15.5),30)
elif name == "pines":
    FOG = ("#9fb3a4", 5, 62, .62, .98)
    world([(0,"#8fa698"),(.55,"#c3cfbf"),(1,"#5f7a6f")], "#8aa396", .5)
    g = lambda x,y: fb(x,y,.09)*.7; terrain(90,90,220,g,mat("#1c2219",.95),-4)
    bk = mat("#151310",.95); lf = mat("#1a2a1f",.95)
    for _ in range(120):
        x, y = random.uniform(-26,26), random.uniform(5,74)
        if abs(x-.3) < 1.5+y*.03: continue
        r = random.uniform(.16,.42); cone(x,y,g(x,y)+14,r,r*.6,30,bk,(random.uniform(-.03,.03),random.uniform(-.03,.03),0))
        for _ in range(9): z = random.uniform(4,24); a = random.uniform(0,6.28); cone(x+math.cos(a)*.7,y+math.sin(a)*.7,z,.035,.01,1.9,bk,(math.sin(a)*-1.25,math.cos(a)*1.25,0))
    for _ in range(1500): x,y = random.uniform(-9,9),random.uniform(-2,26); cone(x,y,g(x,y)+.14,.03,0,random.uniform(.2,.6),lf,(random.uniform(-.5,.5),random.uniform(-.5,.5),0))
    figure(.3,11.5,g(.3,11.5),1.75,mat("#a3141c",.7)); ball(.78,11.2,g(.3,11.5)+.72,.1,mat("#ffc873",1,0,60,False)); light("POINT",(.85,10.9,g(.3,11.5)+.8),"#ffb050",90,.1)
    light("SUN",(4,70,34),"#f3f3dc",3,.05); cam((0,0,1.35),(.1,20,4.6),30)
else:  # crimson
    FOG = ("#7a0f1e", 14, 190, .7, .95)
    world([(0,"#4a0a16"),(.4,"#b01c2c"),(.7,"#4a0a18"),(1,"#12030a")], "#7a1420", .45)
    g = lambda x,y: fb(x,y,.03)*1.3+max(0,1.6-((x-.2)**2+(y-14)**2)*.04); terrain(160,220,240,g,mat("#120509",.95),-6)
    ball(1,300,64,52,mat("#ff5a44",1,0,2.6,False)); gr = mat("#14060a",.9)
    vs, fs = [], []
    for _ in range(26000):
        y = -3+random.random()**1.7*60; x = random.uniform(-1,1)*(5+y*.6); z = g(x,y); h = random.uniform(.35,1.0); dx = random.uniform(.12,.5); i = len(vs); vs += [(x-.014,y,z),(x+.014,y,z),(x+dx,y,z+h)]; fs.append((i,i+1,i+2))
    me = bpy.data.meshes.new("g"); me.from_pydata(vs,[],fs); me.materials.append(gr); o = bpy.data.objects.new("g",me); S.collection.objects.link(o)
    bk = mat("#080306",.6); z = g(.2,14); figure(.2,14,z+.1,2.1,bk); cone(.2,14,z+2.18,.55,.04,.26,bk)
    cone(1.05,13.9,z+.95,.028,.012,1.9,mat("#ffd9c8",.12,1),(0,2.25,0)); cone(-.35,14.1,z+1.5,.12,.5,1.3,bk,(0,-1.25,0))
    light("SUN",(1,300,90),"#ff7a5c",5,.05); cam((0,-1,1.7),(.2,40,8.6),36)
S.render.filepath = out; bpy.ops.render.render(write_still=True)
