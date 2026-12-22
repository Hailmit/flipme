package com.flipme.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "deck_options")
data class DeckOptionsEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "new_cards_per_day") val newCardsPerDay: Int = 20,
    @ColumnInfo(name = "max_reviews_per_day") val maxReviewsPerDay: Int = 200,
    @ColumnInfo(name = "learning_steps") val learningSteps: String = "1,10",
    @ColumnInfo(name = "relearning_steps") val relearningSteps: String = "10",
    @ColumnInfo(name = "desired_retention") val desiredRetention: Double = 0.9,
    @ColumnInfo(name = "maximum_interval_days") val maximumIntervalDays: Int = 36500,
    @ColumnInfo(name = "fsrs_weights_json") val fsrsWeightsJson: String = ""
)

@Entity(
    tableName = "decks",
    foreignKeys = [
        ForeignKey(
            entity = DeckOptionsEntity::class,
            parentColumns = ["id"],
            childColumns = ["options_id"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["options_id"]),
        Index(value = ["parent_id"]),
        Index(value = ["full_name"], unique = true)
    ]
)
data class DeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "parent_id") val parentId: Long? = null,
    @ColumnInfo(name = "options_id") val optionsId: Long = 1L,
    val name: String,
    @ColumnInfo(name = "full_name") val fullName: String,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(tableName = "note_types")
data class NoteTypeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "fields_json") val fieldsJson: String,
    @ColumnInfo(name = "is_reversed") val isReversed: Boolean = false
)

@Entity(
    tableName = "notes",
    foreignKeys = [
        ForeignKey(
            entity = NoteTypeEntity::class,
            parentColumns = ["id"],
            childColumns = ["note_type_id"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["note_type_id"])]
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "note_type_id") val noteTypeId: Long,
    val front: String,
    val back: String,
    @ColumnInfo(name = "front_image") val frontImage: String = "",
    @ColumnInfo(name = "back_image") val backImage: String = "",
    val tags: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "cards",
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["note_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = DeckEntity::class,
            parentColumns = ["id"],
            childColumns = ["deck_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["note_id"]),
        Index(value = ["deck_id", "queue", "state", "due_at"])
    ]
)
data class CardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "note_id") val noteId: Long,
    @ColumnInfo(name = "deck_id") val deckId: Long,
    @ColumnInfo(name = "template_ordinal") val templateOrdinal: Int = 0,
    val state: Int = 0,
    val queue: Int = 0,
    @ColumnInfo(name = "due_at") val dueAt: Long,
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    @ColumnInfo(name = "elapsed_days") val elapsedDays: Int = 0,
    @ColumnInfo(name = "scheduled_days") val scheduledDays: Int = 0,
    val reps: Int = 0,
    val lapses: Int = 0,
    @ColumnInfo(name = "learning_step_index") val learningStepIndex: Int = 0,
    @ColumnInfo(name = "last_review_at") val lastReviewAt: Long? = null,
    val flag: Int = 0
)

@Entity(
    tableName = "review_logs",
    foreignKeys = [
        ForeignKey(
            entity = CardEntity::class,
            parentColumns = ["id"],
            childColumns = ["card_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["card_id"]),
        Index(value = ["reviewed_at"])
    ]
)
data class ReviewLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "card_id") val cardId: Long,
    val rating: Int,
    @ColumnInfo(name = "state_before") val stateBefore: Int,
    @ColumnInfo(name = "state_after") val stateAfter: Int,
    @ColumnInfo(name = "stability_before") val stabilityBefore: Double,
    @ColumnInfo(name = "difficulty_before") val difficultyBefore: Double,
    @ColumnInfo(name = "scheduled_days") val scheduledDays: Int,
    @ColumnInfo(name = "elapsed_days") val elapsedDays: Int,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "reviewed_at") val reviewedAt: Long
)
