package com.artikelduel.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.media.ToneGenerator

enum class Sfx { Tap, Correct, Combo, ShieldBreak, Mistake, Victory, Defeat }

/** Extensible: implement with your own assets and hand it to rememberDuelFeedback(player = ...). */
interface SoundEffectPlayer {
    fun play(sfx: Sfx)
    fun release() {}
}

/** Safe default when sound is unavailable. */
object NoOpSoundPlayer : SoundEffectPlayer {
    override fun play(sfx: Sfx) = Unit
}

/** Zero-asset fallback using system tones. Every call is guarded; failure = silence. */
class ToneSoundPlayer(volume: Int = 60) : SoundEffectPlayer {
    private var gen: ToneGenerator? =
        try { ToneGenerator(AudioManager.STREAM_MUSIC, volume) } catch (_: RuntimeException) { null }

    override fun play(sfx: Sfx) {
        val (tone, ms) = when (sfx) {
            Sfx.Tap -> ToneGenerator.TONE_PROP_BEEP to 40
            Sfx.Correct -> ToneGenerator.TONE_PROP_BEEP to 90
            Sfx.Combo -> ToneGenerator.TONE_PROP_BEEP2 to 220
            Sfx.ShieldBreak -> ToneGenerator.TONE_PROP_PROMPT to 220
            Sfx.Mistake -> ToneGenerator.TONE_PROP_NACK to 200
            Sfx.Victory -> ToneGenerator.TONE_PROP_ACK to 400
            Sfx.Defeat -> ToneGenerator.TONE_SUP_ERROR to 400
        }
        try { gen?.startTone(tone, ms) } catch (_: RuntimeException) { }
    }

    override fun release() { gen?.release(); gen = null }
}

/** Drop .ogg/.wav files in res/raw and map them here; missing entries fall back to [fallback]. */
class SoundPoolSoundPlayer(
    context: Context,
    rawRes: Map<Sfx, Int>,
    private val fallback: SoundEffectPlayer = ToneSoundPlayer(),
) : SoundEffectPlayer {
    private val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val ids = rawRes.mapValues { (_, res) -> pool.load(context.applicationContext, res, 1) }

    override fun play(sfx: Sfx) {
        val id = ids[sfx]
        if (id != null) pool.play(id, 1f, 1f, 1, 0, 1f) else fallback.play(sfx)
    }

    override fun release() { pool.release(); fallback.release() }
}
