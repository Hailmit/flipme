package com.flipme.ui.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flipme.data.repository.FlipMeRepository
import com.flipme.domain.model.BrowserCardItem
import com.flipme.domain.model.CardQueue
import com.flipme.domain.model.CardState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class BrowserFilter(val label: String) {
    ALL("Tất cả"),
    NEW("Mới"),
    LEARNING("Đang học"),
    DUE("Đến hạn"),
    SUSPENDED("Tạm ngưng")
}

@HiltViewModel
class CardBrowserViewModel @Inject constructor(
    private val repository: FlipMeRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(BrowserFilter.ALL)
    val filter: StateFlow<BrowserFilter> = _filter.asStateFlow()

    private val _selectedDeckName = MutableStateFlow<String?>(null)
    val selectedDeckName: StateFlow<String?> = _selectedDeckName.asStateFlow()

    val deckNames: StateFlow<List<String>> = repository.observeDecks()
        .let { flow ->
            combine(flow, _query) { decks, _ -> decks.map { it.fullName }.distinct().sorted() }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val cards: StateFlow<List<BrowserCardItem>> = combine(
        repository.observeBrowserCards(),
        _query,
        _filter,
        _selectedDeckName
    ) { allCards, q, filter, deckFilter ->
        val now = System.currentTimeMillis()
        val trimmed = q.trim().lowercase()
        allCards.filter { item ->
            val matchesDeck = deckFilter == null ||
                item.deckName == deckFilter ||
                item.deckName.startsWith("$deckFilter::")
            val matchesQuery = trimmed.isEmpty() ||
                item.front.lowercase().contains(trimmed) ||
                item.back.lowercase().contains(trimmed) ||
                item.deckName.lowercase().contains(trimmed) ||
                item.tags.any { it.lowercase().contains(trimmed) }

            val matchesFilter = when (filter) {
                BrowserFilter.ALL -> true
                BrowserFilter.NEW -> item.state == CardState.NEW && item.queue == CardQueue.NORMAL
                BrowserFilter.LEARNING -> (item.state == CardState.LEARNING || item.state == CardState.RELEARNING) && item.queue == CardQueue.NORMAL
                BrowserFilter.DUE -> item.state == CardState.REVIEW && item.dueAt <= now && item.queue == CardQueue.NORMAL
                BrowserFilter.SUSPENDED -> item.queue == CardQueue.SUSPENDED
            }
            matchesDeck && matchesQuery && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun updateQuery(value: String) {
        _query.value = value
    }

    fun selectFilter(filter: BrowserFilter) {
        _filter.value = filter
    }

    fun selectDeck(deckName: String?) {
        _selectedDeckName.value = deckName
    }

    fun toggleSuspend(item: BrowserCardItem) {
        viewModelScope.launch {
            val nextQueue = if (item.queue == CardQueue.SUSPENDED) CardQueue.NORMAL else CardQueue.SUSPENDED
            repository.setCardQueue(item.cardId, nextQueue)
        }
    }

    fun deleteNote(noteId: Long) {
        viewModelScope.launch {
            repository.deleteNote(noteId)
        }
    }
}
