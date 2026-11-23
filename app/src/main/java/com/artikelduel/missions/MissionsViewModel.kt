package com.artikelduel.missions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.artikelduel.pvp.PvpArenaState
import com.artikelduel.pvp.PvpSchedule
import com.artikelduel.pvp.WeekendPvpGateway
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class MissionsUiState(
    val tab: MissionType = MissionType.DAILY,
    val daily: List<MissionItem> = emptyList(),
    val weekly: List<MissionItem> = emptyList(),
    val wallet: RewardWallet = RewardWallet(),
    val now: Long = System.currentTimeMillis(),
    val pvpState: PvpArenaState = PvpArenaState.ComingSoon,
    val pvpSchedule: PvpSchedule = PvpSchedule(),
    val pvpEntryCost: Int = 1,
    val message: String? = null,
    val loaded: Boolean = false,
) {
    val shown: List<MissionItem> get() = if (tab == MissionType.DAILY) daily else weekly
    val dailyClaimable: Int get() = daily.count { it.isClaimable }
    val weeklyClaimable: Int get() = weekly.count { it.isClaimable }
    /** Time left in the period of the selected tab (reset countdown). */
    val resetInMillis: Long
        get() = (shown.minOfOrNull { it.resetAt } ?: MissionClock.nextReset(tab, now)) - now
}

/** Missions & Tickets screen state: missions (Room), wallet, reset countdown, Weekend PvP card status. */
class MissionsViewModel(
    private val repo: MissionRepository,
    private val pvp: WeekendPvpGateway,
) : ViewModel() {

    private data class Local(val tab: MissionType = MissionType.DAILY, val now: Long = System.currentTimeMillis(), val message: String? = null)
    private val local = MutableStateFlow(Local())

    val ui: StateFlow<MissionsUiState> = combine(repo.missions, repo.wallet, pvp.arenaState, local) { missions, wallet, arena, l ->
        MissionsUiState(
            tab = l.tab,
            daily = missions.filter { it.type == MissionType.DAILY },
            weekly = missions.filter { it.type == MissionType.WEEKLY },
            wallet = wallet, now = l.now, pvpState = arena,
            pvpSchedule = pvp.schedule, pvpEntryCost = pvp.entryCostTickets,
            message = l.message, loaded = missions.isNotEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MissionsUiState())

    init {
        // Create / roll over missions, then tick the countdown and roll over again when a period ends while the screen is open.
        viewModelScope.launch {
            repo.ensureCurrent()
            while (true) {
                val now = System.currentTimeMillis()
                local.update { it.copy(now = now) }
                delay(TICK_MS)
                val after = System.currentTimeMillis()
                val earliest = ui.value.let { s -> (s.daily + s.weekly).minOfOrNull { it.resetAt } }
                if (earliest != null && after >= earliest) repo.ensureCurrent()
            }
        }
    }

    fun selectTab(type: MissionType) = local.update { it.copy(tab = type) }
    fun dismissMessage() = local.update { it.copy(message = null) }

    fun claim(id: String) = viewModelScope.launch {
        val text = when (val r = repo.claim(id)) {
            is ClaimResult.Success -> buildString {
                append("Claimed: +${r.coins} coins")
                if (r.eventTickets > 0) append(", +${r.eventTickets} Event Ticket${if (r.eventTickets > 1) "s" else ""}")
            }
            ClaimResult.NotReady -> "Not finished yet."
            ClaimResult.AlreadyClaimed -> "Already claimed."
            ClaimResult.NotFound -> "Mission not found."
        }
        local.update { it.copy(message = text) }
    }

    private companion object { const val TICK_MS = 15_000L }
}
