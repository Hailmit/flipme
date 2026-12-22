package com.flipme.ui.decks

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flipme.domain.model.DeckOptions
import com.flipme.domain.model.DeckWithCounts
import com.flipme.ui.theme.FlipMeBrandIcon
import com.flipme.ui.theme.FlipMeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckListScreen(
    onOpenDeck: (Long) -> Unit,
    onStartQuiz: (Long) -> Unit,
    onAddCard: (Long) -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenGuide: () -> Unit,
    viewModel: DeckListViewModel = hiltViewModel()
) {
    val decks by viewModel.decks.collectAsStateWithLifecycle()
    val dailyGoal by viewModel.dailyGoal.collectAsStateWithLifecycle()
    val reviewedToday by viewModel.reviewedToday.collectAsStateWithLifecycle()
    val editingOptions by viewModel.selectedDeckOptions.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val exportedCsv by viewModel.exportedCsv.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showAddSheet by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var createDeckParentId by remember { mutableStateOf<Long?>(null) }
    var showCreateDeckDialog by remember { mutableStateOf(false) }
    var renamingDeck by remember { mutableStateOf<DeckWithCounts?>(null) }
    var csvImportTargetDeckId by remember { mutableStateOf<Long?>(null) }
    var expandedDeckIds by remember { mutableStateOf(setOf<Long>()) }

    val apkgPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importApkg(uri, fallbackName = "Anki Import")
        }
    }

    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val fileName = runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
                }
            }.getOrNull()?.substringBeforeLast('.')?.replace('_', ' ')?.trim()?.ifBlank { null }
                ?: "Gói bộ thẻ"
            viewModel.importZipPack(uri, rootName = fileName)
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

    val parentIdsWithChildren = remember(decks) {
        decks.mapNotNull { it.deck.parentId }.toSet()
    }
    val deckById = remember(decks) { decks.associateBy { it.deck.id } }
    val visibleDecks = remember(decks, expandedDeckIds) {
        decks.filter { item ->
            var parentId = item.deck.parentId
            var visible = true
            while (parentId != null) {
                if (parentId !in expandedDeckIds) {
                    visible = false
                    break
                }
                parentId = deckById[parentId]?.deck?.parentId
            }
            visible
        }
    }
    fun toggleAccordionDeck(targetId: Long) {
        expandedDeckIds = if (targetId in expandedDeckIds) {
            // Collapse target and any expanded descendants
            expandedDeckIds.filterNot { id ->
                var cur: Long? = id
                var isDesc = false
                while (cur != null) {
                    if (cur == targetId) {
                        isDesc = true
                        break
                    }
                    cur = deckById[cur]?.deck?.parentId
                }
                isDesc
            }.toSet()
        } else {
            // Accordion: keep only target and its ancestor chain, auto-collapsing all other parent topics
            val chain = mutableSetOf<Long>()
            var cur: Long? = targetId
            while (cur != null) {
                chain.add(cur)
                cur = deckById[cur]?.deck?.parentId
            }
            chain
        }
    }
    val rootDecks = remember(decks) { decks.filter { it.depth == 0 } }
    val totalDueToday = remember(rootDecks) {
        rootDecks.sumOf { it.newCount + it.learningCount + it.reviewCount }
    }
    val nextStudyDeck = remember(decks) {
        decks.firstOrNull { (it.learningCount + it.reviewCount + it.newCount) > 0 }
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
                        Text(
                            text = "FlipMe",
                            fontWeight = FontWeight.Bold
                        )
                    }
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
            FloatingActionButton(
                onClick = { showAddSheet = true },
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Thêm mới")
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
                        text = "Chưa có bộ thẻ nào.\nNhấn nút + để tạo hoặc tải bộ thẻ!",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "quick_study_banner") {
                        QuickStudyBanner(
                            reviewedToday = reviewedToday,
                            dailyGoal = dailyGoal,
                            totalDue = totalDueToday,
                            deckName = nextStudyDeck?.deck?.name,
                            onEditGoal = { showGoalDialog = true },
                            onStartStudy = { nextStudyDeck?.let { onOpenDeck(it.deck.id) } }
                        )
                    }

                    items(visibleDecks, key = { it.deck.id }) { item ->
                        val hasChildren = item.deck.id in parentIdsWithChildren
                        val isCollapsed = item.deck.id !in expandedDeckIds
                        DeckRowCard(
                            item = item,
                            hasChildren = hasChildren,
                            isCollapsed = isCollapsed,
                            onToggleCollapse = { toggleAccordionDeck(item.deck.id) },
                            onClick = {
                                if (hasChildren) {
                                    toggleAccordionDeck(item.deck.id)
                                } else {
                                    onOpenDeck(item.deck.id)
                                }
                            },
                            onStudyAllSubdecks = { onOpenDeck(item.deck.id) },
                            onStartQuiz = { onStartQuiz(item.deck.id) },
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

    if (showAddSheet) {
        ModalBottomSheet(onDismissRequest = { showAddSheet = false }) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    text = "Thêm nội dung",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                )
                ListItem(
                    headlineContent = { Text("Thêm thẻ mới") },
                    supportingContent = { Text("Tạo thẻ Basic, 2 chiều hoặc Cloze đục lỗ") },
                    leadingContent = { Icon(Icons.AutoMirrored.Outlined.NoteAdd, contentDescription = null) },
                    modifier = Modifier.clickable {
                        showAddSheet = false
                        val defaultDeckId = decks.firstOrNull()?.deck?.id ?: -1L
                        onAddCard(defaultDeckId)
                    }
                )
                ListItem(
                    headlineContent = { Text("Tạo bộ thẻ mới") },
                    supportingContent = { Text("Nhóm thẻ theo môn học hoặc chủ đề") },
                    leadingContent = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                    modifier = Modifier.clickable {
                        showAddSheet = false
                        createDeckParentId = null
                        showCreateDeckDialog = true
                    }
                )
                ListItem(
                    headlineContent = { Text("Nhập gói phân nhóm (.zip)") },
                    supportingContent = { Text("Tự động tạo bộ thẻ cha & các nhóm con từ nhiều file CSV") },
                    leadingContent = { Icon(Icons.Default.FolderZip, contentDescription = null) },
                    modifier = Modifier.clickable {
                        showAddSheet = false
                        zipPickerLauncher.launch(arrayOf("application/zip", "*/*"))
                    }
                )
                ListItem(
                    headlineContent = { Text("Nhập bộ thẻ Anki (.apkg)") },
                    supportingContent = { Text("Tự động giải nén thẻ, Cloze và ảnh media") },
                    leadingContent = { Icon(Icons.Default.FileOpen, contentDescription = null) },
                    modifier = Modifier.clickable {
                        showAddSheet = false
                        apkgPickerLauncher.launch(arrayOf("*/*"))
                    }
                )
                ListItem(
                    headlineContent = { Text("Tải từ Kho GitHub") },
                    supportingContent = { Text("Chọn file .csv, .txt, .apkg về học offline") },
                    leadingContent = { Icon(Icons.Default.CloudDownload, contentDescription = null) },
                    modifier = Modifier.clickable {
                        showAddSheet = false
                        onOpenLibrary()
                    }
                )
            }
        }
    }

    if (showGoalDialog) {
        DailyGoalSliderDialog(
            currentGoal = dailyGoal,
            onDismiss = { showGoalDialog = false },
            onSave = { newGoal ->
                viewModel.setDailyGoal(newGoal)
                showGoalDialog = false
            }
        )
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
private fun QuickStudyBanner(
    reviewedToday: Int,
    dailyGoal: Int,
    totalDue: Int,
    deckName: String?,
    onEditGoal: () -> Unit,
    onStartStudy: () -> Unit
) {
    val goalReached = reviewedToday >= dailyGoal
    val progress = (reviewedToday.toFloat() / dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val accentColor = if (goalReached) FlipMeColors.ReviewGreen else MaterialTheme.colorScheme.primary

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (goalReached) {
            FlipMeColors.ReviewGreen.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        },
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onEditGoal)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (goalReached) {
                                "Đạt mục tiêu! ($reviewedToday / $dailyGoal thẻ)"
                            } else {
                                "Mục tiêu hôm nay: $reviewedToday / $dailyGoal thẻ"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (goalReached) FlipMeColors.ReviewGreen else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Chỉnh mục tiêu",
                            modifier = Modifier.size(15.dp),
                            tint = if (goalReached) FlipMeColors.ReviewGreen else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )
                    }
                    Text(
                        text = if (deckName != null) "Tiếp tục với $deckName" else "Đã hoàn thành hết thẻ đến hạn ($totalDue)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (deckName != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onStartStudy,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Học ngay", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = accentColor,
                trackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
            )
        }
    }
}

@Composable
private fun DailyGoalSliderDialog(
    currentGoal: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var sliderVal by remember { mutableFloatStateOf(currentGoal.toFloat()) }
    val roundedGoal = ((sliderVal / 5f).toInt() * 5).coerceIn(5, 100)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mục tiêu học mỗi ngày") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "$roundedGoal thẻ / ngày",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Slider(
                    value = sliderVal,
                    onValueChange = { sliderVal = it },
                    valueRange = 5f..100f,
                    steps = 18,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(10, 20, 30, 50).forEach { preset ->
                        FilterChip(
                            selected = roundedGoal == preset,
                            onClick = { sliderVal = preset.toFloat() },
                            label = { Text("$preset") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(roundedGoal) }) { Text("Lưu") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        }
    )
}

@Composable
private fun DeckRowCard(
    item: DeckWithCounts,
    hasChildren: Boolean,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onClick: () -> Unit,
    onStudyAllSubdecks: () -> Unit,
    onStartQuiz: () -> Unit,
    onAddCard: () -> Unit,
    onImportCsv: () -> Unit,
    onExportCsv: () -> Unit,
    onCreateSubdeck: () -> Unit,
    onRename: () -> Unit,
    onOpenOptions: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val isExpandedParent = hasChildren && !isCollapsed
    val containerColor = if (isExpandedParent) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (isExpandedParent) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (item.depth * 14).dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(if (isExpandedParent) 1.5.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (hasChildren) 4.dp else 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasChildren) {
                IconButton(onClick = onToggleCollapse, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                        contentDescription = if (isCollapsed) "Mở rộng" else "Thu gọn",
                        tint = if (isExpandedParent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.deck.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isExpandedParent) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${item.totalCards} thẻ",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CountPill(count = item.newCount, color = FlipMeColors.NewBlue)
                CountPill(count = item.learningCount, color = FlipMeColors.LearningOrange)
                CountPill(count = item.reviewCount, color = FlipMeColors.ReviewGreen)
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = "Tùy chọn bộ thẻ",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (hasChildren) {
                        DropdownMenuItem(
                            text = { Text("Học trộn tất cả nhóm con") },
                            onClick = {
                                menuExpanded = false
                                onStudyAllSubdecks()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Trắc nghiệm nhanh (A/B/C/D)") },
                        onClick = {
                            menuExpanded = false
                            onStartQuiz()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Thêm thẻ vào bộ này") },
                        onClick = {
                            menuExpanded = false
                            onAddCard()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Nhập từ CSV / TXT") },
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
private fun CountPill(count: Int, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (count > 0) color.copy(alpha = 0.13f) else Color.Transparent
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (count > 0) FontWeight.Bold else FontWeight.Normal,
            color = if (count > 0) color else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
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
