# Futbol topu (kesik ikosahedron) yüzlerini küreye yansıtıp önden görünür hâlini faces.json'a yazar.
# Kullanım: python3 tools/logo/gen.py 14 -10 && python3 tools/logo/render.py && python3 tools/logo/android.py
import numpy as np, itertools, json, sys, os
OUT=os.path.join(os.path.dirname(os.path.abspath(__file__)),'faces.json')
from scipy.spatial import ConvexHull
phi=(1+5**.5)/2
base=[(0,1,3*phi),(1,2+phi,2*phi),(phi,2,2*phi+1)]
pts=set()
for b in base:
    for s in itertools.product([1,-1],repeat=3):
        v=tuple(x*y for x,y in zip(b,s))
        for k in range(3):
            pts.add(tuple(round(c,9) for c in v[k:]+v[:k]))
P=np.array(sorted(pts)); assert len(P)==60
P/=np.linalg.norm(P[0])
hull=ConvexHull(P)
# group triangles into faces by normal
faces={}
for simp,eq in zip(hull.simplices,hull.equations):
    key=tuple(np.round(eq[:3],5)); faces.setdefault(key,set()).update(simp)
F=[]
for n,idx in faces.items():
    n=np.array(n); idx=list(idx); c=P[idx].mean(0)
    u=P[idx[0]]-c; u/=np.linalg.norm(u); v=np.cross(n,u)
    idx.sort(key=lambda i: np.arctan2((P[i]-c)@v,(P[i]-c)@u))
    F.append((n,idx))
assert len(F)==32
# rotation: a pentagon normal -> +z, a vertex of it pointing up (-y in svg)
pent=[f for f in F if len(f[1])==5]
n0=pent[0][0]
def rot_to(a,b):
    a=a/np.linalg.norm(a); b=b/np.linalg.norm(b); v=np.cross(a,b); c=a@b
    if np.linalg.norm(v)<1e-9: return np.eye(3)
    vx=np.array([[0,-v[2],v[1]],[v[2],0,-v[0]],[-v[1],v[0],0]])
    return np.eye(3)+vx+vx@vx/(1+c)
R=rot_to(n0,np.array([0,0,1.]))
Q=P@R.T
# spin so first pentagon vertex is straight up (svg y negative)
p0=Q[pent[0][1][0]]; ang=np.arctan2(p0[0],-p0[1])
cz=np.cos(ang); sz=np.sin(ang)
Rz=np.array([[cz,-sz,0],[sz,cz,0],[0,0,1]]); Q=Q@Rz.T
def rx(t): c,s=np.cos(t),np.sin(t); return np.array([[1,0,0],[0,c,-s],[0,s,c]])
def ry(t): c,s=np.cos(t),np.sin(t); return np.array([[c,0,s],[0,1,0],[-s,0,c]])
tx=float(sys.argv[1]) if len(sys.argv)>1 else 0; ty=float(sys.argv[2]) if len(sys.argv)>2 else 0
Q=Q@(rx(np.radians(tx))@ry(np.radians(ty))).T
out=[]
light=np.array([-0.45,-0.6,0.66]); light/=np.linalg.norm(light)
for n,idx in F:
    n2=(R@n); n2=Rz@n2; n2=rx(np.radians(tx))@ry(np.radians(ty))@n2
    ring=[]
    for a,b in zip(idx,idx[1:]+idx[:1]):
        for t in np.linspace(0,1,8,endpoint=False):
            p=Q[a]*(1-t)+Q[b]*t; p/=np.linalg.norm(p); ring.append(p)
    ring=np.array(ring)
    if (ring[:,2]>0).sum()==0: continue
    xy=[]
    for p in ring:
        if p[2]<0:
            d=np.hypot(p[0],p[1]); p=np.array([p[0]/d,p[1]/d,0])
        xy.append((p[0],p[1]))
    shade=float(max(0,n2@light))
    out.append(dict(pent=len(idx)==5,z=float(n2[2]),shade=shade,xy=xy))
json.dump(out,open(OUT,'w'))
print(len(out))
