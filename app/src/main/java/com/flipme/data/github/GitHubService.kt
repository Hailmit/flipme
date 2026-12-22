package com.flipme.data.github

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class RemoteDeckCatalog(
    val decks: List<RemoteDeckItem> = emptyList()
)

@Serializable
data class RemoteDeckItem(
    val id: String,
    val name: String,
    val description: String = "",
    val file: String,
    val format: String = "csv", // "csv", "tsv", "txt", or "apkg"
    val category: String = "Chung",
    val cardCount: Int = 0,
    val tags: List<String> = emptyList()
)

@Serializable
data class GitHubTreeResponse(
    val tree: List<GitHubTreeEntry> = emptyList()
)

@Serializable
data class GitHubTreeEntry(
    val path: String,
    val type: String = "blob",
    val size: Long = 0L
)

@Serializable
data class GitHubReleaseResponse(
    @SerialName("tag_name") val tagName: String,
    val name: String = "",
    val body: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

@Serializable
data class GitHubReleaseAsset(
    val name: String,
    @SerialName("browser_download_url") val downloadUrl: String,
    val size: Long = 0L
)

data class AppUpdateInfo(
    val latestTag: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val apkFileName: String,
    val isNewer: Boolean
)

/**
 * Lightweight zero-dependency GitHub client using HttpURLConnection.
 * Supports public repos and private repos (via optional Bearer token).
 */
@Singleton
class GitHubService @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchDeckCatalog(
        repo: String,
        branch: String = "main",
        token: String = ""
    ): List<RemoteDeckItem> = withContext(Dispatchers.IO) {
        val cleanRepo = repo.trim().removePrefix("https://github.com/").removeSuffix("/")
        require(cleanRepo.contains("/")) { "Định dạng repo phải là username/ten-repo" }

        // 1. Recursively scan decks/** via GitHub Git Trees API (1 single call, zero N+1)
        val treeUrl = "https://api.github.com/repos/$cleanRepo/git/trees/$branch?recursive=1"
        val treeRaw = httpGetText(treeUrl, token, accept = "application/vnd.github+json")
        val blobs = json.decodeFromString<GitHubTreeResponse>(treeRaw).tree
            .filter { it.type == "blob" && it.path.startsWith("decks/") }

        // 2. Load optional decks/catalog.json metadata if present
        val catalogByPath = mutableMapOf<String, RemoteDeckItem>()
        if (blobs.any { it.path.equals("decks/catalog.json", ignoreCase = true) }) {
            runCatching {
                val catalogUrl = encodeRawUrl(cleanRepo, branch, "decks/catalog.json")
                val catalogText = httpGetText(catalogUrl, token)
                val catalog = json.decodeFromString<RemoteDeckCatalog>(catalogText)
                catalog.decks.forEach { item ->
                    catalogByPath[item.file.trimStart('/')] = item
                }
            }
        }

        // 3. Collect every .csv / .tsv / .txt / .apkg / .zip file inside decks/ and subfolders
        val supportedExts = setOf("csv", "tsv", "txt", "apkg", "zip")
        val deckFiles = blobs.filter { entry ->
            val fileName = entry.path.substringAfterLast('/')
            val ext = fileName.substringAfterLast('.', "").lowercase()
            ext in supportedExts && !fileName.equals("readme.txt", ignoreCase = true)
        }

        deckFiles.map { entry ->
            val relPath = entry.path.removePrefix("decks/")
            val segments = relPath.split("/")
            val fileName = segments.last()
            val folderCategory = if (segments.size >= 2) prettifyCategory(segments.first()) else "Chung"
            val ext = fileName.substringAfterLast('.', "").lowercase()
            val meta = catalogByPath[entry.path.trimStart('/')]
            val directUrl = encodeRawUrl(cleanRepo, branch, entry.path)

            if (meta != null) {
                meta.copy(
                    file = directUrl,
                    format = meta.format.ifBlank { ext },
                    category = meta.category.takeIf { it.isNotBlank() && it != "Chung" } ?: folderCategory
                )
            } else {
                val prettyName = fileName
                    .substringBeforeLast('.')
                    .replace('_', ' ')
                    .replace('-', ' ')
                    .trim()
                    .replaceFirstChar { it.uppercase() }
                val sizeLabel = formatFileSize(entry.size)
                RemoteDeckItem(
                    id = entry.path,
                    name = prettyName.ifBlank { fileName },
                    description = "Tự động quét từ GitHub • $sizeLabel",
                    file = directUrl,
                    format = ext,
                    category = folderCategory,
                    cardCount = 0,
                    tags = listOf(ext)
                )
            }
        }.sortedWith(compareBy({ it.category }, { it.name }))
    }

    private fun encodeRawUrl(cleanRepo: String, branch: String, path: String): String {
        val encodedPath = path.trimStart('/').split("/").joinToString("/") { segment ->
            java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
        return "https://raw.githubusercontent.com/$cleanRepo/$branch/$encodedPath"
    }

    private fun prettifyCategory(folder: String): String {
        val key = folder.trim().lowercase().replace('_', '-')
        return CATEGORY_LABELS[key]
            ?: folder.replace('_', ' ').replace('-', ' ').trim().replaceFirstChar { it.uppercase() }
    }

    private fun formatFileSize(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }

    companion object {
        private val CATEGORY_LABELS = mapOf(
            "ngoai-ngu" to "Ngoại ngữ",
            "languages" to "Ngoại ngữ",
            "english" to "Tiếng Anh",
            "y-khoa" to "Y khoa",
            "medicine" to "Y khoa",
            "luat" to "Luật",
            "law" to "Luật",
            "it" to "Công nghệ IT",
            "tech" to "Công nghệ IT",
            "kinh-te" to "Kinh tế",
            "tai-chinh" to "Tài chính",
            "lich-su" to "Lịch sử",
            "ky-nang-hoc" to "Kỹ năng học",
            "khoa-hoc" to "Khoa học",
            "vo-thuat" to "Võ thuật"
        )
    }

    suspend fun downloadDeckText(
        repo: String,
        branch: String = "main",
        filePath: String,
        token: String = ""
    ): String = withContext(Dispatchers.IO) {
        val url = resolveRawFileUrl(repo, branch, filePath)
        httpGetText(url, token)
    }

    suspend fun downloadDeckFileToCache(
        repo: String,
        branch: String = "main",
        filePath: String,
        fileName: String,
        token: String = ""
    ): File = withContext(Dispatchers.IO) {
        val url = resolveRawFileUrl(repo, branch, filePath)
        val outDir = File(context.cacheDir, "downloads").apply { mkdirs() }
        val target = File(outDir, fileName)
        httpDownloadFile(url, target, token)
        target
    }

    suspend fun checkLatestRelease(
        repo: String,
        currentVersionName: String,
        token: String = ""
    ): AppUpdateInfo = withContext(Dispatchers.IO) {
        val cleanRepo = repo.trim().removePrefix("https://github.com/").removeSuffix("/")
        require(cleanRepo.contains("/")) { "Định dạng repo phải là username/ten-repo" }
        val apiUrl = "https://api.github.com/repos/$cleanRepo/releases/latest"
        val raw = httpGetText(apiUrl, token, accept = "application/vnd.github+json")
        val release = json.decodeFromString<GitHubReleaseResponse>(raw)
        val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }

        val cleanLatest = release.tagName.trim().removePrefix("v").removePrefix("V")
        val cleanCurrent = currentVersionName.trim().removePrefix("v").removePrefix("V")
        val isNewer = compareVersions(cleanLatest, cleanCurrent) > 0

        AppUpdateInfo(
            latestTag = release.tagName,
            releaseNotes = release.body.ifBlank { "Bản cập nhật mới từ GitHub Releases." },
            apkDownloadUrl = apkAsset?.downloadUrl,
            apkFileName = apkAsset?.name ?: "FlipMe-${release.tagName}.apk",
            isNewer = isNewer
        )
    }

    suspend fun downloadApkToUpdatesCache(
        downloadUrl: String,
        fileName: String,
        token: String = ""
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(updatesDir, fileName)
        httpDownloadFile(downloadUrl, target, token)
        target
    }

    private fun resolveRawFileUrl(repo: String, branch: String, filePath: String): String {
        if (filePath.startsWith("http://") || filePath.startsWith("https://")) return filePath
        val cleanRepo = repo.trim().removePrefix("https://github.com/").removeSuffix("/")
        val cleanPath = filePath.trimStart('/')
        return "https://raw.githubusercontent.com/$cleanRepo/$branch/$cleanPath"
    }

    private fun httpGetText(urlString: String, token: String, accept: String? = null): String {
        val conn = openConnection(urlString, token, accept)
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                error("HTTP $code khi tải $urlString ${errBody.take(120)}")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun httpDownloadFile(urlString: String, target: File, token: String) {
        val conn = openConnection(urlString, token, accept = null)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code khi tải file")
            }
            conn.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnection(urlString: String, token: String, accept: String?): HttpURLConnection {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "FlipMe-Android")
            if (accept != null) setRequestProperty("Accept", accept)
            if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
        }
        return conn
    }

    internal fun compareVersions(a: String, b: String): Int {
        val partsA = a.substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
        val partsB = b.substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
