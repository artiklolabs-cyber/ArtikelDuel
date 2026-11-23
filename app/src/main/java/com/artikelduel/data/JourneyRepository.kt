package com.artikelduel.data

import androidx.room.withTransaction
import com.artikelduel.domain.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** A node plus the player's progress on it. */
data class JourneyNodeState(
    val node: JourneyNode,
    val stars: Int,                  // best result 0..3
    val unlocked: Boolean,
    val isCurrent: Boolean,          // the frontier: first unlocked node that has no star yet
)

/** What a finished Journey stage paid out; shown on the result screen. */
data class JourneyReward(
    val nodeId: String,
    val nodeTitle: String,
    val stars: Int,                  // stars earned THIS run (0 = defeat)
    val bestStars: Int,              // best after this run
    val bonusCoins: Int,             // journey bonus on top of the duel coins
    val firstClear: Boolean,
    val unlockedTitle: String?,      // next stage opened by this run, if any
)

/**
 * Journey Map data: nodes are generated from the words that exist (JourneyGenerator), stars live in Room.
 * Unlock rule (derived, so it survives a re-sync that adds categories): a node is open when it is the first one,
 * when the previous node has >= 1 star, or when it already has stars itself.
 */
class JourneyRepository(private val db: DuelDatabase) {
    private val progressDao get() = db.journeyDao()

    val nodes: Flow<List<JourneyNodeState>> =
        combine(db.nounDao().observeCategoryCounts(), db.categoryMetaDao().observeAll(), progressDao.observe()) { counts, meta, progress ->
            states(JourneyGenerator.build(statsOf(counts, meta)), progress.associate { it.nodeId to it.stars })
        }

    /** (level, category) pairs the Journey Map has opened. Lobby duels may only draw words from these. */
    suspend fun unlockedPairs(): Set<Pair<String, String>> {
        val all = JourneyGenerator.build(statsOf(db.nounDao().categoryCounts(), db.categoryMetaDao().all()))
        val stars = progressDao.all().associate { it.nodeId to it.stars }
        return unlockedPairsOf(states(all, stars))
    }

    /** Finishes a stage: stores the best stars, pays the bonus, all in one transaction with the coin balance. */
    suspend fun complete(r: DuelResult): JourneyReward? {
        val nodeId = r.journeyNodeId ?: return null
        val all = JourneyGenerator.build(statsOf(db.nounDao().categoryCounts(), db.categoryMetaDao().all()))
        val node = all.firstOrNull { it.id == nodeId } ?: return null
        val earned = StarRating.starsFor(r)

        return db.withTransaction {
            val old = progressDao.find(nodeId)
            val oldStars = old?.stars ?: 0
            val best = maxOf(oldStars, earned)
            val bonus = JourneyRewards.bonus(oldStars, earned, node.isBoss)
            if (earned > 0) {
                progressDao.upsert(JourneyProgressEntity(
                    nodeId, best, maxOf(old?.bestAccuracy ?: 0, r.accuracy),
                    if (oldStars == 0) System.currentTimeMillis() else old?.completedAt ?: System.currentTimeMillis(),
                ))
            }
            if (bonus > 0) {
                val s = db.statsDao().get() ?: PlayerStatsEntity()
                db.statsDao().upsert(s.copy(coins = s.coins + bonus))
            }
            val opened = if (oldStars == 0 && earned > 0) all.getOrNull(node.index + 1)?.title else null
            JourneyReward(nodeId, node.title, earned, best, bonus, firstClear = oldStars == 0 && earned > 0, unlockedTitle = opened)
        }
    }

    /** Launch config of the stage after [nodeId] (for the result screen's Next button); null after the last stage. */
    suspend fun nextStageConfig(nodeId: String): DuelConfig? {
        val all = JourneyGenerator.build(statsOf(db.nounDao().categoryCounts(), db.categoryMetaDao().all()))
        val i = all.indexOfFirst { it.id == nodeId }
        return all.getOrNull(i + 1)?.takeIf { i >= 0 }?.duelConfig()
    }

    /**
     * Joins word counts with the category file: Free/Premium, image URLs and the author's category order
     * (categories missing from the file fall back to Free, no images, sheet order after the listed ones).
     */
    private fun statsOf(counts: List<CategoryCountRow>, meta: List<CategoryMetaEntity>): List<CategoryStat> {
        val byKey = meta.associateBy { it.key }
        return counts.map { r ->
            val m = byKey[categoryKey(r.category)]
            CategoryStat(
                level = r.level, category = r.category, wordCount = r.cnt,
                firstRow = m?.sortIdx ?: (10_000 + r.firstRow), iconKey = r.iconKey,
                premium = m?.isPremium == true, iconUrl = m?.iconUrl.orEmpty(), backgroundUrl = m?.backgroundUrl.orEmpty(),
            )
        }
    }

    companion object {
        fun states(nodes: List<JourneyNode>, stars: Map<String, Int>): List<JourneyNodeState> {
            val frontier = nodes.indices.firstOrNull { i ->
                val prevOk = i == 0 || (stars[nodes[i - 1].id] ?: 0) >= 1
                prevOk && (stars[nodes[i].id] ?: 0) == 0
            } ?: nodes.lastIndex
            return nodes.mapIndexed { i, n ->
                val s = stars[n.id] ?: 0
                val prevOk = i == 0 || (stars[nodes[i - 1].id] ?: 0) >= 1
                JourneyNodeState(n, s, unlocked = prevOk || s > 0, isCurrent = i == frontier)
            }
        }
    }
}

/** (level, category) of every unlocked category stage; boss gates have no category and are skipped. */
fun unlockedPairsOf(nodes: List<JourneyNodeState>): Set<Pair<String, String>> =
    nodes.filter { it.unlocked && it.node.category != null }.map { it.node.level to it.node.category!! }.toSet()
