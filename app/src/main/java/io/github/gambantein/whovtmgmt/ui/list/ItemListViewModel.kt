package io.github.gambantein.whovtmgmt.ui.list

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gambantein.whovtmgmt.data.ItemRepository
import io.github.gambantein.whovtmgmt.data.TagRepository
import io.github.gambantein.whovtmgmt.domain.ItemSearch
import io.github.gambantein.whovtmgmt.domain.SearchCriteria
import io.github.gambantein.whovtmgmt.domain.model.Tag
import io.github.gambantein.whovtmgmt.data.settings.ListSettingsRepository
import io.github.gambantein.whovtmgmt.domain.ItemSorter
import io.github.gambantein.whovtmgmt.domain.model.Column
import io.github.gambantein.whovtmgmt.domain.model.Item
import io.github.gambantein.whovtmgmt.domain.model.ListSettings
import io.github.gambantein.whovtmgmt.domain.model.ScannedCode
import io.github.gambantein.whovtmgmt.domain.model.SortKey
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 一覧の状態（設計書 7章） */
data class ItemListUiState(
    val loaded: Boolean = false,
    val rows: List<Item> = emptyList(),
    val totalCount: Int = 0,
    val selectedItemId: Long? = null,
    val settings: ListSettings = ListSettings(),
    val showDetailFor: Long? = null,
    val barcodeFilter: String? = null,
    val unregisteredBarcode: ScannedCode? = null,
    val scrollTarget: Long? = null,
    /** 検索条件（設計書 3.11） */
    val search: SearchCriteria = SearchCriteria(),
    val tags: List<Tag> = emptyList(),
)

sealed interface ListEvent {
    data object Deleted : ListEvent
    data object Saved : ListEvent
}

@HiltViewModel
class ItemListViewModel @Inject constructor(
    private val repository: ItemRepository,
    private val settingsRepository: ListSettingsRepository,
    tagRepository: TagRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val selectedId: StateFlow<Long?> = savedState.getStateFlow(KEY_SELECTED, null)
    private val detailId: StateFlow<Long?> = savedState.getStateFlow(KEY_DETAIL, null)
    private val barcodeFilter: StateFlow<String?> = savedState.getStateFlow(KEY_FILTER, null)
    private val unregistered = MutableStateFlow<ScannedCode?>(null)
    private val scrollTarget = MutableStateFlow<Long?>(null)
    private val search = MutableStateFlow(SearchCriteria())

    private val _events = Channel<ListEvent>(Channel.BUFFERED)
    val events: Flow<ListEvent> = _events.receiveAsFlow()

    private val transient = combine(unregistered, scrollTarget) { u, s -> u to s }
    private val searchAndTags = combine(search, tagRepository.observeAll()) { s, t -> s to t }

    val uiState: StateFlow<ItemListUiState> = combine(
        repository.observeAll(),
        settingsRepository.settings,
        combine(selectedId, detailId, barcodeFilter) { s, d, f -> Triple(s, d, f) },
        transient,
        searchAndTags,
    ) { items, settings, (selected, detail, filter), (unreg, scroll), (criteria, tags) ->
        // スキャン検索の絞り込みと検索条件は、どちらも満たすものを出す
        val byBarcode = if (filter == null) items else items.filter { it.barcode == filter }
        val filtered = ItemSearch.filter(byBarcode, criteria)
        val ids = items.mapTo(HashSet()) { it.id }
        val visible = filtered.mapTo(HashSet()) { it.id }
        ItemListUiState(
            loaded = true,
            rows = ItemSorter.sort(filtered, settings.sortKey, settings.ascending),
            totalCount = items.size,
            // 検索で見えなくなった行の選択は外す
            selectedItemId = selected?.takeIf { it in visible },
            settings = settings,
            showDetailFor = detail?.takeIf { it in ids },
            barcodeFilter = filter,
            unregisteredBarcode = unreg,
            scrollTarget = scroll,
            search = criteria,
            tags = tags,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ItemListUiState())

    /** 単一選択。選択中の行をもう一度タップすると解除（設計書 5.2） */
    fun toggleSelect(id: Long) {
        savedState[KEY_SELECTED] = if (selectedId.value == id) null else id
    }

    fun openDetail() {
        selectedId.value?.let { savedState[KEY_DETAIL] = it }
    }

    fun closeDetail() {
        savedState[KEY_DETAIL] = null
    }

    /** スキャン検索（F13）：1件→詳細、複数件→絞り込み、0件→未登録の確認 */
    fun onScanned(code: ScannedCode) {
        viewModelScope.launch {
            val found = repository.findByBarcode(code.value)
            when (found.size) {
                0 -> unregistered.value = code
                1 -> {
                    val id = found.single().id
                    savedState[KEY_FILTER] = null
                    savedState[KEY_SELECTED] = id
                    savedState[KEY_DETAIL] = id
                    scrollTarget.value = id
                }
                else -> {
                    savedState[KEY_SELECTED] = null
                    savedState[KEY_FILTER] = code.value
                }
            }
        }
    }

    /** 検索（F20）。条件をすべて満たすもの（AND）を出す */
    fun applySearch(criteria: SearchCriteria) {
        if (criteria.isValid) search.value = criteria
    }

    fun clearSearch() {
        search.value = SearchCriteria()
    }

    fun clearFilter() {
        savedState[KEY_FILTER] = null
    }

    fun dismissUnregistered() {
        unregistered.value = null
    }

    /** 今の項目をもう一度選ぶと昇順⇔降順。別の項目はその項目の昇順 */
    fun onSortSelected(key: SortKey) {
        viewModelScope.launch {
            val current = settingsRepository.settings.first()
            val ascending = if (current.sortKey == key) !current.ascending else true
            settingsRepository.setSort(key, ascending)
        }
    }

    fun setColumnVisible(column: Column, visible: Boolean) {
        viewModelScope.launch { settingsRepository.setColumnVisible(column, visible) }
    }

    /** 追加・編集の保存後：その行を選んで画面内に出す */
    fun onItemSaved(id: Long, isNew: Boolean) {
        if (isNew) {
            savedState[KEY_FILTER] = null
            savedState[KEY_SELECTED] = id
            scrollTarget.value = id
        }
        _events.trySend(ListEvent.Saved)
    }

    fun onDeleted() {
        savedState[KEY_DETAIL] = null
        savedState[KEY_SELECTED] = null
        _events.trySend(ListEvent.Deleted)
    }

    fun consumeScrollTarget() {
        scrollTarget.value = null
    }

    private companion object {
        const val KEY_SELECTED = "selected"
        const val KEY_DETAIL = "detail"
        const val KEY_FILTER = "filter"
    }
}
