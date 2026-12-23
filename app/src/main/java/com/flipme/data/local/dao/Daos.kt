package com.flipme.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.flipme.data.local.entity.CardEntity
import com.flipme.data.local.entity.DeckEntity
import com.flipme.data.local.entity.DeckOptionsEntity
import com.flipme.data.local.entity.NoteEntity
import com.flipme.data.local.entity.NoteTypeEntity
import com.flipme.data.local.entity.ReviewLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DeckOptionsDao {
    @Query("SELECT * FROM deck_options WHERE id = :id")
    suspend fun getById(id: Long): DeckOptionsEntity?

    @Query("SELECT * FROM deck_options ORDER BY id ASC")
    fun observeAll(): Flow<List<DeckOptionsEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(options: DeckOptionsEntity): Long

    @Update
    suspend fun update(options: DeckOptionsEntity)
}

@Dao
interface DeckDao {
    @Query("SELECT * FROM decks ORDER BY full_name ASC")
    fun observeAll(): Flow<List<DeckEntity>>

    @Query("SELECT * FROM decks ORDER BY full_name ASC")
    suspend fun getAll(): List<DeckEntity>

    @Query("SELECT * FROM decks WHERE id = :id")
    suspend fun getById(id: Long): DeckEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(deck: DeckEntity): Long

    @Update
    suspend fun update(deck: DeckEntity)

    @Delete
    suspend fun delete(deck: DeckEntity)

    @Query("DELETE FROM decks WHERE id = :deckId")
    suspend fun deleteById(deckId: Long)

    @Query("DELETE FROM decks")
    suspend fun deleteAll()
}

@Dao
interface NoteTypeDao {
    @Query("SELECT * FROM note_types ORDER BY id ASC")
    fun observeAll(): Flow<List<NoteTypeEntity>>

    @Query("SELECT * FROM note_types WHERE id = :id")
    suspend fun getById(id: Long): NoteTypeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(noteType: NoteTypeEntity): Long
}

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getById(id: Long): NoteEntity?

    @Query("SELECT * FROM notes ORDER BY updated_at DESC")
    suspend fun getAll(): List<NoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity): Long

    @Update
    suspend fun update(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :noteId")
    suspend fun deleteById(noteId: Long)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()
}

@Dao
interface CardDao {
    @Query("SELECT * FROM cards")
    fun observeAll(): Flow<List<CardEntity>>

    @Query("SELECT * FROM cards")
    suspend fun getAll(): List<CardEntity>

    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun getById(id: Long): CardEntity?

    @Query("SELECT * FROM cards WHERE note_id = :noteId")
    suspend fun getByNoteId(noteId: Long): List<CardEntity>

    @Query(
        """
        SELECT * FROM cards
        WHERE deck_id IN (:deckIds)
          AND queue = 0
          AND state IN (1, 3)
          AND due_at <= :nowMillis
        ORDER BY due_at ASC
        LIMIT 1
        """
    )
    suspend fun getNextDueLearningCard(deckIds: List<Long>, nowMillis: Long): CardEntity?

    @Query(
        """
        SELECT * FROM cards
        WHERE deck_id IN (:deckIds)
          AND queue = 0
          AND state = 2
          AND due_at <= :nowMillis
        ORDER BY due_at ASC
        LIMIT 1
        """
    )
    suspend fun getNextDueReviewCard(deckIds: List<Long>, nowMillis: Long): CardEntity?

    @Query(
        """
        SELECT * FROM cards
        WHERE deck_id IN (:deckIds)
          AND queue = 0
          AND state = 0
        ORDER BY id ASC
        LIMIT 1
        """
    )
    suspend fun getNextNewCard(deckIds: List<Long>): CardEntity?

    @Query(
        """
        SELECT * FROM cards
        WHERE deck_id IN (:deckIds)
          AND queue = 0
          AND state IN (1, 3)
        ORDER BY due_at ASC
        LIMIT 1
        """
    )
    suspend fun getSoonestLearningCard(deckIds: List<Long>): CardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(card: CardEntity): Long

    @Update
    suspend fun update(card: CardEntity)

    @Query("UPDATE cards SET queue = :queue WHERE id = :cardId")
    suspend fun updateQueue(cardId: Long, queue: Int)

    @Query("UPDATE cards SET flag = :flag WHERE id = :cardId")
    suspend fun updateFlag(cardId: Long, flag: Int)

    @Query("UPDATE cards SET queue = 0 WHERE queue = -1")
    suspend fun unburyAll()

    @Query("DELETE FROM cards WHERE id = :cardId")
    suspend fun deleteById(cardId: Long)

    @Query("DELETE FROM cards")
    suspend fun deleteAll()
}

@Dao
interface ReviewLogDao {
    @Query("SELECT * FROM review_logs ORDER BY reviewed_at DESC")
    fun observeAll(): Flow<List<ReviewLogEntity>>

    @Query("SELECT * FROM review_logs ORDER BY reviewed_at ASC")
    suspend fun getAll(): List<ReviewLogEntity>

    @Query("SELECT * FROM review_logs WHERE reviewed_at >= :sinceMillis ORDER BY reviewed_at DESC")
    suspend fun getSince(sinceMillis: Long): List<ReviewLogEntity>

    @Query(
        """
        SELECT COUNT(*) FROM review_logs
        WHERE reviewed_at >= :startOfDayMillis AND state_before = 0
        """
    )
    suspend fun countNewLearnedSince(startOfDayMillis: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM review_logs
        WHERE reviewed_at >= :startOfDayMillis AND state_before = 2
        """
    )
    suspend fun countReviewsSince(startOfDayMillis: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ReviewLogEntity): Long

    @Query("DELETE FROM review_logs WHERE id = :logId")
    suspend fun deleteById(logId: Long)

    @Query("DELETE FROM review_logs")
    suspend fun deleteAll()
}
