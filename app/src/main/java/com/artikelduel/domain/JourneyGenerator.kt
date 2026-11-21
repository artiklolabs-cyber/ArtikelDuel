package com.artikelduel.domain

import kotlin.math.roundToInt

/** One row of "how many words does (level, category) have" - the only input the journey needs. */
data class CategoryStat(
    val level: String, val category: String, val wordCount: Int,
    val firstRow: Int,                 // position in the sheet: keeps the author's category order
    val iconKey: String = "",
)

/** One stage on the map. [category] == null marks the Zone Boss Gate (words of the whole CEFR level). */
data class JourneyNode(
    val id: String,
    val index: Int,                    // global position on the map (0 = first stage of A1)
    val level: String,                 // CEFR zone: A1..B2
    val zoneIndex: Int,                // 0..3
    val stageNumber: Int,              // "Level N" inside the zone (boss = last number + 1)
    val category: String?,
    val iconKey: String,
    val wordCount: Int,
    val enemy: Enemy,
) {
    val isBoss: Boolean get() = category == null
    val title: String get() = if (isBoss) "Zone Boss · $level" else category.orEmpty()
}

/**
 * Builds the A1 -> A2 -> B1 -> B2 journey from the words that really exist:
 *  - one stage per category that has >= 1 word at that CEFR level (empty ones are skipped),
 *  - stages follow the sheet's category order,
 *  - each zone ends with a Zone Boss Gate that must be cleared to open the next zone.
 */
object JourneyGenerator {
    val ZONES = listOf("A1", "A2", "B1", "B2")

    /** Tiny categories (some A1 ones have 1-3 words) are topped up to this many cards for the battle deck. */
    const val MIN_DECK = 8

    fun build(stats: List<CategoryStat>): List<JourneyNode> {
        val nodes = ArrayList<JourneyNode>()
        ZONES.forEachIndexed { zoneIdx, level ->
            val inZone = stats.filter { it.level == level && it.wordCount > 0 }.sortedBy { it.firstRow }
            if (inZone.isEmpty()) return@forEachIndexed
            inZone.forEachIndexed { i, st ->
                nodes += JourneyNode(
                    id = nodeId(level, st.category), index = nodes.size, level = level, zoneIndex = zoneIdx,
                    stageNumber = i + 1, category = st.category, iconKey = st.iconKey, wordCount = st.wordCount,
                    enemy = normalEnemy(zoneIdx, i),
                )
            }
            nodes += JourneyNode(
                id = bossId(level), index = nodes.size, level = level, zoneIndex = zoneIdx,
                stageNumber = inZone.size + 1, category = null, iconKey = "", wordCount = inZone.sumOf { it.wordCount },
                enemy = bossEnemy(zoneIdx),
            )
        }
        return nodes
    }

    fun nodeId(level: String, category: String) = "${level}_${slug(category)}"
    fun bossId(level: String) = "${level}_boss"

    // ── enemy scaling: same names (=> same sprites), stronger stats per zone / stage ──

    private val normals = listOf(
        Enemy.ArtikelScout, Enemy.GenderTrickster, Enemy.KasusWarden, Enemy.TempoDuelist, Enemy.SyntaxStalker,
    )
    private val bosses = listOf(Enemy.GrammatikMeister, Enemy.AusnahmenHexe, Enemy.ChaosKonstrukt, Enemy.GrammatikMeister)
    private val bossScale = floatArrayOf(1.0f, 1.1f, 1.2f, 1.6f)

    private fun normalEnemy(zoneIdx: Int, stageIdx: Int): Enemy {
        val base = normals[stageIdx % normals.size]
        val hpScale = 1f + 0.35f * zoneIdx + 0.01f * stageIdx
        val atkScale = 1f + 0.12f * zoneIdx
        return base.copy(
            maxHp = round5(base.maxHp * hpScale), maxShield = round5(base.maxShield * hpScale),
            attack = (base.attack * atkScale).roundToInt(), reward = (base.reward * (1f + 0.5f * zoneIdx)).roundToInt(),
        )
    }

    private fun bossEnemy(zoneIdx: Int): Enemy {
        val base = bosses[zoneIdx]
        val k = bossScale[zoneIdx]
        return base.copy(
            maxHp = round5(base.maxHp * k), maxShield = round5(base.maxShield * k),
            attack = (base.attack * (1f + 0.08f * zoneIdx)).roundToInt(), reward = (base.reward * (1f + 0.5f * zoneIdx)).roundToInt(),
        )
    }

    private fun round5(v: Float) = ((v / 5f).roundToInt() * 5)
}

/** Launch config for a stage: its own words, its scaled enemy, standard rules, tiny categories topped up. */
fun JourneyNode.duelConfig() = DuelConfig(
    enemy = enemy, modifier = DuelModifier.Standard,
    category = category, level = level,                     // boss: category == null => every word of the level
    journeyNodeId = id,
    minDeckSize = if (isBoss) 0 else JourneyGenerator.MIN_DECK,
)
