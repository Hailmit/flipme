package com.flipme.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.flipme.domain.model.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "flipme_prefs")

data class GitHubConfig(
    val repo: String = "",
    val branch: String = "main",
    val token: String = ""
)

class ThemePreferences(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val githubRepoKey = stringPreferencesKey("github_repo")
    private val githubBranchKey = stringPreferencesKey("github_branch")
    private val githubTokenKey = stringPreferencesKey("github_token")

    val themeMode: Flow<AppThemeMode> = context.dataStore.data.map { prefs ->
        AppThemeMode.fromKey(prefs[themeKey])
    }

    val githubConfig: Flow<GitHubConfig> = context.dataStore.data.map { prefs ->
        GitHubConfig(
            repo = prefs[githubRepoKey].orEmpty(),
            branch = prefs[githubBranchKey]?.ifBlank { "main" } ?: "main",
            token = prefs[githubTokenKey].orEmpty()
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[themeKey] = mode.key
        }
    }

    suspend fun setGitHubConfig(repo: String, branch: String = "main", token: String = "") {
        context.dataStore.edit { prefs ->
            prefs[githubRepoKey] = repo.trim().removePrefix("https://github.com/").removeSuffix("/")
            prefs[githubBranchKey] = branch.trim().ifBlank { "main" }
            prefs[githubTokenKey] = token.trim()
        }
    }
}
