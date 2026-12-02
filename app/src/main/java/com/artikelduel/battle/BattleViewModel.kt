package com.artikelduel.battle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.artikelduel.data.CharacterRepository
import com.artikelduel.data.DuelRepository
import com.artikelduel.data.JourneyRepository
import com.artikelduel.domain.*
import com.artikelduel.feedback.BattleCue
import com.artikelduel.feedback.SpeechController
import com.artikelduel.missions.MissionTracker
import com.artikelduel.data.AbilityRepository
import com.artikelduel.data.AbilityResult
import com.artikelduel.domain.AbilityProgress
import com.artikelduel.domain.AbilityRules
import com.artikelduel.domain.AbilityType
import com.artikelduel.domain.MeaningMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs one duel for the landscape arena. Owns: the DuelEngine, the 50 ms ticker, the round
 * animation timeline, Listen (TTS), Hint, sound toggle and the end-of-duel hand-off.
 *
 * Round timeline (all timings in [BattleTiming]):
 *   answer / timeout -> engine resolves (Feedback state)
 *   -> attacker lunges + projectile  (PLAYER_ATTACKING | ENEMY_ATTACKING)
 *   -> IMPACT: defender hurt, HP/score/combo committed, floating numbers, shake, cue
 *   -> attacker returns -> ROUND_RESULT (hold) -> engine.advance() -> next card (IDLE) or summary
 *
 * Taps are only accepted in IDLE, and a synchronous [locked] flag closes the one-frame gap before
 * the phase flips, so rapid tapping can never start two rounds.
 */
class BattleViewModel(
    private val repo: DuelRepository,
    startConfig: DuelConfig,
    private val characterId: String?,          // optional override; null = the hero equipped in the shop
    private val catalog: SpriteCatalog,
    private val characters: CharacterRepository,
    private val journey: JourneyRepository,
    private val speech: SpeechController,
    private val prefs: BattlePrefs,
    private val onFinished: (DuelResult) -> Unit = {},      // host hook: award event rewards, missions, analytics...
    private val missions: MissionTracker? = null,           // Daily / Weekly mission progress (battles, journey, weakness practice)
    private val abilityRepo: AbilityRepository? = null,     // premium abilities: levels (free charges / battle) + diamond stock
) : ViewModel() {

    private var config = startConfig
    private var engine: DuelEngine? = null
    private var startJob: Job? = null
    private var engineJob: Job? = null
    private var tickJob: Job? = null
    private var roundJob: Job? = null
    private var paused = false
    private var locked = false
    private var handledEventId = 0L
    private var questionKey = -1
    private var resultHandled = false
    private var fxSeq = 0L

    // abilities: free charges used in THIS battle, stored progress, and whether the hero may use them at all
    private val usedFree = HashMap<AbilityType, Int>()
    private var abilityProgress: List<AbilityProgress> = emptyList()
    private var abilitiesOn = false
    private var heroId = ""
    private var heroLevel = 1

    private val _ui = MutableStateFlow(
        BattleUiState(
            choices = repo.pack.choices,
            player = catalog.character(characterId),     // placeholder until the equipped hero loads in startDuel()
            enemy = startConfig.enemy,
            enemyAsset = catalog.enemy(startConfig.enemy),
            hintsEnabled = startConfig.modifier.hintsEnabled,
            autoRead = prefs.autoRead, soundOn = prefs.soundOn, meaningLang = prefs.meaningLang,
        )
    )
    val ui: StateFlow<BattleUiState> = _ui.asStateFlow()

    private val _timer = MutableStateFlow(BattleTimer())
    val timer: StateFlow<BattleTimer> = _timer.asStateFlow()

    private val _cues = MutableSharedFlow<BattleCue>(extraBufferCapacity = 16)
    val cues: SharedFlow<BattleCue> = _cues.asSharedFlow()

    init {
        speech.state.onEach { s -> _ui.update { it.copy(speech = s) } }.launchIn(viewModelScope)
        repo.weaknessCount.onEach { c -> _ui.update { it.copy(weaknessCount = c) } }.launchIn(viewModelScope)
        repo.playerStats.onEach { st -> _ui.update { it.copy(diamonds = st?.diamonds ?: 0) } }.launchIn(viewModelScope)
        startDuel(startConfig)
    }

    // ───────────── intents from the UI ─────────────

    fun answer(choiceId: String) {
        if (locked || !_ui.value.inputEnabled) return
        locked = true                               // closes the gap until the engine state arrives
        engine?.answer(choiceId)
    }

    fun toggleHint() {
        val s = _ui.value
        if (!s.hintsEnabled || s.phase != BattlePhase.IDLE || s.card == null) return
        if (!s.hintOpen) engine?.revealHint()
        _ui.update { it.copy(hintOpen = !it.hintOpen) }
    }

    // ───────────── premium abilities ─────────────

    /** Bottom buttons. Uses a free charge first, then a diamond-bought one; with none left it offers a diamond top-up. */
    fun useAbility(type: AbilityType) {
        val s = _ui.value
        if (!abilitiesOn || !s.inputEnabled) return
        if (type == AbilityType.MEANING_REVEAL && !s.hintsEnabled) return      // the meaning is the hint: off in Hardcore
        val a = s.ability(type) ?: return
        val alreadyOn = when (type) {
            AbilityType.NO_DAMAGE -> s.noDamageArmed
            AbilityType.DOUBLE_COMBO -> s.doubleComboArmed
            AbilityType.MEANING_REVEAL -> s.meaningRevealed
        }
        if (alreadyOn) return
        if (a.charges <= 0) { setPaused(true); _ui.update { it.copy(topUp = type) }; return }
        viewModelScope.launch { activate(type) }
    }

    private suspend fun activate(type: AbilityType) {
        val a = _ui.value.ability(type) ?: return
        val fromStock = a.freeLeft <= 0
        if (fromStock && abilityRepo?.consumeDiamondCharge(type) != true) { refreshAbilities(); return }
        val ok = when (type) {
            AbilityType.NO_DAMAGE -> engine?.armNoDamage() == true
            AbilityType.DOUBLE_COMBO -> engine?.armDoubleCombo() == true
            AbilityType.MEANING_REVEAL -> { _ui.update { it.copy(meaningRevealed = true) }; true }
        }
        if (ok && !fromStock) usedFree[type] = (usedFree[type] ?: 0) + 1
        if (ok && type == AbilityType.NO_DAMAGE) _ui.update { it.copy(playerShield = true) }   // hero raises the shield
        refreshAbilities()
    }

    fun setMeaningMode(mode: MeaningMode) = _ui.update { it.copy(meaningMode = mode) }

    /** Top-up dialog: buy ONE charge with diamonds and use it straight away. */
    fun confirmTopUp() {
        val type = _ui.value.topUp ?: return
        viewModelScope.launch {
            val r = abilityRepo?.buyCharge(type)
            if (r is AbilityResult.Success) {
                refreshAbilities()
                _ui.update { it.copy(topUp = null) }
                setPaused(false)
                activate(type)
            }
        }
    }

    fun dismissTopUp() { _ui.update { it.copy(topUp = null) }; setPaused(false) }

    private suspend fun refreshAbilities() {
        abilityProgress = abilityRepo?.current() ?: abilityProgress
        publishAbilities()
    }

    private fun publishAbilities() {
        val list = if (!abilitiesOn) emptyList() else abilityProgress.map { p ->
            AbilityUi(p.type, heroLevel, (AbilityRules.freeCharges(p.type, heroId, heroLevel) - (usedFree[p.type] ?: 0)).coerceAtLeast(0), p.diamondCharges)
        }
        _ui.update { it.copy(abilities = list) }
    }

    /** Listen: German TTS via SpeechController; UI shows loading / speaking / unavailable from [BattleUiState.speech]. */
    fun listen() { _ui.value.card?.let { speech.speak(it.audioText) } }

    fun toggleSound() {
        val on = !_ui.value.soundOn
        prefs.soundOn = on
        _ui.update { it.copy(soundOn = on) }
    }

    /** Auto-read option (top bar): speaks the current card right away when switched on, remembered between sessions. */
    fun toggleAutoRead() {
        val on = !_ui.value.autoRead
        prefs.autoRead = on
        _ui.update { it.copy(autoRead = on) }
        if (on) listen() else speech.stop()
    }

    /** Call from ON_PAUSE / ON_RESUME and while a dialog is open: card timers stop while paused. */
    fun setPaused(value: Boolean) { paused = value; if (value) speech.stop() }

    fun onFloatExpired(id: Long) = _ui.update { s -> s.copy(floats = s.floats.filterNot { it.id == id }) }

    fun playAgain() = startDuel(config)
    /** Journey result screen: jump straight into the next stage (same screen, new enemy + words). */
    fun playNext() {
        val id = config.journeyNodeId ?: return
        viewModelScope.launch { journey.nextStageConfig(id)?.let { startDuel(it) } }
    }

    // a weakness drill is practice, not a stage attempt: it must never award Journey stars
    fun practiceWeaknesses() = startDuel(config.copy(modifier = DuelModifier.WeaknessRevenge, journeyNodeId = null))
    fun abandon() = stopEngine()

    // ───────────── duel lifecycle ─────────────

    private fun startDuel(cfg: DuelConfig) {
        config = cfg
        stopEngine()
        resultHandled = false; handledEventId = 0; questionKey = -1; locked = false
        _timer.value = BattleTimer()
        _ui.update {
            it.copy(
                loading = true, error = null, result = null, journeyReward = null, card = null,
                enemy = cfg.enemy, enemyAsset = catalog.enemy(cfg.enemy), hintsEnabled = cfg.modifier.hintsEnabled,
                phase = BattlePhase.IDLE, playerPose = SpritePose.Idle, enemyPose = SpritePose.Idle,
                playerLunging = false, enemyLunging = false, playerDown = false, enemyDown = false,
                projectile = null, hit = null, floats = emptyList(),
                correctChoiceId = null, wrongChoiceId = null, lastRoundCorrect = null, hintOpen = false,
                combo = 0, multiplier = 1, score = 0,
                abilities = emptyList(), noDamageArmed = false, doubleComboArmed = false, meaningRevealed = false, topUp = null,
                playerShield = false,
            )
        }
        usedFree.clear()
        startJob = viewModelScope.launch {
            // Resolve the hero first: its sprite set + level decide this duel's damage and max HP.
            val progress = characters.current()
            val pickedId = characterId?.takeIf { progress.isUnlocked(it) } ?: progress.equippedId
            val hero = catalog.character(pickedId)
            val level = progress.levelOf(hero.id) ?: 1
            _ui.update { it.copy(player = hero, playerLevel = level, categoryMeta = repo.categoryMeta()) }
            heroId = hero.id; heroLevel = level
            abilitiesOn = abilityRepo != null     // free uses come from the equipped premium hero's level, extra ones from diamond stock
            refreshAbilities()

            // Lobby duels (no Journey node / event) may only use words the Journey Map has unlocked.
            val allowed = if (cfg.journeyNodeId == null && cfg.eventId == null && !cfg.modifier.weaknessOnly)
                journey.unlockedPairs().takeIf { it.isNotEmpty() } else null
            val deck = repo.buildDeck(cfg, allowed)
            if (deck.isEmpty()) {
                _ui.update { it.copy(loading = false, error = "No cards match these filters.") }
                return@launch
            }
            val e = DuelEngine(cfg.copy(characterId = hero.id, characterLevel = level), deck).also { engine = it }
            engineJob = e.state.onEach { st -> onEngineState(st) }.launchIn(viewModelScope)
            tickJob = viewModelScope.launch {
                while (isActive) { delay(TICK_MS); if (!paused) e.tick(TICK_MS) }
            }
        }
    }

    private fun onEngineState(st: DuelState) {
        if (_ui.value.noDamageArmed != st.noDamageArmed || _ui.value.doubleComboArmed != st.doubleComboArmed) {
            _ui.update { it.copy(noDamageArmed = st.noDamageArmed, doubleComboArmed = st.doubleComboArmed) }
        }
        when (st.phase) {
            Phase.Question -> {
                _timer.value = BattleTimer(
                    st.cardTimeLeftMs, st.cardTimeTotalMs,
                    config.modifier.duelTimeMs?.let { st.duelTimeLeftMs },
                )
                // tick updates only touch the timer; a new card (answered count changed) refreshes the screen
                if (st.answered != questionKey || _ui.value.card == null) { questionKey = st.answered; showQuestion(st) }
            }
            Phase.Feedback -> {
                val ev = st.lastEvent ?: return
                if (ev.id != handledEventId) { handledEventId = ev.id; playRound(st, ev) }
            }
            Phase.Finished -> finish(st)
        }
    }

    private fun showQuestion(st: DuelState) {
        locked = false
        speech.stop()
        _ui.update {
            it.copy(
                loading = false, error = null, card = st.card, phase = BattlePhase.IDLE,
                playerPose = SpritePose.Idle, enemyPose = SpritePose.Idle,
                playerLunging = false, enemyLunging = false, projectile = null, hit = null,
                correctChoiceId = null, wrongChoiceId = null, lastRoundCorrect = null, hintOpen = false,
                meaningRevealed = false,
                playerHp = st.playerHp, playerMaxHp = st.playerMaxHp,
                enemyHp = st.enemyHp, enemyShield = st.enemyShield,
                combo = st.combo, multiplier = st.multiplier, score = st.score,
                intent = st.intent, intentDamage = st.intentDamage,
            )
        }
        if (_ui.value.autoRead && !paused) st.card?.let { speech.speak(it.audioText) }
    }

    private fun finish(st: DuelState) {
        val r = st.result ?: return
        if (resultHandled) return
        resultHandled = true
        _ui.update { it.copy(result = r, phase = BattlePhase.IDLE, playerLunging = false, enemyLunging = false, projectile = null) }
        _cues.tryEmit(if (r.outcome == Outcome.Victory) BattleCue.Victory else BattleCue.Defeat)
        viewModelScope.launch {
            repo.recordResult(r)                                            // Room: weaknesses + stats
            if (r.journeyNodeId != null) {                                  // Journey stage: stars, bonus coins, unlock
                val reward = journey.complete(r)
                _ui.update { it.copy(journeyReward = reward) }
                if (reward != null && reward.stars > 0) missions?.onJourneyStageCompleted(reward.stars)
            }
            missions?.onBattleFinished(r)                                   // battles completed / won / best score
            onFinished(r)                                                   // host hook
        }
    }

    // ───────────── round animation timeline ─────────────

    private fun playRound(after: DuelState, ev: DuelEvent) {
        roundJob?.cancel()
        roundJob = viewModelScope.launch {
            when (ev) {
                is DuelEvent.EnemyHit -> playerAttack(after, ev)
                is DuelEvent.PlayerHit -> enemyAttack(after, ev)
            }
            val down = after.enemyHp <= 0 || after.playerHp <= 0
            _ui.update { it.copy(phase = BattlePhase.ROUND_RESULT) }
            delay((if (ev is DuelEvent.PlayerHit) BattleTiming.HOLD_MISS_MS else BattleTiming.HOLD_HIT_MS) +
                (if (down) BattleTiming.HOLD_DOWN_MS else 0L))
            engine?.advance()                                   // -> next card, or Finished
        }
    }

    /** Correct answer: player lunges, enemy gets hurt. */
    private suspend fun playerAttack(after: DuelState, ev: DuelEvent.EnemyHit) {
        val fx = ++fxSeq
        _ui.update {
            it.copy(
                phase = BattlePhase.PLAYER_ATTACKING, playerPose = SpritePose.Attack, playerLunging = true,
                projectile = Projectile(fx, Side.Player, ev.crit),
                correctChoiceId = after.card?.correctChoiceId, wrongChoiceId = null, lastRoundCorrect = true,
            )
        }
        delay(BattleTiming.LUNGE_MS)

        missions?.onCorrectAnswer(ev.combo)                             // mission hook: correct answer + combo reached

        val enemyDown = after.enemyHp <= 0
        val floats = buildList {
            if (ev.shieldDamage > 0) add(float("SHIELD -${ev.shieldDamage}", FloatKind.Shield, Side.Enemy, size))
            if (ev.hpDamage > 0) add(float(
                if (ev.crit) "CRIT -${ev.hpDamage}!" else "-${ev.hpDamage}",
                if (ev.crit) FloatKind.Crit else FloatKind.Damage, Side.Enemy, size))
            if (ev.shieldBroken) add(float("SHIELD BROKEN", FloatKind.Shield, Side.Enemy, size))
            if (ev.heal > 0) add(float("+${ev.heal} HP", FloatKind.Heal, Side.Player, 0))
        }
        _ui.update {      // IMPACT: commit the numbers now, exactly when the hit lands
            it.copy(
                enemyPose = SpritePose.Hurt, enemyDown = enemyDown,
                hit = HitFx(fx, Side.Enemy, ev.crit, ev.shieldBroken),
                enemyHp = after.enemyHp, enemyShield = after.enemyShield, playerHp = after.playerHp,
                combo = after.combo, multiplier = after.multiplier, score = after.score,
                floats = it.floats + floats,
            )
        }
        _cues.tryEmit(when {
            ev.shieldBroken -> BattleCue.ShieldBreak
            ev.milestone -> BattleCue.Combo
            else -> BattleCue.Correct
        })
        delay(BattleTiming.IMPACT_MS)
        _ui.update { it.copy(playerLunging = false, enemyPose = if (enemyDown) SpritePose.Hurt else SpritePose.Idle) }
        delay(BattleTiming.RETURN_MS)
        _ui.update { it.copy(playerPose = SpritePose.Idle) }
    }

    /** Wrong answer or time up: enemy lunges, player gets hurt, true article stays highlighted. */
    private suspend fun enemyAttack(after: DuelState, ev: DuelEvent.PlayerHit) {
        val fx = ++fxSeq
        val heavy = ev.intent == EnemyIntent.Heavy
        _ui.update {
            it.copy(
                phase = BattlePhase.ENEMY_ATTACKING, enemyPose = SpritePose.Attack, enemyLunging = true,
                projectile = Projectile(fx, Side.Enemy, heavy),
                correctChoiceId = ev.correctId, wrongChoiceId = ev.chosenId, lastRoundCorrect = false,
            )
        }
        delay(BattleTiming.LUNGE_MS)

        val playerDown = after.playerHp <= 0
        val blocked = ev.damage == 0 && _ui.value.playerShield          // No Damage shield absorbs this hit
        val floats = buildList {
            add(if (ev.damage == 0) float("BLOCKED", FloatKind.Shield, Side.Player, size) else float("-${ev.damage}", FloatKind.Hurt, Side.Player, size))
            if (ev.timedOut) add(float("TIME UP!", FloatKind.Info, Side.Player, size))
            if (ev.shieldGain > 0) add(float("SHIELD +${ev.shieldGain}", FloatKind.Shield, Side.Enemy, 0))
        }
        _ui.update {
            it.copy(
                playerPose = if (blocked) it.playerPose else SpritePose.Hurt, playerDown = playerDown,   // blocked: no hurt pose
                hit = HitFx(fx, Side.Player, heavy && !blocked, blocked),
                playerHp = after.playerHp, enemyShield = after.enemyShield, combo = 0, multiplier = 1,
                floats = it.floats + floats,
            )
        }
        _cues.tryEmit(if (blocked) BattleCue.ShieldBreak else BattleCue.Mistake)
        delay(BattleTiming.IMPACT_MS)
        _ui.update {
            it.copy(enemyLunging = false, playerPose = if (playerDown) SpritePose.Hurt else SpritePose.Idle,
                playerShield = if (blocked) false else it.playerShield)
        }
        delay(BattleTiming.RETURN_MS)
        _ui.update { it.copy(enemyPose = SpritePose.Idle) }
    }

    private fun float(text: String, kind: FloatKind, side: Side, slot: Int) =
        FloatingText(++fxSeq, text, kind, side, slot)

    // ───────────── cleanup ─────────────

    private fun stopEngine() {
        startJob?.cancel(); engineJob?.cancel(); tickJob?.cancel(); roundJob?.cancel()
        engine = null
        speech.stop()
    }

    override fun onCleared() {
        stopEngine()
        speech.shutdown()
    }

    private companion object { const val TICK_MS = 50L }
}
