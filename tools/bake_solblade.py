"""Bake the animated Sovereign Solblade (Obsidian Knight) hero.

Input  : the animated WebPs (idle / slash / hit / shield / shield_hold, RGBA) from the art pack.
Output : 1) static player_sovereign_solblade_{idle,attack,hurt}.webp on the SHARED sprite canvas (hero cards, fallback)
         2) solblade_anim_{idle,slash,hit,shield_intro,shield_hold}.webp  = sprite sheets for the battle arena
         3) app/src/main/java/com/artikelduel/battle/SolbladeAnimData.kt  = sheet metadata (generated)
 - idle + slash are drawn facing LEFT in the art pack -> flipped here so the hero faces RIGHT (like every player)
 - one common scale for every animation (idle body height -> CHAR_FRAC of the canvas), feet anchored
usage: python tools/bake_solblade.py path/to/art_pack [res_dir] [kt_file]     (pip install pillow numpy)
"""
import os, sys, math
import numpy as np
from PIL import Image, ImageSequence

SRC = sys.argv[1]
RES = sys.argv[2] if len(sys.argv) > 2 else "app/src/main/res/drawable-nodpi"
KT = sys.argv[3] if len(sys.argv) > 3 else "app/src/main/java/com/artikelduel/battle/SolbladeAnimData.kt"

# shared canvas (battle/BattleAssets.kt -> SpriteMetrics)
CW, CH = 1284, 596
FOOT_FRAC, GROUND_FRAC, CHAR_FRAC = 0.40948228, 0.97651005, 0.93959737
Q = float(os.environ.get("SOLBLADE_Q", "0.62"))   # sheet resolution relative to the static canvas (memory vs sharpness)
PAD = 3
MAXTEX = 4096

# anchor = (foot x, ground y) in ORIGINAL frame pixels, AFTER the flip (measured on frame 0)
ANIMS = {
    #  name          file                          flip   frames (indices)          frameMs  anchor
    "idle":         ("obsidian_knight_idle.webp",   True,  list(range(0, 48, 2)),     80,     (470, 833)),
    "slash":        ("obsidian_knight_slash.webp",  True,  list(range(0, 48, 2)),     40,     (270, 505)),
    "hit":          ("obsidian_knight_hit.webp",    False, list(range(4, 36, 2)),     40,     (500, 563)),
    "shield_intro": ("obsidian_knight_shield.webp", False, list(range(0, 60, 2)),     40,     (400, 497)),
    "shield_hold":  ("obsidian_knight_shield_hold.webp", False, list(range(0, 24, 2)), 80,    (400, 497)),
}

def load(name):
    f, flip, idx, _, _ = ANIMS[name]
    fr = [x.convert("RGBA").copy() for x in ImageSequence.Iterator(Image.open(os.path.join(SRC, f)))]
    if flip:
        fr = [x.transpose(Image.FLIP_LEFT_RIGHT) for x in fr]
    return fr

def alpha_bbox(im, thr):
    a = np.array(im)[..., 3]
    ys, xs = np.where(a > thr)
    return int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1

def resize(im, s):
    w, h = max(1, round(im.size[0] * s)), max(1, round(im.size[1] * s))
    return im.convert("RGBa").resize((w, h), Image.LANCZOS).convert("RGBA")   # premultiplied -> no dark fringes

# ---- common scale: idle body height (frame 0) -> CHAR_FRAC * canvas height
idle_all = load("idle")
ib = alpha_bbox(idle_all[0], 24)
BODY_ORIG = ib[3] - ib[1]
S = CHAR_FRAC * CH / BODY_ORIG
print("idle body", BODY_ORIG, "px  -> scale", round(S, 4))

# ---- 1) static frames on the shared canvas
def static(name, frame_i, out):
    fr = load(name)[frame_i]
    ax, ay = ANIMS[name][4]
    sm = resize(fr, S)
    can = Image.new("RGBA", (CW, CH), (0, 0, 0, 0))
    ox, oy = round(FOOT_FRAC * CW - ax * S), round(GROUND_FRAC * CH - ay * S)
    can.alpha_composite(sm, (ox, oy)) if ox >= 0 and oy >= 0 else can.paste(sm, (ox, oy), sm)
    can.save(os.path.join(RES, out), "WEBP", quality=88, alpha_quality=100, method=6)
static("idle", 0, "player_sovereign_solblade_idle.webp")
static("slash", 7, "player_sovereign_solblade_attack.webp")    # sampled idx 7 = original frame 14 (arc at its peak)
static("hit", 1, "player_sovereign_solblade_hurt.webp")         # sampled idx 1 = original frame 6
print("static frames written")

# ---- 2) sprite sheets
meta = {}; total_px = 0
for name, (f, flip, idx, ms, (ax, ay)) in ANIMS.items():
    fr = load(name)
    sel = [fr[i] for i in idx]
    boxes = [alpha_bbox(x, 10) for x in sel]
    x0 = max(0, min(b[0] for b in boxes)); y0 = max(0, min(b[1] for b in boxes))
    x1 = min(sel[0].size[0], max(b[2] for b in boxes)); y1 = min(sel[0].size[1], max(b[3] for b in boxes))
    s = S * Q
    cw = math.ceil((x1 - x0) * s) + 2 * PAD; ch = math.ceil((y1 - y0) * s) + 2 * PAD
    n = len(sel)
    cols = max(1, min(n, MAXTEX // cw)); rows = math.ceil(n / cols)
    assert cols * cw <= MAXTEX and rows * ch <= MAXTEX, (name, cols * cw, rows * ch)
    sheet = Image.new("RGBA", (cols * cw, rows * ch), (0, 0, 0, 0))
    for k, im in enumerate(sel):
        crop = resize(im.crop((x0, y0, x1, y1)), s)
        sheet.paste(crop, ((k % cols) * cw + PAD, (k // cols) * ch + PAD))
    fn = f"solblade_anim_{name}.webp"
    sheet.save(os.path.join(RES, fn), "WEBP", quality=82, alpha_quality=100, method=6)
    meta[name] = dict(cols=cols, frames=n, cw=cw, ch=ch, ax=(ax - x0) * s + PAD, ay=(ay - y0) * s + PAD, ms=ms, size=os.path.getsize(os.path.join(RES, fn)))
    total_px += sheet.size[0] * sheet.size[1]
    print(f"{name:13s} {n:2d} frames cell {cw}x{ch} sheet {sheet.size} file {meta[name]['size']/1e6:.2f} MB")
print("decoded memory ~ %.1f MB (RGBA_8888)" % (total_px * 4 / 1e6))

# ---- 3) Kotlin metadata
def spec(n, loop):
    m = meta[n]
    return (f'    val {n.replace("_i", "I").replace("_h", "H").replace("_", "")} = SheetSpec("solblade_anim_{n}", cols = {m["cols"]}, frames = {m["frames"]}, '
            f'cellW = {m["cw"]}, cellH = {m["ch"]}, anchorX = {m["ax"]:.1f}f, anchorY = {m["ay"]:.1f}f, frameMs = {m["ms"]}, loop = {str(loop).lower()})')
with open(KT, "w") as o:
    o.write("package com.artikelduel.battle\n\n// GENERATED by tools/bake_solblade.py - do not edit by hand.\n\n")
    o.write("internal object SolbladeAnimData {\n")
    o.write(f"    /** Height in sheet pixels of the idle body (= CHAR_FRAC of the sprite canvas); every sheet shares this scale. */\n")
    o.write(f"    const val BODY_PX = {CHAR_FRAC * CH * Q:.2f}f\n")
    for n, loop in [("idle", True), ("slash", False), ("hit", False), ("shield_intro", False), ("shield_hold", True)]:
        o.write(spec(n, loop) + "\n")
    o.write("}\n")
print("wrote", KT)
