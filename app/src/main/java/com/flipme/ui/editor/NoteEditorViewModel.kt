package com.flipme.ui.editor

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flipme.data.media.MediaStorage
import com.flipme.data.repository.FlipMeRepository
import com.flipme.domain.model.Deck
import com.flipme.domain.model.NoteType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NoteEditorUiState(
    val noteId: Long? = null,
    val selectedDeckId: Long = 1L,
    val selectedNoteTypeId: Long = 1L,
    val front: String = "",
    val back: String = "",
    val frontImage: String = "",
    val backImage: String = "",
    val tagsInput: String = "",
    val isSaved: Boolean = false
)

@HiltViewModel
class NoteEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: FlipMeRepository,
    val mediaStorage: MediaStorage
) : ViewModel() {

    private val initialDeckId: Long = savedStateHandle["deckId"] ?: -1L
    private val initialNoteId: Long = savedStateHandle["noteId"] ?: -1L

    val decks: StateFlow<List<Deck>> = repository.observeDecks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val noteTypes: StateFlow<List<NoteType>> = repository.observeNoteTypes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(
        NoteEditorUiState(
            noteId = initialNoteId.takeIf { it > 0L },
            selectedDeckId = initialDeckId.takeIf { it > 0L } ?: 1L
        )
    )
    val uiState: StateFlow<NoteEditorUiState> = _uiState.asStateFlow()

    init {
        if (initialNoteId > 0L) {
            viewModelScope.launch {
                repository.getNoteForEdit(initialNoteId)?.let { (note, deckId) ->
                    _uiState.update {
                        it.copy(
                            noteId = note.id,
                            selectedDeckId = deckId,
                            selectedNoteTypeId = note.noteTypeId,
                            front = note.front,
                            back = note.back,
                            frontImage = note.frontImage,
                            backImage = note.backImage,
                            tagsInput = note.tags.joinToString(", ")
                        )
                    }
                }
            }
        }
    }

    fun selectDeck(deckId: Long) = _uiState.update { it.copy(selectedDeckId = deckId) }
    fun selectNoteType(typeId: Long) = _uiState.update { it.copy(selectedNoteTypeId = typeId) }
    fun updateFront(value: String) = _uiState.update { it.copy(front = value) }
    fun updateBack(value: String) = _uiState.update { it.copy(back = value) }
    fun updateTags(value: String) = _uiState.update { it.copy(tagsInput = value) }

    fun setFrontImageFromUri(uri: Uri) {
        viewModelScope.launch {
            val savedName = mediaStorage.savePickedImage(uri) ?: return@launch
            _uiState.update { it.copy(frontImage = savedName) }
        }
    }

    fun setBackImageFromUri(uri: Uri) {
        viewModelScope.launch {
            val savedName = mediaStorage.savePickedImage(uri) ?: return@launch
            _uiState.update { it.copy(backImage = savedName) }
        }
    }

    fun clearFrontImage() = _uiState.update { it.copy(frontImage = "") }
    fun clearBackImage() = _uiState.update { it.copy(backImage = "") }

    fun save() {
        val state = _uiState.value
        val isCloze = state.selectedNoteTypeId == 3L
        val hasFront = state.front.isNotBlank() || state.frontImage.isNotBlank()
        val hasBack = isCloze || state.back.isNotBlank() || state.backImage.isNotBlank()
        if (!hasFront || !hasBack) return

        val effectiveDeckId = decks.value.firstOrNull { it.id == state.selectedDeckId }?.id
            ?: decks.value.firstOrNull()?.id
            ?: return

        viewModelScope.launch {
            val tags = state.tagsInput.split(",", " ").map { it.trim() }.filter { it.isNotEmpty() }
            repository.saveNote(
                noteId = state.noteId,
                deckId = effectiveDeckId,
                noteTypeId = state.selectedNoteTypeId,
                front = state.front.ifBlank { "(Hình ảnh)" },
                back = if (isCloze) state.back.trim() else state.back.ifBlank { "(Hình ảnh)" },
                frontImage = state.frontImage,
                backImage = state.backImage,
                tags = tags
            )
            _uiState.update { it.copy(isSaved = true) }
        }
    }
}
