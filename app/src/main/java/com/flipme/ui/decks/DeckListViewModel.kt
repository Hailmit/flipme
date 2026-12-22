package com.flipme.ui.decks

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flipme.data.preferences.ThemePreferences
import com.flipme.data.repository.FlipMeRepository
import com.flipme.domain.model.DeckOptions
import com.flipme.domain.model.DeckWithCounts
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DeckListViewModel @Inject constructor(
    private val repository: FlipMeRepository,
    private val themePreferences: ThemePreferences
) : ViewModel() {

    val decks: StateFlow<List<DeckWithCounts>> = repository.observeDecksWithCounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dailyGoal: StateFlow<Int> = themePreferences.dailyGoal
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 20)

    val reviewedToday: StateFlow<Int> = repository.observeStudyStats()
        .map { it.reviewedToday }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun setDailyGoal(goal: Int) {
        viewModelScope.launch {
            themePreferences.setDailyGoal(goal)
        }
    }

    private val _selectedDeckOptions = MutableStateFlow<DeckOptions?>(null)
    val selectedDeckOptions: StateFlow<DeckOptions?> = _selectedDeckOptions.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _exportedCsv = MutableStateFlow<Pair<String, String>?>(null)
    val exportedCsv: StateFlow<Pair<String, String>?> = _exportedCsv.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    fun createDeck(name: String, parentId: Long? = null) {
        viewModelScope.launch {
            runCatching { repository.createDeck(name, parentId) }
        }
    }

    fun renameDeck(deckId: Long, newName: String) {
        viewModelScope.launch {
            runCatching { repository.renameDeck(deckId, newName) }
        }
    }

    fun deleteDeck(deckId: Long) {
        viewModelScope.launch {
            repository.deleteDeck(deckId)
        }
    }

    fun loadDeckOptions(deckId: Long) {
        viewModelScope.launch {
            _selectedDeckOptions.value = repository.getDeckOptions(deckId)
        }
    }

    fun dismissDeckOptions() {
        _selectedDeckOptions.value = null
    }

    fun saveDeckOptions(options: DeckOptions) {
        viewModelScope.launch {
            repository.updateDeckOptions(options)
            _selectedDeckOptions.value = null
        }
    }

    fun importCsv(deckId: Long, csvContent: String) {
        viewModelScope.launch {
            runCatching {
                repository.importCsvIntoDeck(deckId = deckId, csvContent = csvContent)
            }.onSuccess { result ->
                _statusMessage.value = if (result.importedCount > 0) {
                    "Đã nhập thành công ${result.importedCount} thẻ từ CSV!"
                } else {
                    "Không tìm thấy thẻ hợp lệ trong file CSV (cần ít nhất 2 cột: Mặt trước, Mặt sau)."
                }
            }.onFailure { err ->
                _statusMessage.value = "Lỗi nhập CSV: ${err.message}"
            }
        }
    }

    fun exportCsv(deckId: Long, deckName: String) {
        viewModelScope.launch {
            runCatching {
                repository.exportDeckToCsv(deckId)
            }.onSuccess { csv ->
                _exportedCsv.value = deckName to csv
            }.onFailure { err ->
                _statusMessage.value = "Lỗi xuất CSV: ${err.message}"
            }
        }
    }

    fun importApkg(uri: Uri, fallbackName: String) {
        viewModelScope.launch {
            _isImporting.value = true
            runCatching {
                repository.importApkg(uri = uri, fallbackDeckName = fallbackName)
            }.onSuccess { summary ->
                _statusMessage.value = if (summary.importedCards > 0) {
                    "Đã nhập ${summary.importedCards} thẻ Anki" +
                        if (summary.importedImages > 0) " (${summary.importedImages} ảnh)!" else "!"
                } else {
                    "Không tìm thấy thẻ nào trong file .apkg."
                }
            }.onFailure { err ->
                _statusMessage.value = "Lỗi nhập .apkg: ${err.message}"
            }
            _isImporting.value = false
        }
    }

    fun importZipPack(uri: Uri, rootName: String) {
        viewModelScope.launch {
            _isImporting.value = true
            runCatching {
                repository.importZipDeckPack(uri = uri, rootDeckName = rootName)
            }.onSuccess { summary ->
                _statusMessage.value = if (summary.importedCards > 0) {
                    "Đã nhập gói '$rootName': ${summary.importedCards} thẻ (${summary.importedSubdecks} nhóm)!"
                } else {
                    "Không tìm thấy file .csv/.txt hợp lệ trong file .zip."
                }
            }.onFailure { err ->
                _statusMessage.value = "Lỗi nhập .zip: ${err.message}"
            }
            _isImporting.value = false
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearExportedCsv() {
        _exportedCsv.value = null
    }
}
