package com.artikelduel.journey

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.artikelduel.data.*
import com.artikelduel.domain.DuelConfig
import com.artikelduel.domain.duelConfig
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** One row of the map list: a CEFR zone banner or a stage node. */
sealed interface MapItem {
    val key: String
    data class ZoneHeader(val level: String, val stages: Int, val stars: Int, val maxStars: Int) : MapItem {
        override val key get() = "zone_$level"
    }
    data class Stage(val state: JourneyNodeState) : MapItem {
        override val key get() = state.node.id
    }
}

data class JourneyUiState(
    val items: List<MapItem> = emptyList(),       // bottom-to-top order: index 0 = A1 banner
    val currentItemIndex: Int = 0,                // list index of the active node (auto-scroll target)
    val totalStars: Int = 0, val maxStars: Int = 0,
    val coins: Int = 0,
    val sync: SyncStatus = SyncStatus(),
    val selected: JourneyNodeState? = null,       // node shown in the preview sheet
    val message: String? = null,
    val loaded: Boolean = false,
)

/** Map screen state: nodes + stars (Room), coin balance, sync status, selected node. */
class JourneyMapViewModel(
    repo: DuelRepository,
    journey: JourneyRepository,
    private val sync: SheetSyncRepository,
) : ViewModel() {

    private val selectedId = MutableStateFlow<String?>(null)
    private val message = MutableStateFlow<String?>(null)

    val ui: StateFlow<JourneyUiState> = combine(
        journey.nodes, repo.playerStats, sync.status, selectedId, message,
    ) { nodes, stats, syncStatus, sel, msg ->
        val items = ArrayList<MapItem>()
        var current = 0
        nodes.groupBy { it.node.level }.forEach { (level, list) ->
            items += MapItem.ZoneHeader(level, list.size - 1, list.sumOf { it.stars }, list.size * 3)
            list.forEach { st ->
                if (st.isCurrent) current = items.size
                items += MapItem.Stage(st)
            }
        }
        JourneyUiState(
            items = items, currentItemIndex = current,
            totalStars = nodes.sumOf { it.stars }, maxStars = nodes.size * 3,
            coins = stats?.coins ?: 0, sync = syncStatus,
            selected = sel?.let { id -> nodes.firstOrNull { it.node.id == id } },
            message = msg, loaded = nodes.isNotEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JourneyUiState())

    fun select(state: JourneyNodeState) {
        if (!state.unlocked) { message.value = "Clear the previous stage (1+ star) to unlock this one."; return }
        selectedId.value = state.node.id
    }
    fun dismissSheet() { selectedId.value = null }
    fun dismissMessage() { message.value = null }

    fun configFor(state: JourneyNodeState): DuelConfig = state.node.duelConfig()

    fun refresh() = viewModelScope.launch {
        message.value = if (sync.refresh()) "Words updated from the sheet." else sync.status.value.message?.let { "Sync failed: $it" }
    }

    fun import(uri: Uri) = viewModelScope.launch {
        message.value = if (sync.importFrom(uri)) "Imported words from file." else sync.status.value.message?.let { "Import failed: $it" }
    }
}
