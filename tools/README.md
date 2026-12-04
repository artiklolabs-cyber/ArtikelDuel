# Sprite pipeline

`bake_sprites.py` turns the raw art (`player/`, `enemy/`, `boss/`, files like `Name_Idle.png`, `Name_Attack.png`, `Name_Hurt.png`)
into the normalised WebP frames in `app/src/main/res/drawable-nodpi/`:

* one shared canvas for ALL frames (feet anchored, ground aligned) so swapping poses never makes a fighter jump or resize
* one pixel scale per character (idle body height), so lunges / hurt frames keep their natural size
* resource-safe names: `player_<slug>_idle|attack|hurt`, `enemy_<slug>_…`, `boss_<slug>_…`
* 87 MB of source PNG -> ~4.5 MB of WebP

```
pip install pillow numpy
python tools/bake_sprites.py path/to/raw_art app/src/main/res/drawable-nodpi
```
If the canvas size changes (new art with bigger effects), copy the printed values from `tools/sprite_metrics.json`
into `SpriteMetrics` in `battle/BattleAssets.kt`.

Add a hero/enemy: bake the 3 PNGs, then add one line in `SpriteCatalog` (heroes) or an `Enemy` entry in `domain/Models.kt`
(enemy sprites are found automatically from `Enemy.id`).

## Animated hero (Sovereign Solblade / Obsidian Knight)
`bake_solblade.py` turns the animated art pack (`obsidian_knight_{idle,slash,hit,shield,shield_hold}.webp`) into
sprite sheets (`solblade_anim_*.webp`), the three static poses for hero cards, and `battle/SolbladeAnimData.kt`.
Idle and slash are flipped so the hero faces right. `SOLBLADE_Q` (default 0.62; the shipped build used 0.56) trades sharpness for memory.
```
python tools/bake_solblade.py path/to/art_pack
```

## Downloadable hero animations (Astral Lexicon-Archon, Mythic Valkyrie-Vanguard)
`bake_hero_packs.py` bakes `astral_*` / `golden_winged_*` art into `hero-packs/<hero_id>/*.webp` (sprite sheets + a portrait) and the
metadata `battle/HeroPackData.kt`. The sheets are not in the APK: the Heroes page shows a Download button on the hero
(`HeroPackStore`, files in `filesDir/hero_packs/`); without it the hero keeps its old static sprites.
Commit the `hero-packs/` folder (the repo must be public) and set `HeroPackConfig.BASE_URL` in `battle/HeroPacks.kt`.
After re-baking with new art, raise `VERSION` in the script so players re-download.
```
python tools/bake_hero_packs.py path/to/art_pack
```

## Battle answer buttons (der / die / das)
`bake_article_buttons.py` bakes the three animated button webps into `btn_article_{der,die,das}.webp` sprite sheets (bundled, ~0.8 MB each)
and `battle/ArticleButtonData.kt`. `BTN_W` (default 300; shipped 264) and `BTN_STEP` (every Nth frame, default 3) trade sharpness / smoothness for memory.
