"""Bake NEW enemy / boss sprites onto the EXISTING shared canvas (tools/sprite_metrics.json), so nothing else has to change.
Usage: python tools/bake_extra_sprites.py <raw_dir> <enemy|boss> [out_dir]
raw_dir holds files like  Asche-Bogenschütze_Idle.png / _Attack.png / _Hurt.png
Frames that would overflow the canvas are scaled down to fit. Output: <kind>_<slug>_idle|attack|hurt.webp"""
import os, re, sys, json, numpy as np
from PIL import Image
THR=24; TARGET_H=560; FOOT_BAND=.16
raw, kind = sys.argv[1], sys.argv[2]
out = sys.argv[3] if len(sys.argv)>3 else "app/src/main/res/drawable-nodpi"
M = json.load(open(os.path.join(os.path.dirname(__file__), "sprite_metrics.json")))
W, H = M["W"], M["H"]; foot_player = M["footFrac"]*W; ground = round(M["groundFrac"]*H); cx = W - foot_player   # enemies face left
def slug(s):
    for a,b in (("ä","ae"),("ö","oe"),("ü","ue"),("ß","ss")): s=s.lower().replace(a,b)
    return re.sub(r"[^a-z0-9]+","_",s).strip("_")
def meas(p):
    im=Image.open(p).convert("RGBA"); a=np.array(im)[...,3]
    ys,xs=np.where(a>THR); x0,x1,y0,y1=int(xs.min()),int(xs.max())+1,int(ys.min()),int(ys.max())+1
    h=y1-y0; band=a[max(y0,y1-int(FOOT_BAND*h)):y1,x0:x1].astype(float); cols=band.sum(0)
    return im,(x0,y0,x1,y1),float((cols*np.arange(x0,x1)).sum()/max(cols.sum(),1))
groups={}
for f in sorted(os.listdir(raw)):
    m=re.match(r"(.+?)_\s*(Idle|Attack|Hurt)\.png",f)
    if m: groups.setdefault(m.group(1),{})[m.group(2).lower()]=os.path.join(raw,f)
os.makedirs(out,exist_ok=True)
for name,st in groups.items():
    _,bb,_=meas(st["idle"]); s=TARGET_H/(bb[3]-bb[1])
    for state,p in st.items():
        im,bb,foot=meas(p); crop=im.crop(bb); ss=s
        left=(foot-bb[0])*ss; right=(bb[2]-foot)*ss; up=(bb[3]-bb[1])*ss
        fit=min(1.0,(cx-6)/max(left,1),(W-cx-6)/max(right,1),(ground-6)/max(up,1))   # facing left: "left" is forward
        ss*=fit
        crop=crop.resize((max(1,round(crop.size[0]*ss)),max(1,round(crop.size[1]*ss))),Image.LANCZOS)
        canvas=Image.new("RGBA",(W,H),(0,0,0,0)); fx=(foot-bb[0])*ss
        canvas.paste(crop,(round(cx-fx),ground-crop.size[1]),crop)
        fn=f"{kind}_{slug(name.replace('_',' '))}_{state}.webp"
        canvas.save(os.path.join(out,fn),"WEBP",quality=88,alpha_quality=100,method=6)
        print(fn, "fit %.2f"%fit)
