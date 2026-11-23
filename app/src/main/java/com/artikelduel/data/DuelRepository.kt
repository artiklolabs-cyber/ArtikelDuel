package com.artikelduel.data

import androidx.room.withTransaction
import com.artikelduel.domain.*
import kotlinx.coroutines.flow.Flow

class DuelRepository(private val db: DuelDatabase, val pack: ContentPack) {
    private val weak get() = db.weaknessDao()
    private val stats get() = db.statsDao()

    val weaknessCount: Flow<Int> get() = weak.count(pack.id)
    val playerStats: Flow<PlayerStatsEntity?> get() = stats.observe()

    suspend fun categories() = pack.categories()
    suspend fun levels() = pack.levels()

    /** Builds the deck. Weakness modifier => only missed cards (falls back to normal if none). */
    /** Category look/access by [categoryKey]; empty when the category file was never synced. */
    suspend fun categoryMeta(): Map<String, CategoryMetaEntity> = db.categoryMetaDao().all().associateBy { it.key }

    /**
     * [allowed] = the (level, category) pairs unlocked on the Journey Map. When given, only those words are used
     * (lobby duels): a category opened at A1 never pulls in its A2 words, and Mixed stays inside what is unlocked.
     */
    suspend fun buildDeck(config: DuelConfig, allowed: Set<Pair<String, String>>? = null): List<DuelCard> {
        if (config.modifier.weaknessOnly) {
            val ids = weak.all(pack.id).map { it.cardId }
            val cards = pack.cardsByIds(ids)
            if (cards.isNotEmpty()) return cards
        }
        var cards = pack.cards(config.category, config.level)
        if (allowed != null) cards = cards.filter { (it.level to it.category) in allowed }
        if (config.parts > 1 && config.category != null) {                  // Journey: this stage's slice of the category
            val range = JourneyGenerator.partRange(cards.size, config.parts, config.part)
            cards = cards.slice(range)
        }
        // Tiny categories: top up with the same category's words from the nearest other levels.
        if (config.minDeckSize > cards.size && config.category != null) {
            val have = cards.map { it.id }.toSet()
            val zones = JourneyGenerator.ZONES
            val target = zones.indexOf(config.level)
            val extra = pack.cards(config.category, null).filter { it.id !in have }
                .sortedBy { kotlin.math.abs(zones.indexOf(it.level) - target) }
                .take(config.minDeckSize - cards.size)
            cards = cards + extra
        }
        return cards
    }

    /** Persists weaknesses + stats in one transaction. */
    suspend fun recordResult(r: DuelResult) = db.withTransaction {
        val now = System.currentTimeMillis()
        r.missed.forEach { c ->
            val old = weak.find(r.packId, c.id)
            weak.upsert(WeaknessEntity(r.packId, c.id, (old?.missCount ?: 0) + 1, 0, now))
        }
        val missedIds = r.missed.map { it.id }.toSet()
        (r.correctIds - missedIds).forEach { id ->
            val old = weak.find(r.packId, id) ?: return@forEach
            if (old.correctStreak + 1 >= MASTERED_STREAK) weak.delete(r.packId, id)
            else weak.upsert(old.copy(correctStreak = old.correctStreak + 1))
        }
        val s = stats.get() ?: PlayerStatsEntity()
        stats.upsert(s.copy(
            coins = s.coins + r.coins, xp = s.xp + r.xp, duels = s.duels + 1,
            highScore = maxOf(s.highScore, r.score), bestCombo = maxOf(s.bestCombo, r.maxCombo),
        ))
    }

    private companion object { const val MASTERED_STREAK = 3 }
}
