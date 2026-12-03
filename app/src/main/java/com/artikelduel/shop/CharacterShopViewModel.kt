package com.artikelduel.shop

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.artikelduel.battle.HeroPackStore
import com.artikelduel.battle.SpriteCatalog
import com.artikelduel.data.CharacterRepository
import com.artikelduel.data.AbilityRepository
import com.artikelduel.data.AbilityResult
import com.artikelduel.domain.AbilityProgress
import com.artikelduel.domain.AbilityType
import com.artikelduel.data.DuelRepository
import com.artikelduel.data.ShopResult
import com.artikelduel.domain.CharacterRules
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** One-shot banner shown at the top of the shop. [id] re-triggers the auto-dismiss for repeated messages. */
data class ShopMessage(val id: Long, val text: String, val isError: Boolean)

/** Animation pack of one hero as the Heroes page shows it. */
data class HeroPackUi(val state: HeroPackStore.State, val sizeBytes: Long)

data class ShopUiState(
    val coins: Int = 0,
    val diamonds: Int = 0,
    val abilities: List<AbilityProgress> = emptyList(),
    val characters: List<PlayerCharacter> = emptyList(),
    /** Download state of the animation pack of every hero that has one (others are absent). */
    val packs: Map<String, HeroPackUi> = emptyMap(),
    val message: ShopMessage? = null,
)

/** Coin balance + hero list + unlock / level-up / equip. All money logic is in CharacterRepository (transactional). */
class CharacterShopViewModel(
    repo: DuelRepository,
    private val characters: CharacterRepository,
    private val catalog: SpriteCatalog,
    private val abilityRepo: AbilityRepository,
    private val packs: HeroPackStore,
) : ViewModel() {

    private val message = MutableStateFlow<ShopMessage?>(null)
    private var messageJob: Job? = null
    private var msgSeq = 0L
    private var busy = false                       // one purchase at a time: double taps can't pay twice

    val ui: StateFlow<ShopUiState> = combine(repo.playerStats, characters.progress, message, abilityRepo.abilities, packs.states) { stats, progress, msg, abilities, packStates ->
        ShopUiState(
            coins = stats?.coins ?: 0, diamonds = stats?.diamonds ?: 0, abilities = abilities,
            characters = catalog.characters.map { PlayerCharacter.from(it, progress) },
            packs = packStates.mapNotNull { (id, st) -> packs.def(id)?.let { id to HeroPackUi(st, it.totalBytes) } }.toMap(),
            message = msg,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShopUiState())

    /** Heroes page: download the animations of this hero (until then it keeps its old static sprites). */
    fun downloadPack(id: String) = packs.download(id)

    fun unlock(id: String) = purchase(id) { characters.unlock(id) }

    fun levelUp(id: String) = purchase(id) { characters.levelUp(id) }

    fun equip(id: String) {
        viewModelScope.launch {
            if (characters.equip(id)) show("${nameOf(id)} equipped", isError = false)
        }
    }

    /** Coins: buy / upgrade an ability (Lv. 0..5). */
    fun upgradeAbility(type: AbilityType) = abilityAction(type) { abilityRepo.upgrade(type) }

    /** Diamonds: +1 stored charge of this ability. */
    fun buyAbilityCharge(type: AbilityType) = abilityAction(type) { abilityRepo.buyCharge(type) }

    private fun abilityAction(type: AbilityType, action: suspend () -> AbilityResult) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                when (val r = action()) {
                    is AbilityResult.Success -> show("${type.title}: Lv. ${r.level}, ${r.diamondCharges} extra charge(s)", isError = false)
                    is AbilityResult.NotEnoughCoins -> show("Not enough coins - you need ${r.missing} more.", isError = true)
                    is AbilityResult.NotEnoughDiamonds -> show("Not enough diamonds - you need ${r.missing} more.", isError = true)
                    AbilityResult.AlreadyMaxed -> show("${type.title} is already at MAX level.", isError = false)
                    AbilityResult.StockFull -> show("${type.title}: you already hold the maximum.", isError = false)
                }
            } finally { busy = false }
        }
    }

    fun dismissMessage() { messageJob?.cancel(); message.value = null }

    private fun purchase(id: String, action: suspend () -> ShopResult) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                when (val r = action()) {
                    is ShopResult.Success ->
                        if (r.level <= 1) show("${nameOf(id)} unlocked!", isError = false)
                        else show("${nameOf(id)} reached " +
                            (if (r.level >= CharacterRules.MAX_LEVEL) "MAX (Lv. ${r.level})" else "Lv. ${r.level}") + "!", isError = false)
                    is ShopResult.NotEnoughCoins -> show("Not enough coins - you need ${r.missing} more.", isError = true)
                    ShopResult.AlreadyMaxed -> show("${nameOf(id)} is already at MAX level.", isError = false)
                    ShopResult.AlreadyUnlocked -> show("${nameOf(id)} is already unlocked.", isError = false)
                    ShopResult.NotUnlocked -> show("Unlock ${nameOf(id)} first.", isError = true)
                    ShopResult.UnknownCharacter -> show("Unknown character.", isError = true)
                }
            } finally {
                busy = false
            }
        }
    }

    private fun nameOf(id: String) = catalog.characters.firstOrNull { it.id == id }?.displayName ?: "Hero"

    private fun show(text: String, isError: Boolean) {
        val m = ShopMessage(++msgSeq, text, isError)
        message.value = m
        messageJob?.cancel()
        messageJob = viewModelScope.launch { delay(2_600); if (message.value?.id == m.id) message.value = null }
    }
}
