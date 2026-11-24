package com.artikelduel.domain

import kotlin.math.ceil

/**
 * The three premium abilities (usable by the 3 premium heroes). Every ability has a level 0..5:
 *  - level = free charges PER BATTLE (Lv.1 = 1 ... Lv.5 = 5);
 *  - [coinCosts] index i = price to reach level i+1 (index 0 = buy / Lv.1);
 *  - [diamondCost] = price of ONE extra stored charge (kept between battles, spent after the free charges).
 */
enum class AbilityType(
    val id: String, val title: String, val blurb: String,
    val coinCosts: IntArray, val diamondCost: Int,
) {
    NO_DAMAGE("no_damage", "No Damage", "Blocks the next enemy hit",
        intArrayOf(10_000, 20_000, 30_000, 40_000, 50_000), 10),
    MEANING_REVEAL("meaning_reveal", "Meaning Reveal", "Shows Bengali / English meaning",
        intArrayOf(20_000, 20_000, 30_000, 40_000, 50_000), 20),
    DOUBLE_COMBO("double_combo", "Double Combo", "Next correct answer counts x2 combo",
        intArrayOf(30_000, 20_000, 30_000, 40_000, 50_000), 30);

    companion object {
        fun byId(id: String) = entries.firstOrNull { it.id == id }
    }
}

object AbilityRules {
    const val MAX_LEVEL = 5

    fun clampLevel(level: Int) = level.coerceIn(0, MAX_LEVEL)

    /** Free charges per battle at [level]. */
    fun chargesPerBattle(level: Int) = clampLevel(level)

    /** Coins to go from [level] to level+1 (level 0 -> 1 is the purchase); null when maxed. */
    fun nextCoinCost(type: AbilityType, level: Int): Int? = type.coinCosts.getOrNull(clampLevel(level)).takeIf { level < MAX_LEVEL }

    /** Abilities belong to the premium heroes. */
    fun usableBy(characterId: String) = CharacterRules.isPremium(characterId)

    /** Diamond-bought charges kept at once, per ability. */
    const val MAX_STOCK = 5

    /** Each premium hero carries one ability: hero 1 -> No Damage, hero 2 -> Meaning Reveal, hero 3 -> Double Combo. */
    fun abilityOf(heroId: String): AbilityType? = when (heroId) {
        "sovereign_solblade" -> AbilityType.NO_DAMAGE
        "astral_lexicon_archon" -> AbilityType.MEANING_REVEAL
        "mythic_valkyrie_vanguard" -> AbilityType.DOUBLE_COMBO
        else -> null
    }

    /** Free uses in ONE match: the equipped premium hero's level (Lv.3 = 3) for ITS ability, nothing for the others. */
    fun freeCharges(type: AbilityType, heroId: String, heroLevel: Int) =
        if (abilityOf(heroId) == type) CharacterRules.clampLevel(heroLevel) else 0
}

/** Persisted state of one ability. */
data class AbilityProgress(val type: AbilityType, val level: Int = 0, val diamondCharges: Int = 0) {
    val isMax: Boolean get() = level >= AbilityRules.MAX_LEVEL
    val nextCoinCost: Int? get() = AbilityRules.nextCoinCost(type, level)
}

/** How the revealed meaning is shown on the card. */
enum class MeaningMode { BENGALI, ENGLISH, BOTH }

/**
 * 80% free-category star gate. A zone's FREE stages (no Member category, no boss) hold `count * 3` stars;
 * the player needs ceil(80%) of them before the zone's boss gate and the next CEFR level open.
 */
data class GateStatus(val level: String, val totalFreeMaxStars: Int, val earnedFreeStars: Int) {
    val required80PercentStars: Int get() = FreeCategoryStarGate.required(totalFreeMaxStars)
    val isNextLevelUnlocked: Boolean get() = earnedFreeStars >= required80PercentStars
    val starsRemaining: Int get() = (required80PercentStars - earnedFreeStars).coerceAtLeast(0)
}

object FreeCategoryStarGate {
    const val PERCENT = 80

    /** ceil(total * 0.80) in integer maths (no float rounding surprises). */
    fun required(totalMax: Int) = (totalMax * PERCENT + 99) / 100

    /** [nodes] = every node of the map with the stars the player has on it. */
    fun status(level: String, nodes: List<Pair<JourneyNode, Int>>): GateStatus {
        val free = nodes.filter { (n, _) -> n.level == level && n.category != null && !n.premium }
        return GateStatus(level, free.size * 3, free.sumOf { (_, s) -> s.coerceIn(0, 3) })
    }
}
