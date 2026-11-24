package com.artikelduel.domain

import kotlin.math.roundToInt

/** Stats shown on a shop card: total damage bonus and max HP (tier + level combined). */
data class CharacterStats(val level: Int, val attackBonusPercent: Int, val maxHp: Int, val comboBonusPercent: Int)

/** Everything the duel engine needs from the equipped hero. */
data class CombatStats(val attackMultiplier: Float, val maxHp: Int, val comboBonus: Float)

/** One hero in the roster. [tier] 1..13 sets the base power; premium heroes get a prestige bonus on top. */
data class RosterEntry(val id: String, val tier: Int, val premium: Boolean, val unlockPrice: Int)

/**
 * Single source of truth for hero power (pure Kotlin, shared by shop UI and [DuelEngine]).
 *
 *  Final power = TIER base (roster order) x LEVEL upgrade (Lv 1..5, bought with coins):
 *   - tier t    : +2.5% damage, +3 max HP, +1% combo-hit bonus per tier above 1
 *   - premium   : +5% damage, +8 max HP, +4% combo bonus on top (prestige heroes)
 *   - level L   : +8% damage and +5 max HP per level above 1 (multiplies with the tier damage)
 *  Tune the numbers below; nothing else needs to change.
 */
object CharacterRules {
    const val MAX_LEVEL = 5
    const val STARTER_ID = "obsidian_blade"
    const val BASE_PLAYER_HP = 100

    const val ATTACK_BONUS_PER_LEVEL = 0.08f
    const val HP_BONUS_PER_LEVEL = 5
    private const val ATTACK_PER_TIER = 0.025f
    private const val HP_PER_TIER = 3
    private const val COMBO_PER_TIER = 0.01f
    private const val PREMIUM_ATTACK = 0.05f
    private const val PREMIUM_HP = 8
    private const val PREMIUM_COMBO = 0.04f

    /** Roster in power order. Keys must match SpriteCatalog hero ids / drawable prefixes (player_<id>_idle...). */
    val ROSTER: List<RosterEntry> = listOf(
        RosterEntry("obsidian_blade", 1, false, 0),
        RosterEntry("shadow_striker", 2, false, 250),
        RosterEntry("ember_weaver", 3, false, 400),
        RosterEntry("iron_vanguard", 4, false, 600),
        RosterEntry("sunforge_alchemist", 5, false, 800),
        RosterEntry("rune_monk", 6, false, 1000),
        RosterEntry("cinder_archer", 7, false, 1250),
        RosterEntry("dusk_halberdier", 8, false, 1500),
        RosterEntry("storm_lancer", 9, false, 1800),
        RosterEntry("chronos_scholar", 10, false, 2100),
        RosterEntry("sovereign_solblade", 11, true, 10_000),
        RosterEntry("astral_lexicon_archon", 12, true, 20_000),
        RosterEntry("mythic_valkyrie_vanguard", 13, true, 30_000),
    )
    private val byId = ROSTER.associateBy { it.id }

    /** Coins to go from level N to N+1 for a standard hero; index 0 = Lv1 -> Lv2. */
    private val levelUpCosts = intArrayOf(150, 300, 500, 800)
    private const val PREMIUM_COST_FACTOR = 1.5f
    /** Premium heroes: buy = 10k / 20k / 30k (see ROSTER), then Lv.2..Lv.5 cost 20k / 30k / 40k / 50k each. */
    private val premiumLevelUpCosts = intArrayOf(20_000, 30_000, 40_000, 50_000)

    fun entry(id: String): RosterEntry? = byId[id]
    fun isKnown(id: String) = byId.containsKey(id)
    fun isPremium(id: String) = byId[id]?.premium == true
    fun tierOf(id: String) = byId[id]?.tier ?: 1
    fun unlockCost(id: String): Int = byId[id]?.unlockPrice ?: 0

    /** Cost of the next level, or null when [level] is already maxed. Premium heroes cost 1.5x. */
    fun levelUpCost(id: String, level: Int): Int? {
        if (level !in 1 until MAX_LEVEL) return null
        if (isPremium(id)) return premiumLevelUpCosts[level - 1]
        return levelUpCosts[level - 1]
    }

    fun clampLevel(level: Int) = level.coerceIn(1, MAX_LEVEL)

    private fun tierAttack(id: String): Float {
        val e = byId[id] ?: return 1f
        return 1f + ATTACK_PER_TIER * (e.tier - 1) + if (e.premium) PREMIUM_ATTACK else 0f
    }
    private fun tierHp(id: String): Int {
        val e = byId[id] ?: return 0
        return HP_PER_TIER * (e.tier - 1) + if (e.premium) PREMIUM_HP else 0
    }
    private fun tierCombo(id: String): Float {
        val e = byId[id] ?: return 0f
        return COMBO_PER_TIER * (e.tier - 1) + if (e.premium) PREMIUM_COMBO else 0f
    }

    /** Engine stats for [id] at [level]; [baseHp] is the duel's configured player HP (100 by default). */
    fun combatStats(id: String, level: Int, baseHp: Int = BASE_PLAYER_HP): CombatStats {
        val l = clampLevel(level)
        return CombatStats(
            attackMultiplier = tierAttack(id) * (1f + ATTACK_BONUS_PER_LEVEL * (l - 1)),
            maxHp = baseHp + tierHp(id) + HP_BONUS_PER_LEVEL * (l - 1),
            comboBonus = tierCombo(id),
        )
    }

    /** Numbers for the shop card (a locked hero previews its Lv 1 stats). */
    fun statsFor(id: String, level: Int): CharacterStats {
        val c = combatStats(id, level)
        return CharacterStats(clampLevel(level), ((c.attackMultiplier - 1f) * 100f).roundToInt(), c.maxHp, (c.comboBonus * 100f).roundToInt())
    }
}
