package com.artikelduel.missions

import com.artikelduel.domain.DuelResult
import com.artikelduel.domain.Outcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Gameplay -> mission bridge. Battles, Journey stages and Weakness Practice all run through the same
 * BattleViewModel, so hooking it there covers every mode. Calls are fire-and-forget on the app scope
 * (they keep running even when the battle screen is closed a moment later).
 */
class MissionTracker(private val repo: MissionRepository, private val scope: CoroutineScope) {

    /** A correct answer. [comboCount] = the streak AFTER this answer (feeds the "reach xN combo" missions). */
    fun onCorrectAnswer(comboCount: Int) = launchTrack(MissionKind.CORRECT_ANSWERS to 1, MissionKind.COMBO to comboCount)

    /** A won duel / journey stage. [score] = final duel score. */
    fun onBattleWon(score: Int) = launchTrack(MissionKind.WINS to 1, MissionKind.SCORE to score)

    /** Any finished duel (win, defeat, time up). */
    fun onBattleCompleted(score: Int) = launchTrack(MissionKind.BATTLES to 1, MissionKind.SCORE to score)

    /** A Journey stage cleared with [starsEarned] stars this run (0 = nothing to add). */
    fun onJourneyStageCompleted(starsEarned: Int) = launchTrack(MissionKind.STARS to starsEarned)

    /** Convenience for the end-of-duel hook: completed battle + win (if any). */
    fun onBattleFinished(r: DuelResult) {
        onBattleCompleted(r.score)
        if (r.outcome == Outcome.Victory) onBattleWon(r.score)
    }

    private fun launchTrack(vararg events: Pair<MissionKind, Int>) {
        scope.launch { runCatching { repo.track(*events) } }
    }
}
