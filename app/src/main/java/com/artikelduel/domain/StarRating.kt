package com.artikelduel.domain

/**
 * Journey star rules (pure Kotlin, one place to tune).
 *
 *  - 0 stars: not a victory.
 *  - 1 star : defeated the stage opponent.
 *  - 2 stars: accuracy >= 75%  OR  >= 50% of your HP left.
 *  - 3 stars: accuracy >= 90%  AND  (fast OR clean):
 *             fast  = at least half of the correct answers were "Quick" (first 40% of the timer),
 *             clean = finished with >= 60% HP left.
 */
object StarRating {
    const val TWO_STAR_ACCURACY = 75
    const val TWO_STAR_HP_PERCENT = 50
    const val THREE_STAR_ACCURACY = 90
    const val THREE_STAR_QUICK_PERCENT = 50
    const val THREE_STAR_CLEAN_HP_PERCENT = 60

    fun starsFor(r: DuelResult): Int {
        if (r.outcome != Outcome.Victory) return 0
        val hpPct = if (r.playerMaxHp > 0) r.playerHp * 100 / r.playerMaxHp else 0
        val correct = r.correctCount.coerceAtLeast(1)
        val quickPct = r.quickHits * 100 / correct
        val fast = quickPct >= THREE_STAR_QUICK_PERCENT
        val clean = hpPct >= THREE_STAR_CLEAN_HP_PERCENT
        return when {
            r.accuracy >= THREE_STAR_ACCURACY && (fast || clean) -> 3
            r.accuracy >= TWO_STAR_ACCURACY || hpPct >= TWO_STAR_HP_PERCENT -> 2
            else -> 1
        }
    }
}

/** Extra coins on top of the normal duel coins (correct x2 + enemy reward). */
object JourneyRewards {
    const val FIRST_CLEAR = 20
    const val FIRST_CLEAR_BOSS = 100
    const val PER_NEW_STAR = 10
    const val FIRST_THREE_STAR = 50

    /** Bonus for improving a node from [oldStars] to [newStars] (only improvements pay, so replays can't be farmed). */
    fun bonus(oldStars: Int, newStars: Int, isBoss: Boolean): Int {
        if (newStars <= oldStars) return 0
        var coins = (newStars - oldStars) * PER_NEW_STAR
        if (oldStars == 0) coins += if (isBoss) FIRST_CLEAR_BOSS else FIRST_CLEAR
        if (newStars == 3) coins += FIRST_THREE_STAR
        return coins
    }

    /** CEFR reward multiplier: A1 x1, A2 x2, B1 x3, B2 x4 (coins and diamonds of Journey stages). */
    fun multiplier(level: String): Int = when (level) { "A2" -> 2; "B1" -> 3; "B2" -> 4; else -> 1 }

    /** Most a node can ever pay in bonus (shown in the preview sheet). */
    fun maxBonus(isBoss: Boolean) = bonus(0, 3, isBoss)
}
