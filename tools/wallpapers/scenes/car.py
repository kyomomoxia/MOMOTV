"""Red concept car in a dark studio, a 10 s loop: python car.py WIDTH SAMPLES "range(0,300,2)" (needs bpy, car-d.glb from decode.mjs).

Model: Car Concept, Khronos Group / Eric Chadwick, CC BY 4.0, from Unity Fan's CC0 model.
github.com/KhronosGroup/glTF-Sample-Assets
"""
import bpy,sys,math
from mathutils import Vector
W,S,frames=int(sys.argv[1]),int(sys.argv[2]),eval(sys.argv[3]); N=300
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath='car-d.glb')
for m in bpy.data.materials: print('MAT',m.name,[n.image.name for n in m.node_tree.nodes if n.type=='TEX_IMAGE'])
sc=bpy.context.scene
root=bpy.data.objects.new('root',None); sc.collection.objects.link(root)
for o in list(bpy.data.objects):
    if o.parent is None and o is not root: o.parent=root
root.rotation_euler=(0,0,math.pi)
w=bpy.data.worlds.new('w'); sc.world=w; w.use_nodes=True; w.node_tree.nodes['Background'].inputs[0].default_value=(.004,.005,.009,1)
def mat(n,c,r,metal=0,em=None,st=0):
    m=bpy.data.materials.new(n); m.use_nodes=True; b=m.node_tree.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value=(*c,1); b.inputs['Roughness'].default_value=r; b.inputs['Metallic'].default_value=metal
    if em: b.inputs['Emission Color'].default_value=(*em,1); b.inputs['Emission Strength'].default_value=st
    return m
bpy.ops.mesh.primitive_plane_add(size=80,location=(0,0,-.005)); fl=bpy.context.object
fm=mat('floor',(.012,.013,.017),.12); nt=fm.node_tree
nz=nt.nodes.new('ShaderNodeTexNoise'); nz.inputs['Scale'].default_value=1.6; nz.inputs['Detail'].default_value=6
rp=nt.nodes.new('ShaderNodeMapRange'); rp.inputs[1].default_value=.42; rp.inputs[2].default_value=.62; rp.inputs[3].default_value=.05; rp.inputs[4].default_value=.16
tc=nt.nodes.new('ShaderNodeTexCoord'); nt.links.new(tc.outputs['Object'],nz.inputs['Vector']); nt.links.new(nz.outputs['Fac'],rp.inputs[0]); nt.links.new(rp.outputs[0],nt.nodes['Principled BSDF'].inputs['Roughness']); fl.data.materials.append(fm)
def area(n,loc,tgt,sx,sy,e,c):
    l=bpy.data.lights.new(n,'AREA'); l.shape='RECTANGLE'; l.size=sx; l.size_y=sy; l.energy=e; l.color=c
    o=bpy.data.objects.new(n,l); sc.collection.objects.link(o); o.location=loc; o.rotation_euler=(Vector(tgt)-Vector(loc)).to_track_quat('-Z','Y').to_euler(); return o
area('top',(0,0,4.2),(0,0,0),.5,7,300,(1,.97,.93))
kl=area('key',(3.5,6.5,2.6),(0,0,.4),3.5,1.2,170,(.8,.88,1)); kl.visible_glossy=False
area('side',(6.5,1.5,2.2),(0,0,.5),5,.6,120,(1,.9,.85))
area('rim',(-4.5,-3.0,1.6),(0,0,.5),.35,6,190,(.25,.55,1))
area('rim2',(4.5,-3.5,1.4),(0,0,.5),.35,6,190,(1,.22,.42))
area('front',(-2.5,8.5,2.0),(0,1.5,.4),4,.6,150,(.75,.85,1))
sweep=area('sweep',(0,0,3.0),(0,0,.4),.22,5,240,(1,1,1))
# light tubes in the background, a gate
import random
tubes=[]
for i,(x,c) in enumerate([(-5.2,(.12,.45,1)),(-3.4,(.12,.45,1)),(3.4,(1,.12,.35)),(5.2,(1,.12,.35))]):
    bpy.ops.mesh.primitive_cylinder_add(radius=.028,depth=3.6,location=(x,-6.5,1.8)); o=bpy.context.object; o.data.materials.append(mat('t%d'%i,(0,0,0),.5,0,c,26))
bpy.ops.mesh.primitive_plane_add(size=1,location=(0,-9,4),rotation=(math.pi/2,0,0)); o=bpy.context.object; o.scale=(50,8,1); o.data.materials.append(mat('wall',(.02,.022,.03),.6))
only=bpy.data.collections.new('only')
for o in bpy.data.objects:
    if o.type=='MESH' and o.name not in ('Plane','Plane.001') and not o.name.startswith('Cylinder'): only.objects.link(o)
for l in bpy.data.objects:
    if l.name in ('top','front','side','key','rim','rim2','sweep'): l.light_linking.receiver_collection=only
cam=bpy.data.cameras.new('c'); co=bpy.data.objects.new('c',cam); sc.collection.objects.link(co); sc.camera=co
cam.lens=50; cam.dof.use_dof=True; cam.dof.aperture_fstop=2.0
r=sc.render; r.engine='CYCLES'; sc.cycles.samples=S; sc.cycles.use_denoising=True; sc.cycles.use_adaptive_sampling=True; sc.cycles.adaptive_threshold=.03
sc.cycles.max_bounces=6; sc.cycles.transparent_max_bounces=8; sc.cycles.sample_clamp_indirect=3; sc.cycles.caustics_reflective=False; sc.cycles.caustics_refractive=False
r.resolution_x=W; r.resolution_y=W*9//16; r.image_settings.file_format='PNG'; sc.view_settings.view_transform='AgX'; sc.view_settings.look='AgX - Punchy'; sc.render.use_persistent_data=True
def pose(f):
    t=f/N*2*math.pi
    root.rotation_mode='XYZ'
    a=math.radians(38+7*math.sin(t)); d=8.7
    tgt=Vector((-1.15*math.cos(a),1.15*math.sin(a)*0,.30))
    co.location=(d*math.sin(a),d*math.cos(a),1.0+.18*math.sin(t+1)); 
    fw=(Vector((0,0,.0))-co.location).normalized(); right=fw.cross(Vector((0,0,1))).normalized()
    aim=Vector((0,0,.15))-right*.62
    co.rotation_euler=(aim-co.location).to_track_quat('-Z','Y').to_euler()
    cam.dof.focus_distance=d-1.4
    sweep.location=(0,-6+12*((f/N)%1),2.6); sweep.rotation_euler=(0,0,math.pi/2)
import time
for f in frames:
    pose(f); r.filepath='out/%04d.png'%f; t0=time.time(); bpy.ops.render.render(write_still=True); print('FRAME',f,round(time.time()-t0,1))
