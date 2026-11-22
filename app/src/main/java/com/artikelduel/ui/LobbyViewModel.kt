package com.artikelduel.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.artikelduel.battle.BattlePrefs
import com.artikelduel.data.DuelRepository
import com.artikelduel.data.PlayerStatsEntity
import com.artikelduel.domain.*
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
)

class LobbyViewModel(
    private val repo: DuelRepository,
    private val request: DuelLaunchRequest? = null,
    private val prefs: BattlePrefs,
) : ViewModel() {

    // Event/deep-link preselections are applied synchronously so the first frame is already correct.
    private val _ui = MutableStateFlow(
        LobbyUiState(
            category = request?.category, level = request?.level,
            enemy = Enemy.all.firstOrNull { it.name == request?.enemyName || it.id == request?.enemyName } ?: Enemy.ArtikelScout,
            modifier = DuelModifier.byId(request?.modifierId) ?: DuelModifier.Standard,
            eventTitle = request?.eventTitle,
            soundOn = prefs.soundOn, autoRead = prefs.autoRead,
        )
    )
    val ui: StateFlow<LobbyUiState> = _ui.asStateFlow()
    private var autoStarted = false

    init {
        viewModelScope.launch { _ui.update { it.copy(categories = repo.categories(), levels = repo.levels()) } }
        repo.weaknessCount.onEach { c -> _ui.update { it.copy(weaknessCount = c) } }.launchIn(viewModelScope)
        repo.playerStats.onEach { s -> _ui.update { it.copy(stats = s) } }.launchIn(viewModelScope)
    }

    fun setCategory(c: String?) = _ui.update { it.copy(category = c) }
    fun setLevel(l: String?) = _ui.update { it.copy(level = l) }
    fun setEnemy(e: Enemy) = _ui.update { it.copy(enemy = e) }
    fun setModifier(m: DuelModifier) = _ui.update { it.copy(modifier = m) }
    fun setSound(on: Boolean) { prefs.soundOn = on; _ui.update { it.copy(soundOn = on) } }
    fun setAutoRead(on: Boolean) { prefs.autoRead = on; _ui.update { it.copy(autoRead = on) } }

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

    /** True exactly once, so an Event launched with autoStart doesn't re-fire after returning from the battle. */
    fun consumeAutoStart(): Boolean {
        val go = !autoStarted && request?.autoStart == true
        autoStarted = true
        return go
    }
}
