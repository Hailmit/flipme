package com.flipme.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.flipme.data.local.dao.CardDao
import com.flipme.data.local.dao.DeckDao
import com.flipme.data.local.dao.DeckOptionsDao
import com.flipme.data.local.dao.NoteDao
import com.flipme.data.local.dao.NoteTypeDao
import com.flipme.data.local.dao.ReviewLogDao
import com.flipme.data.local.entity.CardEntity
import com.flipme.data.local.entity.DeckEntity
import com.flipme.data.local.entity.DeckOptionsEntity
import com.flipme.data.local.entity.NoteEntity
import com.flipme.data.local.entity.NoteTypeEntity
import com.flipme.data.local.entity.ReviewLogEntity

@Database(
    entities = [
        DeckOptionsEntity::class,
        DeckEntity::class,
        NoteTypeEntity::class,
        NoteEntity::class,
        CardEntity::class,
        ReviewLogEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class FlipMeDatabase : RoomDatabase() {
    abstract fun deckOptionsDao(): DeckOptionsDao
    abstract fun deckDao(): DeckDao
    abstract fun noteTypeDao(): NoteTypeDao
    abstract fun noteDao(): NoteDao
    abstract fun cardDao(): CardDao
    abstract fun reviewLogDao(): ReviewLogDao

    companion object {
        const val DATABASE_NAME = "flipme.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN front_image TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notes ADD COLUMN back_image TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO note_types (id, name, fields_json, is_reversed)
                    VALUES (3, 'Cloze (Điền khuyết)', '["Nội dung Cloze","Ghi chú thêm"]', 0)
                    """.trimIndent()
                )
            }
        }

        fun create(context: Context): FlipMeDatabase =
            Room.databaseBuilder(context, FlipMeDatabase::class.java, DATABASE_NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(SeedDatabaseCallback)
                .build()
    }
}

private object SeedDatabaseCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        val now = System.currentTimeMillis()

        // 1. Default Deck Options (FSRS-5)
        db.execSQL(
            """
            INSERT INTO deck_options (id, name, new_cards_per_day, max_reviews_per_day, learning_steps, relearning_steps, desired_retention, maximum_interval_days, fsrs_weights_json)
            VALUES (1, 'Mặc định (FSRS-5)', 20, 200, '1,10', '10', 0.9, 36500, '')
            """.trimIndent()
        )

        // 2. Default Note Types
        db.execSQL(
            """
            INSERT INTO note_types (id, name, fields_json, is_reversed)
            VALUES (1, 'Basic', '["Mặt trước","Mặt sau"]', 0)
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO note_types (id, name, fields_json, is_reversed)
            VALUES (2, 'Basic (2 chiều)', '["Mặt trước","Mặt sau"]', 1)
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO note_types (id, name, fields_json, is_reversed)
            VALUES (3, 'Cloze (Điền khuyết)', '["Nội dung Cloze","Ghi chú thêm"]', 0)
            """.trimIndent()
        )

        // 3. Starter Deck & Subdeck
        db.execSQL(
            """
            INSERT INTO decks (id, parent_id, options_id, name, full_name, created_at)
            VALUES (1, NULL, 1, 'Tiếng Anh', 'Tiếng Anh', $now)
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO decks (id, parent_id, options_id, name, full_name, created_at)
            VALUES (2, 1, 1, 'Từ vựng cốt lõi', 'Tiếng Anh::Từ vựng cốt lõi', $now)
            """.trimIndent()
        )

        // 4. Sample Starter Cards
        val samples = listOf(
            "Ubiquitous" to "Có mặt ở khắp mọi nơi\n\nVí dụ: Smartphones have become ubiquitous in modern life.",
            "Resilient" to "Kiên cường, có khả năng phục hồi nhanh\n\nVí dụ: She is resilient in the face of challenges.",
            "Spaced Repetition" to "Lặp lại ngắt quãng — kỹ thuật ôn tập ngay trước thời điểm sắp quên để tối ưu trí nhớ dài hạn.",
            "Ephemeral" to "Ngắn ngủi, chóng tàn\n\nVí dụ: Fame in the internet era is often ephemeral.",
            "Pragmatic" to "Thực tế, thực dụng (giải quyết vấn đề dựa trên tình huống cụ thể)"
        )

        samples.forEachIndexed { index, (front, back) ->
            val noteId = index + 1L
            val escapedFront = front.replace("'", "''")
            val escapedBack = back.replace("'", "''")
            db.execSQL(
                """
                INSERT INTO notes (id, note_type_id, front, back, front_image, back_image, tags, created_at, updated_at)
                VALUES ($noteId, 1, '$escapedFront', '$escapedBack', '', '', 'starter,english', $now, $now)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO cards (id, note_id, deck_id, template_ordinal, state, queue, due_at, stability, difficulty, elapsed_days, scheduled_days, reps, lapses, learning_step_index, last_review_at, flag)
                VALUES ($noteId, $noteId, 2, 0, 0, 0, $now, 0.0, 0.0, 0, 0, 0, 0, 0, NULL, 0)
                """.trimIndent()
            )
        }
    }
}
