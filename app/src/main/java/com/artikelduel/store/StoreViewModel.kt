package com.artikelduel.store

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.artikelduel.data.AbilityRepository
import com.artikelduel.data.AbilityResult
import com.artikelduel.data.DuelRepository
import com.artikelduel.domain.AbilityProgress
import com.artikelduel.domain.AbilityType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class StoreTab(val title: String) { ABILITIES("Abilities"), COINS("Coins"), DIAMONDS("Diamonds") }

data class StoreMessage(val id: Long, val text: String, val isError: Boolean)

data class StoreUiState(
    val tab: StoreTab = StoreTab.ABILITIES,
    val coins: Int = 0,
    val diamonds: Int = 0,
    val abilities: List<AbilityProgress> = emptyList(),
    val packs: List<DiamondPack> = emptyList(),
    val message: StoreMessage? = null,
)

/** Shop hub: 1 Ability shop (diamonds), 2 Coin shop (free pack + diamonds -> coins), 3 Diamond shop (real money, placeholder). */
class StoreViewModel(
    repo: DuelRepository,
    private val abilityRepo: AbilityRepository,
    private val store: StoreRepository,
    private val billing: PurchaseGateway,
) : ViewModel() {

    private data class Local(val tab: StoreTab = StoreTab.ABILITIES, val message: StoreMessage? = null)
    private val local = MutableStateFlow(Local())
    private var seq = 0L
    private var busy = false

    val ui: StateFlow<StoreUiState> = combine(repo.playerStats, abilityRepo.abilities, local) { stats, abilities, l ->
        StoreUiState(l.tab, stats?.coins ?: 0, stats?.diamonds ?: 0, abilities, billing.packs, l.message)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StoreUiState(packs = billing.packs))

    fun selectTab(t: StoreTab) = local.update { it.copy(tab = t) }
    fun dismissMessage() = local.update { it.copy(message = null) }

    fun buyAbilityCharge(type: AbilityType) = launchBusy {
        when (val r = abilityRepo.buyCharge(type)) {
            is AbilityResult.Success -> show("${type.title}: ${r.diamondCharges}/5 stored", false)
            is AbilityResult.NotEnoughDiamonds -> show("Need ${r.missing} more diamonds.", true)
            AbilityResult.StockFull -> show("${type.title} is full (5/5).", false)
            is AbilityResult.NotEnoughCoins, AbilityResult.AlreadyMaxed -> Unit
        }
    }

    fun claimFreeCoins() = launchBusy {
        val r = store.claimFreeCoins()
        if (r is StoreResult.Success) show("+%,d coins".format(r.coins), false)
    }

    fun buyCoins(diamonds: Int) = launchBusy {
        when (val r = store.buyCoinsWithDiamonds(diamonds)) {
            is StoreResult.Success -> show("+%,d coins for %d diamonds".format(r.coins, r.diamonds), false)
            is StoreResult.NotEnoughDiamonds -> show("Need ${r.missing} more diamonds.", true)
        }
    }

    fun buyDiamondPack(pack: DiamondPack) = launchBusy {
        when (val r = billing.purchase(pack.id)) {
            PurchaseResult.ComingSoon -> show("Play Store purchases are coming soon.", false)
            is PurchaseResult.Purchased -> { store.grantDiamonds(r.diamonds); show("+${r.diamonds} diamonds", false) }
            is PurchaseResult.Failed -> show(r.reason, true)
        }
    }

    private fun launchBusy(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch { try { block() } finally { busy = false } }
    }

    private fun show(text: String, isError: Boolean) {
        val m = StoreMessage(++seq, text, isError)
        local.update { it.copy(message = m) }
        viewModelScope.launch { delay(2_600); local.update { l -> if (l.message?.id == m.id) l.copy(message = null) else l } }
    }
}
