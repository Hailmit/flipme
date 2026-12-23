package com.flipme.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flipme.data.github.AppUpdateInfo
import com.flipme.data.github.GitHubService
import com.flipme.data.preferences.GitHubConfig
import com.flipme.data.preferences.ReminderConfig
import com.flipme.data.preferences.ThemePreferences
import com.flipme.data.reminder.StudyReminderScheduler
import com.flipme.data.repository.FlipMeRepository
import com.flipme.domain.model.AppThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val themePreferences: ThemePreferences,
    private val repository: FlipMeRepository,
    private val gitHubService: GitHubService
) : ViewModel() {

    val themeMode: StateFlow<AppThemeMode> = themePreferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppThemeMode.SYSTEM)

    val githubConfig: StateFlow<GitHubConfig> = themePreferences.githubConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GitHubConfig())

    val reminderConfig: StateFlow<ReminderConfig> = themePreferences.reminderConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReminderConfig())

    private val _backupJson = MutableStateFlow<String?>(null)
    val backupJson: StateFlow<String?> = _backupJson.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _isDownloadingApk = MutableStateFlow(false)
    val isDownloadingApk: StateFlow<Boolean> = _isDownloadingApk.asStateFlow()

    private val _updateInfo = MutableStateFlow<AppUpdateInfo?>(null)
    val updateInfo: StateFlow<AppUpdateInfo?> = _updateInfo.asStateFlow()

    private val _downloadedApkFile = MutableStateFlow<File?>(null)
    val downloadedApkFile: StateFlow<File?> = _downloadedApkFile.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
        }
    }

    fun updateReminder(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            themePreferences.setReminderConfig(enabled, hour, minute)
            if (enabled) {
                StudyReminderScheduler.scheduleDaily(context, hour, minute)
                val timeLabel = String.format("%02d:%02d", hour, minute)
                _statusMessage.value = "Đã bật nhắc học hàng ngày lúc $timeLabel"
            } else {
                StudyReminderScheduler.cancel(context)
                _statusMessage.value = "Đã tắt nhắc học hàng ngày"
            }
        }
    }

    fun saveGitHubConfig(repo: String, branch: String, token: String) {
        viewModelScope.launch {
            themePreferences.setGitHubConfig(repo, branch, token)
            _statusMessage.value = "Đã lưu cấu hình GitHub Repo!"
        }
    }

    fun checkForUpdates(currentVersionName: String) {
        val cfg = githubConfig.value
        if (cfg.repo.isBlank()) {
            _statusMessage.value = "Vui lòng cấu hình GitHub Repo trước."
            return
        }
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            runCatching {
                gitHubService.checkLatestRelease(cfg.repo, currentVersionName, cfg.token)
            }.onSuccess { info ->
                if (info.isNewer) {
                    _updateInfo.value = info
                } else {
                    _statusMessage.value = "Bạn đang dùng bản mới nhất ($currentVersionName)!"
                }
            }.onFailure { err ->
                _statusMessage.value = "Không kiểm tra được cập nhật: ${err.message}"
            }
            _isCheckingUpdate.value = false
        }
    }

    fun downloadUpdateApk(info: AppUpdateInfo) {
        val url = info.apkDownloadUrl
        if (url.isNullOrBlank()) {
            _statusMessage.value = "Bản phát hành ${info.latestTag} chưa đính kèm file .apk."
            return
        }
        val cfg = githubConfig.value
        viewModelScope.launch {
            _isDownloadingApk.value = true
            runCatching {
                gitHubService.downloadApkToUpdatesCache(url, info.apkFileName, cfg.token)
            }.onSuccess { file ->
                _updateInfo.value = null
                _downloadedApkFile.value = file
            }.onFailure { err ->
                _statusMessage.value = "Lỗi tải APK: ${err.message}"
            }
            _isDownloadingApk.value = false
        }
    }

    fun clearDownloadedApk() {
        _downloadedApkFile.value = null
    }

    fun dismissUpdateDialog() {
        _updateInfo.value = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun generateBackup() {
        viewModelScope.launch {
            _backupJson.value = repository.exportBackupJson()
        }
    }

    fun restoreBackup(jsonText: String) {
        viewModelScope.launch {
            runCatching {
                repository.importBackupJson(jsonText)
            }.onSuccess { count ->
                _statusMessage.value = "Đã khôi phục $count thẻ & toàn bộ tiến trình FSRS!"
            }.onFailure { err ->
                _statusMessage.value = "Lỗi khôi phục backup: ${err.message}"
            }
        }
    }

    fun dismissBackupPreview() {
        _backupJson.value = null
    }
}
