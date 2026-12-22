package com.flipme.ui.quiz

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flipme.data.repository.FlipMeRepository
import com.flipme.domain.model.StudyCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class QuizQuestion(
    val card: StudyCard,
    val options: List<String>,
    val correctIndex: Int
)

data class QuizUiState(
    val isLoading: Boolean = true,
    val deckName: String = "Trắc nghiệm",
    val questions: List<QuizQuestion> = emptyList(),
    val wrongQuestions: List<QuizQuestion> = emptyList(),
    val currentIndex: Int = 0,
    val selectedOptionIndex: Int? = null,
    val correctCount: Int = 0,
    val isFinished: Boolean = false
) {
    val currentQuestion: QuizQuestion? get() = questions.getOrNull(currentIndex)
}

@HiltViewModel
class QuizViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: FlipMeRepository
) : ViewModel() {

    private val deckId: Long = savedStateHandle["deckId"] ?: 1L

    private val _uiState = MutableStateFlow(QuizUiState())
    val uiState: StateFlow<QuizUiState> = _uiState.asStateFlow()

    init {
        startNewQuiz()
    }

    fun startNewQuiz() {
        viewModelScope.launch {
            _uiState.update { QuizUiState(isLoading = true) }
            val studyCards = repository.getStudyCardsForQuiz(deckId, limit = 20)
            val builtQuestions = studyCards.map { card ->
                val correctAns = card.answer.trim()
                val distractors = repository.getAllQuizDistractors(correctAns, deckId, count = 3)
                val allOptions = (distractors + correctAns).shuffled()
                val correctIdx = allOptions.indexOf(correctAns).coerceAtLeast(0)
                QuizQuestion(card = card, options = allOptions, correctIndex = correctIdx)
            }
            _uiState.value = QuizUiState(
                isLoading = false,
                deckName = studyCards.firstOrNull()?.deckName ?: "Trắc nghiệm",
                questions = builtQuestions,
                isFinished = builtQuestions.isEmpty()
            )
        }
    }

    fun selectOption(index: Int) {
        val state = _uiState.value
        val q = state.currentQuestion ?: return
        if (state.selectedOptionIndex != null) return
        val isCorrect = index == q.correctIndex
        _uiState.update {
            it.copy(
                selectedOptionIndex = index,
                correctCount = it.correctCount + if (isCorrect) 1 else 0,
                wrongQuestions = if (isCorrect) it.wrongQuestions else it.wrongQuestions + q
            )
        }
    }

    fun retryWrongQuestions() {
        val state = _uiState.value
        val missed = state.wrongQuestions
        if (missed.isEmpty()) {
            startNewQuiz()
            return
        }
        val reshuffled = missed.shuffled().map { q ->
            val correctAns = q.options.getOrNull(q.correctIndex) ?: q.card.answer.trim()
            val newOptions = q.options.shuffled()
            q.copy(options = newOptions, correctIndex = newOptions.indexOf(correctAns).coerceAtLeast(0))
        }
        _uiState.value = QuizUiState(
            isLoading = false,
            deckName = state.deckName,
            questions = reshuffled,
            wrongQuestions = emptyList(),
            currentIndex = 0,
            selectedOptionIndex = null,
            correctCount = 0,
            isFinished = false
        )
    }

    fun nextQuestion() {
        val state = _uiState.value
        val nextIdx = state.currentIndex + 1
        if (nextIdx >= state.questions.size) {
            _uiState.update { it.copy(isFinished = true, selectedOptionIndex = null) }
        } else {
            _uiState.update { it.copy(currentIndex = nextIdx, selectedOptionIndex = null) }
        }
    }
}
