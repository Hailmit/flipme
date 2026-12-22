package com.flipme.domain.fsrs

/**
 * Default FSRS-5 parameters (19 weights) from the open-spaced-repetition specification.
 */
data class FsrsParameters(
    val weights: DoubleArray = DEFAULT_WEIGHTS_V5,
    val desiredRetention: Double = 0.9,
    val maximumIntervalDays: Int = 36500,
    val learningStepsMinutes: List<Int> = listOf(1, 10),
    val relearningStepsMinutes: List<Int> = listOf(10)
) {
    init {
        require(weights.size == 19) { "FSRS-5 requires exactly 19 weights, got ${weights.size}" }
        require(desiredRetention in 0.7..0.99) { "Desired retention must be in [0.7, 0.99]" }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FsrsParameters) return false
        return weights.contentEquals(other.weights) &&
            desiredRetention == other.desiredRetention &&
            maximumIntervalDays == other.maximumIntervalDays &&
            learningStepsMinutes == other.learningStepsMinutes &&
            relearningStepsMinutes == other.relearningStepsMinutes
    }

    override fun hashCode(): Int {
        var result = weights.contentHashCode()
        result = 31 * result + desiredRetention.hashCode()
        result = 31 * result + maximumIntervalDays
        result = 31 * result + learningStepsMinutes.hashCode()
        result = 31 * result + relearningStepsMinutes.hashCode()
        return result
    }

    companion object {
        const val DECAY: Double = -0.5
        const val FACTOR: Double = 19.0 / 81.0

        val DEFAULT_WEIGHTS_V5: DoubleArray = doubleArrayOf(
            0.40255, 1.18385, 3.173, 15.69105,
            7.1949, 0.5345, 1.4604, 0.0046,
            1.54575, 0.1192, 1.01925, 1.9395,
            0.11, 0.29605, 2.2698, 0.2315,
            2.9898, 0.51655, 0.6621
        )
    }
}
