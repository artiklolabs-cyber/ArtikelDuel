package com.artikelduel.domain

/** One answer button (e.g. der/die/das). Generic so an English pack can supply other choices. */
data class Choice(val id: String, val label: String, val colorKey: String)

/** Content-agnostic quiz card. German noun today, English grammar item tomorrow. */
data class DuelCard(
    val id: Long,
    val packId: String,
    val prompt: String,
    val correctChoiceId: String,
    val hints: Map<String, String>,   // "en", "bn", optional "note" (short clue)
    val category: String,
    val level: String,
    val audioText: String = prompt,
    val iconKey: String = "",          // optional category icon key from the sheet (empty = derive from category)
)

/** Swap this to swap the whole game's content (German nouns, English grammar, ...). */
interface ContentPack {
    val id: String
    val title: String
    val choices: List<Choice>
    val speechLocale: String                // BCP-47, used for TTS
    suspend fun categories(): List<String>
    suspend fun levels(): List<String>
    suspend fun cards(category: String?, level: String?): List<DuelCard>   // null = All / Mixed
    suspend fun cardsByIds(ids: Collection<Long>): List<DuelCard>
}

data class Enemy(
    val name: String, val maxHp: Int, val maxShield: Int,
    val attack: Int, val reward: Int, val isBoss: Boolean = false,
) {
    /** Stable key, also used to look up this enemy's sprites: boss_/enemy_ + id + _idle|_attack|_hurt */
    val id: String get() = slug(name)

    companion object {
        val ArtikelScout = Enemy("Artikel Scout", 60, 0, 10, 10)
        val GenderTrickster = Enemy("Gender Trickster", 70, 20, 11, 15)
        val KasusWarden = Enemy("Kasus Warden", 90, 30, 12, 20)
        val TempoDuelist = Enemy("Tempo Duelist", 80, 40, 15, 25)
        val SyntaxStalker = Enemy("Syntax Stalker", 100, 25, 13, 22)
        val DeklinationShade = Enemy("Deklination Shade", 95, 35, 14, 24)
        val KasusBrute = Enemy("Kasus Brute", 120, 20, 16, 28)
        val KonjunktionSentinel = Enemy("Konjunktion Sentinel", 110, 45, 15, 28)
        val PluralSwarmMage = Enemy("Plural Swarm-Mage", 90, 30, 17, 26)
        val PraepositionRaider = Enemy("Präposition Raider", 100, 25, 18, 30)
        val GrammatikMeister = Enemy("Der Grammatik-Meister", 160, 60, 18, 60, isBoss = true)
        val AusnahmenHexe = Enemy("Die Ausnahmen-Hexe", 180, 70, 19, 65, isBoss = true)
        val ChaosKonstrukt = Enemy("Das Chaos-Konstrukt", 200, 80, 20, 70, isBoss = true)
        val ImperativTitan = Enemy("Der Imperativ-Titan", 220, 90, 22, 75, isBoss = true)
        val SatzbauKoenigin = Enemy("Die Satzbau-Königin", 240, 100, 23, 80, isBoss = true)
        val NeutralOrakel = Enemy("Das Neutral-Orakel", 260, 110, 24, 85, isBoss = true)

        // 10 advanced enemies for the B1 / B2 zones (the first 10 stay in A1 / A2)
        val SilbenSpaeher = Enemy("Silben-Späher", 110, 30, 16, 32)
        val AscheBogenschuetze = Enemy("Asche-Bogenschütze", 115, 35, 17, 34)
        val EndungHexe = Enemy("Endung-Hexe", 120, 40, 17, 36)
        val PluralWaechter = Enemy("Plural-Wächter", 130, 45, 18, 38)
        val UmlautGreif = Enemy("Umlaut-Greif", 130, 40, 19, 40)
        val SchattenSchreiber = Enemy("Schatten-Schreiber", 135, 45, 19, 42)
        val GlutVerzauberer = Enemy("Glut-Verzauberer", 140, 50, 20, 44)
        val KompositumSchmied = Enemy("Kompositum-Schmied", 150, 55, 20, 46)
        val NebelKlingenmeister = Enemy("Nebel-Klingenmeister", 150, 50, 21, 48)
        val RunenGolem = Enemy("Runen-Golem", 170, 70, 22, 52)
        // three new bosses: the B2 zone boss gate
        val AstralMonolith = Enemy("Das Astral-Monolith", 280, 120, 25, 90, isBoss = true)
        val WortKaiser = Enemy("Der Wort-Kaiser", 300, 130, 26, 95, isBoss = true)
        val SchattenMatriarchin = Enemy("Die Schatten-Matriarchin", 320, 140, 28, 100, isBoss = true)

        /** The 10 regular enemies, weakest first. */
        val regulars = listOf(
            ArtikelScout, GenderTrickster, KasusWarden, TempoDuelist, SyntaxStalker,
            DeklinationShade, KasusBrute, KonjunktionSentinel, PluralSwarmMage, PraepositionRaider,
        )
        /** The 6 bosses, weakest first. */
        val bosses = listOf(GrammatikMeister, AusnahmenHexe, ChaosKonstrukt, ImperativTitan, SatzbauKoenigin, NeutralOrakel)
        /** The 10 advanced enemies (B1 / B2), weakest first. */
        val advanced = listOf(
            SilbenSpaeher, AscheBogenschuetze, EndungHexe, PluralWaechter, UmlautGreif,
            SchattenSchreiber, GlutVerzauberer, KompositumSchmied, NebelKlingenmeister, RunenGolem,
        )
        /** The 3 B2 bosses. */
        val bossesB2 = listOf(AstralMonolith, WortKaiser, SchattenMatriarchin)
        val all = regulars + advanced + bosses + bossesB2
        fun byId(id: String?) = all.firstOrNull { it.id == id }
    }
}

/** "Der Grammatik-Meister" -> "der_grammatik_meister" (safe Android resource / route key). */
fun slug(s: String): String = s.lowercase()
    .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
    .replace(Regex("[^a-z0-9]+"), "_").trim('_')

/** What the enemy will do if the player misses the CURRENT card. Shown as a "Next" cue. */
enum class EnemyIntent { Strike, Heavy, Guard }

const val GUARD_SHIELD_GAIN = 15
private const val HEAVY_MULTIPLIER = 1.5f

/** Deterministic pattern so the cue is honest: every 4th turn is Heavy; shielded enemies Guard on turn 1. */
fun intentFor(turn: Int, enemy: Enemy): EnemyIntent = when {
    turn % 4 == 3 -> EnemyIntent.Heavy
    turn % 4 == 1 && enemy.maxShield > 0 -> EnemyIntent.Guard
    else -> EnemyIntent.Strike
}
fun heavyMultiplier() = HEAVY_MULTIPLIER

/** Pluggable rule tweaks. The Event system only has to pass one of these in. */
data class DuelModifier(
    val id: String,
    val title: String,
    val cardTimeMs: Long = 8_000,
    val duelTimeMs: Long? = null,          // overall timer (null = untimed)
    val hintsEnabled: Boolean = true,
    val enemyDamageMultiplier: Float = 1f,
    val scoreMultiplier: Float = 1f,
    val weaknessOnly: Boolean = false,
) {
    /** One-line description for the lobby. */
    val summary: String
        get() = buildString {
            append("${cardTimeMs / 1000}s per card")
            duelTimeMs?.let { append(" · ${it / 1000}s total") }
            append(if (hintsEnabled) " · hints on" else " · no hints")
            if (enemyDamageMultiplier != 1f) append(" · enemy ×$enemyDamageMultiplier")
            if (weaknessOnly) append(" · missed words only")
            if (scoreMultiplier != 1f) append(" · score ×$scoreMultiplier")
        }

    companion object {
        val Standard = DuelModifier("standard", "Standard")
        val SpeedBlitz = DuelModifier("blitz", "Speed Blitz", cardTimeMs = 4_000, duelTimeMs = 60_000, scoreMultiplier = 1.5f)
        val NoHintHardcore = DuelModifier("hardcore", "No-Hint Hardcore", hintsEnabled = false, enemyDamageMultiplier = 1.5f, scoreMultiplier = 2f)
        val WeaknessRevenge = DuelModifier("revenge", "Weakness Revenge", weaknessOnly = true, scoreMultiplier = 1.25f)
        val DailyChallenge = DuelModifier("daily", "Daily Challenge", cardTimeMs = 6_000, scoreMultiplier = 1.5f)
        val all = listOf(Standard, SpeedBlitz, NoHintHardcore, WeaknessRevenge, DailyChallenge)
        fun byId(id: String?) = all.firstOrNull { it.id == id }
    }
}

/** Everything the engine needs to run one duel. Self-contained and serialisable-friendly. */
data class DuelConfig(
    val enemy: Enemy,
    val modifier: DuelModifier = DuelModifier.Standard,
    val category: String? = null,
    val level: String? = null,
    val seed: Long? = null,                // fixed seed => same deck order (daily challenge)
    val playerMaxHp: Int = 100,
    val characterId: String = CharacterRules.STARTER_ID,   // equipped hero: tier power (CharacterRules)
    val characterLevel: Int = 1,           // equipped hero level 1..5: stacks on the tier power
    val eventId: String? = null,           // set when launched from the host app's Event button
    val journeyNodeId: String? = null,     // set when launched from a Journey Map node (result => stars)
    val minDeckSize: Int = 0,              // top up tiny categories with same-category words of other levels
    val part: Int = 0,                     // 0-based part of the category's words at this level (Journey multi-stage)
    val parts: Int = 1,                    // how many progressive parts the category is split into
)

/** What an outside caller (Event button / deep link) can ask for. */
data class DuelLaunchRequest(
    val modifierId: String? = null,
    val category: String? = null,
    val level: String? = null,
    val enemyName: String? = null,
    val autoStart: Boolean = false,
    val eventId: String? = null,
    val eventTitle: String? = null,
)

enum class Phase { Question, Feedback, Finished }
enum class Outcome { Victory, Defeat, TimeUp }

/** One-shot UI events; the increasing [id] lets Compose key animations/sounds on them. */
sealed interface DuelEvent {
    val id: Long

    data class EnemyHit(
        override val id: Long,
        val hpDamage: Int, val shieldDamage: Int,
        val quick: Boolean, val crit: Boolean,
        val shieldBroken: Boolean, val heal: Int, val combo: Int,
    ) : DuelEvent {
        val milestone: Boolean get() = combo == 3 || combo == 6 || combo == 10
    }

    data class PlayerHit(
        override val id: Long,
        val damage: Int, val timedOut: Boolean,
        val chosenId: String?, val correctId: String,
        val intent: EnemyIntent, val shieldGain: Int,
    ) : DuelEvent
}

data class DuelResult(
    val outcome: Outcome, val accuracy: Int, val maxCombo: Int, val score: Int,
    val coins: Int, val xp: Int, val answered: Int,
    val missed: List<DuelCard>, val correctIds: Set<Long>, val packId: String,
    val modifierId: String, val eventId: String?,
    val journeyNodeId: String? = null,
    val playerHp: Int = 0, val playerMaxHp: Int = 100,     // HP left at the end (2-star rule)
    val correctCount: Int = 0,                             // correct answers (repeats included)
    val quickHits: Int = 0,                                // correct answers given in the fast window (3-star rule)
)

data class DuelState(
    val phase: Phase,
    val card: DuelCard?,
    val enemy: Enemy,
    val playerHp: Int, val playerMaxHp: Int,
    val enemyHp: Int, val enemyShield: Int,
    val intent: EnemyIntent = EnemyIntent.Strike,
    val intentDamage: Int = 0,
    val combo: Int = 0, val maxCombo: Int = 0,
    val score: Int = 0,
    val cardTimeLeftMs: Long = 0, val cardTimeTotalMs: Long = 1,
    val duelTimeLeftMs: Long = 0,
    val hintRevealed: Boolean = false,
    val answered: Int = 0, val correct: Int = 0, val quickHits: Int = 0,
    val missed: List<DuelCard> = emptyList(),
    val correctIds: Set<Long> = emptySet(),
    val lastEvent: DuelEvent? = null,
    val result: DuelResult? = null,
    val noDamageArmed: Boolean = false,            // ability: the next enemy hit is blocked
    val doubleComboArmed: Boolean = false,         // ability: the next correct answer counts as x2 combo
) {
    val multiplier: Int get() = comboMultiplier(combo)
}

fun comboMultiplier(combo: Int): Int = when {
    combo >= 10 -> 5
    combo >= 6 -> 3
    combo >= 3 -> 2
    else -> 1
}
