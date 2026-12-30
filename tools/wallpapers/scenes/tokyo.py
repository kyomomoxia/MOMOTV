"""A little Tokyo street corner at dusk, a 10 s loop: python tokyo.py WIDTH SAMPLES "range(0,300,2)" -40 (needs bpy, tokyo-d.glb).

Model: Littlest Tokyo, Glen Fox, CC BY 4.0. artstation.com/artwork/1AGwX, from three.js's examples.
"""
import bpy,sys,math,time
from mathutils import Vector
W,S,frames=int(sys.argv[1]),int(sys.argv[2]),eval(sys.argv[3]); N=300
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath='tokyo-d.glb')
sc=bpy.context.scene
root=bpy.data.objects.new('root',None); sc.collection.objects.link(root)
for o in list(bpy.data.objects):
    if o.parent is None and o is not root: o.parent=root
for m in bpy.data.materials:
    if m.node_tree:
        for n in m.node_tree.nodes:
            if n.type=='BSDF_PRINCIPLED':
                i=n.inputs['Metallic']
                for l in list(i.links): m.node_tree.links.remove(l)
                i.default_value=0
                if not n.inputs['Roughness'].links: n.inputs['Roughness'].default_value=max(.45,n.inputs['Roughness'].default_value)
for o in list(bpy.data.objects):
    if 'outline' in o.name: bpy.data.objects.remove(o)
root.scale=(.01,)*3; root.location=(0,0,2.115)
def mat(n,c,r,em=None,st=0):
    m=bpy.data.materials.new(n); m.use_nodes=True; b=m.node_tree.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value=(*c,1); b.inputs['Roughness'].default_value=r
    if em: b.inputs['Emission Color'].default_value=(*em,1); b.inputs['Emission Strength'].default_value=st
    return m
w=bpy.data.worlds.new('w'); sc.world=w; w.use_nodes=True; nt=w.node_tree
bg=nt.nodes['Background']; tc=nt.nodes.new('ShaderNodeTexCoord'); sx=nt.nodes.new('ShaderNodeSeparateXYZ'); cr=nt.nodes.new('ShaderNodeValToRGB')
nt.links.new(tc.outputs['Generated'],sx.inputs[0]); nt.links.new(sx.outputs['Z'],cr.inputs[0]); nt.links.new(cr.outputs[0],bg.inputs[0])
e=cr.color_ramp.elements; e[0].position=.0; e[0].color=(1.0,.38,.22,1); e[1].position=.75; e[1].color=(.05,.06,.22,1); m=e.new(.28); m.color=(.62,.20,.36,1); bg.inputs[1].default_value=.8
bpy.ops.mesh.primitive_plane_add(size=3000); bpy.context.object.data.materials.append(mat('sea',(.05,.035,.09),.13))
def area(loc,tgt,s,e_,c):
    l=bpy.data.lights.new('a','AREA'); l.size=s; l.energy=e_; l.color=c; o=bpy.data.objects.new('a',l); sc.collection.objects.link(o); o.location=loc; o.rotation_euler=(Vector(tgt)-Vector(loc)).to_track_quat('-Z','Y').to_euler()
sun=bpy.data.lights.new('s','SUN'); sun.energy=5.5; sun.angle=.05; sun.color=(1,.62,.36); so=bpy.data.objects.new('s',sun); sc.collection.objects.link(so); so.rotation_euler=(math.radians(60),0,math.radians(-78))
area((3,-9,6),(0,0,2),5,420,(.55,.5,1))
sc.view_settings.exposure=.45
for p,c,e_ in [((-.4,-1.9,.9),(1,.55,.2),70),((-2.0,-.6,.9),(1,.5,.2),50),((1.6,-1.6,.8),(1,.6,.25),50)]:
    l=bpy.data.lights.new('p','POINT'); l.energy=e_; l.color=c; l.shadow_soft_size=.15; o=bpy.data.objects.new('p',l); sc.collection.objects.link(o); o.location=p
cam=bpy.data.cameras.new('c'); co=bpy.data.objects.new('c',cam); sc.collection.objects.link(co); sc.camera=co; cam.lens=55
r=sc.render; r.engine='CYCLES'; sc.cycles.samples=S; sc.cycles.use_denoising=True; sc.cycles.adaptive_threshold=.03; sc.cycles.max_bounces=5; sc.cycles.transparent_max_bounces=12; sc.cycles.caustics_reflective=False; sc.cycles.caustics_refractive=False; sc.cycles.sample_clamp_indirect=3
r.resolution_x=W; r.resolution_y=W*9//16; sc.view_settings.view_transform='AgX'; sc.view_settings.look='AgX - Punchy'; r.use_persistent_data=True
a0=float(sys.argv[4]) if len(sys.argv)>4 else -40
for f in frames:
    sc.frame_set(int(f*.8),subframe=f*.8%1); t=f/N*2*math.pi; a=math.radians(a0+9*math.sin(t)); d=21.2
    co.location=(d*math.sin(a),-d*math.cos(a),5.2+.35*math.sin(t+1)); fw=(Vector((0,0,2))-co.location).normalized(); rt=fw.cross(Vector((0,0,1))).normalized()
    aim=Vector((0,0,.62))-rt*2.25; co.rotation_euler=(aim-co.location).to_track_quat('-Z','Y').to_euler()
    r.filepath='out/%04d.png'%f; t0=time.time(); bpy.ops.render.render(write_still=True); print('FRAME',f,round(time.time()-t0,1),flush=True)
