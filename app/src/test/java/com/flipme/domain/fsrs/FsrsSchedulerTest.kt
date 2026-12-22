package com.flipme.domain.fsrs

import com.flipme.domain.model.Card
import com.flipme.domain.model.CardQueue
import com.flipme.domain.model.CardState
import com.flipme.domain.model.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FsrsSchedulerTest {

    private val scheduler = FsrsScheduler()
    private val now = 1_700_000_000_000L
    private val dayMs = 24L * 60L * 60_000L

    private fun newCard() = Card(
        id = 1L,
        noteId = 1L,
        deckId = 1L,
        templateOrdinal = 0,
        state = CardState.NEW,
        queue = CardQueue.NORMAL,
        dueAt = now,
        stability = 0.0,
        difficulty = 0.0,
        elapsedDays = 0,
        scheduledDays = 0,
        reps = 0,
        lapses = 0,
        learningStepIndex = 0,
        lastReviewAt = null,
        flag = 0
    )

    @Test
    fun `new card previews produce monotonic intervals across ratings`() {
        val previews = scheduler.previewAll(newCard(), now)

        val again = previews.getValue(Rating.AGAIN)
        val hard = previews.getValue(Rating.HARD)
        val good = previews.getValue(Rating.GOOD)
        val easy = previews.getValue(Rating.EASY)

        assertEquals(CardState.LEARNING, again.nextState)
        assertEquals("1m", again.displayInterval)

        assertEquals(CardState.LEARNING, hard.nextState)
        assertTrue(hard.nextDueAt > again.nextDueAt)

        assertEquals(CardState.LEARNING, good.nextState)
        assertEquals("10m", good.displayInterval)

        assertEquals(CardState.REVIEW, easy.nextState)
        assertTrue(easy.scheduledDays >= 1)
        assertTrue(easy.nextDueAt > good.nextDueAt)
    }

    @Test
    fun `learning card graduates to review on final good step`() {
        val firstGood = scheduler.schedule(newCard(), Rating.GOOD, now)
        val learningCard = newCard().copy(
            state = firstGood.nextState,
            stability = firstGood.nextStability,
            difficulty = firstGood.nextDifficulty,
            learningStepIndex = firstGood.nextLearningStepIndex,
            reps = firstGood.nextReps,
            lastReviewAt = now
        )

        val secondGood = scheduler.schedule(learningCard, Rating.GOOD, now + 10 * 60_000L)
        assertEquals(CardState.REVIEW, secondGood.nextState)
        assertTrue(secondGood.scheduledDays >= 1)
    }

    @Test
    fun `review card increases stability on good and lapses on again`() {
        val reviewCard = newCard().copy(
            state = CardState.REVIEW,
            stability = 5.0,
            difficulty = 5.0,
            scheduledDays = 5,
            reps = 3,
            lapses = 0,
            lastReviewAt = now - 5 * dayMs
        )

        val good = scheduler.schedule(reviewCard, Rating.GOOD, now)
        assertEquals(CardState.REVIEW, good.nextState)
        assertTrue("Stability should increase on recall", good.nextStability > reviewCard.stability)
        assertTrue("Scheduled days should grow", good.scheduledDays > reviewCard.scheduledDays)

        val again = scheduler.schedule(reviewCard, Rating.AGAIN, now)
        assertEquals(CardState.RELEARNING, again.nextState)
        assertEquals(1, again.nextLapses)
        assertTrue("Stability should decrease on lapse", again.nextStability < reviewCard.stability)
        assertTrue("Difficulty should increase on lapse", again.nextDifficulty >= reviewCard.difficulty)
    }

    @Test
    fun `review card intervals strictly increase from hard to good to easy`() {
        val reviewCard = newCard().copy(
            state = CardState.REVIEW,
            stability = 10.0,
            difficulty = 5.0,
            scheduledDays = 10,
            reps = 4,
            lapses = 0,
            lastReviewAt = now - 10 * dayMs
        )

        val previews = scheduler.previewAll(reviewCard, now)
        val hardDays = previews.getValue(Rating.HARD).scheduledDays
        val goodDays = previews.getValue(Rating.GOOD).scheduledDays
        val easyDays = previews.getValue(Rating.EASY).scheduledDays

        assertTrue("Hard ($hardDays) < Good ($goodDays)", hardDays < goodDays)
        assertTrue("Good ($goodDays) < Easy ($easyDays)", goodDays < easyDays)
    }

    @Test
    fun `interval formatter formats minutes hours days months and years`() {
        assertEquals("<1m", IntervalFormatter.formatDurationMillis(20_000L))
        assertEquals("1m", IntervalFormatter.formatDurationMillis(60_000L))
        assertEquals("10m", IntervalFormatter.formatDurationMillis(10 * 60_000L))
        assertEquals("2h", IntervalFormatter.formatDurationMillis(2 * 3_600_000L))
        assertEquals("7d", IntervalFormatter.formatDays(7))
        assertEquals("1.5mo", IntervalFormatter.formatDays(45))
        assertEquals("1.5y", IntervalFormatter.formatDays(548))
    }
}
