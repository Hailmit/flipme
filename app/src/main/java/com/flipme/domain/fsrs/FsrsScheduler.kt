package com.flipme.domain.fsrs

import com.flipme.domain.model.Card
import com.flipme.domain.model.CardState
import com.flipme.domain.model.Rating
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class SchedulingPreview(
    val rating: Rating,
    val nextState: CardState,
    val nextDueAt: Long,
    val nextStability: Double,
    val nextDifficulty: Double,
    val elapsedDays: Int,
    val scheduledDays: Int,
    val nextLearningStepIndex: Int,
    val nextReps: Int,
    val nextLapses: Int,
    val displayInterval: String
)

/**
 * Pure-Kotlin FSRS-5 scheduler supporting intraday learning/relearning steps
 * and long-term FSRS memory state transitions.
 */
class FsrsScheduler {

    fun previewAll(
        card: Card,
        nowMillis: Long,
        params: FsrsParameters = FsrsParameters()
    ): Map<Rating, SchedulingPreview> = Rating.entries.associateWith { rating ->
        schedule(card, rating, nowMillis, params)
    }

    fun schedule(
        card: Card,
        rating: Rating,
        nowMillis: Long,
        params: FsrsParameters = FsrsParameters()
    ): SchedulingPreview {
        val elapsedDays = if (card.lastReviewAt != null && card.state != CardState.NEW) {
            max(0, ((nowMillis - card.lastReviewAt) / DAY_MS).toInt())
        } else {
            0
        }

        return when (card.state) {
            CardState.NEW -> scheduleNew(card, rating, nowMillis, params)
            CardState.LEARNING -> scheduleLearning(card, rating, nowMillis, elapsedDays, params, isRelearning = false)
            CardState.RELEARNING -> scheduleLearning(card, rating, nowMillis, elapsedDays, params, isRelearning = true)
            CardState.REVIEW -> scheduleReview(card, rating, nowMillis, elapsedDays, params)
        }
    }

    private fun scheduleNew(
        card: Card,
        rating: Rating,
        nowMillis: Long,
        params: FsrsParameters
    ): SchedulingPreview {
        val s0 = initStability(rating, params.weights)
        val d0 = initDifficulty(rating, params.weights)
        val steps = params.learningStepsMinutes

        return when (rating) {
            Rating.AGAIN -> {
                val delayMs = (steps.firstOrNull() ?: 1) * MINUTE_MS
                SchedulingPreview(
                    rating = rating,
                    nextState = CardState.LEARNING,
                    nextDueAt = nowMillis + delayMs,
                    nextStability = s0,
                    nextDifficulty = d0,
                    elapsedDays = 0,
                    scheduledDays = 0,
                    nextLearningStepIndex = 0,
                    nextReps = card.reps + 1,
                    nextLapses = card.lapses,
                    displayInterval = IntervalFormatter.formatDurationMillis(delayMs)
                )
            }

            Rating.HARD -> {
                val hardMinutes = when {
                    steps.isEmpty() -> 5
                    steps.size == 1 -> max(1, (steps[0] * 1.5).roundToInt())
                    else -> ((steps[0] + steps[1]) / 2.0).roundToInt().coerceAtLeast(1)
                }
                val delayMs = hardMinutes * MINUTE_MS
                SchedulingPreview(
                    rating = rating,
                    nextState = CardState.LEARNING,
                    nextDueAt = nowMillis + delayMs,
                    nextStability = s0,
                    nextDifficulty = d0,
                    elapsedDays = 0,
                    scheduledDays = 0,
                    nextLearningStepIndex = 0,
                    nextReps = card.reps + 1,
                    nextLapses = card.lapses,
                    displayInterval = IntervalFormatter.formatDurationMillis(delayMs)
                )
            }

            Rating.GOOD -> {
                if (steps.size >= 2) {
                    val delayMs = steps[1] * MINUTE_MS
                    SchedulingPreview(
                        rating = rating,
                        nextState = CardState.LEARNING,
                        nextDueAt = nowMillis + delayMs,
                        nextStability = s0,
                        nextDifficulty = d0,
                        elapsedDays = 0,
                        scheduledDays = 0,
                        nextLearningStepIndex = 1,
                        nextReps = card.reps + 1,
                        nextLapses = card.lapses,
                        displayInterval = IntervalFormatter.formatDurationMillis(delayMs)
                    )
                } else {
                    val intervalDays = nextInterval(s0, params)
                    SchedulingPreview(
                        rating = rating,
                        nextState = CardState.REVIEW,
                        nextDueAt = nowMillis + intervalDays * DAY_MS,
                        nextStability = s0,
                        nextDifficulty = d0,
                        elapsedDays = 0,
                        scheduledDays = intervalDays,
                        nextLearningStepIndex = 0,
                        nextReps = card.reps + 1,
                        nextLapses = card.lapses,
                        displayInterval = IntervalFormatter.formatDays(intervalDays)
                    )
                }
            }

            Rating.EASY -> {
                val intervalDays = nextInterval(s0, params)
                SchedulingPreview(
                    rating = rating,
                    nextState = CardState.REVIEW,
                    nextDueAt = nowMillis + intervalDays * DAY_MS,
                    nextStability = s0,
                    nextDifficulty = d0,
                    elapsedDays = 0,
                    scheduledDays = intervalDays,
                    nextLearningStepIndex = 0,
                    nextReps = card.reps + 1,
                    nextLapses = card.lapses,
                    displayInterval = IntervalFormatter.formatDays(intervalDays)
                )
            }
        }
    }

    private fun scheduleLearning(
        card: Card,
        rating: Rating,
        nowMillis: Long,
        elapsedDays: Int,
        params: FsrsParameters,
        isRelearning: Boolean
    ): SchedulingPreview {
        val steps = if (isRelearning) params.relearningStepsMinutes else params.learningStepsMinutes
        val currentStability = if (card.stability > 0.0) card.stability else initStability(rating, params.weights)
        val currentDifficulty = if (card.difficulty > 0.0) card.difficulty else initDifficulty(rating, params.weights)

        val nextD = nextDifficulty(currentDifficulty, rating, params.weights)
        val nextS = if (elapsedDays == 0) {
            shortTermStability(currentStability, rating, params.weights)
        } else {
            val r = forgettingCurve(elapsedDays, currentStability)
            if (rating == Rating.AGAIN) {
                nextForgetStability(nextD, currentStability, r, params.weights)
            } else {
                nextRecallStability(nextD, currentStability, r, rating, params.weights)
            }
        }

        val currentState = if (isRelearning) CardState.RELEARNING else CardState.LEARNING

        return when (rating) {
            Rating.AGAIN -> {
                val delayMs = (steps.firstOrNull() ?: 1) * MINUTE_MS
                SchedulingPreview(
                    rating = rating,
                    nextState = currentState,
                    nextDueAt = nowMillis + delayMs,
                    nextStability = nextS,
                    nextDifficulty = nextD,
                    elapsedDays = elapsedDays,
                    scheduledDays = 0,
                    nextLearningStepIndex = 0,
                    nextReps = card.reps + 1,
                    nextLapses = card.lapses,
                    displayInterval = IntervalFormatter.formatDurationMillis(delayMs)
                )
            }

            Rating.HARD -> {
                val stepIdx = card.learningStepIndex.coerceIn(0, max(0, steps.lastIndex))
                val delayMinutes = steps.getOrElse(stepIdx) { 5 }
                val delayMs = delayMinutes * MINUTE_MS
                SchedulingPreview(
                    rating = rating,
                    nextState = currentState,
                    nextDueAt = nowMillis + delayMs,
                    nextStability = nextS,
                    nextDifficulty = nextD,
                    elapsedDays = elapsedDays,
                    scheduledDays = 0,
                    nextLearningStepIndex = stepIdx,
                    nextReps = card.reps + 1,
                    nextLapses = card.lapses,
                    displayInterval = IntervalFormatter.formatDurationMillis(delayMs)
                )
            }

            Rating.GOOD -> {
                val nextStepIdx = card.learningStepIndex + 1
                if (nextStepIdx < steps.size) {
                    val delayMs = steps[nextStepIdx] * MINUTE_MS
                    SchedulingPreview(
                        rating = rating,
                        nextState = currentState,
                        nextDueAt = nowMillis + delayMs,
                        nextStability = nextS,
                        nextDifficulty = nextD,
                        elapsedDays = elapsedDays,
                        scheduledDays = 0,
                        nextLearningStepIndex = nextStepIdx,
                        nextReps = card.reps + 1,
                        nextLapses = card.lapses,
                        displayInterval = IntervalFormatter.formatDurationMillis(delayMs)
                    )
                } else {
                    val intervalDays = nextInterval(nextS, params)
                    SchedulingPreview(
                        rating = rating,
                        nextState = CardState.REVIEW,
                        nextDueAt = nowMillis + intervalDays * DAY_MS,
                        nextStability = nextS,
                        nextDifficulty = nextD,
                        elapsedDays = elapsedDays,
                        scheduledDays = intervalDays,
                        nextLearningStepIndex = 0,
                        nextReps = card.reps + 1,
                        nextLapses = card.lapses,
                        displayInterval = IntervalFormatter.formatDays(intervalDays)
                    )
                }
            }

            Rating.EASY -> {
                val goodInterval = nextInterval(nextS, params)
                val easyInterval = max(goodInterval + 1, nextInterval(nextS, params))
                SchedulingPreview(
                    rating = rating,
                    nextState = CardState.REVIEW,
                    nextDueAt = nowMillis + easyInterval * DAY_MS,
                    nextStability = nextS,
                    nextDifficulty = nextD,
                    elapsedDays = elapsedDays,
                    scheduledDays = easyInterval,
                    nextLearningStepIndex = 0,
                    nextReps = card.reps + 1,
                    nextLapses = card.lapses,
                    displayInterval = IntervalFormatter.formatDays(easyInterval)
                )
            }
        }
    }

    private fun scheduleReview(
        card: Card,
        rating: Rating,
        nowMillis: Long,
        elapsedDays: Int,
        params: FsrsParameters
    ): SchedulingPreview {
        val s = max(0.1, card.stability)
        val d = card.difficulty.coerceIn(1.0, 10.0)
        val r = forgettingCurve(elapsedDays, s)
        val nextD = nextDifficulty(d, rating, params.weights)

        if (rating == Rating.AGAIN) {
            val nextS = nextForgetStability(nextD, s, r, params.weights)
            val relearnSteps = params.relearningStepsMinutes
            return if (relearnSteps.isNotEmpty()) {
                val delayMs = relearnSteps.first() * MINUTE_MS
                SchedulingPreview(
                    rating = rating,
                    nextState = CardState.RELEARNING,
                    nextDueAt = nowMillis + delayMs,
                    nextStability = nextS,
                    nextDifficulty = nextD,
                    elapsedDays = elapsedDays,
                    scheduledDays = 0,
                    nextLearningStepIndex = 0,
                    nextReps = card.reps + 1,
                    nextLapses = card.lapses + 1,
                    displayInterval = IntervalFormatter.formatDurationMillis(delayMs)
                )
            } else {
                val intervalDays = nextInterval(nextS, params)
                SchedulingPreview(
                    rating = rating,
                    nextState = CardState.REVIEW,
                    nextDueAt = nowMillis + intervalDays * DAY_MS,
                    nextStability = nextS,
                    nextDifficulty = nextD,
                    elapsedDays = elapsedDays,
                    scheduledDays = intervalDays,
                    nextLearningStepIndex = 0,
                    nextReps = card.reps + 1,
                    nextLapses = card.lapses + 1,
                    displayInterval = IntervalFormatter.formatDays(intervalDays)
                )
            }
        }

        val hardS = nextRecallStability(nextD, s, r, Rating.HARD, params.weights)
        val goodS = nextRecallStability(nextD, s, r, Rating.GOOD, params.weights)
        val easyS = nextRecallStability(nextD, s, r, Rating.EASY, params.weights)

        var hardInterval = nextInterval(hardS, params)
        var goodInterval = nextInterval(goodS, params)
        hardInterval = min(hardInterval, goodInterval)
        goodInterval = max(goodInterval, hardInterval + 1)
        val easyInterval = max(nextInterval(easyS, params), goodInterval + 1)

        val (finalS, finalInterval) = when (rating) {
            Rating.HARD -> hardS to hardInterval
            Rating.GOOD -> goodS to goodInterval
            Rating.EASY -> easyS to easyInterval
            Rating.AGAIN -> error("Handled above")
        }

        return SchedulingPreview(
            rating = rating,
            nextState = CardState.REVIEW,
            nextDueAt = nowMillis + finalInterval * DAY_MS,
            nextStability = finalS,
            nextDifficulty = nextD,
            elapsedDays = elapsedDays,
            scheduledDays = finalInterval,
            nextLearningStepIndex = 0,
            nextReps = card.reps + 1,
            nextLapses = card.lapses,
            displayInterval = IntervalFormatter.formatDays(finalInterval)
        )
    }

    internal fun initStability(rating: Rating, w: DoubleArray): Double =
        max(w[rating.value - 1], 0.1)

    internal fun initDifficulty(rating: Rating, w: DoubleArray): Double =
        constrainDifficulty(w[4] - exp(w[5] * (rating.value - 1)) + 1.0)

    internal fun nextDifficulty(d: Double, rating: Rating, w: DoubleArray): Double {
        val deltaD = -w[6] * (rating.value - 3)
        val nextD = d + linearDamping(deltaD, d)
        return constrainDifficulty(meanReversion(initDifficulty(Rating.EASY, w), nextD, w[7]))
    }

    internal fun forgettingCurve(elapsedDays: Int, stability: Double): Double =
        (1.0 + FsrsParameters.FACTOR * elapsedDays / max(stability, 0.1)).pow(FsrsParameters.DECAY)

    internal fun nextRecallStability(
        d: Double,
        s: Double,
        r: Double,
        rating: Rating,
        w: DoubleArray
    ): Double {
        val hardPenalty = if (rating == Rating.HARD) w[15] else 1.0
        val easyBonus = if (rating == Rating.EASY) w[16] else 1.0
        val factor = exp(w[8]) *
            (11.0 - d) *
            s.pow(-w[9]) *
            (exp((1.0 - r) * w[10]) - 1.0) *
            hardPenalty *
            easyBonus
        return max(0.1, s * (factor + 1.0))
    }

    internal fun nextForgetStability(
        d: Double,
        s: Double,
        r: Double,
        w: DoubleArray
    ): Double {
        val sMin = s / exp(w[17] * w[18])
        val nextS = w[11] *
            d.pow(-w[12]) *
            ((s + 1.0).pow(w[13]) - 1.0) *
            exp((1.0 - r) * w[14])
        return max(0.1, min(nextS, sMin))
    }

    internal fun shortTermStability(s: Double, rating: Rating, w: DoubleArray): Double =
        max(0.1, s * exp(w[17] * (rating.value - 3 + w[18])))

    internal fun nextInterval(stability: Double, params: FsrsParameters): Int {
        val rawInterval = stability / FsrsParameters.FACTOR *
            (params.desiredRetention.pow(1.0 / FsrsParameters.DECAY) - 1.0)
        return rawInterval.roundToInt().coerceIn(1, params.maximumIntervalDays)
    }

    private fun linearDamping(deltaD: Double, oldD: Double): Double =
        deltaD * (10.0 - oldD) / 9.0

    private fun meanReversion(init: Double, current: Double, weight: Double): Double =
        weight * init + (1.0 - weight) * current

    private fun constrainDifficulty(d: Double): Double = d.coerceIn(1.0, 10.0)

    companion object {
        private const val MINUTE_MS = 60_000L
        private const val DAY_MS = 24L * 60L * 60_000L
    }
}
