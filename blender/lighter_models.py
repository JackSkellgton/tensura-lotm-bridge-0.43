# blender --background --python lighter_models.py -- <models dir> <out dir> : near (at most NEAR faces) and far (at most FAR) versions of our OBJ models
import bpy,sys,os,math
src,out=sys.argv[sys.argv.index('--')+1:][:2]
os.makedirs(out,exist_ok=True)
NEAR,FAR=5000,1100
NAMES=['antigonus_puppet','antigonus_puppet_body','antigonus_puppet_head','arrodes','blood_vessel','blood_vessel_worn','mirror_shade','pale_hand','poison_bottle','poison_bottle_open','selena_ashes','selena_ashes_open','selena_ashes_heart','spirit_mirror','sun_brooch','sun_emblem']
def write(objs,path,mtl):
    v=[];vt={};vn={};body=[]
    for o in objs:
        m=o.data; base=len(v)+1; v+=[tuple(o.matrix_world@x.co) for x in m.vertices]
        uv=m.uv_layers.active.data; body.append('usemtl '+o.material_slots[0].material.name.split('.')[0])
        for p in m.polygons:
            c=[]
            for l in p.loop_indices:
                t='%.5f %.5f'%tuple(uv[l].uv); n='%.4f %.4f %.4f'%tuple(m.corner_normals[l].vector)
                c.append('%d/%d/%d'%(base+m.loops[l].vertex_index,vt.setdefault(t,len(vt)+1),vn.setdefault(n,len(vn)+1)))
            body.append('f '+' '.join(c))
    with open(path,'w',newline='\n') as f:
        f.write('# tensuralotm Sealed Artifact model, lighter version made by blender/lighter_models.py\nmtllib %s\n'%mtl)
        f.writelines('v %.5f %.5f %.5f\n'%x for x in v); f.writelines('vt '+x+'\n' for x in vt); f.writelines('vn '+x+'\n' for x in vn); f.write('\n'.join(body)+'\n')
    return sum(b[0]=='f' for b in body)
for name in NAMES:
    res=[]
    for kind,limit in (('near',NEAR),('far',FAR)):
        bpy.ops.wm.read_factory_settings(use_empty=True)
        bpy.ops.wm.obj_import(filepath=os.path.join(src,name+'.obj'),forward_axis='Y',up_axis='Z',validate_meshes=True)
        objs=[o for o in bpy.data.objects if o.type=='MESH']
        for o in list(objs):                                        # one object per material
            bpy.context.view_layer.objects.active=o; bpy.ops.object.select_all(action='DESELECT'); o.select_set(True)
            if len(o.material_slots)>1: bpy.ops.mesh.separate(type='MATERIAL')
        objs=[o for o in bpy.data.objects if o.type=='MESH']
        faces=sum(len(o.data.polygons) for o in objs)
        if faces<=limit and kind=='near': res.append('near=same %d'%faces); continue
        tris=sum(len(p.vertices)-2 for o in objs for p in o.data.polygons)
        for o in objs:
            bpy.context.view_layer.objects.active=o
            if faces>limit:
                w=o.modifiers.new('w','WELD'); w.merge_threshold=1e-5
                d=o.modifiers.new('d','DECIMATE'); d.ratio=min(1,limit/tris); d.use_collapse_triangulate=False; d.delimit={'UV'}
                for m in ('w','d'): bpy.ops.object.modifier_apply(modifier=m)
                try: bpy.ops.mesh.customdata_custom_splitnormals_clear()
                except Exception: pass
                o.data.shade_smooth(); o.data.set_sharp_from_angle(angle=math.radians(40)); o.data.update()
        res.append('%s=%d'%(kind,write(objs,os.path.join(out,name+'_'+kind+'.obj'),name+'.mtl')))
    print('LOD',name,faces,*res)
