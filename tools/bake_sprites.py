"""Normalise raw sprite PNGs into drawable-nodpi WebP frames.
 - one common pixel scale per character (idle body height -> TARGET_H)
 - every frame placed on ONE shared canvas, feet anchored (alpha-weighted foot centroid) & ground-aligned
 - players face right (feet at FOOT_FRAC), enemies/bosses face left (feet at 1-FOOT_FRAC)
 - valid Android resource names: player_/enemy_/boss_ + slug + _idle|_attack|_hurt"""
import os, re, json, sys, numpy as np
from PIL import Image
THR=24; TARGET_H=560; FOOT_BAND=.16; MARGIN=14
SRC=sys.argv[1] if len(sys.argv)>1 else "tools/sprites_src"          # folder with player/ enemy/ boss/ PNGs
OUT=sys.argv[2] if len(sys.argv)>2 else "app/src/main/res/drawable-nodpi"
os.makedirs(OUT,exist_ok=True)
def slug(s): return re.sub(r"[^a-z0-9]+","_",s.lower()).strip("_")
def meas(p):
    im=Image.open(p).convert("RGBA"); a=np.array(im)[...,3]
    ys,xs=np.where(a>THR); x0,x1,y0,y1=int(xs.min()),int(xs.max())+1,int(ys.min()),int(ys.max())+1
    h=y1-y0; band=a[max(y0,y1-int(FOOT_BAND*h)):y1,x0:x1].astype(float); cols=band.sum(0)
    foot=float((cols*np.arange(x0,x1)).sum()/max(cols.sum(),1))
    return im,(x0,y0,x1,y1),foot
groups={}
for d in ["player","enemy","boss"]:
    for f in sorted(os.listdir(f"{SRC}/{d}")):
        m=re.match(r"(.+?)_\s*(Idle|Attack|Hurt)\.png",f); groups.setdefault((d,m.group(1)),{})[m.group(2).lower()]=f"{SRC}/{d}/{f}"
frames=[]  # (d,name,state,crop RGBA scaled, footx_in_crop, h)
for (d,name),st in groups.items():
    idle_im,idle_bb,_=meas(st["idle"]); idle_h=idle_bb[3]-idle_bb[1]; s=TARGET_H/idle_h
    for state,p in st.items():
        im,bb,foot=meas(p); h=bb[3]-bb[1]; ss=s
        if im.size[0]>2500:               # Syntax_Stalker_Hurt outlier (3264px canvas, sparse particles)
            ss=0.85*TARGET_H/h
        crop=im.crop(bb); nw,nh=max(1,round(crop.size[0]*ss)),max(1,round(crop.size[1]*ss))
        crop=crop.resize((nw,nh),Image.LANCZOS)
        frames.append((d,name,state,crop,(foot-bb[0])*ss))
# extents relative to foot (back = away from opponent, fwd = toward)
back=fwd=up=0
for d,name,state,crop,fx in frames:
    l,r=fx,crop.size[0]-fx
    b,f=(l,r) if d=="player" else (r,l)
    back=max(back,b); fwd=max(fwd,f); up=max(up,crop.size[1])
W=int(np.ceil(back+fwd+2*MARGIN)); H=int(np.ceil(up+2*MARGIN))
foot_x_player=back+MARGIN            # px from left edge for right-facing players
ground_y=H-MARGIN
print("canvas",W,H,"aspect %.3f"%(W/H),"back",round(back),"fwd",round(fwd),"up",up)
tot=0; names=[]
for d,name,state,crop,fx in frames:
    cx = foot_x_player if d=="player" else W-foot_x_player
    canvas=Image.new("RGBA",(W,H),(0,0,0,0))
    ox=round(cx-fx); oy=ground_y-crop.size[1]
    canvas.paste(crop,(ox,oy),crop)
    fn=f"{d}_{slug(name)}_{state}.webp"; canvas.save(f"{OUT}/{fn}","WEBP",quality=88,alpha_quality=100,method=6)
    tot+=os.path.getsize(f"{OUT}/{fn}"); names.append(fn)
print(len(names),"files, total %.1f MB"%(tot/1e6))
json.dump({"W":W,"H":H,"aspect":W/H,"footFrac":foot_x_player/W,"groundFrac":ground_y/H,"charFrac":TARGET_H/H,"files":names},open("tools/sprite_metrics.json","w"),indent=1)
print("copy these constants into battle/BattleAssets.kt -> SpriteMetrics")
