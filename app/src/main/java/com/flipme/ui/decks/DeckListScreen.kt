package com.flipme.ui.decks

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flipme.domain.model.DeckOptions
import com.flipme.domain.model.DeckWithCounts
import com.flipme.ui.theme.FlipMeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckListScreen(
    onOpenDeck: (Long) -> Unit,
    onAddCard: (Long) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenGuide: () -> Unit,
    viewModel: DeckListViewModel = hiltViewModel()
) {
    val decks by viewModel.decks.collectAsStateWithLifecycle()
    val editingOptions by viewModel.selectedDeckOptions.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val exportedCsv by viewModel.exportedCsv.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showFabMenu by remember { mutableStateOf(false) }
    var createDeckParentId by remember { mutableStateOf<Long?>(null) }
    var showCreateDeckDialog by remember { mutableStateOf(false) }
    var renamingDeck by remember { mutableStateOf<DeckWithCounts?>(null) }
    var csvImportTargetDeckId by remember { mutableStateOf<Long?>(null) }

    val apkgPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importApkg(uri, fallbackName = "Anki Import")
        }
    }

    val csvPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetDeckId = csvImportTargetDeckId ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()
            if (content != null) {
                viewModel.importCsv(targetDeckId, content)
            }
        }
        csvImportTargetDeckId = null
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(exportedCsv) {
        exportedCsv?.let { (deckName, csvContent) ->
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, "$deckName.csv")
                putExtra(Intent.EXTRA_TEXT, csvContent)
            }
            context.startActivity(Intent.createChooser(intent, "Xuất CSV: $deckName"))
            viewModel.clearExportedCsv()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "FlipMe",
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = onOpenLibrary) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = "Kho bộ thẻ GitHub"
                        )
                    }
                    IconButton(onClick = onOpenGuide) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                            contentDescription = "Hướng dẫn & Prompt AI"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            Box {
                FloatingActionButton(onClick = { showFabMenu = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Thêm mới")
                }
                DropdownMenu(
                    expanded = showFabMenu,
                    onDismissRequest = { showFabMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Thêm thẻ mới") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.NoteAdd, contentDescription = null) },
                        onClick = {
                            showFabMenu = false
                            val defaultDeckId = decks.firstOrNull()?.deck?.id ?: -1L
                            onAddCard(defaultDeckId)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Tạo bộ thẻ mới") },
                        leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                        onClick = {
                            showFabMenu = false
                            createDeckParentId = null
                            showCreateDeckDialog = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Nhập bộ thẻ Anki (.apkg)") },
                        leadingIcon = { Icon(Icons.Default.FileOpen, contentDescription = null) },
                        onClick = {
                            showFabMenu = false
                            apkgPickerLauncher.launch(arrayOf("*/*"))
                        }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isImporting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (decks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Chưa có bộ thẻ nào.\nNhấn nút + để tạo bộ thẻ hoặc nhập file .apkg!",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                items(decks, key = { it.deck.id }) { item ->
                    DeckRowCard(
                        item = item,
                        onClick = { onOpenDeck(item.deck.id) },
                        onAddCard = { onAddCard(item.deck.id) },
                        onImportCsv = {
                            csvImportTargetDeckId = item.deck.id
                            csvPickerLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                        },
                        onExportCsv = { viewModel.exportCsv(item.deck.id, item.deck.name) },
                        onCreateSubdeck = {
                            createDeckParentId = item.deck.id
                            showCreateDeckDialog = true
                        },
                        onRename = { renamingDeck = item },
                        onOpenOptions = { viewModel.loadDeckOptions(item.deck.id) },
                        onDelete = { viewModel.deleteDeck(item.deck.id) }
                    )
                }
                }
            }
        }
    }

    if (showCreateDeckDialog) {
        DeckNameDialog(
            title = if (createDeckParentId == null) "Tạo bộ thẻ mới" else "Tạo bộ thẻ con",
            initialName = "",
            confirmLabel = "Tạo",
            onDismiss = { showCreateDeckDialog = false },
            onConfirm = { name ->
                viewModel.createDeck(name, createDeckParentId)
                showCreateDeckDialog = false
            }
        )
    }

    renamingDeck?.let { target ->
        DeckNameDialog(
            title = "Đổi tên bộ thẻ",
            initialName = target.deck.name,
            confirmLabel = "Lưu",
            onDismiss = { renamingDeck = null },
            onConfirm = { newName ->
                viewModel.renameDeck(target.deck.id, newName)
                renamingDeck = null
            }
        )
    }

    editingOptions?.let { options ->
        DeckOptionsDialog(
            options = options,
            onDismiss = { viewModel.dismissDeckOptions() },
            onSave = { updated -> viewModel.saveDeckOptions(updated) }
        )
    }
}

@Composable
private fun DeckRowCard(
    item: DeckWithCounts,
    onClick: () -> Unit,
    onAddCard: () -> Unit,
    onImportCsv: () -> Unit,
    onExportCsv: () -> Unit,
    onCreateSubdeck: () -> Unit,
    onRename: () -> Unit,
    onOpenOptions: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (item.depth * 16).dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.deck.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${item.totalCards} thẻ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CountBadge(count = item.newCount, color = FlipMeColors.NewBlue)
                CountBadge(count = item.learningCount, color = FlipMeColors.LearningOrange)
                CountBadge(count = item.reviewCount, color = FlipMeColors.ReviewGreen)
            }

            Spacer(modifier = Modifier.width(4.dp))

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Tùy chọn bộ thẻ")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Thêm thẻ vào bộ này") },
                        onClick = {
                            menuExpanded = false
                            onAddCard()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Nhập thẻ từ file CSV") },
                        onClick = {
                            menuExpanded = false
                            onImportCsv()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Xuất bộ thẻ ra CSV") },
                        onClick = {
                            menuExpanded = false
                            onExportCsv()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Tạo bộ thẻ con") },
                        onClick = {
                            menuExpanded = false
                            onCreateSubdeck()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Cài đặt giới hạn & FSRS") },
                        onClick = {
                            menuExpanded = false
                            onOpenOptions()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Đổi tên") },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Xóa bộ thẻ", color = FlipMeColors.AgainRed) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CountBadge(count: Int, color: Color) {
    Text(
        text = count.toString(),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = if (count > 0) color else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    )
}

@Composable
private fun DeckNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Tên bộ thẻ") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun DeckOptionsDialog(
    options: DeckOptions,
    onDismiss: () -> Unit,
    onSave: (DeckOptions) -> Unit
) {
    var newPerDay by remember { mutableStateOf(options.newCardsPerDay.toString()) }
    var reviewPerDay by remember { mutableStateOf(options.maxReviewsPerDay.toString()) }
    var retention by remember { mutableStateOf((options.desiredRetention * 100).toInt().toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cài đặt FSRS & Giới hạn") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = newPerDay,
                    onValueChange = { newPerDay = it.filter(Char::isDigit) },
                    label = { Text("Thẻ mới tối đa / ngày") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reviewPerDay,
                    onValueChange = { reviewPerDay = it.filter(Char::isDigit) },
                    label = { Text("Thẻ ôn tập tối đa / ngày") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = retention,
                    onValueChange = { retention = it.filter(Char::isDigit) },
                    label = { Text("Tỷ lệ ghi nhớ mục tiêu (%) [70-99]") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val updated = options.copy(
                        newCardsPerDay = newPerDay.toIntOrNull() ?: options.newCardsPerDay,
                        maxReviewsPerDay = reviewPerDay.toIntOrNull() ?: options.maxReviewsPerDay,
                        desiredRetention = ((retention.toIntOrNull() ?: 90).coerceIn(70, 99)) / 100.0
                    )
                    onSave(updated)
                }
            ) {
                Text("Lưu")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}
