package com.artikelduel.domain

import kotlin.math.roundToInt

/** What a character is worth at one level; used by the shop cards and (via the engine) in battle. */
data class CharacterStats(val level: Int, val attackBonusPercent: Int, val maxHp: Int)

/**
 * Single source of truth for hero progression (pure Kotlin, shared by shop UI and [DuelEngine]).
 *
 *  - Levels run 1..[MAX_LEVEL]; the starter hero is always unlocked at Lv 1.
 *  - Every level above 1 gives +[ATTACK_BONUS_PER_LEVEL] hit damage and +[HP_BONUS_PER_LEVEL] max HP.
 *  - Costs are plain tables below, so balancing = editing two lines.
 */
object CharacterRules {
    const val MAX_LEVEL = 5
    const val STARTER_ID = "obsidian_blade"
    const val BASE_PLAYER_HP = 100

    const val ATTACK_BONUS_PER_LEVEL = 0.08f   // +8% damage per level above 1
    const val HP_BONUS_PER_LEVEL = 5           // +5 max HP per level above 1

    /** Coins to unlock a hero at Lv 1 (the starter is free). Keys must match SpriteCatalog hero ids. */
    private val unlockPrices = mapOf(
        STARTER_ID to 0,
        "shadow_striker" to 250,
        "ember_weaver" to 400,
        "iron_vanguard" to 600,
        "sunforge_alchemist" to 800,
    )

    /** Coins to go from level N to N+1; index 0 = Lv1 -> Lv2. Size must be MAX_LEVEL - 1. */
    private val levelUpCosts = intArrayOf(150, 300, 500, 800)

    fun isKnown(id: String) = unlockPrices.containsKey(id)
    fun unlockCost(id: String): Int = unlockPrices[id] ?: 0

    /** Cost of the next level, or null when [level] is already maxed. */
    fun levelUpCost(level: Int): Int? = if (level in 1 until MAX_LEVEL) levelUpCosts[level - 1] else null

    fun clampLevel(level: Int) = level.coerceIn(1, MAX_LEVEL)

    fun attackMultiplier(level: Int): Float = 1f + ATTACK_BONUS_PER_LEVEL * (clampLevel(level) - 1)
    fun bonusHp(level: Int): Int = HP_BONUS_PER_LEVEL * (clampLevel(level) - 1)
    fun maxHp(baseHp: Int, level: Int): Int = baseHp + bonusHp(level)

    fun statsFor(level: Int, baseHp: Int = BASE_PLAYER_HP): CharacterStats {
        val l = clampLevel(level)
        return CharacterStats(l, ((attackMultiplier(l) - 1f) * 100f).roundToInt(), maxHp(baseHp, l))
    }
}
