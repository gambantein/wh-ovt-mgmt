package io.github.gambantein.whovtmgmt.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gambantein.whovtmgmt.data.ItemRepository
import io.github.gambantein.whovtmgmt.domain.model.Item
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface DetailMessage {
    data class StockedIn(val quantity: Int) : DetailMessage
    data class StockedOut(val quantity: Int) : DetailMessage
    data object OutOfStock : DetailMessage
}

/** SC-05 詳細ダイアログ。表示は DB の変更に追従する（設計書 5.6） */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ItemDetailViewModel @Inject constructor(private val repository: ItemRepository) : ViewModel() {
    private val id = MutableStateFlow<Long?>(null)

    val item: StateFlow<Item?> = id
        .flatMapLatest { it?.let(repository::observeById) ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _message = MutableStateFlow<DetailMessage?>(null)
    val message: StateFlow<DetailMessage?> = _message.asStateFlow()

    fun setId(value: Long) {
        if (id.value != value) {
            id.value = value
            _message.value = null
        }
    }

    /** 処理中はボタンを無効にし、連打による二重更新を防ぐ */
    fun stockIn() = runExclusive {
        repository.stockIn(it)?.let { q -> _message.value = DetailMessage.StockedIn(q) }
    }

    fun stockOut() = runExclusive {
        _message.value = repository.stockOut(it)?.let { q -> DetailMessage.StockedOut(q) } ?: DetailMessage.OutOfStock
    }

    fun delete(onDeleted: () -> Unit) = runExclusive {
        if (repository.delete(it)) onDeleted()
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun runExclusive(block: suspend (Long) -> Unit) {
        val current = id.value ?: return
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block(current)
            } finally {
                _busy.value = false
            }
        }
    }
}
