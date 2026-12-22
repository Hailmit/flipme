package com.flipme.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flipme.data.github.GitHubService
import com.flipme.data.github.RemoteDeckItem
import com.flipme.data.preferences.GitHubConfig
import com.flipme.data.preferences.ThemePreferences
import com.flipme.data.repository.FlipMeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LibraryUiState(
    val isLoading: Boolean = false,
    val downloadingDeckId: String? = null,
    val items: List<RemoteDeckItem> = emptyList(),
    val downloadedIds: Set<String> = emptySet(),
    val error: String? = null,
    val statusMessage: String? = null
)

@HiltViewModel
class GitHubLibraryViewModel @Inject constructor(
    private val themePreferences: ThemePreferences,
    private val gitHubService: GitHubService,
    private val repository: FlipMeRepository
) : ViewModel() {

    val githubConfig: StateFlow<GitHubConfig> = themePreferences.githubConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GitHubConfig())

    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            themePreferences.githubConfig.collect { cfg ->
                if (cfg.repo.isNotBlank() && _uiState.value.items.isEmpty() && !_uiState.value.isLoading) {
                    refreshCatalog(cfg)
                }
            }
        }
        viewModelScope.launch {
            repository.observeDecks().collect { existingDecks ->
                val existingNames = existingDecks.map { it.name.trim().lowercase() }.toSet()
                val matchedIds = _uiState.value.items
                    .filter { it.name.trim().lowercase() in existingNames }
                    .map { it.id }
                    .toSet()
                if (matchedIds.isNotEmpty()) {
                    _uiState.update { it.copy(downloadedIds = it.downloadedIds + matchedIds) }
                }
            }
        }
    }

    fun saveConfigAndRefresh(repo: String, branch: String, token: String) {
        viewModelScope.launch {
            themePreferences.setGitHubConfig(repo, branch, token)
            refreshCatalog(GitHubConfig(repo.trim(), branch.trim().ifBlank { "main" }, token.trim()))
        }
    }

    fun refreshCatalog(configOverride: GitHubConfig? = null) {
        val cfg = configOverride ?: githubConfig.value
        if (cfg.repo.isBlank()) {
            _uiState.update { it.copy(error = "Chưa cấu hình GitHub Repo (VD: username/flipme).") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching {
                gitHubService.fetchDeckCatalog(cfg.repo, cfg.branch, cfg.token)
            }.onSuccess { decks ->
                _uiState.update { it.copy(isLoading = false, items = decks, error = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = "Không tải được decks/catalog.json: ${err.message}"
                    )
                }
            }
        }
    }

    fun downloadDeckForOffline(item: RemoteDeckItem) {
        val cfg = githubConfig.value
        if (cfg.repo.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(downloadingDeckId = item.id, error = null) }
            runCatching {
                if (item.format.equals("apkg", ignoreCase = true) || item.file.endsWith(".apkg", ignoreCase = true)) {
                    val tempFile = gitHubService.downloadDeckFileToCache(
                        repo = cfg.repo,
                        branch = cfg.branch,
                        filePath = item.file,
                        fileName = "${item.id.hashCode()}.apkg",
                        token = cfg.token
                    )
                    try {
                        val summary = repository.importApkg(Uri.fromFile(tempFile), fallbackDeckName = item.name)
                        "Đã tải offline '${item.name}': ${summary.importedCards} thẻ" +
                            if (summary.importedImages > 0) " (${summary.importedImages} ảnh)!" else "!"
                    } finally {
                        tempFile.delete()
                    }
                } else if (item.format.equals("zip", ignoreCase = true) || item.file.endsWith(".zip", ignoreCase = true)) {
                    val tempFile = gitHubService.downloadDeckFileToCache(
                        repo = cfg.repo,
                        branch = cfg.branch,
                        filePath = item.file,
                        fileName = "${item.id.hashCode()}.zip",
                        token = cfg.token
                    )
                    try {
                        val summary = repository.importZipDeckPack(Uri.fromFile(tempFile), rootDeckName = item.name)
                        "Đã tải gói '${item.name}': ${summary.importedCards} thẻ (${summary.importedSubdecks} nhóm)!"
                    } finally {
                        tempFile.delete()
                    }
                } else {
                    val csvText = gitHubService.downloadDeckText(
                        repo = cfg.repo,
                        branch = cfg.branch,
                        filePath = item.file,
                        token = cfg.token
                    )
                    val deckId = runCatching { repository.createDeck(item.name) }
                        .getOrElse {
                            // If deck already exists, find its id by name
                            repository.createDeck("${item.name} (${System.currentTimeMillis() % 1000})")
                        }
                    val result = repository.importCsvIntoDeck(deckId = deckId, csvContent = csvText)
                    "Đã tải offline '${item.name}': ${result.importedCount} thẻ!"
                }
            }.onSuccess { message ->
                _uiState.update {
                    it.copy(
                        downloadingDeckId = null,
                        downloadedIds = it.downloadedIds + item.id,
                        statusMessage = message
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        downloadingDeckId = null,
                        statusMessage = "Lỗi tải '${item.name}': ${err.message}"
                    )
                }
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
