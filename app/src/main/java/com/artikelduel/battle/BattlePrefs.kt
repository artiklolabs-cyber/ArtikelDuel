package com.artikelduel.battle

import android.content.Context

/** Tiny persisted battle options (survive app restarts). */
class BattlePrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("artikel_duel_battle", Context.MODE_PRIVATE)

    /** Auto-read: every new card is spoken (German TTS) as soon as it appears. */
    var autoRead: Boolean
        get() = sp.getBoolean(KEY_AUTO_READ, false)
        set(value) { sp.edit().putBoolean(KEY_AUTO_READ, value).apply() }

    /** Sound effects + haptics in battle (the speaker button in the lobby settings and in battle). */
    var soundOn: Boolean
        get() = sp.getBoolean(KEY_SOUND, true)
        set(value) { sp.edit().putBoolean(KEY_SOUND, value).apply() }

    /** Language of the meaning shown on the word card: "bn" (Bengali) or "en" (English). Chosen in the lobby settings. */
    var meaningLang: String
        get() = sp.getString(KEY_LANG, "bn") ?: "bn"
        set(value) { sp.edit().putString(KEY_LANG, if (value == "en") "en" else "bn").apply() }

    private companion object {
        const val KEY_LANG = "meaning_lang"
        const val KEY_SOUND = "sound_on"
        const val KEY_AUTO_READ = "auto_read"
    }
}
