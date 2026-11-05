import os
os.makedirs(os.path.join(os.path.dirname(os.path.abspath(__file__)),'build'),exist_ok=True)
# 素日图标几何（生成脚本）。运行：python suri_icon_geometry.py && python suri_icon_fit.py，输出在 build/（已 gitignore）。
# 逆时针一笔圆，缺口约 40°（右上），圆头压笔入锋，内外缘都有低频起伏，末端略内收出锋；朱印在右下角。
import math, json, sys
from PIL import Image, ImageDraw
CX, CY, R = 55.5, 52.5, 19.0
START, SWEEP = 284.0, 322.0
TMAX, N = 9.6, 480
def thick(u):
    head = 1 + 0.06*math.exp(-(u/0.05)**2)                      # 入锋处略鼓
    press = 1 + 0.09*math.sin(2*math.pi*(1.15*u)+0.9)            # 行笔收放
    taper = (1-u**2.6)**0.8
    return max(0.35, TMAX*head*press*taper)
def ripple(u, phase): return 0.38*math.sin(2*math.pi*(2.4*u)+phase)+0.18*math.sin(2*math.pi*(5.3*u)+phase*1.7)
def radius(u): return R + 0.5*math.sin(2*math.pi*0.9*u+0.3) - 2.4*max(0,u-0.80)/0.20   # 末端内收，指向起笔
def P(r,deg): a=math.radians(deg); return (CX+r*math.cos(a), CY+r*math.sin(a))
outer=[];inner=[]
for i in range(N+1):
    u=i/N; d=START-SWEEP*u; t=thick(u); r=radius(u)
    outer.append(P(r+t/2+ripple(u,0.0),d)); inner.append(P(r-t/2+0.7*ripple(u,2.1),d))
# 圆头：以起点为中心、半径 t0/2*1.05 的半圆，向笔画后方（顺时针方向）鼓出，略向外偏表现斜压
t0=thick(0); r0=radius(0); c=P(r0+0.4,START+0.6)
rad=math.radians(START); fx,fy=math.sin(rad),-math.cos(rad)   # 逆时针前进方向
rx,ry=math.cos(rad),math.sin(rad)
cap=[]
for k in range(1,24):
    phi=math.pi*k/24
    s=t0/2*1.02; back=0.45
    vx=-rx*math.cos(phi)*s-fx*math.sin(phi)*s*back; vy=-ry*math.cos(phi)*s-fy*math.sin(phi)*s*back
    cap.append((c[0]+vx, c[1]+vy))
poly=outer+inner[::-1]+cap
f=lambda p:f"{p[0]:.2f},{p[1]:.2f}"
path=lambda pts:"M"+f(pts[0])+"".join("L"+f(p) for p in pts[1:])+"Z"
S=6.8; sc=P(R+11.2,133.0); x0,y0=sc[0]-S/2,sc[1]-S/2
seal=[(x0+0.25,y0),(x0+S,y0+0.2),(x0+S-0.15,y0+S),(x0,y0+S-0.25)]
dist=lambda a,b:math.hypot(a[0]-b[0],a[1]-b[1])
edge=[(seal[k][0]+(seal[(k+1)%4][0]-seal[k][0])*j/20, seal[k][1]+(seal[(k+1)%4][1]-seal[k][1])*j/20) for k in range(4) for j in range(20)]
tail=outer[-1]
gap_deg=360-SWEEP
print(json.dumps({"max_r":round(max(dist(p,(54,54)) for p in poly+seal),2),"seal_gap_to_stroke":round(min(dist(a,b) for a in edge for b in poly),2),"seal_to_tail":round(min(dist(a,tail) for a in edge),2),"gap_deg":gap_deg,"max_t":round(max(thick(i/N) for i in range(N+1)),2)}))
import os
HERE=os.path.dirname(os.path.abspath(__file__))
json.dump({"ring":path(poly),"seal":path(seal)},open(os.path.join(HERE,"build","paths.json"),"w"))
K=8; BG=(0xDA,0xDB,0xE0)
def render(ink,paper,red):
    img=Image.new("RGB",(108*K,108*K),paper); d=ImageDraw.Draw(img)
    d.polygon([(x*K,y*K) for x,y in poly],fill=ink); d.polygon([(x*K,y*K) for x,y in seal],fill=red); return img
def masked(img,shape):
    m=Image.new("L",img.size,0); md=ImageDraw.Draw(m); a,b=18*K,90*K
    (md.ellipse([a,a,b,b],fill=255) if shape=="circle" else md.rounded_rectangle([a,a,b,b],radius=20*K,fill=255))
    out=Image.new("RGB",img.size,BG); out.paste(img,(0,0),m); return out.crop((16*K,16*K,92*K,92*K)).resize((280,280),Image.LANCZOS)
light=render((0x1C,0x1B,0x1A),(0xF3,0xF2,0xEF),(0xA8,0x32,0x2A)); dark=render((0xEC,0xE8,0xE0),(0x16,0x16,0x16),(0xC4,0x4A,0x3A))
tiles=[masked(light,"circle"),masked(light,"squircle"),masked(dark,"squircle")]
row=Image.new("RGB",(3*300+3*72+20,300),BG); x=0
for t in tiles: row.paste(t,(x,10)); x+=300
for t in tiles: row.paste(t.resize((56,56),Image.LANCZOS),(x,122)); x+=72
row.save(os.path.join(HERE,"build","preview.png"))
