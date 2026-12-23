package com.flipme.ui.reviewer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flipme.data.media.MediaStorage
import com.flipme.data.repository.FlipMeRepository
import com.flipme.data.repository.ReviewUndoSnapshot
import com.flipme.domain.fsrs.SchedulingPreview
import com.flipme.domain.model.CardQueue
import com.flipme.domain.model.Rating
import com.flipme.domain.model.StudyCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewerUiState(
    val isLoading: Boolean = true,
    val deckId: Long = 0L,
    val currentCard: StudyCard? = null,
    val isFlipped: Boolean = false,
    val hasRevealedAnswer: Boolean = false,
    val previews: Map<Rating, SchedulingPreview> = emptyMap(),
    val newRemaining: Int = 0,
    val learningRemaining: Int = 0,
    val reviewRemaining: Int = 0,
    val canUndo: Boolean = false,
    val reviewedInSession: Int = 0
)

@HiltViewModel
class ReviewerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: FlipMeRepository,
    val mediaStorage: MediaStorage
) : ViewModel() {

    private val deckId: Long = savedStateHandle["deckId"] ?: 1L
    private val undoStack = ArrayDeque<ReviewUndoSnapshot>()
    private val sessionCardIdHistory = ArrayDeque<Long>()
    private var cardShownAtMillis: Long = System.currentTimeMillis()

    private val _uiState = MutableStateFlow(ReviewerUiState(deckId = deckId))
    val uiState: StateFlow<ReviewerUiState> = _uiState.asStateFlow()

    init {
        loadNextCard()
    }

    fun loadNextCard() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val next = repository.getNextStudyCard(deckId)
            val (newCount, learningCount, reviewCount) = repository.getDeckDueCounts(deckId)
            val previews = if (next != null) {
                repository.previewScheduling(next.card, next.card.deckId)
            } else {
                emptyMap()
            }
            cardShownAtMillis = System.currentTimeMillis()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    currentCard = next,
                    isFlipped = false,
                    hasRevealedAnswer = false,
                    previews = previews,
                    newRemaining = newCount,
                    learningRemaining = learningCount,
                    reviewRemaining = reviewCount,
                    canUndo = undoStack.isNotEmpty()
                )
            }
        }
    }

    fun flipCard() {
        _uiState.update {
            it.copy(
                isFlipped = !it.isFlipped,
                hasRevealedAnswer = true
            )
        }
    }

    fun rateCard(rating: Rating) {
        val studyCard = _uiState.value.currentCard ?: return
        val durationMs = (System.currentTimeMillis() - cardShownAtMillis).coerceAtLeast(0L)
        viewModelScope.launch {
            val snapshot = repository.submitReview(
                cardId = studyCard.card.id,
                rating = rating,
                durationMs = durationMs
            )
            if (snapshot != null) {
                if (undoStack.size >= 20) undoStack.removeFirst()
                undoStack.addLast(snapshot)
            }
            sessionCardIdHistory.addLast(studyCard.card.id)
            _uiState.update { it.copy(reviewedInSession = sessionCardIdHistory.toSet().size) }
            loadNextCard()
        }
    }

    fun undoLastReview() {
        if (undoStack.isEmpty()) return
        val last = undoStack.removeLast()
        if (sessionCardIdHistory.isNotEmpty()) sessionCardIdHistory.removeLast()
        viewModelScope.launch {
            repository.undoReview(last)
            _uiState.update {
                it.copy(reviewedInSession = sessionCardIdHistory.toSet().size)
            }
            loadNextCard()
        }
    }

    fun cycleFlag() {
        val studyCard = _uiState.value.currentCard ?: return
        val nextFlag = (studyCard.card.flag + 1) % 6
        viewModelScope.launch {
            repository.setCardFlag(studyCard.card.id, nextFlag)
            _uiState.update { state ->
                val updated = state.currentCard?.copy(
                    card = state.currentCard.card.copy(flag = nextFlag)
                )
                state.copy(currentCard = updated)
            }
        }
    }

    fun buryCurrentCard() {
        val studyCard = _uiState.value.currentCard ?: return
        viewModelScope.launch {
            repository.setCardQueue(studyCard.card.id, CardQueue.BURIED)
            loadNextCard()
        }
    }

    fun suspendCurrentCard() {
        val studyCard = _uiState.value.currentCard ?: return
        viewModelScope.launch {
            repository.setCardQueue(studyCard.card.id, CardQueue.SUSPENDED)
            loadNextCard()
        }
    }
}
