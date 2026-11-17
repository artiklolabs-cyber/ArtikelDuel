package com.artikelduel.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.artikelduel.data.DuelRepository
import com.artikelduel.data.PlayerStatsEntity
import com.artikelduel.domain.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class Stage { Setup, Battle, Summary }

/** Single immutable UI state (unidirectional data flow). */
data class DuelUiState(
    val stage: Stage = Stage.Setup,
    val choices: List<Choice> = emptyList(),
    val speechLocale: String = "de-DE",
    val categories: List<String> = emptyList(),
    val levels: List<String> = emptyList(),
    val category: String? = null,
    val level: String? = null,
    val enemy: Enemy = Enemy.ArtikelScout,
    val modifier: DuelModifier = DuelModifier.Standard,
    val weaknessCount: Int = 0,
    val stats: PlayerStatsEntity? = null,
    val duel: DuelState? = null,
    val message: String? = null,
)

class DuelViewModel(
    private val repo: DuelRepository,
    private val launchRequest: DuelLaunchRequest? = null,
) : ViewModel() {

    private val _ui = MutableStateFlow(DuelUiState(choices = repo.pack.choices, speechLocale = repo.pack.speechLocale))
    val ui: StateFlow<DuelUiState> = _ui.asStateFlow()

    private var engine: DuelEngine? = null
    private var tickJob: Job? = null
    private var engineJob: Job? = null
    private var scheduledFor = -1L
    private var saved = false

    init {
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    categories = repo.categories(), levels = repo.levels(),
                    category = launchRequest?.category, level = launchRequest?.level,
                    modifier = DuelModifier.byId(launchRequest?.modifierId) ?: it.modifier,
                    enemy = Enemy.all.firstOrNull { e -> e.name == launchRequest?.enemyName } ?: it.enemy,
                )
            }
            if (launchRequest?.autoStart == true) startDuel()
        }
        repo.weaknessCount.onEach { c -> _ui.update { it.copy(weaknessCount = c) } }.launchIn(viewModelScope)
        repo.playerStats.onEach { s -> _ui.update { it.copy(stats = s) } }.launchIn(viewModelScope)
    }

    // ---- setup intents ---------------------------------------------------
    fun setCategory(c: String?) = _ui.update { it.copy(category = c) }
    fun setLevel(l: String?) = _ui.update { it.copy(level = l) }
    fun setEnemy(e: Enemy) = _ui.update { it.copy(enemy = e) }
    fun setModifier(m: DuelModifier) = _ui.update { it.copy(modifier = m) }
    fun practiceWeaknesses() { setModifier(DuelModifier.WeaknessRevenge); startDuel() }
    fun backToSetup() { stopEngine(); _ui.update { it.copy(stage = Stage.Setup, duel = null) } }

    fun startDuel() {
        viewModelScope.launch {
            val s = _ui.value
            val config = DuelConfig(
                enemy = s.enemy, modifier = s.modifier, category = s.category, level = s.level,
                seed = if (s.modifier.id == DuelModifier.DailyChallenge.id) LocalDate.now().toEpochDay() else null,
            )
            val deck = repo.buildDeck(config)
            if (deck.isEmpty()) { _ui.update { it.copy(message = "No cards match these filters.") }; return@launch }
            run(config, deck)
        }
    }

    // ---- battle intents --------------------------------------------------
    fun answer(choiceId: String) { engine?.answer(choiceId) }
    fun hint() { engine?.revealHint() }
    fun dismissMessage() = _ui.update { it.copy(message = null) }

    // ---- internals -------------------------------------------------------
    private fun run(config: DuelConfig, deck: List<DuelCard>) {
        stopEngine(); saved = false; scheduledFor = -1
        val e = DuelEngine(config, deck).also { engine = it }
        engineJob = e.state.onEach { st ->
            _ui.update { it.copy(duel = st, stage = if (st.phase == Phase.Finished) Stage.Summary else Stage.Battle) }
            if (st.phase == Phase.Feedback) scheduleAdvance(st)
            if (st.phase == Phase.Finished && !saved) {
                saved = true
                st.result?.let { r -> viewModelScope.launch { repo.recordResult(r) } }
            }
        }.launchIn(viewModelScope)
        tickJob = viewModelScope.launch {
            while (isActive) { delay(TICK_MS); e.tick(TICK_MS) }
        }
    }

    private fun scheduleAdvance(st: DuelState) {
        val ev = st.lastEvent ?: return
        if (ev.id == scheduledFor) return
        scheduledFor = ev.id
        viewModelScope.launch {
            delay(if (ev is DuelEvent.EnemyHit) HIT_FEEDBACK_MS else MISS_FEEDBACK_MS)
            engine?.advance()
        }
    }

    private fun stopEngine() { tickJob?.cancel(); engineJob?.cancel(); engine = null }
    override fun onCleared() = stopEngine()

    private companion object {
        const val TICK_MS = 50L
        const val HIT_FEEDBACK_MS = 550L
        const val MISS_FEEDBACK_MS = 1_300L   // long enough to read the correct article
    }
}
