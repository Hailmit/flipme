package com.flipme.ui.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.flipme.domain.cloze.ClozeParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorScreen(
    onBack: () -> Unit,
    viewModel: NoteEditorViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val decks by viewModel.decks.collectAsStateWithLifecycle()
    val noteTypes by viewModel.noteTypes.collectAsStateWithLifecycle()

    var deckMenuExpanded by remember { mutableStateOf(false) }
    var typeMenuExpanded by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }

    val frontPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.setFrontImageFromUri(uri)
    }

    val backPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.setBackImageFromUri(uri)
    }

    LaunchedEffect(state.isSaved) {
        if (state.isSaved) onBack()
    }

    val selectedDeck = decks.firstOrNull { it.id == state.selectedDeckId } ?: decks.firstOrNull()
    val selectedType = noteTypes.firstOrNull { it.id == state.selectedNoteTypeId } ?: noteTypes.firstOrNull()
    val isCloze = state.selectedNoteTypeId == 3L
    val canSave = (state.front.isNotBlank() || state.frontImage.isNotBlank()) &&
        (isCloze || state.back.isNotBlank() || state.backImage.isNotBlank())

    var frontFieldValue by remember { mutableStateOf(TextFieldValue(state.front)) }
    LaunchedEffect(state.front) {
        if (state.front != frontFieldValue.text) {
            frontFieldValue = TextFieldValue(
                text = state.front,
                selection = TextRange(state.front.length)
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                title = {
                    Text(if (state.noteId == null) "Thêm thẻ mới" else "Sửa thẻ")
                },
                actions = {
                    IconButton(
                        onClick = { showPreview = true },
                        enabled = state.front.isNotBlank() || state.back.isNotBlank() || state.frontImage.isNotBlank() || state.backImage.isNotBlank()
                    ) {
                        Icon(Icons.Outlined.Visibility, contentDescription = "Xem trước")
                    }
                    IconButton(
                        onClick = { viewModel.save() },
                        enabled = canSave
                    ) {
                        Icon(Icons.Default.Check, contentDescription = "Lưu thẻ")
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ExposedDropdownMenuBox(
                expanded = deckMenuExpanded,
                onExpandedChange = { deckMenuExpanded = !deckMenuExpanded }
            ) {
                OutlinedTextField(
                    value = selectedDeck?.fullName ?: "Chọn bộ thẻ",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Bộ thẻ (Deck)") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = deckMenuExpanded) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = deckMenuExpanded,
                    onDismissRequest = { deckMenuExpanded = false }
                ) {
                    decks.forEach { deck ->
                        DropdownMenuItem(
                            text = { Text(deck.fullName) },
                            onClick = {
                                viewModel.selectDeck(deck.id)
                                deckMenuExpanded = false
                            }
                        )
                    }
                }
            }

            if (state.noteId == null) {
                ExposedDropdownMenuBox(
                    expanded = typeMenuExpanded,
                    onExpandedChange = { typeMenuExpanded = !typeMenuExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedType?.name ?: "Basic",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Loại thẻ (Note Type)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = typeMenuExpanded,
                        onDismissRequest = { typeMenuExpanded = false }
                    ) {
                        noteTypes.forEach { type ->
                            DropdownMenuItem(
                                text = { Text(type.name) },
                                onClick = {
                                    viewModel.selectNoteType(type.id)
                                    typeMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            if (isCloze) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Bôi đen từ khóa rồi bấm nút bên phải để đục lỗ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = {
                            val text = frontFieldValue.text
                            val start = frontFieldValue.selection.min.coerceIn(0, text.length)
                            val end = frontFieldValue.selection.max.coerceIn(0, text.length)
                            val nextNum = ClozeParser.nextClozeNumber(text)
                            val selected = text.substring(start, end)
                            val wrapped = "{{c$nextNum::$selected}}"
                            val newText = text.substring(0, start) + wrapped + text.substring(end)
                            val cursorPos = if (selected.isEmpty()) {
                                start + "{{c$nextNum::".length
                            } else {
                                start + wrapped.length
                            }
                            frontFieldValue = TextFieldValue(newText, TextRange(cursorPos))
                            viewModel.updateFront(newText)
                        }
                    ) {
                        Text("[...] Đục lỗ")
                    }
                }
            }

            OutlinedTextField(
                value = frontFieldValue,
                onValueChange = {
                    frontFieldValue = it
                    viewModel.updateFront(it.text)
                },
                label = {
                    Text(
                        if (isCloze) "Nội dung Cloze (VD: {{c1::từ khóa}})"
                        else "Mặt trước (Câu hỏi / Từ vựng)"
                    )
                },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            ImageAttachmentRow(
                label = "Ảnh mặt trước",
                imageModel = viewModel.mediaStorage.resolveImageModel(state.frontImage),
                onPickImage = {
                    frontPhotoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemoveImage = { viewModel.clearFrontImage() }
            )

            OutlinedTextField(
                value = state.back,
                onValueChange = { viewModel.updateBack(it) },
                label = {
                    Text(
                        if (isCloze) "Ghi chú thêm (tùy chọn, hiện khi lật đáp án)"
                        else "Mặt sau (Đáp án / Giải thích)"
                    )
                },
                minLines = if (isCloze) 2 else 4,
                modifier = Modifier.fillMaxWidth()
            )

            ImageAttachmentRow(
                label = "Ảnh mặt sau",
                imageModel = viewModel.mediaStorage.resolveImageModel(state.backImage),
                onPickImage = {
                    backPhotoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemoveImage = { viewModel.clearBackImage() }
            )

            OutlinedTextField(
                value = state.tagsInput,
                onValueChange = { viewModel.updateTags(it) },
                label = { Text("Nhãn (Tags, cách nhau bởi dấu phẩy)") },
                placeholder = { Text("VD: ielts, vocab") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showPreview) {
        AlertDialog(
            onDismissRequest = { showPreview = false },
            title = { Text("Xem trước thẻ") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val previewFront = if (isCloze) {
                        val firstNum = ClozeParser.extractClozeNumbers(state.front).firstOrNull() ?: 1
                        ClozeParser.renderFrontText(state.front, firstNum)
                    } else {
                        state.front
                    }
                    val previewBack = if (isCloze) {
                        val firstNum = ClozeParser.extractClozeNumbers(state.front).firstOrNull() ?: 1
                        val revealed = ClozeParser.renderBackText(state.front, firstNum)
                        if (state.back.isNotBlank()) "$revealed\n\n${state.back}" else revealed
                    } else {
                        state.back
                    }
                    Text(
                        text = previewFront.ifBlank { "(Trống)" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    viewModel.mediaStorage.resolveImageModel(state.frontImage)?.let { model ->
                        AsyncImage(
                            model = model,
                            contentDescription = "Ảnh mặt trước",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                    HorizontalDivider()
                    Text(
                        text = previewBack.ifBlank { "(Trống)" },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    viewModel.mediaStorage.resolveImageModel(state.backImage)?.let { model ->
                        AsyncImage(
                            model = model,
                            contentDescription = "Ảnh mặt sau",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPreview = false }) { Text("Đóng") }
            }
        )
    }
}

@Composable
private fun ImageAttachmentRow(
    label: String,
    imageModel: Any?,
    onPickImage: () -> Unit,
    onRemoveImage: () -> Unit
) {
    if (imageModel == null) {
        OutlinedButton(onClick = onPickImage) {
            Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Thêm $label")
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box {
                AsyncImage(
                    model = imageModel,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = label, style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onPickImage) { Text("Đổi ảnh") }
                    FilledTonalIconButton(onClick = onRemoveImage, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Gỡ ảnh", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
