package com.artikelduel.domain

/** Reliable German noun-ending tendencies, used by the Hint pill (no answer is spelled out, only the pattern). */
object ArticleHints {
    private val der = listOf("ling", "ismus", "ist", "ant")
    private val die = listOf("ung", "heit", "keit", "schaft", "tät", "ion", "ik", "enz", "anz", "ur")
    private val das = listOf("chen", "lein", "ment")

    /** e.g. "Ending -ung usually means: feminine" or null when no dependable ending matches. */
    fun rule(word: String): String? {
        val w = word.lowercase()
        fun hit(list: List<String>) = list.firstOrNull { w.length > it.length + 1 && w.endsWith(it) }
        hit(die)?.let { return "Ending -$it is usually feminine" }
        hit(das)?.let { return "Ending -$it is usually neuter" }
        hit(der)?.let { return "Ending -$it is usually masculine" }
        return null
    }
}
