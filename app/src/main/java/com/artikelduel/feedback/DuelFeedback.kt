package com.artikelduel.feedback

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** One-shot audio/haptic moments emitted by the BattleViewModel (UI-agnostic). */
enum class BattleCue { Correct, Combo, ShieldBreak, Mistake, Victory, Defeat }

/** Maps cues to sound + haptics in one place. [enabled] = the player's sound/haptics toggle. */
class DuelFeedback(
    private val sound: SoundEffectPlayer,
    private val haptics: HapticFeedback,
    private val enabled: Boolean,
) {
    fun onCue(cue: BattleCue) {
        if (!enabled) return
        when (cue) {
            BattleCue.Correct -> { sound.play(Sfx.Correct); haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            BattleCue.Combo -> { sound.play(Sfx.Combo); haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
            BattleCue.ShieldBreak -> { sound.play(Sfx.ShieldBreak); haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
            BattleCue.Mistake -> { sound.play(Sfx.Mistake); haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
            BattleCue.Victory -> { sound.play(Sfx.Victory); haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
            BattleCue.Defeat -> { sound.play(Sfx.Defeat); haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
        }
    }
}

@Composable
fun rememberDuelFeedback(enabled: Boolean, player: SoundEffectPlayer? = null): DuelFeedback {
    val haptics = LocalHapticFeedback.current
    val sound = remember(player) { player ?: ToneSoundPlayer() }
    DisposableEffect(sound) { onDispose { if (player == null) sound.release() } }   // host owns injected players
    return remember(sound, haptics, enabled) { DuelFeedback(sound, haptics, enabled) }
}
