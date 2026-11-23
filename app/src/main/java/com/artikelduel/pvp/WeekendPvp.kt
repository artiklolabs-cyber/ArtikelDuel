package com.artikelduel.pvp

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * Weekend Real-Player Duel window: Fri & Sat, 6:00 PM - 8:00 PM (device local time).
 * Pure schedule maths, no backend. The future server can still be the authority for "is the arena open".
 */
data class PvpSchedule(
    val days: Set<DayOfWeek> = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
    val start: LocalTime = LocalTime.of(18, 0),
    val end: LocalTime = LocalTime.of(20, 0),
    val zone: ZoneId = ZoneId.systemDefault(),
) {
    /** "Weekend Real-Player Duel — Fri & Sat, 6:00 PM – 8:00 PM" */
    val label: String
        get() = "Weekend Real-Player Duel — " +
            days.sorted().joinToString(" & ") { it.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) } +
            ", ${fmt(start)} – ${fmt(end)}"

    fun isOpen(nowMillis: Long): Boolean {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        return now.dayOfWeek in days && !now.toLocalTime().isBefore(start) && now.toLocalTime().isBefore(end)
    }

    /** Epoch millis of the next window start (today's if it has not started yet). */
    fun nextOpening(nowMillis: Long): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        for (offset in 0..7) {
            val day = now.toLocalDate().plusDays(offset.toLong())
            if (day.dayOfWeek !in days) continue
            val opening: ZonedDateTime = day.atTime(start).atZone(zone)
            if (opening.toInstant().toEpochMilli() > nowMillis) return opening.toInstant().toEpochMilli()
        }
        return nowMillis
    }

    /** "Fri 6:00 PM" for a countdown / preview line. */
    fun describeOpening(nowMillis: Long): String {
        val at = Instant.ofEpochMilli(nextOpening(nowMillis)).atZone(zone)
        return "${at.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${fmt(at.toLocalTime())}"
    }

    private fun fmt(t: LocalTime): String {
        val h12 = if (t.hour % 12 == 0) 12 else t.hour % 12
        return "$h12:%02d %s".format(t.minute, if (t.hour < 12) "AM" else "PM")
    }
}

/** What the PvP card shows. Real implementations will add Queued / InMatch here without touching the card's callers. */
sealed interface PvpArenaState {
    /** Feature not released yet: card shows "Coming Soon". */
    object ComingSoon : PvpArenaState
    /** Backend live but the weekend window is closed. */
    data class Closed(val opensAt: Long) : PvpArenaState
    /** Window open: Join is possible if the player has enough tickets. */
    object Open : PvpArenaState
}

/** Opaque signed-in player (Firebase uid / display name later). */
data class PvpPlayer(val id: String, val displayName: String)

sealed interface PvpJoinResult {
    object ComingSoon : PvpJoinResult
    data class Matched(val matchId: String, val opponent: PvpPlayer) : PvpJoinResult
    data class Rejected(val reason: String) : PvpJoinResult
}

/**
 * The ONLY seam between the game and the real-player backend. UI and the mission/ticket economy talk to this
 * interface, so Firebase Auth + Realtime Database / Firestore matchmaking can be plugged in later by writing a
 * new implementation and swapping it in DuelModule. Nothing else has to change.
 *
 * Ticket flow (to be wired in the PvP step): check [entryCostTickets] -> MissionRepository.spendTickets(cost) ->
 * [joinQueue]; refund through the wallet if the queue fails.
 */
interface WeekendPvpGateway {
    val schedule: PvpSchedule
    val entryCostTickets: Int

    /** Live arena status for the card. */
    val arenaState: Flow<PvpArenaState>

    /** Anonymous / Google sign-in with Firebase Auth later. */
    suspend fun signIn(): Result<PvpPlayer>

    /** Enter matchmaking for the current window. */
    suspend fun joinQueue(): PvpJoinResult

    suspend fun leaveQueue()
}

/** Stub used until the Firebase step: everything reports "coming soon" and nothing touches the network. */
class FirebasePvpPlaceholder(
    override val schedule: PvpSchedule = PvpSchedule(),
    override val entryCostTickets: Int = 1,
) : WeekendPvpGateway {
    override val arenaState: Flow<PvpArenaState> = flowOf(PvpArenaState.ComingSoon)
    override suspend fun signIn(): Result<PvpPlayer> = Result.failure(UnsupportedOperationException("Weekend PvP is coming soon"))
    override suspend fun joinQueue(): PvpJoinResult = PvpJoinResult.ComingSoon
    override suspend fun leaveQueue() = Unit
}
