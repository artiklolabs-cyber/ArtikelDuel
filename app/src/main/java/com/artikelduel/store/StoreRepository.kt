package com.artikelduel.store

import androidx.room.withTransaction
import com.artikelduel.data.DuelDatabase
import com.artikelduel.data.PlayerStatsEntity

sealed interface StoreResult {
    data class Success(val coins: Int, val diamonds: Int) : StoreResult
    data class NotEnoughDiamonds(val missing: Int) : StoreResult
}

/** Coin / diamond transactions (each one atomic, on the same player_stats row as everything else). */
class StoreRepository(private val db: DuelDatabase) {
    private val stats get() = db.statsDao()

    /** The free test coin pack. */
    suspend fun claimFreeCoins(): StoreResult = db.withTransaction {
        val s = stats.get() ?: PlayerStatsEntity()
        val coins = (s.coins.toLong() + StoreRules.FREE_COIN_PACK).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        stats.upsert(s.copy(coins = coins))
        StoreResult.Success(coins - s.coins, 0)
    }

    /** 1 diamond = 10 coins. */
    suspend fun buyCoinsWithDiamonds(diamonds: Int): StoreResult = db.withTransaction {
        val s = stats.get() ?: PlayerStatsEntity()
        if (s.diamonds < diamonds) return@withTransaction StoreResult.NotEnoughDiamonds(diamonds - s.diamonds)
        val gained = diamonds * StoreRules.COINS_PER_DIAMOND
        stats.upsert(s.copy(diamonds = s.diamonds - diamonds, coins = (s.coins.toLong() + gained).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()))
        StoreResult.Success(gained, diamonds)
    }

    /** Called when a real purchase succeeds. */
    suspend fun grantDiamonds(amount: Int) = db.withTransaction {
        val s = stats.get() ?: PlayerStatsEntity()
        stats.upsert(s.copy(diamonds = s.diamonds + amount))
    }
}
