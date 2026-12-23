package com.flipme.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flipme.BuildConfig
import com.flipme.domain.model.AppThemeMode
import com.flipme.ui.library.GitHubConfigDialog
import com.flipme.ui.theme.FlipMeBrandIcon

private val CURRENT_VERSION: String get() = BuildConfig.VERSION_NAME

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenLibrary: () -> Unit,
    onOpenGuide: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val githubConfig by viewModel.githubConfig.collectAsStateWithLifecycle()
    val reminderConfig by viewModel.reminderConfig.collectAsStateWithLifecycle()
    val backupJson by viewModel.backupJson.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val isDownloadingApk by viewModel.isDownloadingApk.collectAsStateWithLifecycle()
    val updateInfo by viewModel.updateInfo.collectAsStateWithLifecycle()
    val downloadedApk by viewModel.downloadedApkFile.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showGitHubConfigDialog by remember { mutableStateOf(false) }
    var showTimePickerDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.updateReminder(true, reminderConfig.hour, reminderConfig.minute)
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (content != null) {
                viewModel.restoreBackup(content)
            }
        }
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(downloadedApk) {
        downloadedApk?.let { apkFile ->
            runCatching {
                val apkUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(apkUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
            }
            viewModel.clearDownloadedApk()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlipMeBrandIcon(size = 28.dp)
                        Text("Cài đặt", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Compact Theme Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "GIAO DIỆN",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp)
                )
                val themeOptions = listOf(
                    AppThemeMode.SYSTEM to "Hệ thống",
                    AppThemeMode.LIGHT to "Sáng",
                    AppThemeMode.DARK to "Tối",
                    AppThemeMode.AMOLED to "Đen"
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    themeOptions.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            selected = themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = themeOptions.size),
                            icon = {}
                        ) {
                            Text(text = label, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            // 1.5. Smart Study Reminder
            SettingsGroup(title = "NHẮC NHỞ HỌC TẬP") {
                val timeLabel = String.format("%02d:%02d", reminderConfig.hour, reminderConfig.minute)
                SettingsRowItem(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "Nhắc học hàng ngày",
                    subtitle = if (reminderConfig.enabled) "Chỉ báo khi còn thẻ cần ôn lúc $timeLabel" else "Đang tắt",
                    trailing = {
                        Switch(
                            checked = reminderConfig.enabled,
                            onCheckedChange = { wantEnable ->
                                if (!wantEnable) {
                                    viewModel.updateReminder(false, reminderConfig.hour, reminderConfig.minute)
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.updateReminder(true, reminderConfig.hour, reminderConfig.minute)
                                }
                            }
                        )
                    },
                    onClick = {
                        if (reminderConfig.enabled) {
                            showTimePickerDialog = true
                        }
                    }
                )
                if (reminderConfig.enabled) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    SettingsRowItem(
                        icon = Icons.Outlined.Schedule,
                        title = "Giờ nhắc nhở",
                        subtitle = timeLabel,
                        onClick = { showTimePickerDialog = true }
                    )
                }
            }

            // 2. GitHub & Update Group
            SettingsGroup(title = "GITHUB & CẬP NHẬT") {
                SettingsRowItem(
                    icon = Icons.Outlined.CloudDownload,
                    title = "Kho bộ thẻ GitHub",
                    subtitle = if (githubConfig.repo.isNotBlank()) "Đang kết nối: ${githubConfig.repo}" else "Tải bộ thẻ .csv / .txt / .apkg về học offline",
                    onClick = onOpenLibrary
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                SettingsRowItem(
                    icon = Icons.Outlined.Link,
                    title = "Cấu hình GitHub Repo",
                    subtitle = if (githubConfig.repo.isNotBlank()) "${githubConfig.repo} (${githubConfig.branch})" else "Chưa nhập username/repo",
                    onClick = { showGitHubConfigDialog = true }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                SettingsRowItem(
                    icon = Icons.Outlined.SystemUpdate,
                    title = "Kiểm tra cập nhật",
                    subtitle = if (isCheckingUpdate) "Đang kiểm tra GitHub Releases..." else "Phiên bản hiện tại: v$CURRENT_VERSION",
                    trailing = if (isCheckingUpdate) {
                        { CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp) }
                    } else null,
                    onClick = { if (!isCheckingUpdate) viewModel.checkForUpdates(CURRENT_VERSION) }
                )
            }

            // 3. Data & Guide Group
            SettingsGroup(title = "DỮ LIỆU & HƯỚNG DẪN") {
                SettingsRowItem(
                    icon = Icons.Outlined.Backup,
                    title = "Sao lưu JSON (kèm tiến trình FSRS)",
                    subtitle = "Xuất toàn bộ bộ thẻ, lịch ôn & Streak (tương thích Web/iOS)",
                    onClick = { viewModel.generateBackup() }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                SettingsRowItem(
                    icon = Icons.Outlined.CloudDownload,
                    title = "Khôi phục từ file Backup JSON",
                    subtitle = "Nhập bản sao lưu từ Android hoặc Web/iOS PWA",
                    onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                SettingsRowItem(
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    title = "Hướng dẫn & Prompt AI",
                    subtitle = "Quy trình tạo thẻ từ PDF + Copy Prompt NotebookLM",
                    onClick = onOpenGuide
                )
            }

            Text(
                text = "FlipMe - HaiLM - FSRS",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(vertical = 8.dp)
            )
        }
    }

    if (showTimePickerDialog) {
        val timePickerState = rememberTimePickerState(
            initialHour = reminderConfig.hour,
            initialMinute = reminderConfig.minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePickerDialog = false },
            title = { Text("Chọn giờ nhắc học") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateReminder(true, timePickerState.hour, timePickerState.minute)
                        showTimePickerDialog = false
                    }
                ) {
                    Text("Lưu")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePickerDialog = false }) { Text("Hủy") }
            }
        )
    }

    if (showGitHubConfigDialog) {
        GitHubConfigDialog(
            initialRepo = githubConfig.repo,
            initialBranch = githubConfig.branch,
            initialToken = githubConfig.token,
            onDismiss = { showGitHubConfigDialog = false },
            onSave = { repo, branch, token ->
                viewModel.saveGitHubConfig(repo, branch, token)
                showGitHubConfigDialog = false
            }
        )
    }

    updateInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { if (!isDownloadingApk) viewModel.dismissUpdateDialog() },
            title = { Text("Có bản cập nhật ${info.latestTag}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = info.releaseNotes,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (isDownloadingApk) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Đang tải ${info.apkFileName}...")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.downloadUpdateApk(info) },
                    enabled = !isDownloadingApk && info.apkDownloadUrl != null
                ) {
                    Text("Tải & Cài đặt")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissUpdateDialog() },
                    enabled = !isDownloadingApk
                ) {
                    Text("Để sau")
                }
            }
        )
    }

    backupJson?.let { jsonContent ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissBackupPreview() },
            title = { Text("Bản sao lưu JSON sẵn sàng") },
            text = {
                Text(
                    text = "Đã tạo bản sao lưu (${jsonContent.length} ký tự). Bạn có thể chia sẻ hoặc lưu vào ứng dụng ghi chú/Drive.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        runCatching {
                            val dir = java.io.File(context.cacheDir, "updates").apply { mkdirs() }
                            val dateStr = java.time.LocalDate.now().toString()
                            val backupFile = java.io.File(dir, "flipme-backup-$dateStr.json")
                            backupFile.writeText(jsonContent, Charsets.UTF_8)
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                backupFile
                            )
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_SUBJECT, backupFile.name)
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Lưu / Chia sẻ bản sao lưu FlipMe"))
                        }
                        viewModel.dismissBackupPreview()
                    }
                ) {
                    Text("Chia sẻ / Lưu file .json")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissBackupPreview() }) { Text("Đóng") }
            }
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                content()
            }
        }
    }
}

@Composable
private fun SettingsRowItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        trailingContent = trailing ?: {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick)
    )
}
