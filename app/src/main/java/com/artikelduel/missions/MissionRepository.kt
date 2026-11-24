package com.artikelduel.missions

import androidx.room.withTransaction
import com.artikelduel.data.DuelDatabase
import com.artikelduel.data.PlayerStatsEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Missions + reward wallet on top of Room.
 *  - progress, claimed flags and reset timestamps are persisted (survive restarts);
 *  - coins and Event Tickets live in player_stats, so a Claim is ONE transaction (flag + both balances);
 *  - expired periods are rolled over lazily on every access (no background job needed). A mission that was
 *    completed but never claimed is paid out automatically at rollover, so nobody loses a reward by claiming at 00:01.
 */
class MissionRepository(
    private val db: DuelDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val dao get() = db.missionDao()
    private val stats get() = db.statsDao()

    val wallet: Flow<RewardWallet> = stats.observe().map { RewardWallet(it?.coins ?: 0, it?.eventTickets ?: 0, it?.diamonds ?: 0) }

    /** Missions of the current period, daily first. Rows of removed templates are ignored. */
    val missions: Flow<List<MissionItem>> = dao.observeAll().map { rows ->
        rows.mapNotNull { toItem(it) }.sortedWith(compareBy<MissionItem>({ it.type }, { MissionCatalog.all.indexOfFirst { t -> t.id == it.id } }))
    }

    /** Creates missing missions and rolls expired ones over. Call on screen open and when a countdown hits zero. */
    suspend fun ensureCurrent() = db.withTransaction { refreshExpired(clock()) }

    /**
     * Applies gameplay events. Accumulating kinds add the value, best-of kinds keep the maximum; progress is
     * capped at the target. Pass several events at once to use a single transaction.
     */
    suspend fun track(vararg events: Pair<MissionKind, Int>) {
        val valid = events.filter { it.second > 0 }
        if (valid.isEmpty()) return
        db.withTransaction {
            refreshExpired(clock())
            val rows = dao.all()
            val updated = ArrayList<MissionEntity>()
            for (row in rows) {
                if (row.claimed || row.progress >= row.target) continue
                val kind = runCatching { MissionKind.valueOf(row.kind) }.getOrNull() ?: continue
                var p = row.progress
                for ((k, v) in valid) {
                    if (k != kind) continue
                    p = if (kind.accumulates) p + v else maxOf(p, v)
                }
                p = p.coerceAtMost(row.target)
                if (p != row.progress) updated += row.copy(progress = p)
            }
            if (updated.isNotEmpty()) dao.upsertAll(updated)
        }
    }

    /** Claim tap: marks the mission claimed and pays Coins + Event Tickets in the same transaction. */
    suspend fun claim(id: String): ClaimResult = db.withTransaction {
        val row = dao.find(id) ?: return@withTransaction ClaimResult.NotFound
        if (row.claimed) return@withTransaction ClaimResult.AlreadyClaimed
        if (row.progress < row.target) return@withTransaction ClaimResult.NotReady
        dao.upsert(row.copy(claimed = true))
        pay(row.rewardCoins, row.rewardTickets)
        ClaimResult.Success(row.rewardCoins, row.rewardTickets)
    }

    /** For the future PvP entry fee: false (nothing spent) when the player has too few tickets. */
    suspend fun spendTickets(amount: Int): Boolean = db.withTransaction {
        if (amount <= 0) return@withTransaction true
        val s = stats.get() ?: PlayerStatsEntity()
        if (s.eventTickets < amount) return@withTransaction false
        stats.upsert(s.copy(eventTickets = s.eventTickets - amount))
        true
    }

    // ───────────── internals ─────────────

    private suspend fun pay(coins: Int, tickets: Int) {
        if (coins == 0 && tickets == 0) return
        val s = stats.get() ?: PlayerStatsEntity()
        stats.upsert(s.copy(coins = s.coins + coins, eventTickets = s.eventTickets + tickets))
    }

    private suspend fun refreshExpired(now: Long) {
        val have = dao.all().associateBy { it.id }
        var autoCoins = 0
        var autoTickets = 0
        val fresh = ArrayList<MissionEntity>()
        for (t in MissionCatalog.all) {
            val row = have[t.id]
            if (row != null && now < row.resetAt) continue
            if (row != null && row.progress >= row.target && !row.claimed) {     // finished but unclaimed: pay at rollover
                autoCoins += row.rewardCoins; autoTickets += row.rewardTickets
            }
            fresh += MissionEntity(
                id = t.id, type = t.type.name, kind = t.kind.name, target = t.target, progress = 0,
                rewardCoins = t.rewardCoins, rewardTickets = t.rewardTickets, claimed = false,
                resetAt = MissionClock.nextReset(t.type, now),
            )
        }
        if (fresh.isEmpty()) return
        dao.upsertAll(fresh)
        pay(autoCoins, autoTickets)
    }

    private fun toItem(e: MissionEntity): MissionItem? {
        val t = MissionCatalog.byId(e.id) ?: return null
        return MissionItem(
            id = e.id, type = t.type, kind = t.kind, title = t.title,
            progress = e.progress.coerceAtMost(e.target), target = e.target,
            rewardCoins = e.rewardCoins, rewardTickets = e.rewardTickets, claimed = e.claimed, resetAt = e.resetAt,
        )
    }
}
