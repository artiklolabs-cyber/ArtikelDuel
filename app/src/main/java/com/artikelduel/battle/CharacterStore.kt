package com.artikelduel.battle

import android.content.Context

/** Which hero is equipped. Step 2 swaps this for a Room/coin-backed store without touching the UI. */
interface CharacterStore {
    fun equippedId(): String?
    fun equip(id: String)
}

class PrefsCharacterStore(context: Context) : CharacterStore {
    private val prefs = context.applicationContext.getSharedPreferences("duel_character", Context.MODE_PRIVATE)
    override fun equippedId(): String? = prefs.getString(KEY, null)
    override fun equip(id: String) { prefs.edit().putString(KEY, id).apply() }
    private companion object { const val KEY = "equipped" }
}
