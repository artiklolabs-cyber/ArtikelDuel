package com.artikelduel.shop

import com.artikelduel.battle.CharacterAsset
import com.artikelduel.data.CharacterProgress
import com.artikelduel.domain.CharacterRules
import com.artikelduel.domain.CharacterStats

/**
 * A hero as the shop sees it: art + ownership + level. [level] is 0 while locked.
 * Everything derived (stats, next cost, MAX) comes from [CharacterRules], so UI never does math.
 */
data class PlayerCharacter(
    val asset: CharacterAsset,
    val level: Int,
    val unlocked: Boolean,
    val equipped: Boolean,
    val unlockPrice: Int,
) {
    val id: String get() = asset.id
    val name: String get() = asset.displayName
    val premium: Boolean get() = CharacterRules.isPremium(id)
    val tier: Int get() = CharacterRules.tierOf(id)
    val isMax: Boolean get() = unlocked && level >= CharacterRules.MAX_LEVEL

    /** Stats at the current level (a locked hero previews its Lv 1 stats). */
    val stats: CharacterStats get() = CharacterRules.statsFor(id, if (unlocked) level else 1)

    /** Coins for the next level; null when locked or maxed. */
    val nextLevelCost: Int? get() = if (unlocked) CharacterRules.levelUpCost(id, level) else null
    val nextStats: CharacterStats? get() = if (unlocked && !isMax) CharacterRules.statsFor(id, level + 1) else null

    companion object {
        fun from(asset: CharacterAsset, progress: CharacterProgress): PlayerCharacter {
            val lv = progress.levelOf(asset.id)
            return PlayerCharacter(
                asset = asset, level = lv ?: 0, unlocked = lv != null,
                equipped = progress.equippedId == asset.id, unlockPrice = CharacterRules.unlockCost(asset.id),
            )
        }
    }
}
