package com.artikelduel.store

/** Coin economy of the shop. */
object StoreRules {
    /** 1 diamond buys this many coins. */
    const val COINS_PER_DIAMOND = 10
    /** Free test pack for now (10 million coins). Remove / price it when real payments exist. */
    const val FREE_COIN_PACK = 10_000_000
    /** Diamond amounts offered in the "diamonds -> coins" list. */
    val DIAMOND_TO_COIN_STEPS = listOf(10, 50, 100, 500)
}

/** A diamond pack sold for real money (billing is a placeholder for now). */
data class DiamondPack(val id: String, val diamonds: Int)

sealed interface PurchaseResult {
    /** Play Store billing is not connected yet. */
    object ComingSoon : PurchaseResult
    data class Purchased(val diamonds: Int) : PurchaseResult
    data class Failed(val reason: String) : PurchaseResult
}

/**
 * The ONLY seam to real-money purchases. The shop UI calls this and credits diamonds through
 * StoreRepository.grantDiamonds() when it returns [PurchaseResult.Purchased]. Plug Google Play Billing in later by
 * writing a new implementation and swapping it in DuelModule: no UI change needed.
 */
interface PurchaseGateway {
    val packs: List<DiamondPack>
    suspend fun purchase(packId: String): PurchaseResult
}

/** Stub: shows the packs, every "Buy now" answers "coming soon". */
class PlayStoreBillingPlaceholder : PurchaseGateway {
    override val packs = listOf(
        DiamondPack("diamonds_100", 100), DiamondPack("diamonds_550", 550),
        DiamondPack("diamonds_1200", 1_200), DiamondPack("diamonds_2600", 2_600),
    )
    override suspend fun purchase(packId: String): PurchaseResult = PurchaseResult.ComingSoon
}
