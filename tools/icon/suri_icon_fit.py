# 把 suri_icon_geometry 的多边形重采样为闭合 Catmull-Rom → 三次贝塞尔，缩短 pathData，并与原多边形对比最大偏差。
import math, json, importlib.util, io, contextlib
import os
HERE=os.path.dirname(os.path.abspath(__file__))
spec=importlib.util.spec_from_file_location("g",os.path.join(HERE,"suri_icon_geometry.py")); g=importlib.util.module_from_spec(spec)
with contextlib.redirect_stdout(io.StringIO()): spec.loader.exec_module(g)
poly=g.poly
def resample(pts,n):
    seg=[math.dist(pts[i],pts[(i+1)%len(pts)]) for i in range(len(pts))]; L=sum(seg); out=[]; acc=0; i=0
    for k in range(n):
        target=L*k/n
        while acc+seg[i]<target: acc+=seg[i]; i+=1
        t=(target-acc)/seg[i]; a=pts[i]; b=pts[(i+1)%len(pts)]; out.append((a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t))
    return out
def bez_path(P):
    n=len(P); fmt=lambda v:f"{v:.1f}".rstrip("0").rstrip(".")
    s=f"M{fmt(P[0][0])},{fmt(P[0][1])}"; curves=[]
    for i in range(n):
        p0,p1,p2,p3=P[i-1],P[i],P[(i+1)%n],P[(i+2)%n]
        c1=(p1[0]+(p2[0]-p0[0])/6,p1[1]+(p2[1]-p0[1])/6); c2=(p2[0]-(p3[0]-p1[0])/6,p2[1]-(p3[1]-p1[1])/6)
        s+=f"C{fmt(c1[0])},{fmt(c1[1])} {fmt(c2[0])},{fmt(c2[1])} {fmt(p2[0])},{fmt(p2[1])}"; curves.append((p1,c1,c2,p2))
    return s+"Z",curves
def sample(curves,m=12):
    out=[]
    for p1,c1,c2,p2 in curves:
        for j in range(m):
            t=j/m; u=1-t; out.append(tuple(u**3*p1[k]+3*u*u*t*c1[k]+3*u*t*t*c2[k]+t**3*p2[k] for k in (0,1)))
    return out
best=None
for n in (84,):
    path,curves=bez_path(resample(poly,n)); approx=sample(curves)
    dev=max(min(math.dist(a,b) for b in poly) for a in approx)
    print(n,"chars",len(path),"max_dev_dp",round(dev,3))
    best=(n,path)
n,path=best or (110,bez_path(resample(poly,110))[0])
print("chosen",n,len(path))
json.dump({"ring":path,"seal":json.load(open(os.path.join(HERE,"build","paths.json")))["seal"]},open(os.path.join(HERE,"build","paths_fitted.json"),"w"))
