# Artikel Duel: Der Die Das

## 1. Package structure
```
com.artikelduel
├── domain/        Pure Kotlin. No Android imports.
│   ├── Models.kt      DuelCard, ContentPack, Enemy, DuelModifier, DuelConfig, DuelState, DuelEvent, DuelResult
│   └── DuelEngine.kt  The rules. Driven by tick() / answer() / advance(). Unit-testable.
├── data/          Room + repository
│   ├── Db.kt              Entities, DAOs, DuelDatabase (nouns, weaknesses, player_stats)
│   ├── GermanNounPack.kt  ContentPack impl + 30 seed nouns (der/die/das, EN + BN, A1–B2)
│   └── DuelRepository.kt  Deck building, weakness/stat persistence (one transaction)
├── ui/            Compose (Material 3 dark)
│   ├── DuelViewModel.kt   Single StateFlow<DuelUiState>, owns the ticker
│   ├── DuelScreen.kt      Setup, Battle (HUD, shake, floating numbers), Summary sheet, TTS hook
│   └── Theme.kt           #120E0C bg, amber accent, der=blue / die=rose / das=yellow
└── integration/
    └── DuelModule.kt      Event route, nav graph, standalone entry. The only file the host touches.
```

## 2. Key design choices
- **Engine is pure Kotlin.** It exposes `StateFlow<DuelState>` and has no timers or Android deps; the ViewModel
  owns the 50 ms ticker. Same engine runs standalone, inside an Event, or in a JVM unit test.
- **`DuelCard` + `ContentPack` instead of hard-coded nouns.** The engine only sees "prompt, correct choice id,
  hints, choices". German articles are one pack; English grammar is another.
- **`DuelModifier` = pluggable rule config** (card time, duel timer, hints, enemy damage, score multiplier,
  weakness-only). Events just pick one. Presets: Speed Blitz, No-Hint Hardcore, Weakness Revenge, Daily Challenge
  (fixed seed = same deck for everyone that day).
- **`DuelEvent` with an increasing id** triggers one-shot animations (shake, floating numbers) without
  replaying them on recomposition.
- **Weakness loop:** a miss/timeout upserts `weaknesses`, re-queues the card ~3 cards later in the same duel,
  and a card leaves the table after 3 correct answers in a later duel (mastered).
- **Combat:** correct = 10 × combo multiplier (x1 / x2 at 3 / x3 at 6 / x5 at 10). "Quick" (answered in the
  first 40% of the timer) = ×1.5 and double effect on shields. Every 5th combo heals 8 HP.
  Wrong/timeout = combo reset + enemy hit. All numbers are constants at the top of `DuelEngine`.

## 3. Gradle (app module)
```kotlin
plugins { id("com.android.application"); kotlin("android"); id("com.google.devtools.ksp"); kotlin("plugin.compose") }
android { defaultConfig { minSdk = 26 } }   // java.time in the daily challenge
dependencies {
    val room = "2.6.1"
    implementation("androidx.room:room-runtime:$room"); implementation("androidx.room:room-ktx:$room")
    ksp("androidx.room:room-compiler:$room")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.material3:material3"); implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.navigation:navigation-compose:2.8.3")
}
```

## 4. Run standalone
```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) { super.onCreate(b)
        val module = DuelModule(applicationContext)
        setContent { StandaloneDuel(module, onExit = ::finish) }
    }
}
```

## 5. Embed as an Event Mode in the existing German app
1. Copy the package in (or make it a `:duel` Gradle module).
2. Create one `DuelModule` in your Application/DI graph.
3. Replace `GermanNounPack` with an adapter over your existing noun repository so you reuse your nouns, categories,
   CEFR levels and audio. No duplicate data, and `SeedData` can be deleted:
   ```kotlin
   class ExistingAppPack(private val nouns: YourNounRepository) : ContentPack {
       override val id = "de-articles"            // keep stable: weakness rows are keyed by it
       override val choices = listOf(Choice("der","der","der"), Choice("die","die","die"), Choice("das","das","das"))
       override suspend fun cards(category: String?, level: String?) =
           nouns.query(category, level).map { DuelCard(it.id, id, it.word, it.article, mapOf("en" to it.en, "bn" to it.bn), it.category, it.level) }
       // categories(), levels(), cardsByIds(), speechLocale = "de-DE"
   }
   val module = DuelModule(context, pack = ExistingAppPack(repo))
   ```
4. Register the route and add the Event button:
   ```kotlin
   NavHost(nav, startDestination = "home") {
       /* existing destinations */
       duelEventGraph(module) { nav.popBackStack() }
   }
   // Event button (e.g. weekend "Speed Blitz" on A2 Food):
   Button(onClick = { nav.navigate(DuelEventRoute.of("blitz", "Food & Drink", "A2", autoStart = true)) }) { Text("⚔️ Duel Event") }
   ```
   Your event/config system only needs to produce a modifier id (see `DuelModifier.all`) plus optional category/level.
5. Audio: edit `rememberSpeaker()` in `DuelScreen.kt` to play the app's existing pronunciation files instead of TTS.
6. Theme: `DuelTheme` uses the same palette; to inherit the app's theme, remove the `DuelTheme { }` wrapper in `DuelModule.kt`.

## 6. English version later
Add `EnglishGrammarPack : ContentPack` and pass it to `DuelModule`. Nothing else changes.
```kotlin
// "She ___ to school yesterday." with choices went / goed / gone
choices = listOf(Choice("a","A","das"), Choice("b","B","die"), Choice("c","C","der"))   // colorKey picks the button color
DuelCard(id, "en-grammar", prompt = "She ___ to school yesterday.", correctChoiceId = "a", hints = mapOf("bn" to "…"), ...)
```
Choice labels are free text (the UI is already generic); set `speechLocale = "en-US"`.
Notes: `DuelCard.hints` keys ("en", "bn") are shown if present, so any language pair works. Rename `Enemy` names in
`Models.kt` for a new theme. For 4-choice questions, the Row in `BattleScreen` already lays out any number of choices.

## 7. Suggested next steps
- Unit-test `DuelEngine` (inject a seed; assert combo/shield/heal numbers).
- Tune constants after watching 5–10 playtest sessions (HP, timer, heal amount).
- Add case/grammar modifiers: a pack whose cards have 4 choices (e.g. `dem/den/der/des`) works without engine changes.
