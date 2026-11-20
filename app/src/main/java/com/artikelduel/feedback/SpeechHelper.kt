package com.artikelduel.feedback

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed interface SpeechState {
    data object Initializing : SpeechState
    data object Ready : SpeechState
    data object Speaking : SpeechState
    data object Unsupported : SpeechState   // no voice / language data installed
    data object Error : SpeechState         // engine failed to start
}

/** What the BattleViewModel needs from a TTS engine (lets tests / other engines plug in). */
interface SpeechController {
    val state: StateFlow<SpeechState>
    fun speak(text: String)
    fun stop()
    fun shutdown()
}

/**
 * Thin TextToSpeech wrapper exposing [state] so the UI can show loading / speaking / unavailable.
 * A speak() request made while the engine is still starting is queued and played once ready.
 */
class SpeechHelper(context: Context, private val locale: Locale) : SpeechController {
    private val _state = MutableStateFlow<SpeechState>(SpeechState.Initializing)
    override val state: StateFlow<SpeechState> = _state.asStateFlow()
    private var tts: TextToSpeech? = null
    private var pending: String? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val engine = tts
            if (status != TextToSpeech.SUCCESS || engine == null) { _state.value = SpeechState.Error; return@TextToSpeech }
            val r = engine.setLanguage(locale)
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                _state.value = SpeechState.Unsupported; return@TextToSpeech
            }
            engine.setSpeechRate(0.9f)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { _state.value = SpeechState.Speaking }
                override fun onDone(utteranceId: String?) { _state.value = SpeechState.Ready }
                @Deprecated("Required override") override fun onError(utteranceId: String?) { _state.value = SpeechState.Ready }
            })
            _state.value = SpeechState.Ready
            pending?.let { pending = null; speak(it) }
        }
    }

    override fun speak(text: String) {
        when (_state.value) {
            SpeechState.Initializing -> pending = text
            SpeechState.Unsupported, SpeechState.Error -> Unit
            else -> tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "duel-${text.hashCode()}")
        }
    }

    override fun stop() {
        pending = null
        tts?.stop()
        if (_state.value == SpeechState.Speaking) _state.value = SpeechState.Ready
    }

    override fun shutdown() { tts?.stop(); tts?.shutdown(); tts = null }
}

/** Lifecycle-aware: stops speech when the app is backgrounded, shuts the engine down on leaving composition. */
@Composable
fun rememberSpeechHelper(locale: Locale = Locale.GERMAN): SpeechHelper {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val helper = remember(locale) { SpeechHelper(ctx, locale) }
    DisposableEffect(owner, helper) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) helper.stop() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); helper.shutdown() }
    }
    return helper
}
