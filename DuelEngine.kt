P=app/src/main/java/com/artikelduel
mkdir -p $P/domain $P/data $P/ui $P/integration
mv -f Models.kt DuelEngine.kt $P/domain/
mv -f Db.kt GermanNounPack.kt DuelRepository.kt $P/data/
mv -f DuelViewModel.kt DuelScreen.kt Theme.kt $P/ui/
mv -f DuelModule.kt $P/integration/
package com.artikelduel.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure-Kotlin duel rules. No Android, no Room, no coroutines scheduling:
 * the host (ViewModel, test, event runner) drives it with tick() / answer() / advance().
 * That's what makes it embeddable as an Event later.
 *
 * Rules:
 *  - Correct: damage = 10 x comboMultiplier (x1.5 if "quick", answered in first 40% of the timer).
 *    Quick strikes hit shields for double. Every 5th combo heals the player.
 *  - Wrong / timeout: combo resets, enemy hits player, card is logged as missed and
 *    re-queued a few cards later ("counter-strike" retry).
 */
class DuelEngine(private val config: DuelConfig, cards: List<DuelCard>) {

    private val source = cards.distinctBy { it.id }
    private val rng = config.seed?.let { Random(it) } ?: Random.Default
    private val queue = ArrayDeque<DuelCard>()
    private var seq = 0L

    init {
        require(source.isNotEmpty()) { "DuelEngine needs at least one card" }
        queue.addAll(source.shuffled(rng))
    }

    private val _state = MutableStateFlow(drawCard(blankState()))
    val state: StateFlow<DuelState> = _state.asStateFlow()

    /** Advance clocks. Call every ~50ms while the screen is visible. */
    fun tick(dtMs: Long) {
        val s = _state.value
        if (s.phase != Phase.Question) return
        val duelLeft = config.modifier.duelTimeMs?.let { (s.duelTimeLeftMs - dtMs).coerceAtLeast(0) } ?: 0L
        val cardLeft = (s.cardTimeLeftMs - dtMs).coerceAtLeast(0)
        val next = s.copy(cardTimeLeftMs = cardLeft, duelTimeLeftMs = duelLeft)
        when {
            config.modifier.duelTimeMs != null && duelLeft == 0L -> finish(next, Outcome.TimeUp)
            cardLeft == 0L -> resolveMiss(next, next.card!!, chosen = null)
            else -> _state.value = next
        }
    }

    fun answer(choiceId: String) {
        val s = _state.value
        val card = s.card ?: return
        if (s.phase != Phase.Question) return
        if (choiceId == card.correctChoiceId) resolveHit(s, card) else resolveMiss(s, card, choiceId)
    }

    fun revealHint() {
        if (!config.modifier.hintsEnabled) return
        _state.update { if (it.phase == Phase.Question) it.copy(hintRevealed = true) else it }
    }

    /** Called by the host after the feedback animation has played. */
    fun advance() {
        val s = _state.value
        if (s.phase != Phase.Feedback) return
        when {
            s.enemyHp <= 0 -> finish(s, Outcome.Victory)
            s.playerHp <= 0 -> finish(s, Outcome.Defeat)
            else -> _state.value = drawCard(s)
        }
    }

    // ---- internals -------------------------------------------------------

    private fun resolveHit(s: DuelState, card: DuelCard) {
        val quick = s.cardTimeLeftMs >= s.cardTimeTotalMs * 0.6
        val combo = s.combo + 1
        val dmg = (BASE_DAMAGE * comboMultiplier(combo) * (if (quick) 1.5 else 1.0)).roundToInt()
        val factor = if (quick) 2 else 1                 // quick strikes crack shields faster
        val eff = dmg * factor
        val absorbed = minOf(s.enemyShield, eff)
        val shield = s.enemyShield - absorbed
        val hp = (s.enemyHp - (eff - absorbed) / factor).coerceAtLeast(0)
        val heal = if (combo % 5 == 0) HEAL_EVERY_5 else 0
        _state.value = s.copy(
            phase = Phase.Feedback,
            enemyHp = hp, enemyShield = shield,
            playerHp = minOf(s.playerMaxHp, s.playerHp + heal),
            combo = combo, maxCombo = maxOf(s.maxCombo, combo),
            score = s.score + (dmg * 10 * config.modifier.scoreMultiplier).roundToInt(),
            answered = s.answered + 1, correct = s.correct + 1,
            correctIds = s.correctIds + card.id,
            lastEvent = DuelEvent.EnemyHit(++seq, dmg, quick, s.enemyShield > 0 && shield == 0, heal),
        )
    }

    private fun resolveMiss(s: DuelState, card: DuelCard, chosen: String?) {
        val dmg = (config.enemy.attack * config.modifier.enemyDamageMultiplier).roundToInt()
        queue.add(minOf(3, queue.size), card)            // retry soon
        _state.value = s.copy(
            phase = Phase.Feedback,
            playerHp = (s.playerHp - dmg).coerceAtLeast(0),
            combo = 0,
            answered = s.answered + 1,
            missed = if (s.missed.any { it.id == card.id }) s.missed else s.missed + card,
            hintRevealed = true,
            lastEvent = DuelEvent.PlayerHit(++seq, dmg, chosen == null, chosen, card.correctChoiceId),
        )
    }

    private fun drawCard(s: DuelState): DuelState {
        if (queue.isEmpty()) queue.addAll(source.shuffled(rng))
        val card = queue.removeFirst()
        val t = config.modifier.cardTimeMs
        return s.copy(phase = Phase.Question, card = card, cardTimeTotalMs = t, cardTimeLeftMs = t, hintRevealed = false)
    }

    private fun finish(s: DuelState, outcome: Outcome) {
        val win = outcome == Outcome.Victory
        val result = DuelResult(
            outcome = outcome,
            accuracy = if (s.answered == 0) 0 else s.correct * 100 / s.answered,
            maxCombo = s.maxCombo, score = s.score, answered = s.answered,
            coins = s.correct * 2 + if (win) config.enemy.reward else 0,
            xp = s.correct * 5 + if (win) 25 else 0,
            missed = s.missed, correctIds = s.correctIds,
            packId = source.first().packId,
        )
        _state.value = s.copy(phase = Phase.Finished, result = result)
    }

    private fun blankState() = DuelState(
        phase = Phase.Question, card = null, enemy = config.enemy,
        playerHp = config.playerMaxHp, playerMaxHp = config.playerMaxHp,
        enemyHp = config.enemy.maxHp, enemyShield = config.enemy.maxShield,
        duelTimeLeftMs = config.modifier.duelTimeMs ?: 0,
    )

    private companion object {
        const val BASE_DAMAGE = 10
        const val HEAL_EVERY_5 = 8
    }
}
