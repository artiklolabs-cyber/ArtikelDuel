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
