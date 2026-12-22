package com.flipme.data.anki

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.flipme.data.media.MediaStorage
import com.flipme.domain.anki.AnkiFieldCleaner
import com.flipme.domain.cloze.ClozeParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class ParsedApkgNote(
    val deckName: String,
    val front: String,
    val back: String,
    val frontImage: String,
    val backImage: String,
    val tags: List<String>
)

data class ApkgParseResult(
    val notes: List<ParsedApkgNote>,
    val mediaFilesImported: Int
)

/**
 * Lightweight Anki .apkg importer using built-in Android ZipInputStream & SQLiteDatabase.
 * Supports both collection.anki21 and legacy collection.anki2 packages, including embedded images.
 */
@Singleton
class ApkgImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaStorage: MediaStorage
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun parseApkg(uri: Uri, fallbackDeckName: String): ApkgParseResult = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "apkg_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val extractedFiles = mutableMapOf<String, File>()
            context.contentResolver.openInputStream(uri)?.use { rawStream ->
                ZipInputStream(rawStream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val safeName = File(entry.name).name
                            val outFile = File(tempDir, safeName)
                            FileOutputStream(outFile).use { out ->
                                zip.copyTo(out)
                            }
                            extractedFiles[safeName] = outFile
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } ?: error("Không thể mở file .apkg")

            // 1. Parse media map (JSON: {"0": "image.jpg", ...})
            val mediaNameToStored = mutableMapOf<String, String>()
            var mediaCount = 0
            extractedFiles["media"]?.let { mediaMapFile ->
                runCatching {
                    val rawJson = mediaMapFile.readText(Charsets.UTF_8)
                    val obj = json.parseToJsonElement(rawJson).jsonObject
                    for ((key, value) in obj) {
                        val originalName = value.jsonPrimitive.content
                        val numericFile = extractedFiles[key]
                        if (numericFile != null && isImageFile(originalName)) {
                            val stored = numericFile.inputStream().use { input ->
                                mediaStorage.saveRawMedia(originalName, input)
                            }
                            mediaNameToStored[originalName] = stored
                            mediaCount++
                        }
                    }
                }
            }

            // 2. Open SQLite database (prefer collection.anki21 over collection.anki2)
            val dbFile = extractedFiles["collection.anki21"]
                ?: extractedFiles["collection.anki2"]
                ?: error("File .apkg không chứa cơ sở dữ liệu Anki hợp lệ (chưa hỗ trợ .anki21b nén Zstd)")

            val parsedNotes = readAnkiSqlite(
                dbFile = dbFile,
                fallbackDeckName = fallbackDeckName,
                mediaMap = mediaNameToStored
            )
            ApkgParseResult(notes = parsedNotes, mediaFilesImported = mediaCount)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun readAnkiSqlite(
        dbFile: File,
        fallbackDeckName: String,
        mediaMap: Map<String, String>
    ): List<ParsedApkgNote> {
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        return db.use { sqlite ->
            // Read deck names from col.decks JSON
            val deckIdToName = mutableMapOf<Long, String>()
            sqlite.rawQuery("SELECT decks FROM col LIMIT 1", null).use { cursor ->
                if (cursor.moveToFirst()) {
                    val decksJson = cursor.getString(0)
                    runCatching {
                        val root = json.parseToJsonElement(decksJson).jsonObject
                        for ((idStr, elem) in root) {
                            val id = idStr.toLongOrNull() ?: continue
                            val name = (elem as? JsonObject)?.get("name")?.jsonPrimitive?.content ?: continue
                            deckIdToName[id] = name
                        }
                    }
                }
            }

            // Map noteId -> primary deckId from cards table
            val noteIdToDeckId = mutableMapOf<Long, Long>()
            sqlite.rawQuery("SELECT nid, did FROM cards", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val nid = cursor.getLong(0)
                    val did = cursor.getLong(1)
                    noteIdToDeckId.putIfAbsent(nid, did)
                }
            }

            // Read notes table
            val results = mutableListOf<ParsedApkgNote>()
            sqlite.rawQuery("SELECT id, flds, tags FROM notes", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val nid = cursor.getLong(0)
                    val flds = cursor.getString(1) ?: continue
                    val rawTags = cursor.getString(2).orEmpty()

                    val fields = flds.split('\u001F')
                    val rawFront = fields.getOrNull(0).orEmpty()
                    val rawBack = if (fields.size >= 2) {
                        fields.drop(1).filter { it.isNotBlank() }.joinToString("\n\n")
                    } else {
                        ""
                    }

                    val frontImgRef = AnkiFieldCleaner.extractFirstImageName(rawFront)
                    val backImgRef = AnkiFieldCleaner.extractFirstImageName(rawBack)

                    val frontText = AnkiFieldCleaner.toPlainText(rawFront)
                    val backText = AnkiFieldCleaner.toPlainText(rawBack)

                    val frontStoredImg = frontImgRef?.let { mediaMap[it] ?: it.takeIf { ref -> ref.startsWith("http") } }.orEmpty()
                    val backStoredImg = backImgRef?.let { mediaMap[it] ?: it.takeIf { ref -> ref.startsWith("http") } }.orEmpty()

                    val isCloze = ClozeParser.hasCloze(frontText)
                    if (frontText.isEmpty() && frontStoredImg.isEmpty()) continue
                    if (!isCloze && backText.isEmpty() && backStoredImg.isEmpty()) continue

                    val deckId = noteIdToDeckId[nid]
                    val rawDeckName = deckId?.let { deckIdToName[it] }
                    val resolvedDeckName = if (rawDeckName.isNullOrBlank() || rawDeckName == "Default") {
                        fallbackDeckName
                    } else {
                        rawDeckName
                    }

                    val tags = rawTags.trim().split(Regex("\\s+")).filter { it.isNotBlank() }

                    results.add(
                        ParsedApkgNote(
                            deckName = resolvedDeckName,
                            front = frontText.ifEmpty { "(Xem hình ảnh)" },
                            back = if (isCloze) backText else backText.ifEmpty { "(Xem hình ảnh)" },
                            frontImage = frontStoredImg,
                            backImage = backStoredImg,
                            tags = tags
                        )
                    )
                }
            }
            results
        }
    }

    private fun isImageFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    }
}
