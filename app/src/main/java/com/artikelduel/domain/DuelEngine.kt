package com.artikelduel.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure-Kotlin duel rules. No Android deps; the host drives it with tick() / answer() / advance().
 *
 *  - Hero power (see CharacterRules): roster tier base x level 1..5 upgrade (damage, max HP, combo bonus).
 *  - Correct: damage = 10 x comboMultiplier. "Quick" (first 40% of the timer) = x1.5 and double
 *    effect on shields. Quick strike at combo x2+ is a CRIT. Every 5th combo heals 8 HP.
 *  - Wrong / timeout: combo resets, the enemy executes its current [EnemyIntent]
 *    (Strike = normal hit, Heavy = x1.5 hit, Guard = hit + regains shield), the card is logged as
 *    missed and re-queued a few cards later.
 */
class DuelEngine(private val config: DuelConfig, cards: List<DuelCard>) {

    private val source = cards.distinctBy { it.id }
    private val rng = config.seed?.let { Random(it) } ?: Random.Default
    private val queue = ArrayDeque<DuelCard>()
    private var seq = 0L
    private val hero = CharacterRules.combatStats(config.characterId, config.characterLevel, config.playerMaxHp)

    init {
        require(source.isNotEmpty()) { "DuelEngine needs at least one card" }
        queue.addAll(source.shuffled(rng))
    }

    private val _state = MutableStateFlow(drawCard(blankState()))
    val state: StateFlow<DuelState> = _state.asStateFlow()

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

    /** Ability hooks (host checks charges). Only while a question is open and not already armed. */
    fun armNoDamage(): Boolean {
        val s = _state.value
        if (s.phase != Phase.Question || s.noDamageArmed) return false
        _state.value = s.copy(noDamageArmed = true); return true
    }
    fun armDoubleCombo(): Boolean {
        val s = _state.value
        if (s.phase != Phase.Question || s.doubleComboArmed) return false
        _state.value = s.copy(doubleComboArmed = true); return true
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
        val combo = s.combo + if (s.doubleComboArmed) 2 else 1          // Double Combo: this answer counts twice
        val mult = comboMultiplier(combo)
        val baseDmg = (BASE_DAMAGE * mult * (if (quick) 1.5 else 1.0)).roundToInt()   // level-neutral: keeps scores comparable
        // hero power = tier x level; the hero's combo bonus only applies once the combo multiplier is above x1
        val dmg = (baseDmg * hero.attackMultiplier * (if (mult > 1) 1f + hero.comboBonus else 1f)).roundToInt()
        val factor = if (quick) 2 else 1
        val eff = dmg * factor
        val absorbed = minOf(s.enemyShield, eff)
        val shield = s.enemyShield - absorbed
        val hp = (s.enemyHp - (eff - absorbed) / factor).coerceAtLeast(0)
        val heal = if (combo / 5 > s.combo / 5) HEAL_EVERY_5 else 0      // crossing a multiple of 5 (also when x2 skips it)
        _state.value = s.copy(
            phase = Phase.Feedback,
            enemyHp = hp, enemyShield = shield,
            playerHp = minOf(s.playerMaxHp, s.playerHp + heal),
            combo = combo, maxCombo = maxOf(s.maxCombo, combo), doubleComboArmed = false,
            score = s.score + (baseDmg * 10 * config.modifier.scoreMultiplier).roundToInt(),
            answered = s.answered + 1, correct = s.correct + 1,
            quickHits = s.quickHits + if (quick) 1 else 0,
            correctIds = s.correctIds + card.id,
            lastEvent = DuelEvent.EnemyHit(
                id = ++seq, hpDamage = s.enemyHp - hp, shieldDamage = absorbed,
                quick = quick, crit = quick && mult >= 2,
                shieldBroken = s.enemyShield > 0 && shield == 0, heal = heal, combo = combo,
            ),
        )
    }

    private fun resolveMiss(s: DuelState, card: DuelCard, chosen: String?) {
        val gain = if (s.intent == EnemyIntent.Guard) minOf(GUARD_SHIELD_GAIN, config.enemy.maxShield - s.enemyShield) else 0
        queue.add(minOf(3, queue.size), card)
        val dmg = if (s.noDamageArmed) 0 else s.intentDamage            // No Damage: the hit is blocked (and the shield is used up)
        _state.value = s.copy(
            phase = Phase.Feedback, noDamageArmed = false,
            playerHp = (s.playerHp - dmg).coerceAtLeast(0),
            enemyShield = s.enemyShield + gain,
            combo = 0,
            answered = s.answered + 1,
            missed = if (s.missed.any { it.id == card.id }) s.missed else s.missed + card,
            hintRevealed = true,   // post-answer learning reveal; not a "hint", so shown even in Hardcore
            lastEvent = DuelEvent.PlayerHit(++seq, dmg, chosen == null, chosen, card.correctChoiceId, s.intent, gain),
        )
    }

    private fun drawCard(s: DuelState): DuelState {
        if (queue.isEmpty()) queue.addAll(source.shuffled(rng))
        val card = queue.removeFirst()
        val t = config.modifier.cardTimeMs
        val intent = intentFor(s.answered, config.enemy)
        val dmg = (config.enemy.attack * config.modifier.enemyDamageMultiplier *
            (if (intent == EnemyIntent.Heavy) heavyMultiplier() else 1f)).roundToInt()
        return s.copy(
            phase = Phase.Question, card = card, cardTimeTotalMs = t, cardTimeLeftMs = t,
            hintRevealed = false, intent = intent, intentDamage = dmg,
        )
    }

    private fun finish(s: DuelState, outcome: Outcome) {
        val win = outcome == Outcome.Victory
        _state.value = s.copy(
            phase = Phase.Finished,
            result = DuelResult(
                outcome = outcome,
                accuracy = if (s.answered == 0) 0 else s.correct * 100 / s.answered,
                maxCombo = s.maxCombo, score = s.score, answered = s.answered,
                coins = s.correct * 2 + if (win) config.enemy.reward else 0,
                xp = s.correct * 5 + if (win) 25 else 0,
                missed = s.missed, correctIds = s.correctIds,
                packId = source.first().packId,
                modifierId = config.modifier.id, eventId = config.eventId,
                journeyNodeId = config.journeyNodeId,
                playerHp = s.playerHp, playerMaxHp = s.playerMaxHp, correctCount = s.correct, quickHits = s.quickHits,
            ),
        )
    }

    private fun heroMaxHp() = hero.maxHp

    private fun blankState() = DuelState(
        phase = Phase.Question, card = null, enemy = config.enemy,
        playerHp = heroMaxHp(), playerMaxHp = heroMaxHp(),
        enemyHp = config.enemy.maxHp, enemyShield = config.enemy.maxShield,
        duelTimeLeftMs = config.modifier.duelTimeMs ?: 0,
    )

    private companion object {
        const val BASE_DAMAGE = 10
        const val HEAL_EVERY_5 = 8
    }
}
