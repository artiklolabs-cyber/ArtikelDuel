# Artikel Duel: Der Die Das

German article (der / die / das) battle RPG. Kotlin · Jetpack Compose (Material 3, dark) · Room · MVVM / unidirectional data flow.

## 1. Package structure
```
com.artikelduel
├── MainActivity.kt          standalone host (StandaloneDuel)
├── domain/                  pure Kotlin, no Android
│   ├── Models.kt            DuelCard, ContentPack, Enemy (8: 5 enemies + 3 bosses), DuelModifier, DuelConfig, DuelEvent, DuelResult
│   └── DuelEngine.kt        the rules: tick() / answer() / advance(), enemy intents, combo, shields
├── data/                    Room + repository (nouns, weaknesses, player_stats), GermanNounPack
├── feedback/                SoundEffects (no-op / tone / SoundPool), DuelFeedback (BattleCue -> sound + haptics), SpeechHelper (TTS)
├── ui/                      Theme, Components, Lobby (LobbyScreen + LobbyViewModel), ScreenEffects (landscape + immersive)
├── battle/                  STEP 1: the landscape arena
│   ├── BattleAssets.kt      SpritePose, CharacterSpriteSet, CharacterAsset, EnemyAsset, SpriteCatalog, SpriteMetrics
│   ├── BattleUiState.kt     BattleUiState, BattlePhase, BattleTiming, Projectile/HitFx/FloatingText
│   ├── BattleViewModel.kt   engine + round timeline + Listen + Hint + summary hand-off
│   ├── BattleScreen.kt      BattleRoute + 3-zone layout (world / UI / fighters+FX / overlays)
│   ├── ArenaViews.kt        FighterSprite, ProjectileLayer, ImpactBurst, DamageVignette, shake, FloatingNumber, background
│   ├── CenterPanel.kt       Time / Combo / Score, word card, Listen + Hint, der / die / das
│   ├── SidePanels.kt        player HUD (+ character selector), enemy HUD (+ Next intent)
│   ├── BattleSummary.kt     end-of-duel overlay
│   └── CharacterStore.kt    equipped-hero hook
└── integration/DuelModule.kt   DuelModule, DuelEventRoute, duelEventGraph(), StandaloneDuel()
```
Sprites: `app/src/main/res/drawable-nodpi/{player,enemy,boss}_<slug>_{idle,attack,hurt}.webp` (39 frames, ~4.5 MB). See `tools/README.md`.

## 2. How the battle works
**Screens.** Lobby (portrait or landscape) -> `event/duel/battle` (forced landscape, immersive). `LandscapeImmersiveEffect` sets
`SCREEN_ORIENTATION_SENSOR_LANDSCAPE` and hides the system bars on entry and restores the *previous* orientation and bars on exit.
The manifest handles `configChanges`, so rotating never re-creates the Activity (TTS and animations survive).

**Layout (3 zones).** Left: `You`, HP, Focus (combo progress) and a hero selector; player sprite on the ground line with a shadow.
Center: Time / Combo / Score, word card (noun, level + category, `Listen`, `Hint`), `der` `die` `das`.
Right: enemy name (BOSS tag), HP, Shield, "Next intent" chip; enemy/boss sprite (bosses scaled 1.12x).

**Round timeline** (`BattleViewModel`, durations in `BattleTiming`):
```
answer / timeout -> engine resolves
 -> PLAYER_ATTACKING (correct)  player: attack pose + lunge + projectile   | enemy: hurt, recoil, white flash, shake, floating numbers
 -> ENEMY_ATTACKING  (wrong/time up) enemy: attack pose + lunge + projectile | player: hurt, red flash, vignette, shake, -HP, true article highlighted, word logged as weakness
 -> ROUND_RESULT (hold) -> engine.advance() -> next card (IDLE) or summary
```
* HP / score / combo are committed at the moment of **impact**, not at tap time, so bars drop exactly when the hit lands.
* **Rapid taps:** input is accepted only in `IDLE`, plus a synchronous `locked` flag closes the one-frame gap; the engine also rejects answers outside the question phase. Animations are `Animatable`s keyed by event ids, so overlapping events can never corrupt state.
* Card timer pauses while the app is backgrounded or the leave dialog is open.
* Floating numbers: `-25`, `CRIT -40!`, `SHIELD -30`, `SHIELD BROKEN`, `-10` (player), `+8 HP`.
* **Listen**: German TTS owned by the ViewModel; the pill shows Loading / Speaking / "No German voice" / "Audio unavailable".
* **Hint**: toggles EN + BN meaning; disabled in No-Hint Hardcore. After a miss the meaning is always revealed (learning moment).
* Summary: victory / defeat / time up, final score, accuracy, max combo, XP, coins, missed words, **Play Again**, **Practice Weaknesses**, **Back to Lobby**.

## 3. Sprites & assets
`SpriteCatalog` resolves drawables **by name**, so the project compiles and runs (with a placeholder silhouette) even if frames are missing.
All frames share one canvas (`SpriteMetrics`): feet-anchored and ground-aligned, so pose swaps never jump or resize.
Players face right (feet at 41% of the canvas width), enemies/bosses face left (mirrored anchor).
Add a hero: bake 3 PNGs (`tools/bake_sprites.py`), add one line in `SpriteCatalog.characters`.
Add an enemy: add an `Enemy` in `domain/Models.kt` (sprites are found from `Enemy.id`, e.g. `boss_die_ausnahmen_hexe_idle`).

## 4. Gradle (app module)
Compose BOM 2024.10.01, Material 3, `material-icons-extended`, `activity-compose`, `lifecycle-viewmodel-compose` / `lifecycle-runtime-compose` 2.8.6,
`navigation-compose` 2.8.3, Room 2.6.1 (KSP). minSdk 26. CI: `.github/workflows/android-build.yml`.

## 5. Run standalone
```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) { super.onCreate(b)
        val module = DuelModule(applicationContext)
        setContent { StandaloneDuel(module, onExit = ::finish) }
    }
}
```

## 6. Embed as an Event Mode in the German app
```kotlin
val module = DuelModule(context, pack = ExistingAppPack(repo))          // your nouns, levels, audio
NavHost(nav, startDestination = "home") {
    /* existing destinations */
    duelEventGraph(module, nav, onResult = { r -> events.award(r.eventId, r.score, r.xp) }) { nav.popBackStack() }
}
Button(onClick = { nav.navigate(DuelEventRoute.of("blitz", "Food & Drink", "A2", autoStart = true,
    eventId = "weekend-1", eventTitle = "Weekend Blitz")) }) { Text("Duel Event") }
```
* `DuelEventRoute.of(...)` opens the lobby (prefilled, optionally auto-starting). `DuelEventRoute.battle(config, characterId)` goes straight into the arena.
* `duelEventGraph` now takes the `NavController` (it registers the lobby and the battle destination).
* `onResult` fires once per finished duel after Room is updated; `DuelResult` includes `eventId` and `modifierId`.
* `ContentPack` adapter sketch:
```kotlin
class ExistingAppPack(private val nouns: YourNounRepository) : ContentPack {
    override val id = "de-articles"          // keep stable: weakness rows are keyed by it
    override val choices = listOf(Choice("der","der","der"), Choice("die","die","die"), Choice("das","das","das"))
    override val speechLocale = "de-DE"
    override suspend fun cards(category: String?, level: String?) =
        nouns.query(category, level).map { DuelCard(it.id, id, it.word, it.article, mapOf("en" to it.en, "bn" to it.bn), it.category, it.level) }
    // categories(), levels(), cardsByIds()
}
```

## 7. English version later
Add `EnglishGrammarPack : ContentPack` and pass it to `DuelModule`; nothing else changes. Choice labels are free text, `colorKey` picks the
button color, `speechLocale = "en-US"`. Hints show `en` / `bn` / `note` keys if present.

## 8. Hooks for the next steps
| Step | Where it plugs in |
|---|---|
| 2. Coin-unlocked characters | implement `CharacterStore` (Room + coins); `CharacterAsset.unlocked` / `price` already drive the selector (locked heroes show their price and stay disabled) |
| 3. A1 -> A2 journey map | each level builds a `DuelConfig(category, level, enemy, ...)` and navigates `DuelEventRoute.battle(config)` |
| 4. Missions, tickets, PvP | `onResult(DuelResult)` (score, accuracy, maxCombo, missed, eventId, modifierId); `DuelModifier` presets for event rules |

## 9. Not verified yet
This environment had no Android SDK/Gradle/network, so the code was desk-checked and statically linted but **not compiled or run on a device**.
First thing to do: build it (CI workflow), then playtest the timings in `BattleTiming` and the arena proportions in `BattleArena` (`charH`, `groundFrac`, foot X positions).
