package com.flipme.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.flipme.domain.model.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "flipme_prefs")

data class GitHubConfig(
    val repo: String = DEFAULT_GITHUB_REPO,
    val branch: String = "main",
    val token: String = ""
) {
    companion object {
        const val DEFAULT_GITHUB_REPO = "Hailmit/flipme"
    }
}

data class ReminderConfig(
    val enabled: Boolean = false,
    val hour: Int = 20,
    val minute: Int = 0
)

class ThemePreferences(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val githubRepoKey = stringPreferencesKey("github_repo")
    private val githubBranchKey = stringPreferencesKey("github_branch")
    private val githubTokenKey = stringPreferencesKey("github_token")
    private val reminderEnabledKey = booleanPreferencesKey("reminder_enabled")
    private val reminderHourKey = intPreferencesKey("reminder_hour")
    private val reminderMinuteKey = intPreferencesKey("reminder_minute")
    private val dailyGoalKey = intPreferencesKey("daily_goal")

    val themeMode: Flow<AppThemeMode> = context.dataStore.data.map { prefs ->
        AppThemeMode.fromKey(prefs[themeKey])
    }

    val githubConfig: Flow<GitHubConfig> = context.dataStore.data.map { prefs ->
        GitHubConfig(
            repo = prefs[githubRepoKey]?.ifBlank { GitHubConfig.DEFAULT_GITHUB_REPO } ?: GitHubConfig.DEFAULT_GITHUB_REPO,
            branch = prefs[githubBranchKey]?.ifBlank { "main" } ?: "main",
            token = prefs[githubTokenKey].orEmpty()
        )
    }

    val reminderConfig: Flow<ReminderConfig> = context.dataStore.data.map { prefs ->
        ReminderConfig(
            enabled = prefs[reminderEnabledKey] ?: false,
            hour = (prefs[reminderHourKey] ?: 20).coerceIn(0, 23),
            minute = (prefs[reminderMinuteKey] ?: 0).coerceIn(0, 59)
        )
    }

    val dailyGoal: Flow<Int> = context.dataStore.data.map { prefs ->
        (prefs[dailyGoalKey] ?: 20).coerceIn(5, 100)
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

    suspend fun setReminderConfig(enabled: Boolean, hour: Int, minute: Int) {
        context.dataStore.edit { prefs ->
            prefs[reminderEnabledKey] = enabled
            prefs[reminderHourKey] = hour.coerceIn(0, 23)
            prefs[reminderMinuteKey] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setDailyGoal(goal: Int) {
        context.dataStore.edit { prefs ->
            prefs[dailyGoalKey] = goal.coerceIn(5, 100)
        }
    }
}
