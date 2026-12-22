package com.flipme.domain.model

enum class Rating(val value: Int) {
    AGAIN(1),
    HARD(2),
    GOOD(3),
    EASY(4);

    companion object {
        fun fromValue(value: Int): Rating = entries.firstOrNull { it.value == value } ?: GOOD
    }
}

enum class CardState(val value: Int) {
    NEW(0),
    LEARNING(1),
    REVIEW(2),
    RELEARNING(3);

    companion object {
        fun fromValue(value: Int): CardState = entries.firstOrNull { it.value == value } ?: NEW
    }
}

enum class CardQueue(val value: Int) {
    NORMAL(0),
    BURIED(-1),
    SUSPENDED(-2);

    companion object {
        fun fromValue(value: Int): CardQueue = entries.firstOrNull { it.value == value } ?: NORMAL
    }
}

enum class AppThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    AMOLED("amoled");

    companion object {
        fun fromKey(key: String?): AppThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

data class DeckOptions(
    val id: Long = 1L,
    val name: String = "Mặc định",
    val newCardsPerDay: Int = 20,
    val maxReviewsPerDay: Int = 200,
    val learningStepsMinutes: List<Int> = listOf(1, 10),
    val relearningStepsMinutes: List<Int> = listOf(10),
    val desiredRetention: Double = 0.9,
    val maximumIntervalDays: Int = 36500,
    val fsrsWeights: List<Double> = emptyList()
)

data class Deck(
    val id: Long,
    val parentId: Long?,
    val optionsId: Long,
    val name: String,
    val fullName: String,
    val createdAt: Long
)

data class DeckWithCounts(
    val deck: Deck,
    val newCount: Int,
    val learningCount: Int,
    val reviewCount: Int,
    val totalCards: Int,
    val depth: Int = 0
)

data class NoteType(
    val id: Long,
    val name: String,
    val fields: List<String>,
    val isReversed: Boolean,
    val isCloze: Boolean = false
)

data class Note(
    val id: Long,
    val noteTypeId: Long,
    val front: String,
    val back: String,
    val frontImage: String = "",
    val backImage: String = "",
    val tags: List<String>,
    val createdAt: Long,
    val updatedAt: Long
)

data class Card(
    val id: Long,
    val noteId: Long,
    val deckId: Long,
    val templateOrdinal: Int,
    val state: CardState,
    val queue: CardQueue,
    val dueAt: Long,
    val stability: Double,
    val difficulty: Double,
    val elapsedDays: Int,
    val scheduledDays: Int,
    val reps: Int,
    val lapses: Int,
    val learningStepIndex: Int,
    val lastReviewAt: Long?,
    val flag: Int
)

data class StudyCard(
    val card: Card,
    val note: Note,
    val deckName: String,
    val isReversedCard: Boolean,
    val isClozeCard: Boolean = false
) {
    val clozeNumber: Int get() = card.templateOrdinal + 1
    val question: String
        get() = when {
            isClozeCard -> com.flipme.domain.cloze.ClozeParser.renderFrontText(note.front, clozeNumber)
            isReversedCard -> note.back
            else -> note.front
        }
    val answer: String
        get() = when {
            isClozeCard -> {
                val revealed = com.flipme.domain.cloze.ClozeParser.renderBackText(note.front, clozeNumber)
                if (note.back.isNotBlank()) "$revealed\n\n${note.back}" else revealed
            }
            isReversedCard -> note.front
            else -> note.back
        }
    val questionImage: String get() = if (isReversedCard && !isClozeCard) note.backImage else note.frontImage
    val answerImage: String get() = if (isReversedCard && !isClozeCard) note.frontImage else note.backImage
}

data class BrowserCardItem(
    val cardId: Long,
    val noteId: Long,
    val deckId: Long,
    val deckName: String,
    val front: String,
    val back: String,
    val tags: List<String>,
    val state: CardState,
    val queue: CardQueue,
    val dueAt: Long,
    val flag: Int,
    val lapses: Int
)

data class DailyReviewStat(
    val dayEpoch: Long,
    val label: String,
    val reviewCount: Int,
    val studyMinutes: Int = 0
)

data class DeckReviewShare(
    val deckName: String,
    val reviewCount: Int,
    val percent: Int
)

data class StudyStats(
    val reviewedToday: Int,
    val newLearnedToday: Int,
    val studyTimeMinutesToday: Int,
    val currentStreakDays: Int,
    val retentionPercent: Int = 100,
    val newCardsTotal: Int,
    val learningCardsTotal: Int,
    val youngCardsTotal: Int,
    val matureCardsTotal: Int,
    val last7Days: List<DailyReviewStat>,
    val last30Days: List<DailyReviewStat> = emptyList(),
    val last12Months: List<DailyReviewStat> = emptyList(),
    val topDeckShares: List<DeckReviewShare> = emptyList()
)
