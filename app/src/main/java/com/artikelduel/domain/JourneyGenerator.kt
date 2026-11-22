package com.artikelduel.domain

import kotlin.math.roundToInt

/** One row of "how many words does (level, category) have", plus the category's look/access from the category file. */
data class CategoryStat(
    val level: String, val category: String, val wordCount: Int,
    val firstRow: Int,                 // position in the sheet: keeps the author's category order
    val iconKey: String = "",
    val premium: Boolean = false,      // Access = Premium in the category file (still playable: no paywall yet)
    val iconUrl: String = "",          // direct image URLs (Drive links already converted)
    val backgroundUrl: String = "",
)

/** One stage on the map. [category] == null marks the Zone Boss Gate (words of the whole CEFR level). */
data class JourneyNode(
    val id: String,
    val index: Int,                    // global position on the map (0 = first stage of A1)
    val level: String,                 // CEFR zone: A1..B2
    val zoneIndex: Int,                // 0..3
    val stageNumber: Int,              // "Level N" inside the zone (boss gate has none: 0)
    val category: String?,
    val iconKey: String,
    val iconUrl: String,
    val backgroundUrl: String,
    val wordCount: Int,                // words in THIS stage (its part of the category)
    val premium: Boolean,
    val part: Int,                     // 1-based part of the category at this level
    val parts: Int,                    // 1 (A1), 2 (A2), 3 (B1), 4 (B2)
    val enemy: Enemy,
) {
    val isBoss: Boolean get() = category == null
    /** "Daily Life 2/3"; plain "Daily Life" when the level has a single part. */
    val title: String
        get() = when {
            isBoss -> "Zone Boss · $level"
            parts > 1 -> "$category $part/$parts"
            else -> category.orEmpty()
        }
}

/**
 * Builds the A1 -> A2 -> B1 -> B2 journey from the words that really exist. Inside every CEFR level:
 *   Block 1  Free categories (sheet order)  ->  Block 2  Zone Boss Gate  ->  Block 3  Premium categories.
 * Each category becomes 1 (A1) / 2 (A2) / 3 (B1) / 4 (B2) practice stages, each splitting that category's words of the level
 * into progressive parts. Categories with no words at a level are skipped. Premium stages are NOT locked (no paywall yet);
 * they carry [JourneyNode.premium] so the UI can tag them and a gate can be added later.
 */
object JourneyGenerator {
    val ZONES = listOf("A1", "A2", "B1", "B2")
    private val PARTS_PER_LEVEL = mapOf("A1" to 1, "A2" to 2, "B1" to 3, "B2" to 4)

    /** Tiny categories (some A1 ones have 1-3 words) are topped up to this many cards for the battle deck. */
    const val MIN_DECK = 8

    fun partsFor(level: String) = PARTS_PER_LEVEL[level] ?: 1

    /** Words of part [part] (0-based): balanced contiguous slices; the same maths slices the real deck. */
    fun partRange(total: Int, parts: Int, part: Int): IntRange = (total * part / parts) until (total * (part + 1) / parts)

    fun build(stats: List<CategoryStat>): List<JourneyNode> {
        val nodes = ArrayList<JourneyNode>()
        ZONES.forEachIndexed { zoneIdx, level ->
            val inZone = stats.filter { it.level == level && it.wordCount > 0 }.sortedBy { it.firstRow }
            if (inZone.isEmpty()) return@forEachIndexed
            val free = inZone.filter { !it.premium }
            val premium = inZone.filter { it.premium }
            val perCat = partsFor(level)
            val stageTotal = inZone.sumOf { minOf(perCat, it.wordCount) }
            var stageNo = 0

            fun addBlock(block: List<CategoryStat>) {
                for (st in block) {
                    val parts = minOf(perCat, st.wordCount).coerceAtLeast(1)
                    for (p in 0 until parts) {
                        stageNo++
                        val last = stageNo == stageTotal
                        nodes += JourneyNode(
                            id = nodeId(level, st.category, p + 1, parts), index = nodes.size, level = level, zoneIndex = zoneIdx,
                            stageNumber = stageNo, category = st.category, iconKey = st.iconKey, iconUrl = st.iconUrl,
                            backgroundUrl = st.backgroundUrl, wordCount = partRange(st.wordCount, parts, p).count(),
                            premium = st.premium, part = p + 1, parts = parts,
                            enemy = if (last) finaleEnemy(zoneIdx, stageNo) else normalEnemy(zoneIdx, stageNo - 1),
                        )
                    }
                }
            }
            addBlock(free)
            nodes += JourneyNode(                                           // Block 2: Zone Boss Gate
                id = bossId(level), index = nodes.size, level = level, zoneIndex = zoneIdx, stageNumber = 0,
                category = null, iconKey = "", iconUrl = "", backgroundUrl = "", wordCount = inZone.sumOf { it.wordCount },
                premium = false, part = 1, parts = 1, enemy = bossEnemy(zoneIdx),
            )
            addBlock(premium)
        }
        return nodes
    }

    fun nodeId(level: String, category: String, part: Int = 1, parts: Int = 1) =
        "${level}_${slug(category)}" + if (parts > 1) "_p$part" else ""
    fun bossId(level: String) = "${level}_boss"

    // ── enemy scaling: same names (=> same sprites), stronger stats per zone / stage ──

    private val bossGate = listOf(Enemy.GrammatikMeister, Enemy.AusnahmenHexe, Enemy.ChaosKonstrukt, Enemy.ImperativTitan)
    private val bossScale = floatArrayOf(1.0f, 1.1f, 1.2f, 1.3f)

    private fun normalEnemy(zoneIdx: Int, stageIdx: Int): Enemy {
        val base = Enemy.regulars[stageIdx % Enemy.regulars.size]
        val hpScale = 1f + 0.35f * zoneIdx + 0.004f * stageIdx
        val atkScale = 1f + 0.12f * zoneIdx
        return base.copy(
            maxHp = round5(base.maxHp * hpScale), maxShield = round5(base.maxShield * hpScale),
            attack = (base.attack * atkScale).roundToInt(), reward = (base.reward * (1f + 0.5f * zoneIdx)).roundToInt(),
        )
    }

    private fun bossEnemy(zoneIdx: Int): Enemy {
        val base = bossGate[zoneIdx]
        val k = bossScale[zoneIdx]
        return base.copy(
            maxHp = round5(base.maxHp * k), maxShield = round5(base.maxShield * k),
            attack = (base.attack * (1f + 0.08f * zoneIdx)).roundToInt(), reward = (base.reward * (1f + 0.5f * zoneIdx)).roundToInt(),
        )
    }

    /** The last stage of the B1 / B2 zones is fought against the two remaining bosses (a finale before the next zone). */
    private fun finaleEnemy(zoneIdx: Int, stageNo: Int): Enemy = when (zoneIdx) {
        2 -> Enemy.SatzbauKoenigin.scaled(1.15f, 1.2f, stageNo)
        3 -> Enemy.NeutralOrakel.scaled(1.25f, 1.3f, stageNo)
        else -> normalEnemy(zoneIdx, stageNo - 1)
    }

    private fun Enemy.scaled(hp: Float, atk: Float, @Suppress("UNUSED_PARAMETER") stageNo: Int) = copy(
        maxHp = round5(maxHp * hp), maxShield = round5(maxShield * hp), attack = (attack * atk).roundToInt(), reward = (reward * 1.6f).roundToInt(),
    )

    private fun round5(v: Float) = ((v / 5f).roundToInt() * 5)
}

/** Launch config for a stage: its own words (part of the category), scaled enemy, standard rules, tiny parts topped up. */
fun JourneyNode.duelConfig() = DuelConfig(
    enemy = enemy, modifier = DuelModifier.Standard,
    category = category, level = level,                     // boss: category == null => every word of the level
    journeyNodeId = id, part = part - 1, parts = parts,
    minDeckSize = if (isBoss) 0 else JourneyGenerator.MIN_DECK,
)
