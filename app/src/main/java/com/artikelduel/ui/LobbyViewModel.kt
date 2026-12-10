package com.artikelduel.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.artikelduel.battle.BattlePrefs
import com.artikelduel.data.DuelRepository
import com.artikelduel.data.JourneyRepository
import com.artikelduel.data.unlockedPairsOf
import com.artikelduel.data.PlayerStatsEntity
import com.artikelduel.domain.*
import com.artikelduel.missions.MissionRepository
import com.artikelduel.pvp.PvpArenaState
import com.artikelduel.pvp.PvpSchedule
import com.artikelduel.pvp.WeekendPvpGateway
import com.artikelduel.store.StoreRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Lobby selections + stats. The duel itself lives in BattleViewModel; the lobby only builds a [DuelConfig]. */
data class LobbyUiState(
    val categories: List<String> = emptyList(),
    val levels: List<String> = emptyList(),
    val category: String? = null,
    val level: String? = null,
    val enemy: Enemy = Enemy.ArtikelScout,
    val modifier: DuelModifier = DuelModifier.Standard,
    val weaknessCount: Int = 0,
    val stats: PlayerStatsEntity? = null,
    val eventTitle: String? = null,
    val soundOn: Boolean = true,            // lobby settings: battle sound + haptics
    val autoRead: Boolean = false,          // lobby settings: speak every new card
    val meaningLang: String = "bn",         // lobby settings: meaning language on the word card ("bn" | "en")
    val unlockedPairs: Set<Pair<String, String>>? = null,   // (level, category) stages opened on the Journey Map; null = unknown (nothing locked)
    val eventTickets: Int = 0,              // Weekend PvP tickets (mission rewards)
    val claimableMissions: Int = 0,         // finished, unclaimed Daily / Weekly missions
    val pvpState: PvpArenaState = PvpArenaState.ComingSoon,
    val pvpSchedule: PvpSchedule = PvpSchedule(),
    val pvpEntryCost: Int = 1,
    val welcomeClaimed: Boolean = true,     // the welcome mail (1000 diamonds) was claimed; true until prefs are read
) {
    /** A category is locked until the Journey Map has opened at least one of its stages. */
    fun isCategoryLocked(category: String): Boolean = unlockedPairs?.none { it.second == category } ?: false

    /** A level is locked when the chosen category (or, for "All", any category) has no opened stage at that level. */
    fun isLevelLocked(level: String): Boolean = unlockedPairs?.let { pairs ->
        if (category != null) (level to category) !in pairs else pairs.none { it.first == level }
    } ?: false
}

class LobbyViewModel(
    private val repo: DuelRepository,
    private val request: DuelLaunchRequest? = null,
    private val prefs: BattlePrefs,
    private val journey: JourneyRepository? = null,        // unlock state of the categories (Journey Map)
    private val missions: MissionRepository? = null,       // Event Tickets + claimable mission badge
    private val pvp: WeekendPvpGateway? = null,            // Weekend PvP card (placeholder gateway for now)
    private val store: StoreRepository? = null,            // diamond grants (welcome mail)
) : ViewModel() {

    // Event/deep-link preselections are applied synchronously so the first frame is already correct.
    private val _ui = MutableStateFlow(
        LobbyUiState(
            category = request?.category, level = request?.level,
            enemy = Enemy.all.firstOrNull { it.name == request?.enemyName || it.id == request?.enemyName } ?: Enemy.ArtikelScout,
            modifier = DuelModifier.byId(request?.modifierId) ?: DuelModifier.Standard,
            eventTitle = request?.eventTitle,
            soundOn = prefs.soundOn, autoRead = prefs.autoRead, meaningLang = prefs.meaningLang,
            welcomeClaimed = prefs.welcomeClaimed,
        )
    )
    val ui: StateFlow<LobbyUiState> = _ui.asStateFlow()
    private var autoStarted = false

    init {
        viewModelScope.launch { _ui.update { it.copy(categories = repo.categories(), levels = repo.levels()) } }
        repo.weaknessCount.onEach { c -> _ui.update { it.copy(weaknessCount = c) } }.launchIn(viewModelScope)
        repo.playerStats.onEach { s -> _ui.update { it.copy(stats = s) } }.launchIn(viewModelScope)
        journey?.nodes?.onEach { nodes ->
            // an empty map (still loading) locks nothing
            val open = if (nodes.isEmpty()) null else unlockedPairsOf(nodes)
            _ui.update { st ->
                val next = st.copy(unlockedPairs = open)
                if (st.level != null && next.isLevelLocked(st.level)) next.copy(level = null) else next   // selection became invalid
            }
        }?.launchIn(viewModelScope)
        missions?.let { m ->
            m.wallet.onEach { w -> _ui.update { it.copy(eventTickets = w.eventTickets) } }.launchIn(viewModelScope)
            m.missions.onEach { list -> _ui.update { it.copy(claimableMissions = list.count { x -> x.isClaimable }) } }.launchIn(viewModelScope)
            viewModelScope.launch { m.ensureCurrent() }
        }
        pvp?.let { g ->
            _ui.update { it.copy(pvpSchedule = g.schedule, pvpEntryCost = g.entryCostTickets) }
            g.arenaState.onEach { st -> _ui.update { it.copy(pvpState = st) } }.launchIn(viewModelScope)
        }
    }

    /** Locked categories (not yet reached on the Journey Map) cannot be selected. */
    fun setCategory(c: String?) {
        if (c != null && _ui.value.isCategoryLocked(c)) return
        _ui.update { st ->
            val next = st.copy(category = c)
            // levels this category has not opened yet cannot stay selected: fall back to Mixed
            if (st.level != null && next.isLevelLocked(st.level)) next.copy(level = null) else next
        }
    }
    fun setLevel(l: String?) {
        if (l != null && _ui.value.isLevelLocked(l)) return
        _ui.update { it.copy(level = l) }
    }
    fun setEnemy(e: Enemy) = _ui.update { it.copy(enemy = e) }
    fun setModifier(m: DuelModifier) = _ui.update { it.copy(modifier = m) }
    fun setSound(on: Boolean) { prefs.soundOn = on; _ui.update { it.copy(soundOn = on) } }
    fun setMeaningLang(lang: String) { prefs.meaningLang = lang; _ui.update { it.copy(meaningLang = prefs.meaningLang) } }
    fun setAutoRead(on: Boolean) { prefs.autoRead = on; _ui.update { it.copy(autoRead = on) } }

    /** Filter -> Reset: back to All categories, Mixed level, the default opponent and Standard mode. */
    fun resetFilters() = _ui.update { it.copy(category = null, level = null, enemy = Enemy.ArtikelScout, modifier = DuelModifier.Standard) }

    /** Mailbox: the welcome mail pays 1000 diamonds, once. The flag is set first so a double tap can't pay twice. */
    fun claimWelcome() {
        if (prefs.welcomeClaimed) return
        prefs.welcomeClaimed = true
        _ui.update { it.copy(welcomeClaimed = true) }
        viewModelScope.launch { store?.grantDiamonds(WELCOME_DIAMONDS) }
    }

    /** Builds the config handed to the battle screen (Event button, journey level or mission can build the same). */
    fun config(modifierOverride: DuelModifier? = null): DuelConfig {
        val s = _ui.value
        val modifier = modifierOverride ?: s.modifier
        return DuelConfig(
            enemy = s.enemy, modifier = modifier, category = s.category, level = s.level,
            seed = if (modifier.id == DuelModifier.DailyChallenge.id) LocalDate.now().toEpochDay() else null,
            eventId = request?.eventId,
        )
    }

    companion object { const val WELCOME_DIAMONDS = 1000 }

    /** True exactly once, so an Event launched with autoStart doesn't re-fire after returning from the battle. */
    fun consumeAutoStart(): Boolean {
        val go = !autoStarted && request?.autoStart == true
        autoStarted = true
        return go
    }
}
