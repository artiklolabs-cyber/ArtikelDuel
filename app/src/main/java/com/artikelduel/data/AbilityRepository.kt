package com.artikelduel.data

import androidx.room.withTransaction
import com.artikelduel.domain.AbilityProgress
import com.artikelduel.domain.AbilityRules
import com.artikelduel.domain.AbilityType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

sealed interface AbilityResult {
    data class Success(val level: Int, val diamondCharges: Int) : AbilityResult
    data class NotEnoughCoins(val missing: Int) : AbilityResult
    data class NotEnoughDiamonds(val missing: Int) : AbilityResult
    object AlreadyMaxed : AbilityResult
    object StockFull : AbilityResult          // already holds the maximum (5) diamond-bought charges
}

/**
 * Ability levels (coins) and extra charges (diamonds) on top of Room. Currency + progress change in ONE transaction,
 * so nothing is ever half-paid. Abilities are shared by the premium heroes.
 */
class AbilityRepository(private val db: DuelDatabase) {
    private val dao get() = db.abilityDao()
    private val stats get() = db.statsDao()

    /** All three abilities, missing rows as level 0 / 0 charges. */
    val abilities: Flow<List<AbilityProgress>> = dao.observeAll().map { build(it) }

    suspend fun current(): List<AbilityProgress> = build(dao.all())

    /** Coins: buy (level 0 -> 1) or upgrade (level N -> N+1). */
    suspend fun upgrade(type: AbilityType): AbilityResult = db.withTransaction {
        val row = dao.find(type.id) ?: AbilityProgressEntity(type.id, 0, 0)
        val cost = AbilityRules.nextCoinCost(type, row.level) ?: return@withTransaction AbilityResult.AlreadyMaxed
        val s = stats.get() ?: PlayerStatsEntity()
        if (s.coins < cost) return@withTransaction AbilityResult.NotEnoughCoins(cost - s.coins)
        stats.upsert(s.copy(coins = s.coins - cost))
        dao.upsert(row.copy(level = row.level + 1))
        AbilityResult.Success(row.level + 1, row.diamondCharges)
    }

    /** Diamonds: +1 stored charge of this ability (10 / 20 / 30 diamonds). */
    suspend fun buyCharge(type: AbilityType): AbilityResult = db.withTransaction {
        val row = dao.find(type.id) ?: AbilityProgressEntity(type.id, 0, 0)
        if (row.diamondCharges >= AbilityRules.MAX_STOCK) return@withTransaction AbilityResult.StockFull
        val s = stats.get() ?: PlayerStatsEntity()
        if (s.diamonds < type.diamondCost) return@withTransaction AbilityResult.NotEnoughDiamonds(type.diamondCost - s.diamonds)
        stats.upsert(s.copy(diamonds = s.diamonds - type.diamondCost))
        dao.upsert(row.copy(diamondCharges = row.diamondCharges + 1))
        AbilityResult.Success(row.level, row.diamondCharges + 1)
    }

    /** Spends one stored (diamond) charge in battle; false when there is none. */
    suspend fun consumeDiamondCharge(type: AbilityType): Boolean = db.withTransaction {
        val row = dao.find(type.id) ?: return@withTransaction false
        if (row.diamondCharges <= 0) return@withTransaction false
        dao.upsert(row.copy(diamondCharges = row.diamondCharges - 1))
        true
    }

    private fun build(rows: List<AbilityProgressEntity>): List<AbilityProgress> {
        val byId = rows.associateBy { it.id }
        return AbilityType.entries.map { t ->
            val r = byId[t.id]
            AbilityProgress(t, AbilityRules.clampLevel(r?.level ?: 0), (r?.diamondCharges ?: 0).coerceAtLeast(0))
        }
    }
}
