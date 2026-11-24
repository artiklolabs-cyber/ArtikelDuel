package com.artikelduel.missions

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class MissionType { DAILY, WEEKLY }

/**
 * Which gameplay event feeds a mission.
 * [accumulates] = true  -> every event adds to the progress (answers, wins, stars, battles).
 * [accumulates] = false -> the progress is the BEST value seen in the period (combo, single-duel score).
 */
enum class MissionKind(val accumulates: Boolean) {
    CORRECT_ANSWERS(true),
    COMBO(false),
    WINS(true),
    SCORE(false),
    STARS(true),
    BATTLES(true),
}

/** Static definition of a mission. Titles live here (not in Room), so wording / rewards can change without a migration. */
data class MissionTemplate(
    val id: String,
    val type: MissionType,
    val kind: MissionKind,
    val title: String,
    val target: Int,
    val rewardCoins: Int,
    val rewardTickets: Int,
)

/** The mission pool. Add / tweak entries here; every template is active in every period. */
object MissionCatalog {
    val daily = listOf(
        MissionTemplate("d_correct_15", MissionType.DAILY, MissionKind.CORRECT_ANSWERS, "Answer 15 articles correctly today", 15, 30, 1),
        MissionTemplate("d_combo_5", MissionType.DAILY, MissionKind.COMBO, "Reach an x5 combo", 5, 40, 1),
        MissionTemplate("d_win_2", MissionType.DAILY, MissionKind.WINS, "Win 2 duels or journey stages", 2, 50, 1),
        MissionTemplate("d_stars_5", MissionType.DAILY, MissionKind.STARS, "Earn 5 stars in Journey Map", 5, 50, 1),
        MissionTemplate("d_score_1200", MissionType.DAILY, MissionKind.SCORE, "Score 1,200+ points in one duel", 1_200, 60, 2),
    )
    val weekly = listOf(
        MissionTemplate("w_correct_100", MissionType.WEEKLY, MissionKind.CORRECT_ANSWERS, "Answer 100 articles correctly this week", 100, 150, 2),
        MissionTemplate("w_stars_12", MissionType.WEEKLY, MissionKind.STARS, "Earn 12 stars in Journey Map", 12, 200, 2),
        MissionTemplate("w_stars_20", MissionType.WEEKLY, MissionKind.STARS, "Earn 20 stars in Journey Map", 20, 300, 3),
        MissionTemplate("w_combo_10", MissionType.WEEKLY, MissionKind.COMBO, "Reach an x10 combo", 10, 180, 2),
        MissionTemplate("w_battles_10", MissionType.WEEKLY, MissionKind.BATTLES, "Complete 10 battles", 10, 120, 1),
    )
    val all = daily + weekly
    fun byId(id: String) = all.firstOrNull { it.id == id }
}

/** Reward balances shown in the headers. Coins feed hero unlocks / Lv. 1-5 upgrades; tickets are for Weekend PvP. */
data class RewardWallet(val coins: Int = 0, val eventTickets: Int = 0, val diamonds: Int = 0)

/** Spec name: coins + diamonds + event tickets. */
typealias WalletState = RewardWallet

/** UI model of one mission in the current period. */
data class MissionItem(
    val id: String,
    val type: MissionType,
    val kind: MissionKind,
    val title: String,
    val progress: Int,
    val target: Int,
    val rewardCoins: Int,
    val rewardTickets: Int,
    val claimed: Boolean,
    val resetAt: Long,
) {
    val isComplete: Boolean get() = progress >= target
    val isClaimable: Boolean get() = isComplete && !claimed
    val fraction: Float get() = if (target <= 0) 1f else (progress.toFloat() / target).coerceIn(0f, 1f)
}

/** Outcome of a Claim tap. */
sealed interface ClaimResult {
    data class Success(val coins: Int, val eventTickets: Int) : ClaimResult
    object NotReady : ClaimResult
    object AlreadyClaimed : ClaimResult
    object NotFound : ClaimResult
}

/** Local-time period boundaries: daily at midnight, weekly on Monday 00:00. */
object MissionClock {
    fun nextDailyReset(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun nextWeeklyReset(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            .with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atStartOfDay(zone).toInstant().toEpochMilli()

    fun nextReset(type: MissionType, now: Long): Long =
        if (type == MissionType.DAILY) nextDailyReset(now) else nextWeeklyReset(now)

    /** "5h 12m", "2d 4h", "<1m". */
    fun countdown(millis: Long): String {
        val min = (millis / 60_000L).coerceAtLeast(0)
        val d = min / (60 * 24)
        val h = (min / 60) % 24
        val m = min % 60
        return when {
            d > 0 -> "${d}d ${h}h"
            h > 0 -> "${h}h ${m}m"
            min > 0 -> "${m}m"
            else -> "<1m"
        }
    }
}
