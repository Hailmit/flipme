package com.flipme.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.flipme.data.anki.ApkgImporter
import com.flipme.data.local.FlipMeDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.zip.ZipInputStream
import com.flipme.data.local.entity.CardEntity
import com.flipme.data.local.entity.DeckEntity
import com.flipme.data.local.entity.DeckOptionsEntity
import com.flipme.data.local.entity.NoteEntity
import com.flipme.data.local.entity.ReviewLogEntity
import com.flipme.domain.cloze.ClozeParser
import com.flipme.domain.csv.CsvCardRow
import com.flipme.domain.csv.CsvImportResult
import com.flipme.domain.csv.CsvParser
import com.flipme.domain.fsrs.FsrsParameters
import com.flipme.domain.fsrs.FsrsScheduler
import com.flipme.domain.fsrs.SchedulingPreview
import com.flipme.domain.model.BrowserCardItem
import com.flipme.domain.model.Card
import com.flipme.domain.model.CardQueue
import com.flipme.domain.model.CardState
import com.flipme.domain.model.DailyReviewStat
import com.flipme.domain.model.Deck
import com.flipme.domain.model.DeckOptions
import com.flipme.domain.model.DeckReviewShare
import com.flipme.domain.model.DeckWithCounts
import com.flipme.domain.model.Note
import com.flipme.domain.model.NoteType
import com.flipme.domain.model.Rating
import com.flipme.domain.model.StudyCard
import com.flipme.domain.model.StudyStats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class ReviewUndoSnapshot(
    val previousCard: CardEntity,
    val reviewLogId: Long
)

@Serializable
data class BackupPayload(
    val version: Int = 2,
    val exportedAt: Long,
    val decks: List<BackupDeck>,
    val notes: List<BackupNote>,
    val cards: List<BackupCard> = emptyList(),
    val reviewLogs: List<BackupReviewLog> = emptyList()
)

@Serializable
data class BackupDeck(
    val id: Long = 0L,
    val parentId: Long? = null,
    val name: String = "",
    val fullName: String = "",
    val createdAt: Long = 0L
)

@Serializable
data class BackupNote(
    val id: Long = 0L,
    val noteType: String = "basic",
    val front: String,
    val back: String = "",
    val frontImage: String = "",
    val backImage: String = "",
    val tags: List<String> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

@Serializable
data class BackupCard(
    val id: Long = 0L,
    val noteId: Long,
    val deckId: Long,
    val templateOrdinal: Int = 0,
    val state: Int = 0,
    val queue: Int = 0,
    val dueAt: Long = 0L,
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    val elapsedDays: Int = 0,
    val scheduledDays: Int = 0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val learningStepIndex: Int = 0,
    val lastReviewAt: Long? = null,
    val flag: Int = 0
)

@Serializable
data class BackupReviewLog(
    val id: Long = 0L,
    val cardId: Long,
    val rating: Int,
    val stateBefore: Int = 0,
    val stateAfter: Int = 0,
    val durationMs: Long = 0L,
    val reviewedAt: Long = 0L
)

data class ApkgImportSummary(
    val importedCards: Int,
    val importedDecks: Int,
    val importedImages: Int
)

data class ZipImportSummary(
    val importedCards: Int,
    val importedSubdecks: Int
)

@Singleton
class FlipMeRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: FlipMeDatabase,
    private val fsrsScheduler: FsrsScheduler,
    private val apkgImporter: ApkgImporter
) {
    private val deckDao = db.deckDao()
    private val deckOptionsDao = db.deckOptionsDao()
    private val noteTypeDao = db.noteTypeDao()
    private val noteDao = db.noteDao()
    private val cardDao = db.cardDao()
    private val reviewLogDao = db.reviewLogDao()

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }

    private suspend fun ensureDailyUnbury() {
        val todayEpoch = LocalDate.now(ZoneId.systemDefault()).toEpochDay()
        val prefs = context.getSharedPreferences("flipme_daily", Context.MODE_PRIVATE)
        val lastDay = prefs.getLong("last_unbury_epoch_day", -1L)
        if (lastDay != todayEpoch) {
            cardDao.unburyAll()
            prefs.edit().putLong("last_unbury_epoch_day", todayEpoch).apply()
        }
    }

    fun observeDecksWithCounts(): Flow<List<DeckWithCounts>> = combine(
        deckDao.observeAll(),
        cardDao.observeAll()
    ) { decks, cards ->
        val now = System.currentTimeMillis()
        decks.map { deck ->
            val subtreeIds = collectSubtreeIds(deck.id, decks)
            val deckCards = cards.filter { it.deckId in subtreeIds }
            val activeCards = deckCards.filter { it.queue == CardQueue.NORMAL.value }
            val newCount = activeCards.count { it.state == CardState.NEW.value }
            val learningCount = activeCards.count {
                it.state == CardState.LEARNING.value || it.state == CardState.RELEARNING.value
            }
            val reviewCount = activeCards.count {
                it.state == CardState.REVIEW.value && it.dueAt <= now
            }
            val depth = deck.fullName.split("::").size - 1
            DeckWithCounts(
                deck = deck.toDomain(),
                newCount = newCount,
                learningCount = learningCount,
                reviewCount = reviewCount,
                totalCards = deckCards.size,
                depth = depth
            )
        }
    }

    fun observeDecks(): Flow<List<Deck>> = deckDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    fun observeNoteTypes(): Flow<List<NoteType>> = noteTypeDao.observeAll().map { list ->
        list.map { entity ->
            NoteType(
                id = entity.id,
                name = entity.name,
                fields = if (entity.id == 3L) listOf("Nội dung Cloze", "Ghi chú thêm") else listOf("Mặt trước", "Mặt sau"),
                isReversed = entity.isReversed,
                isCloze = entity.id == 3L
            )
        }
    }

    suspend fun createDeck(name: String, parentId: Long? = null): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Tên bộ thẻ không được để trống" }
        val parent = parentId?.let { deckDao.getById(it) }
        val fullName = if (parent != null) "${parent.fullName}::$trimmed" else trimmed
        return deckDao.insert(
            DeckEntity(
                parentId = parentId,
                optionsId = parent?.optionsId ?: 1L,
                name = trimmed,
                fullName = fullName,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun renameDeck(deckId: Long, newName: String) {
        val trimmed = newName.trim()
        require(trimmed.isNotEmpty())
        val deck = deckDao.getById(deckId) ?: return
        val parent = deck.parentId?.let { deckDao.getById(it) }
        val newFullName = if (parent != null) "${parent.fullName}::$trimmed" else trimmed
        deckDao.update(deck.copy(name = trimmed, fullName = newFullName))
    }

    suspend fun deleteDeck(deckId: Long) {
        deckDao.deleteById(deckId)
    }

    suspend fun getDeckOptions(deckId: Long): DeckOptions {
        val deck = deckDao.getById(deckId)
        val entity = deckOptionsDao.getById(deck?.optionsId ?: 1L)
            ?: DeckOptionsEntity(id = 1L, name = "Mặc định (FSRS-5)")
        return entity.toDomain()
    }

    suspend fun updateDeckOptions(options: DeckOptions) {
        deckOptionsDao.update(
            DeckOptionsEntity(
                id = options.id,
                name = options.name,
                newCardsPerDay = options.newCardsPerDay.coerceIn(1, 9999),
                maxReviewsPerDay = options.maxReviewsPerDay.coerceIn(1, 9999),
                learningSteps = options.learningStepsMinutes.joinToString(","),
                relearningSteps = options.relearningStepsMinutes.joinToString(","),
                desiredRetention = options.desiredRetention.coerceIn(0.7, 0.99),
                maximumIntervalDays = options.maximumIntervalDays.coerceIn(30, 36500),
                fsrsWeightsJson = ""
            )
        )
    }

    suspend fun saveNote(
        noteId: Long? = null,
        deckId: Long,
        noteTypeId: Long,
        front: String,
        back: String,
        frontImage: String = "",
        backImage: String = "",
        tags: List<String>
    ): Long {
        val now = System.currentTimeMillis()
        val normalizedTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(",")
        return db.withTransaction {
            if (noteId == null) {
                val insertedNoteId = noteDao.insert(
                    NoteEntity(
                        noteTypeId = noteTypeId,
                        front = front.trim(),
                        back = back.trim(),
                        frontImage = frontImage.trim(),
                        backImage = backImage.trim(),
                        tags = normalizedTags,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                val noteType = noteTypeDao.getById(noteTypeId)
                if (noteTypeId == 3L) {
                    val clozeNumbers = ClozeParser.extractClozeNumbers(front.trim()).ifEmpty { listOf(1) }
                    clozeNumbers.forEach { num ->
                        cardDao.insert(
                            CardEntity(
                                noteId = insertedNoteId,
                                deckId = deckId,
                                templateOrdinal = num - 1,
                                dueAt = now
                            )
                        )
                    }
                } else {
                    cardDao.insert(
                        CardEntity(
                            noteId = insertedNoteId,
                            deckId = deckId,
                            templateOrdinal = 0,
                            dueAt = now
                        )
                    )
                    if (noteType?.isReversed == true) {
                        cardDao.insert(
                            CardEntity(
                                noteId = insertedNoteId,
                                deckId = deckId,
                                templateOrdinal = 1,
                                dueAt = now
                            )
                        )
                    }
                }
                insertedNoteId
            } else {
                val existing = noteDao.getById(noteId) ?: return@withTransaction noteId
                noteDao.update(
                    existing.copy(
                        front = front.trim(),
                        back = back.trim(),
                        frontImage = frontImage.trim(),
                        backImage = backImage.trim(),
                        tags = normalizedTags,
                        updatedAt = now
                    )
                )
                val existingCards = cardDao.getByNoteId(noteId)
                existingCards.forEach { card ->
                    if (card.deckId != deckId) {
                        cardDao.update(card.copy(deckId = deckId))
                    }
                }
                if (existing.noteTypeId == 3L) {
                    val existingOrdinals = existingCards.map { it.templateOrdinal }.toSet()
                    val clozeNumbers = ClozeParser.extractClozeNumbers(front.trim())
                    clozeNumbers.forEach { num ->
                        val ord = num - 1
                        if (ord !in existingOrdinals) {
                            cardDao.insert(
                                CardEntity(
                                    noteId = noteId,
                                    deckId = deckId,
                                    templateOrdinal = ord,
                                    dueAt = now
                                )
                            )
                        }
                    }
                }
                noteId
            }
        }
    }

    suspend fun getNoteForEdit(noteId: Long): Pair<Note, Long>? {
        val note = noteDao.getById(noteId) ?: return null
        val cards = cardDao.getByNoteId(noteId)
        val deckId = cards.firstOrNull()?.deckId ?: 1L
        return note.toDomain() to deckId
    }

    suspend fun getNextStudyCard(deckId: Long, nowMillis: Long = System.currentTimeMillis()): StudyCard? {
        ensureDailyUnbury()
        val allDecks = deckDao.getAll()
        val subtreeIds = collectSubtreeIds(deckId, allDecks)
        if (subtreeIds.isEmpty()) return null

        val options = getDeckOptions(deckId)
        val startOfDay = startOfTodayMillis()

        // 1. Learning / Relearning cards due now
        val dueLearning = cardDao.getNextDueLearningCard(subtreeIds, nowMillis)
        if (dueLearning != null) return toStudyCard(dueLearning, allDecks)

        // 2. Review cards due now (within daily review cap)
        val reviewedToday = reviewLogDao.countReviewsSince(startOfDay)
        if (reviewedToday < options.maxReviewsPerDay) {
            val dueReview = cardDao.getNextDueReviewCard(subtreeIds, nowMillis)
            if (dueReview != null) return toStudyCard(dueReview, allDecks)
        }

        // 3. New cards (within daily new cap)
        val newToday = reviewLogDao.countNewLearnedSince(startOfDay)
        if (newToday < options.newCardsPerDay) {
            val nextNew = cardDao.getNextNewCard(subtreeIds)
            if (nextNew != null) return toStudyCard(nextNew, allDecks)
        }

        // 4. Learn-ahead: if any learning card is due within 20 minutes, surface it
        val soonestLearning = cardDao.getSoonestLearningCard(subtreeIds)
        if (soonestLearning != null && soonestLearning.dueAt <= nowMillis + 20 * 60_000L) {
            return toStudyCard(soonestLearning, allDecks)
        }

        return null
    }

    suspend fun getStudyCardsForQuiz(deckId: Long, limit: Int = 20): List<StudyCard> {
        val allDecks = deckDao.getAll()
        val subtreeIds = collectSubtreeIds(deckId, allDecks)
        val now = System.currentTimeMillis()
        val candidates = cardDao.getAll()
            .filter { it.deckId in subtreeIds && it.queue != CardQueue.SUSPENDED.value }

        // Smart weighted sampling without replacement (Efraimidis-Spirakis):
        // Prioritize lapsed/struggling, learning/due, and new cards; strongly reduce mature cards (>= 21d).
        val weighted = candidates
            .map { card ->
                val weight = when {
                    card.state == CardState.RELEARNING.value || card.lapses > 0 -> 6.0 + card.lapses.coerceAtMost(4)
                    card.state == CardState.LEARNING.value -> 4.8
                    card.state == CardState.REVIEW.value && card.dueAt <= now -> 4.5
                    card.state == CardState.NEW.value -> 3.5
                    card.scheduledDays < 21.0 -> 2.0
                    else -> 0.6
                }
                val u = kotlin.random.Random.nextDouble(0.0001, 1.0)
                val key = Math.pow(u, 1.0 / weight)
                card to key
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }

        return weighted.mapNotNull { toStudyCard(it, allDecks) }
    }

    suspend fun getAllQuizDistractors(excludeAnswer: String, deckId: Long, count: Int = 3): List<String> {
        val allDecks = deckDao.getAll()
        val subtreeIds = collectSubtreeIds(deckId, allDecks)
        val cards = cardDao.getAll()
        val sameDeckAnswers = cards
            .filter { it.deckId in subtreeIds }
            .mapNotNull { toStudyCard(it, allDecks)?.answer?.trim() }
            .filter { it.isNotBlank() && !it.equals(excludeAnswer.trim(), ignoreCase = true) }
            .distinct()
            .shuffled()

        if (sameDeckAnswers.size >= count) return sameDeckAnswers.take(count)

        val fallbackAnswers = cards
            .mapNotNull { toStudyCard(it, allDecks)?.answer?.trim() }
            .filter {
                it.isNotBlank() &&
                    !it.equals(excludeAnswer.trim(), ignoreCase = true) &&
                    it !in sameDeckAnswers
            }
            .distinct()
            .shuffled()

        return (sameDeckAnswers + fallbackAnswers).take(count)
    }

    suspend fun getDeckDueCounts(deckId: Long, nowMillis: Long = System.currentTimeMillis()): Triple<Int, Int, Int> {
        val allDecks = deckDao.getAll()
        val subtreeIds = collectSubtreeIds(deckId, allDecks)
        val cards = cardDao.getAll().filter { it.deckId in subtreeIds && it.queue == CardQueue.NORMAL.value }
        val newCount = cards.count { it.state == CardState.NEW.value }
        val learningCount = cards.count {
            it.state == CardState.LEARNING.value || it.state == CardState.RELEARNING.value
        }
        val reviewCount = cards.count {
            it.state == CardState.REVIEW.value && it.dueAt <= nowMillis
        }
        return Triple(newCount, learningCount, reviewCount)
    }

    suspend fun previewScheduling(card: Card, deckId: Long, nowMillis: Long = System.currentTimeMillis()): Map<Rating, SchedulingPreview> {
        val options = getDeckOptions(deckId)
        val params = options.toFsrsParameters()
        return fsrsScheduler.previewAll(card, nowMillis, params)
    }

    suspend fun submitReview(
        cardId: Long,
        rating: Rating,
        durationMs: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): ReviewUndoSnapshot? {
        val existingEntity = cardDao.getById(cardId) ?: return null
        val options = getDeckOptions(existingEntity.deckId)
        val preview = fsrsScheduler.schedule(
            card = existingEntity.toDomain(),
            rating = rating,
            nowMillis = nowMillis,
            params = options.toFsrsParameters()
        )

        val updatedCard = existingEntity.copy(
            state = preview.nextState.value,
            dueAt = preview.nextDueAt,
            stability = preview.nextStability,
            difficulty = preview.nextDifficulty,
            elapsedDays = preview.elapsedDays,
            scheduledDays = preview.scheduledDays,
            reps = preview.nextReps,
            lapses = preview.nextLapses,
            learningStepIndex = preview.nextLearningStepIndex,
            lastReviewAt = nowMillis
        )

        val logId = db.withTransaction {
            cardDao.update(updatedCard)
            reviewLogDao.insert(
                ReviewLogEntity(
                    cardId = cardId,
                    rating = rating.value,
                    stateBefore = existingEntity.state,
                    stateAfter = preview.nextState.value,
                    stabilityBefore = existingEntity.stability,
                    difficultyBefore = existingEntity.difficulty,
                    scheduledDays = preview.scheduledDays,
                    elapsedDays = preview.elapsedDays,
                    durationMs = durationMs.coerceIn(0L, 600_000L),
                    reviewedAt = nowMillis
                )
            )
        }
        return ReviewUndoSnapshot(previousCard = existingEntity, reviewLogId = logId)
    }

    suspend fun undoReview(snapshot: ReviewUndoSnapshot) {
        db.withTransaction {
            cardDao.update(snapshot.previousCard)
            reviewLogDao.deleteById(snapshot.reviewLogId)
        }
    }

    suspend fun setCardFlag(cardId: Long, flag: Int) {
        cardDao.updateFlag(cardId, flag)
    }

    suspend fun setCardQueue(cardId: Long, queue: CardQueue) {
        cardDao.updateQueue(cardId, queue.value)
    }

    suspend fun deleteNote(noteId: Long) {
        noteDao.deleteById(noteId)
    }

    fun observeBrowserCards(): Flow<List<BrowserCardItem>> = combine(
        cardDao.observeAll(),
        deckDao.observeAll()
    ) { cards, decks ->
        val deckMap = decks.associateBy { it.id }
        val noteMap = noteDao.getAll().associateBy { it.id }
        cards.mapNotNull { card ->
            val note = noteMap[card.noteId] ?: return@mapNotNull null
            val deck = deckMap[card.deckId] ?: return@mapNotNull null
            BrowserCardItem(
                cardId = card.id,
                noteId = note.id,
                deckId = deck.id,
                deckName = deck.fullName,
                front = note.front,
                back = note.back,
                tags = note.tags.split(",").filter { it.isNotBlank() },
                state = CardState.fromValue(card.state),
                queue = CardQueue.fromValue(card.queue),
                dueAt = card.dueAt,
                flag = card.flag,
                lapses = card.lapses
            )
        }
    }

    fun observeStudyStats(): Flow<StudyStats> = combine(
        cardDao.observeAll(),
        reviewLogDao.observeAll(),
        deckDao.observeAll()
    ) { cards, logs, decks ->
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val startOfToday = today.atStartOfDay(zone).toInstant().toEpochMilli()

        val todayLogs = logs.filter { it.reviewedAt >= startOfToday }
        val reviewedToday = todayLogs.map { it.cardId }.distinct().size
        val newLearnedToday = todayLogs
            .filter { it.stateBefore == CardState.NEW.value }
            .map { it.cardId }
            .distinct()
            .size
        val studyTimeMinutesToday = (todayLogs.sumOf { it.durationMs } / 60_000L).toInt()

        val daysWithReviews = logs.map {
            Instant.ofEpochMilli(it.reviewedAt).atZone(zone).toLocalDate()
        }.toSet()

        var streak = 0
        var cursor = if (today in daysWithReviews) today else today.minusDays(1)
        while (cursor in daysWithReviews) {
            streak++
            cursor = cursor.minusDays(1)
        }

        val retentionPercent = if (logs.isEmpty()) 100 else {
            val recalled = logs.count { it.rating != Rating.AGAIN.value }
            ((recalled * 100.0) / logs.size).toInt().coerceIn(0, 100)
        }

        val dayFormatter = DateTimeFormatter.ofPattern("E", Locale("vi", "VN"))
        val last7Days = (6 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val dayLogs = logs.filter { it.reviewedAt in start until end }
            DailyReviewStat(
                dayEpoch = date.toEpochDay(),
                label = date.format(dayFormatter),
                reviewCount = dayLogs.map { it.cardId }.distinct().size,
                studyMinutes = (dayLogs.sumOf { it.durationMs } / 60_000L).toInt()
            )
        }

        val last30Days = (29 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val dayLogs = logs.filter { it.reviewedAt in start until end }
            DailyReviewStat(
                dayEpoch = date.toEpochDay(),
                label = "${date.dayOfMonth}",
                reviewCount = dayLogs.map { it.cardId }.distinct().size,
                studyMinutes = (dayLogs.sumOf { it.durationMs } / 60_000L).toInt()
            )
        }

        val last12Months = (11 downTo 0).map { offset ->
            val monthStartDate = today.withDayOfMonth(1).minusMonths(offset.toLong())
            val nextMonthDate = monthStartDate.plusMonths(1)
            val start = monthStartDate.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = nextMonthDate.atStartOfDay(zone).toInstant().toEpochMilli()
            val monthLogs = logs.filter { it.reviewedAt in start until end }
            val uniqueCardDays = monthLogs
                .groupBy { Instant.ofEpochMilli(it.reviewedAt).atZone(zone).toLocalDate() }
                .values
                .sumOf { list -> list.map { it.cardId }.distinct().size }
            DailyReviewStat(
                dayEpoch = monthStartDate.toEpochDay(),
                label = "T${monthStartDate.monthValue}",
                reviewCount = uniqueCardDays,
                studyMinutes = (monthLogs.sumOf { it.durationMs } / 60_000L).toInt()
            )
        }

        // Deck distribution share (Forest-style tag/topic distribution)
        val cardToDeckId = cards.associate { it.id to it.deckId }
        val deckNames = decks.associate { it.id to it.name }
        val deckReviewCounts = mutableMapOf<String, Int>()
        logs.forEach { log ->
            val deckName = cardToDeckId[log.cardId]?.let { deckNames[it] } ?: "Khác"
            deckReviewCounts[deckName] = (deckReviewCounts[deckName] ?: 0) + 1
        }
        val totalLogCount = logs.size.coerceAtLeast(1)
        val topDeckShares = deckReviewCounts.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { (name, count) ->
                DeckReviewShare(
                    deckName = name,
                    reviewCount = count,
                    percent = ((count * 100.0) / totalLogCount).toInt().coerceIn(1, 100)
                )
            }

        val newTotal = cards.count { it.state == CardState.NEW.value }
        val learningTotal = cards.count {
            it.state == CardState.LEARNING.value || it.state == CardState.RELEARNING.value
        }
        val youngTotal = cards.count { it.state == CardState.REVIEW.value && it.scheduledDays < 21 }
        val matureTotal = cards.count { it.state == CardState.REVIEW.value && it.scheduledDays >= 21 }

        StudyStats(
            reviewedToday = reviewedToday,
            newLearnedToday = newLearnedToday,
            studyTimeMinutesToday = studyTimeMinutesToday,
            currentStreakDays = streak,
            retentionPercent = retentionPercent,
            newCardsTotal = newTotal,
            learningCardsTotal = learningTotal,
            youngCardsTotal = youngTotal,
            matureCardsTotal = matureTotal,
            last7Days = last7Days,
            last30Days = last30Days,
            last12Months = last12Months,
            topDeckShares = topDeckShares
        )
    }

    suspend fun exportBackupJson(): String {
        val decks = deckDao.getAll()
        val notes = noteDao.getAll()
        val cards = cardDao.getAll()
        val logs = reviewLogDao.getAll()

        val payload = BackupPayload(
            version = 2,
            exportedAt = System.currentTimeMillis(),
            decks = decks.map {
                BackupDeck(
                    id = it.id,
                    parentId = it.parentId,
                    name = it.name,
                    fullName = it.fullName,
                    createdAt = it.createdAt
                )
            },
            notes = notes.map { note ->
                val typeStr = when (note.noteTypeId) {
                    2L -> "reversed"
                    3L -> "cloze"
                    else -> "basic"
                }
                BackupNote(
                    id = note.id,
                    noteType = typeStr,
                    front = note.front,
                    back = note.back,
                    frontImage = note.frontImage,
                    backImage = note.backImage,
                    tags = note.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                    createdAt = note.createdAt,
                    updatedAt = note.updatedAt
                )
            },
            cards = cards.map { c ->
                BackupCard(
                    id = c.id,
                    noteId = c.noteId,
                    deckId = c.deckId,
                    templateOrdinal = c.templateOrdinal,
                    state = c.state,
                    queue = c.queue,
                    dueAt = c.dueAt,
                    stability = c.stability,
                    difficulty = c.difficulty,
                    elapsedDays = c.elapsedDays,
                    scheduledDays = c.scheduledDays,
                    reps = c.reps,
                    lapses = c.lapses,
                    learningStepIndex = c.learningStepIndex,
                    lastReviewAt = c.lastReviewAt,
                    flag = c.flag
                )
            },
            reviewLogs = logs.map { l ->
                BackupReviewLog(
                    id = l.id,
                    cardId = l.cardId,
                    rating = l.rating,
                    stateBefore = l.stateBefore,
                    stateAfter = l.stateAfter,
                    durationMs = l.durationMs,
                    reviewedAt = l.reviewedAt
                )
            }
        )
        return json.encodeToString(payload)
    }

    suspend fun importBackupJson(jsonText: String): Int {
        val payload = json.decodeFromString<BackupPayload>(jsonText)
        require(payload.decks.isNotEmpty()) { "File backup không có dữ liệu bộ thẻ hợp lệ" }
        val now = System.currentTimeMillis()
        var restoredCards = 0

        db.withTransaction {
            reviewLogDao.deleteAll()
            cardDao.deleteAll()
            noteDao.deleteAll()
            deckDao.deleteAll()

            val deckIdMap = mutableMapOf<Long, Long>()
            val existingByFull = mutableMapOf<String, DeckEntity>()
            val sortedDecks = payload.decks.sortedBy {
                (it.fullName.ifBlank { it.name }).split("::").size
            }
            for (d in sortedDecks) {
                val full = d.fullName.ifBlank { d.name }.trim().ifBlank { "Mặc định" }
                val existing = existingByFull[full]
                if (existing != null) {
                    deckIdMap[d.id] = existing.id
                    continue
                }
                val name = d.name.ifBlank { full.substringAfterLast("::") }.trim()
                val mappedParent = d.parentId?.let { deckIdMap[it] }
                    ?: full.substringBeforeLast("::", "").takeIf { it.isNotEmpty() }?.let { existingByFull[it]?.id }
                val newId = deckDao.insert(
                    DeckEntity(
                        parentId = mappedParent,
                        optionsId = 1L,
                        name = name,
                        fullName = full,
                        createdAt = if (d.createdAt > 0L) d.createdAt else now
                    )
                )
                deckIdMap[d.id] = newId
                existingByFull[full] = DeckEntity(
                    id = newId,
                    parentId = mappedParent,
                    optionsId = 1L,
                    name = name,
                    fullName = full,
                    createdAt = if (d.createdAt > 0L) d.createdAt else now
                )
            }
            val fallbackDeckId = deckIdMap.values.first()

            val noteIdMap = mutableMapOf<Long, Long>()
            for (n in payload.notes) {
                val typeId = when (n.noteType.lowercase()) {
                    "reversed" -> 2L
                    "cloze" -> 3L
                    else -> if (ClozeParser.hasCloze(n.front)) 3L else 1L
                }
                val newNoteId = noteDao.insert(
                    NoteEntity(
                        noteTypeId = typeId,
                        front = n.front,
                        back = n.back,
                        frontImage = n.frontImage,
                        backImage = n.backImage,
                        tags = n.tags.joinToString(","),
                        createdAt = if (n.createdAt > 0L) n.createdAt else now,
                        updatedAt = if (n.updatedAt > 0L) n.updatedAt else now
                    )
                )
                noteIdMap[n.id] = newNoteId
            }

            val cardIdMap = mutableMapOf<Long, Long>()
            if (payload.cards.isNotEmpty()) {
                for (c in payload.cards) {
                    val mappedNoteId = noteIdMap[c.noteId] ?: continue
                    val mappedDeckId = deckIdMap[c.deckId] ?: fallbackDeckId
                    val newCardId = cardDao.insert(
                        CardEntity(
                            noteId = mappedNoteId,
                            deckId = mappedDeckId,
                            templateOrdinal = c.templateOrdinal,
                            state = c.state,
                            queue = c.queue,
                            dueAt = if (c.dueAt > 0L) c.dueAt else now,
                            stability = c.stability,
                            difficulty = c.difficulty,
                            elapsedDays = c.elapsedDays,
                            scheduledDays = c.scheduledDays,
                            reps = c.reps,
                            lapses = c.lapses,
                            learningStepIndex = c.learningStepIndex,
                            lastReviewAt = c.lastReviewAt,
                            flag = c.flag
                        )
                    )
                    cardIdMap[c.id] = newCardId
                    restoredCards++
                }
            } else {
                // Fallback if backup has notes without cards array
                for ((_, mappedNoteId) in noteIdMap) {
                    cardDao.insert(CardEntity(noteId = mappedNoteId, deckId = fallbackDeckId, dueAt = now))
                    restoredCards++
                }
            }

            for (l in payload.reviewLogs) {
                val mappedCardId = cardIdMap[l.cardId] ?: continue
                reviewLogDao.insert(
                    ReviewLogEntity(
                        cardId = mappedCardId,
                        rating = l.rating,
                        stateBefore = l.stateBefore,
                        stateAfter = l.stateAfter,
                        stabilityBefore = 0.0,
                        difficultyBefore = 0.0,
                        scheduledDays = 0,
                        elapsedDays = 0,
                        durationMs = l.durationMs,
                        reviewedAt = if (l.reviewedAt > 0L) l.reviewedAt else now
                    )
                )
            }
        }
        return restoredCards
    }

    suspend fun importCsvIntoDeck(
        deckId: Long,
        csvContent: String,
        isReversed: Boolean = false
    ): CsvImportResult {
        val rows = CsvParser.parse(csvContent)
        if (rows.isEmpty()) return CsvImportResult(importedCount = 0, skippedCount = 0)

        val now = System.currentTimeMillis()
        var totalCardsInserted = 0

        db.withTransaction {
            val existingDecks = deckDao.getAll().associateBy { it.fullName }.toMutableMap()
            rows.forEach { row ->
                val targetDeckId = if (row.deck.isNotBlank()) {
                    ensureDeckPath(row.deck, existingDecks, now)
                } else {
                    deckId
                }
                val isClozeRow = ClozeParser.hasCloze(row.front)
                val rowNoteTypeId = when {
                    isClozeRow -> 3L
                    isReversed -> 2L
                    else -> 1L
                }
                val noteId = noteDao.insert(
                    NoteEntity(
                        noteTypeId = rowNoteTypeId,
                        front = row.front,
                        back = row.back,
                        frontImage = row.frontImage,
                        backImage = row.backImage,
                        tags = row.tags.joinToString(","),
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (isClozeRow) {
                    val clozeNumbers = ClozeParser.extractClozeNumbers(row.front).ifEmpty { listOf(1) }
                    clozeNumbers.forEach { num ->
                        cardDao.insert(
                            CardEntity(
                                noteId = noteId,
                                deckId = targetDeckId,
                                templateOrdinal = num - 1,
                                dueAt = now
                            )
                        )
                        totalCardsInserted++
                    }
                } else {
                    cardDao.insert(
                        CardEntity(
                            noteId = noteId,
                            deckId = targetDeckId,
                            templateOrdinal = 0,
                            dueAt = now
                        )
                    )
                    totalCardsInserted++
                    if (isReversed) {
                        cardDao.insert(
                            CardEntity(
                                noteId = noteId,
                                deckId = targetDeckId,
                                templateOrdinal = 1,
                                dueAt = now
                            )
                        )
                        totalCardsInserted++
                    }
                }
            }
        }
        return CsvImportResult(importedCount = totalCardsInserted, skippedCount = 0)
    }

    suspend fun importZipDeckPack(uri: Uri, rootDeckName: String): ZipImportSummary {
        val entries = mutableListOf<Pair<String, String>>()
        context.contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(raw).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && !entry.name.startsWith("__MACOSX/")) {
                        val fileName = File(entry.name).name
                        val ext = fileName.substringAfterLast('.', "").lowercase()
                        if (ext in setOf("csv", "tsv", "txt") && !fileName.equals("readme.txt", ignoreCase = true)) {
                            val text = zip.bufferedReader(Charsets.UTF_8).readText()
                            entries.add(entry.name to text)
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: error("Không thể mở file .zip")

        if (entries.isEmpty()) return ZipImportSummary(importedCards = 0, importedSubdecks = 0)
        entries.sortBy { it.first.lowercase() }

        val cleanRoot = rootDeckName.trim().ifBlank { "Bộ thẻ ZIP" }
        val now = System.currentTimeMillis()
        var totalCards = 0
        var subdeckCount = 0

        db.withTransaction {
            val existingDecks = deckDao.getAll().associateBy { it.fullName }.toMutableMap()
            ensureDeckPath(cleanRoot, existingDecks, now)

            entries.forEach { (entryPath, content) ->
                val rows = CsvParser.parse(content)
                if (rows.isEmpty()) return@forEach

                val subName = File(entryPath).name
                    .substringBeforeLast('.')
                    .replace('_', ' ')
                    .replace('-', ' ')
                    .trim()
                    .replaceFirstChar { it.uppercase() }
                val defaultFullPath = "$cleanRoot::$subName"
                subdeckCount++

                rows.forEach { row ->
                    val targetPath = if (row.deck.isNotBlank()) row.deck else defaultFullPath
                    val targetDeckId = ensureDeckPath(targetPath, existingDecks, now)
                    val isClozeRow = ClozeParser.hasCloze(row.front)
                    val noteId = noteDao.insert(
                        NoteEntity(
                            noteTypeId = if (isClozeRow) 3L else 1L,
                            front = row.front,
                            back = row.back,
                            frontImage = row.frontImage,
                            backImage = row.backImage,
                            tags = row.tags.joinToString(","),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                    if (isClozeRow) {
                        val clozeNumbers = ClozeParser.extractClozeNumbers(row.front).ifEmpty { listOf(1) }
                        clozeNumbers.forEach { num ->
                            cardDao.insert(
                                CardEntity(
                                    noteId = noteId,
                                    deckId = targetDeckId,
                                    templateOrdinal = num - 1,
                                    dueAt = now
                                )
                            )
                            totalCards++
                        }
                    } else {
                        cardDao.insert(
                            CardEntity(
                                noteId = noteId,
                                deckId = targetDeckId,
                                templateOrdinal = 0,
                                dueAt = now
                            )
                        )
                        totalCards++
                    }
                }
            }
        }
        return ZipImportSummary(importedCards = totalCards, importedSubdecks = subdeckCount)
    }

    private suspend fun ensureDeckPath(
        fullDeckName: String,
        existingDecks: MutableMap<String, DeckEntity>,
        now: Long
    ): Long {
        val parts = fullDeckName.split("::").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return existingDecks.values.firstOrNull()?.id ?: 1L

        var parentId: Long? = null
        var currentPath = ""
        var lastId = 1L

        for (part in parts) {
            currentPath = if (currentPath.isEmpty()) part else "$currentPath::$part"
            val existing = existingDecks[currentPath]
            if (existing != null) {
                parentId = existing.id
                lastId = existing.id
            } else {
                val newId = deckDao.insert(
                    DeckEntity(
                        parentId = parentId,
                        optionsId = 1L,
                        name = part,
                        fullName = currentPath,
                        createdAt = now
                    )
                )
                existingDecks[currentPath] = DeckEntity(
                    id = newId,
                    parentId = parentId,
                    optionsId = 1L,
                    name = part,
                    fullName = currentPath,
                    createdAt = now
                )
                parentId = newId
                lastId = newId
            }
        }
        return lastId
    }

    suspend fun exportDeckToCsv(deckId: Long): String {
        val allDecks = deckDao.getAll()
        val subtreeIds = collectSubtreeIds(deckId, allDecks)
        val noteIds = cardDao.getAll()
            .filter { it.deckId in subtreeIds }
            .map { it.noteId }
            .distinct()
            .toSet()

        val rows = noteDao.getAll()
            .filter { it.id in noteIds }
            .map { note ->
                CsvCardRow(
                    front = note.front,
                    back = note.back,
                    tags = note.tags.split(",").filter { it.isNotBlank() },
                    frontImage = note.frontImage,
                    backImage = note.backImage
                )
            }
        return CsvParser.export(rows)
    }

    suspend fun importApkg(uri: Uri, fallbackDeckName: String = "Anki Import"): ApkgImportSummary {
        val parsed = apkgImporter.parseApkg(uri, fallbackDeckName)
        if (parsed.notes.isEmpty()) {
            return ApkgImportSummary(importedCards = 0, importedDecks = 0, importedImages = parsed.mediaFilesImported)
        }

        val now = System.currentTimeMillis()
        val createdDecks = mutableSetOf<String>()

        db.withTransaction {
            val existingDecks = deckDao.getAll().associateBy { it.fullName }.toMutableMap()

            suspend fun ensureDeckHierarchy(fullDeckName: String): Long {
                val parts = fullDeckName.split("::").map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.isEmpty()) return ensureDeckHierarchy(fallbackDeckName)

                var parentId: Long? = null
                var currentPath = ""
                var lastId = 1L

                for (part in parts) {
                    currentPath = if (currentPath.isEmpty()) part else "$currentPath::$part"
                    val existing = existingDecks[currentPath]
                    if (existing != null) {
                        parentId = existing.id
                        lastId = existing.id
                    } else {
                        val newId = deckDao.insert(
                            DeckEntity(
                                parentId = parentId,
                                optionsId = 1L,
                                name = part,
                                fullName = currentPath,
                                createdAt = now
                            )
                        )
                        val created = DeckEntity(
                            id = newId,
                            parentId = parentId,
                            optionsId = 1L,
                            name = part,
                            fullName = currentPath,
                            createdAt = now
                        )
                        existingDecks[currentPath] = created
                        createdDecks.add(currentPath)
                        parentId = newId
                        lastId = newId
                    }
                }
                return lastId
            }

            var cardsCreated = 0
            for (item in parsed.notes) {
                val targetDeckId = ensureDeckHierarchy(item.deckName)
                val isCloze = ClozeParser.hasCloze(item.front)
                val noteId = noteDao.insert(
                    NoteEntity(
                        noteTypeId = if (isCloze) 3L else 1L,
                        front = item.front,
                        back = item.back,
                        frontImage = item.frontImage,
                        backImage = item.backImage,
                        tags = item.tags.joinToString(","),
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (isCloze) {
                    val clozeNumbers = ClozeParser.extractClozeNumbers(item.front).ifEmpty { listOf(1) }
                    clozeNumbers.forEach { num ->
                        cardDao.insert(
                            CardEntity(
                                noteId = noteId,
                                deckId = targetDeckId,
                                templateOrdinal = num - 1,
                                dueAt = now
                            )
                        )
                        cardsCreated++
                    }
                } else {
                    cardDao.insert(
                        CardEntity(
                            noteId = noteId,
                            deckId = targetDeckId,
                            templateOrdinal = 0,
                            dueAt = now
                        )
                    )
                    cardsCreated++
                }
            }
            cardsCreated
        }.let { totalCards ->
            return ApkgImportSummary(
                importedCards = totalCards,
                importedDecks = createdDecks.size,
                importedImages = parsed.mediaFilesImported
            )
        }
    }

    private suspend fun toStudyCard(card: CardEntity, allDecks: List<DeckEntity>): StudyCard? {
        val note = noteDao.getById(card.noteId) ?: return null
        val deck = allDecks.firstOrNull { it.id == card.deckId }
        val isCloze = note.noteTypeId == 3L
        return StudyCard(
            card = card.toDomain(),
            note = note.toDomain(),
            deckName = deck?.name ?: "Bộ thẻ",
            isReversedCard = !isCloze && card.templateOrdinal == 1,
            isClozeCard = isCloze
        )
    }

    private fun collectSubtreeIds(rootId: Long, allDecks: List<DeckEntity>): List<Long> {
        val result = mutableListOf(rootId)
        val children = allDecks.filter { it.parentId == rootId }
        children.forEach { child ->
            result.addAll(collectSubtreeIds(child.id, allDecks))
        }
        return result
    }

    private fun startOfTodayMillis(): Long {
        val zone = ZoneId.systemDefault()
        return LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
    }
}

private fun DeckEntity.toDomain() = Deck(
    id = id,
    parentId = parentId,
    optionsId = optionsId,
    name = name,
    fullName = fullName,
    createdAt = createdAt
)

private fun DeckOptionsEntity.toDomain() = DeckOptions(
    id = id,
    name = name,
    newCardsPerDay = newCardsPerDay,
    maxReviewsPerDay = maxReviewsPerDay,
    learningStepsMinutes = learningSteps.split(",").mapNotNull { it.trim().toIntOrNull() }.ifEmpty { listOf(1, 10) },
    relearningStepsMinutes = relearningSteps.split(",").mapNotNull { it.trim().toIntOrNull() }.ifEmpty { listOf(10) },
    desiredRetention = desiredRetention,
    maximumIntervalDays = maximumIntervalDays
)

private fun DeckOptions.toFsrsParameters() = FsrsParameters(
    desiredRetention = desiredRetention.coerceIn(0.7, 0.99),
    maximumIntervalDays = maximumIntervalDays,
    learningStepsMinutes = learningStepsMinutes,
    relearningStepsMinutes = relearningStepsMinutes
)

private fun NoteEntity.toDomain() = Note(
    id = id,
    noteTypeId = noteTypeId,
    front = front,
    back = back,
    frontImage = frontImage,
    backImage = backImage,
    tags = tags.split(",").filter { it.isNotBlank() },
    createdAt = createdAt,
    updatedAt = updatedAt
)

private fun CardEntity.toDomain() = Card(
    id = id,
    noteId = noteId,
    deckId = deckId,
    templateOrdinal = templateOrdinal,
    state = CardState.fromValue(state),
    queue = CardQueue.fromValue(queue),
    dueAt = dueAt,
    stability = stability,
    difficulty = difficulty,
    elapsedDays = elapsedDays,
    scheduledDays = scheduledDays,
    reps = reps,
    lapses = lapses,
    learningStepIndex = learningStepIndex,
    lastReviewAt = lastReviewAt,
    flag = flag
)
