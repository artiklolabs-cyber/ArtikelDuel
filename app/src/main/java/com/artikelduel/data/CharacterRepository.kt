package com.artikelduel.data

import androidx.room.withTransaction
import com.artikelduel.domain.CharacterRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Snapshot of hero progression: unlocked heroes with their level, and the equipped hero. */
data class CharacterProgress(val levels: Map<String, Int>, val equippedId: String) {
    fun isUnlocked(id: String) = levels.containsKey(id)
    fun levelOf(id: String): Int? = levels[id]
}

/** Outcome of a shop action; the UI maps it to a message. */
sealed interface ShopResult {
    data class Success(val level: Int) : ShopResult
    data class NotEnoughCoins(val missing: Int) : ShopResult
    object AlreadyUnlocked : ShopResult
    object AlreadyMaxed : ShopResult
    object NotUnlocked : ShopResult
    object UnknownCharacter : ShopResult
}

/**
 * Hero progression on top of Room. Coins live in player_stats, so every purchase is ONE transaction:
 * coins are only deducted when the unlock / level-up row is written too (no half-paid upgrades).
 */
class CharacterRepository(private val db: DuelDatabase) {
    private val dao get() = db.characterDao()
    private val stats get() = db.statsDao()

    /** Live progression (shop screen). */
    val progress: Flow<CharacterProgress> =
        combine(dao.observeProgress(), dao.observeEquipped()) { rows, equipped -> build(rows, equipped) }

    /** One-shot read (battle start). */
    suspend fun current(): CharacterProgress = build(dao.progress(), dao.equipped())

    suspend fun unlock(id: String): ShopResult = db.withTransaction {
        if (!CharacterRules.isKnown(id)) return@withTransaction ShopResult.UnknownCharacter
        if (build(dao.progress(), dao.equipped()).isUnlocked(id)) return@withTransaction ShopResult.AlreadyUnlocked
        val price = CharacterRules.unlockCost(id)
        val s = stats.get() ?: PlayerStatsEntity()
        if (s.coins < price) return@withTransaction ShopResult.NotEnoughCoins(price - s.coins)
        stats.upsert(s.copy(coins = s.coins - price))
        dao.upsert(CharacterProgressEntity(id, 1))
        ShopResult.Success(1)
    }

    suspend fun levelUp(id: String): ShopResult = db.withTransaction {
        val level = build(dao.progress(), dao.equipped()).levelOf(id) ?: return@withTransaction ShopResult.NotUnlocked
        val cost = CharacterRules.levelUpCost(id, level) ?: return@withTransaction ShopResult.AlreadyMaxed
        val s = stats.get() ?: PlayerStatsEntity()
        if (s.coins < cost) return@withTransaction ShopResult.NotEnoughCoins(cost - s.coins)
        stats.upsert(s.copy(coins = s.coins - cost))
        dao.upsert(CharacterProgressEntity(id, level + 1))
        ShopResult.Success(level + 1)
    }

    /** Equips any unlocked hero (any level). Returns false when the hero is not unlocked. */
    suspend fun equip(id: String): Boolean = db.withTransaction {
        if (!build(dao.progress(), dao.equipped()).isUnlocked(id)) return@withTransaction false
        dao.setEquipped(EquippedCharacterEntity(0, id))
        true
    }

    /** The starter is always unlocked (Lv 1 minimum); an equipped id that is not unlocked falls back to it. */
    private fun build(rows: List<CharacterProgressEntity>, equipped: String?): CharacterProgress {
        val levels = HashMap<String, Int>()
        levels[CharacterRules.STARTER_ID] = 1
        rows.forEach { levels[it.id] = CharacterRules.clampLevel(it.level) }
        val eq = equipped?.takeIf { levels.containsKey(it) } ?: CharacterRules.STARTER_ID
        return CharacterProgress(levels, eq)
    }
}
