package com.flipme.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flipme.data.repository.FlipMeRepository
import com.flipme.domain.model.StudyStats
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class StatsViewModel @Inject constructor(
    repository: FlipMeRepository
) : ViewModel() {

    val stats: StateFlow<StudyStats> = repository.observeStudyStats()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = StudyStats(
                reviewedToday = 0,
                newLearnedToday = 0,
                studyTimeMinutesToday = 0,
                currentStreakDays = 0,
                newCardsTotal = 0,
                learningCardsTotal = 0,
                youngCardsTotal = 0,
                matureCardsTotal = 0,
                last7Days = emptyList()
            )
        )
}
