"""Own work: the mist of the labyrinth's gate (animated, loops) and the ruin it stands in."""
import numpy as np, gzip, struct, random
from PIL import Image
rng=np.random.default_rng(7); F=24
def noise(px,py,pt,seed):
    g=np.random.default_rng(seed).random((pt,py,px))
    t,y,x=np.meshgrid(np.arange(F)/F*pt,np.arange(16)/16*py,np.arange(16)/16*px,indexing='ij')
    out=np.zeros(t.shape); s=lambda a:a*a*(3-2*a)
    for dt in(0,1):
        for dy in(0,1):
            for dx in(0,1):
                w=1
                for a,d in((t,dt),(y,dy),(x,dx)):
                    f=s(a-np.floor(a)); w=w*(f if d else 1-f)
                out+=w*g[(np.floor(t).astype(int)+dt)%pt,(np.floor(y).astype(int)+dy)%py,(np.floor(x).astype(int)+dx)%px]
    return out
v=0.6*noise(2,3,3,1)+0.3*noise(4,6,6,2)+0.1*noise(8,8,8,3)
v=(v-v.min())/(v.max()-v.min()); v=np.round(v*7)/7
lo=np.array([58,62,78]); hi=np.array([226,230,238])
rgb=lo+(hi-lo)*v[...,None]; a=150+90*v
img=np.concatenate([rgb,a[...,None]],-1).astype('uint8').reshape(F*16,16,4)
Image.fromarray(img).save('labyrinth_gate.png')
# ---- the ruin
random.seed(5); W,H,D=11,8,11; B={}
def put(x,y,z,n,**p): B[x,y,z]=('minecraft:'+n if ':' not in n else n,tuple(sorted(p.items())))
brick=lambda: random.choice(['stone_bricks','stone_bricks','mossy_stone_bricks','cracked_stone_bricks'])
dark=lambda: random.choice(['polished_deepslate','deepslate_bricks','cracked_deepslate_bricks','deepslate_bricks'])
for x in range(W):
    for z in range(D):
        d=((x-5)**2+(z-5)**2)**.5
        for y in range(1,H): put(x,y,z,'air')
        if d<4.3: put(x,0,z,brick())
        elif d<5.4 and random.random()<.6: put(x,0,z,random.choice(['mossy_cobblestone','cobblestone','coarse_dirt','gravel']))
        if d>=5.4:
            for y in range(1,H): B.pop((x,y,z),None)
for x in range(2,9): put(x,1,5,dark())
for z in(4,6):
    for x in range(3,8): put(x,1,z,'deepslate_brick_stairs',facing='south' if z==4 else 'north',half='bottom',shape='straight',waterlogged='false')
for y in range(1,7):
    for x in(3,7): put(x,y,5,dark())
for x in range(3,8): put(x,6,5,dark())
put(5,7,5,'chiseled_deepslate')
for x in(3,7): put(x,7,5,'deepslate_brick_slab',type='bottom',waterlogged='false')
for x in(4,5,6):
    for y in range(2,6): put(x,y,5,'tensuralotm:labyrinth_gate',axis='x')
for (x,z),h in {(1,3):3,(9,3):1,(1,7):2,(9,7):4}.items():
    for y in range(1,h+1): put(x,y,z,brick())
    put(x,0,z,brick())
    if h>=3: put(x,h+1,z,'stone_brick_slab',type='bottom',waterlogged='false')
put(2,1,8,'soul_lantern',hanging='false',waterlogged='false'); put(2,0,8,brick())
put(8,1,2,'soul_lantern',hanging='false',waterlogged='false'); put(8,0,2,brick())
for x,z in((7,8),(3,2)): put(x,1,z,'moss_carpet')
# ---- NBT
def s(t): b=t.encode(); return struct.pack('>H',len(b))+b
def T(t,n,b): return bytes([t])+s(n)+b
def I(v): return struct.pack('>i',v)
def L(t,it): return bytes([t])+I(len(it))+b''.join(it)
pal=sorted(set(B.values())); idx={p:i for i,p in enumerate(pal)}
def pe(p):
    b=T(8,'Name',s(p[0]))
    if p[1]: b+=T(10,'Properties',b''.join(T(8,k,s(v)) for k,v in p[1])+b'\0')
    return b+b'\0'
blocks=[T(9,'pos',L(3,[I(c) for c in k]))+T(3,'state',I(idx[v]))+b'\0' for k,v in sorted(B.items(),key=lambda i:(i[0][1],i[0]))]
root=T(3,'DataVersion',I(3955))+T(9,'size',L(3,[I(W),I(H),I(D)]))+T(9,'palette',L(10,[pe(p) for p in pal]))+T(9,'blocks',L(10,blocks))+T(9,'entities',L(0,[]))
open('labyrinth_gate.nbt','wb').write(gzip.compress(b'\x0a\0\0'+root+b'\0'))
print(len(B),'blocks',len(pal),'states')
