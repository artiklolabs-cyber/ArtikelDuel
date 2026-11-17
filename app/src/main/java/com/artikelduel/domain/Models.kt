package com.artikelduel.domain

import kotlin.math.roundToInt

/** One answer button (e.g. der/die/das). Generic so an English pack can supply other choices. */
data class Choice(val id: String, val label: String, val colorKey: String)

/** Content-agnostic quiz card. German noun today, English grammar item tomorrow. */
data class DuelCard(
    val id: Long,
    val packId: String,
    val prompt: String,
    val correctChoiceId: String,
    val hints: Map<String, String>,   // "en" -> "overweight", "bn" -> "অতিরিক্ত ওজন"
    val category: String,
    val level: String,
    val audioText: String = prompt,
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
    companion object {
        val ArtikelScout = Enemy("Artikel Scout", 60, 0, 10, 10)
        val KasusWarden = Enemy("Kasus Warden", 90, 30, 12, 20)
        val TempoDuelist = Enemy("Tempo Duelist", 80, 40, 15, 25)
        val GrammatikMeister = Enemy("Der Grammatik-Meister", 160, 60, 18, 60, isBoss = true)
        val all = listOf(ArtikelScout, KasusWarden, TempoDuelist, GrammatikMeister)
    }
}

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

data class DuelConfig(
    val enemy: Enemy,
    val modifier: DuelModifier = DuelModifier.Standard,
    val category: String? = null,
    val level: String? = null,
    val seed: Long? = null,                // fixed seed => same deck order (daily challenge)
    val playerMaxHp: Int = 100,
)

/** What an outside caller (Event button / deep link) can ask for. */
data class DuelLaunchRequest(
    val modifierId: String? = null,
    val category: String? = null,
    val level: String? = null,
    val enemyName: String? = null,
    val autoStart: Boolean = false,
)

enum class Phase { Question, Feedback, Finished }
enum class Outcome { Victory, Defeat, TimeUp }

/** One-shot UI events; the increasing [id] lets Compose key animations on them. */
sealed interface DuelEvent {
    val id: Long
    data class EnemyHit(override val id: Long, val damage: Int, val quick: Boolean, val shieldBroken: Boolean, val heal: Int) : DuelEvent
    data class PlayerHit(override val id: Long, val damage: Int, val timedOut: Boolean, val chosenId: String?, val correctId: String) : DuelEvent
}

data class DuelResult(
    val outcome: Outcome, val accuracy: Int, val maxCombo: Int, val score: Int,
    val coins: Int, val xp: Int, val answered: Int,
    val missed: List<DuelCard>, val correctIds: Set<Long>, val packId: String,
)

data class DuelState(
    val phase: Phase,
    val card: DuelCard?,
    val enemy: Enemy,
    val playerHp: Int, val playerMaxHp: Int,
    val enemyHp: Int, val enemyShield: Int,
    val combo: Int = 0, val maxCombo: Int = 0,
    val score: Int = 0,
    val cardTimeLeftMs: Long = 0, val cardTimeTotalMs: Long = 1,
    val duelTimeLeftMs: Long = 0,
    val hintRevealed: Boolean = false,
    val answered: Int = 0, val correct: Int = 0,
    val missed: List<DuelCard> = emptyList(),
    val correctIds: Set<Long> = emptySet(),
    val lastEvent: DuelEvent? = null,
    val result: DuelResult? = null,
) {
    val multiplier: Int get() = comboMultiplier(combo)
}

fun comboMultiplier(combo: Int): Int = when {
    combo >= 10 -> 5
    combo >= 6 -> 3
    combo >= 3 -> 2
    else -> 1
}

internal fun Float.pct() = (this * 100).roundToInt()
