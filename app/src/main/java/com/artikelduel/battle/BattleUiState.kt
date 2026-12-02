package com.artikelduel.battle

import com.artikelduel.data.CategoryMetaEntity
import com.artikelduel.data.JourneyReward
import com.artikelduel.domain.AbilityType
import com.artikelduel.domain.MeaningMode
import com.artikelduel.domain.*
import com.artikelduel.feedback.SpeechState

/** Where we are in one answer -> animation -> next-card round. */
enum class BattlePhase { IDLE, PLAYER_ATTACKING, ENEMY_ATTACKING, ROUND_RESULT }

/** Single source of truth for all animation timing (ms). The ViewModel sequences, the UI interpolates. */
object BattleTiming {
    const val LUNGE_MS = 260L          // attacker lunges + projectile flies
    const val IMPACT_MS = 380L         // defender hurt: recoil, flash, shake
    const val RETURN_MS = 280L         // attacker returns to its spot
    const val HOLD_HIT_MS = 120L       // short beat before the next card after a correct answer
    const val HOLD_MISS_MS = 550L      // long enough to see the highlighted correct article
    const val HOLD_DOWN_MS = 650L      // extra beat when a fighter is knocked out
    const val FLOAT_MS = 1_000L        // floating number lifetime
}

/** A travelling energy slash / orb. [crit] makes it bigger and whiter. */
data class Projectile(val id: Long, val from: Side, val crit: Boolean)

/** A landed hit; drives recoil, flash, burst, shake and vignette on [target]. */
data class HitFx(val id: Long, val target: Side, val crit: Boolean, val shieldBreak: Boolean)

enum class FloatKind { Damage, Crit, Shield, Heal, Hurt, Info }
/** [slot] stacks simultaneous numbers on one fighter (0 = lowest) so they never overlap. */
data class FloatingText(val id: Long, val text: String, val kind: FloatKind, val side: Side, val slot: Int = 0)

/** Countdown values, kept OUT of [BattleUiState] because they change every 50 ms. */
data class BattleTimer(val cardLeftMs: Long = 0, val cardTotalMs: Long = 1, val duelLeftMs: Long? = null)

/** Launch arguments: everything a duel needs. Event / journey / mission screens just build one of these. */
data class BattleArgs(val config: DuelConfig, val characterId: String? = null)

/** Immutable UI state for the landscape arena (unidirectional data flow). */
data class BattleUiState(
    val loading: Boolean = true,
    val error: String? = null,

    // content
    val choices: List<Choice> = emptyList(),
    val card: DuelCard? = null,

    // fighters (values shown on screen; committed at the moment of impact, not at tap time)
    val player: CharacterAsset = CharacterAsset.Placeholder,
    val enemy: Enemy = Enemy.ArtikelScout,
    val enemyAsset: EnemyAsset = EnemyAsset.Placeholder,
    val playerLevel: Int = 1,              // equipped hero level 1..5 (drives damage + max HP in the engine)
    val playerHp: Int = 100, val playerMaxHp: Int = 100,
    val enemyHp: Int = 1, val enemyShield: Int = 0,
    val combo: Int = 0, val multiplier: Int = 1,
    val score: Int = 0,
    val intent: EnemyIntent = EnemyIntent.Strike, val intentDamage: Int = 0,

    // animation
    val phase: BattlePhase = BattlePhase.IDLE,
    val playerPose: SpritePose = SpritePose.Idle,
    val enemyPose: SpritePose = SpritePose.Idle,
    val playerLunging: Boolean = false, val enemyLunging: Boolean = false,
    val playerDown: Boolean = false, val enemyDown: Boolean = false,
    val projectile: Projectile? = null,
    val hit: HitFx? = null,
    val floats: List<FloatingText> = emptyList(),

    // answer feedback
    val correctChoiceId: String? = null,   // set during a round => the true article is highlighted
    val wrongChoiceId: String? = null,
    val lastRoundCorrect: Boolean? = null,

    // hint / listen / settings
    val hintsEnabled: Boolean = true,
    val hintOpen: Boolean = false,
    val speech: SpeechState = SpeechState.Initializing,
    val soundOn: Boolean = true,

    // end of duel
    val weaknessCount: Int = 0,
    val result: DuelResult? = null,
    val autoRead: Boolean = false,                                      // speak every new card automatically
    val meaningLang: String = "bn",                                     // word-card meaning language: "bn" | "en" (lobby settings)
    val categoryMeta: Map<String, CategoryMetaEntity> = emptyMap(),   // category look from the sheet, by categoryKey()
    val journeyReward: JourneyReward? = null,   // set after a Journey stage result is stored (stars, bonus coins, unlock)

    // premium abilities (empty list = the equipped hero cannot use them)
    val abilities: List<AbilityUi> = emptyList(),
    val diamonds: Int = 0,
    val noDamageArmed: Boolean = false,                                 // next enemy hit is blocked
    val playerShield: Boolean = false,                                  // hero shield is up (set on No Damage, dropped when the hit is blocked)
    val doubleComboArmed: Boolean = false,                              // next correct answer counts x2 combo
    val meaningRevealed: Boolean = false,                               // Meaning Reveal is active on THIS card
    val meaningMode: MeaningMode = MeaningMode.BOTH,
    val topUp: AbilityType? = null,                                     // "out of charges: buy one with diamonds?" prompt
) {
    fun ability(type: AbilityType) = abilities.firstOrNull { it.type == type }
    /** Taps are accepted only between rounds; this is what makes rapid tapping safe. */
    val inputEnabled: Boolean
        get() = !loading && error == null && result == null && card != null && phase == BattlePhase.IDLE

    /** Focus bar = progress toward the next combo tier (x2 at 3, x3 at 6, x5 at 10). */
    val focusMax: Int get() = when { combo >= 6 -> 10; combo >= 3 -> 6; else -> 3 }
    val focus: Int get() = combo.coerceAtMost(focusMax)
}

/** One ability as the battle UI needs it: charges = free charges left this battle + diamond-bought stock. */
data class AbilityUi(val type: AbilityType, val level: Int, val freeLeft: Int, val stock: Int) {
    val charges: Int get() = freeLeft + stock
}
