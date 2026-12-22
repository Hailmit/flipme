package com.flipme.ui.reviewer

import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import java.util.Locale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.flipme.domain.cloze.ClozeParser
import com.flipme.domain.model.CardState
import com.flipme.domain.model.Rating
import com.flipme.ui.theme.FlipMeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewerScreen(
    onBack: () -> Unit,
    onEditNote: (noteId: Long, deckId: Long) -> Unit,
    viewModel: ReviewerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }

    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(context) {
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) tts = engine
        }
        onDispose {
            engine.stop()
            engine.shutdown()
        }
    }

    fun speakText(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        tts?.let {
            it.language = detectTtsLocale(clean)
            it.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "flipme_review_tts")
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val currentType = state.currentCard?.card?.state
                        DueCounter(
                            count = state.newRemaining,
                            color = FlipMeColors.NewBlue,
                            isCurrent = currentType == CardState.NEW
                        )
                        DueCounter(
                            count = state.learningRemaining,
                            color = FlipMeColors.LearningOrange,
                            isCurrent = currentType == CardState.LEARNING || currentType == CardState.RELEARNING
                        )
                        DueCounter(
                            count = state.reviewRemaining,
                            color = FlipMeColors.ReviewGreen,
                            isCurrent = currentType == CardState.REVIEW
                        )
                    }
                },
                actions = {
                    state.currentCard?.let { card ->
                        IconButton(onClick = {
                            val toRead = if (state.isFlipped) card.answer else card.question
                            speakText(toRead)
                        }) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Đọc phát âm")
                        }
                    }
                    IconButton(
                        onClick = { viewModel.undoLastReview() },
                        enabled = state.canUndo
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Hoàn tác")
                    }
                    state.currentCard?.let { card ->
                        val flagIndex = card.card.flag.coerceIn(0, FlipMeColors.FlagColors.lastIndex)
                        IconButton(onClick = { viewModel.cycleFlag() }) {
                            Icon(
                                imageVector = if (flagIndex > 0) Icons.Filled.Flag else Icons.Outlined.Flag,
                                contentDescription = "Đánh dấu cờ",
                                tint = if (flagIndex > 0) FlipMeColors.FlagColors[flagIndex] else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Thêm")
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Sửa thẻ này") },
                                    onClick = {
                                        menuExpanded = false
                                        onEditNote(card.note.id, card.card.deckId)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Tạm ẩn hôm nay (Bury)") },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.buryCurrentCard()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Tạm ngưng thẻ (Suspend)") },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.suspendCurrentCard()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }

            state.currentCard == null -> {
                CongratsView(
                    reviewedCount = state.reviewedInSession,
                    onBack = onBack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                )
            }

            else -> {
                val studyCard = state.currentCard!!
                val density = LocalDensity.current.density
                val rotation by animateFloatAsState(
                    targetValue = if (state.isFlipped) 180f else 0f,
                    animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                    label = "cardFlip3D"
                )
                val showingBack = rotation > 90f

                val totalRemaining = (state.newRemaining + state.learningRemaining + state.reviewRemaining).coerceAtLeast(1)
                val sessionProgress = (state.reviewedInSession.toFloat() / (state.reviewedInSession + totalRemaining).toFloat()).coerceIn(0f, 1f)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    LinearProgressIndicator(
                        progress = { sessionProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = studyCard.deckName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .graphicsLayer {
                                    rotationY = rotation
                                    cameraDistance = 12f * density
                                }
                                .clickable { viewModel.flipCard() },
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            if (!showingBack) {
                                val frontStyled = buildCardAnnotatedText(
                                    studyCard = studyCard,
                                    isFront = true,
                                    highlightColor = FlipMeColors.NewBlue
                                )
                                FlashcardFace(
                                    badge = if (studyCard.isClozeCard) "CLOZE • C${studyCard.clozeNumber}" else "MẶT TRƯỚC",
                                    badgeColor = MaterialTheme.colorScheme.primary,
                                    styledText = frontStyled,
                                    imageModel = viewModel.mediaStorage.resolveImageModel(studyCard.questionImage),
                                    tags = emptyList(),
                                    footerHint = if (state.reviewedInSession == 0) "Chạm thẻ để lật" else ""
                                )
                            } else {
                                val backStyled = buildCardAnnotatedText(
                                    studyCard = studyCard,
                                    isFront = false,
                                    highlightColor = FlipMeColors.ReviewGreen
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { rotationY = 180f }
                                ) {
                                    FlashcardFace(
                                        badge = "ĐÁP ÁN",
                                        badgeColor = FlipMeColors.ReviewGreen,
                                        styledText = backStyled,
                                        imageModel = viewModel.mediaStorage.resolveImageModel(studyCard.answerImage),
                                        tags = studyCard.note.tags,
                                        footerHint = ""
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (!state.hasRevealedAnswer) {
                            Button(
                                onClick = { viewModel.flipCard() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text(
                                    text = "Lật thẻ",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RatingButton(
                                    label = "Lại",
                                    interval = state.previews[Rating.AGAIN]?.displayInterval.orEmpty(),
                                    color = FlipMeColors.AgainRed,
                                    onClick = { viewModel.rateCard(Rating.AGAIN) },
                                    modifier = Modifier.weight(1f)
                                )
                                RatingButton(
                                    label = "Khó",
                                    interval = state.previews[Rating.HARD]?.displayInterval.orEmpty(),
                                    color = FlipMeColors.HardAmber,
                                    onClick = { viewModel.rateCard(Rating.HARD) },
                                    modifier = Modifier.weight(1f)
                                )
                                RatingButton(
                                    label = "Tốt",
                                    interval = state.previews[Rating.GOOD]?.displayInterval.orEmpty(),
                                    color = FlipMeColors.ReviewGreen,
                                    onClick = { viewModel.rateCard(Rating.GOOD) },
                                    modifier = Modifier.weight(1f)
                                )
                                RatingButton(
                                    label = "Dễ",
                                    interval = state.previews[Rating.EASY]?.displayInterval.orEmpty(),
                                    color = FlipMeColors.EasyCyan,
                                    onClick = { viewModel.rateCard(Rating.EASY) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun detectTtsLocale(text: String): Locale {
    val hasJapanese = text.any { ch ->
        ch in '\u3040'..'\u30FF' || ch in '\u4E00'..'\u9FAF'
    }
    if (hasJapanese) return Locale.JAPANESE

    val vietChars = "ăâđêôơưàáảãạằắẳẵặầấẩẫậèéẻẽẹềếểễệìíỉĩịòóỏõọồốổỗộờớởỡợùúủũụừứửữựỳýỷỹỵ"
    val hasVietnamese = text.lowercase().any { it in vietChars }
    return if (hasVietnamese) Locale("vi", "VN") else Locale.US
}

private fun buildCardAnnotatedText(
    studyCard: com.flipme.domain.model.StudyCard,
    isFront: Boolean,
    highlightColor: Color
): AnnotatedString = buildAnnotatedString {
    if (!studyCard.isClozeCard) {
        append(if (isFront) studyCard.question else studyCard.answer)
        return@buildAnnotatedString
    }
    val segments = if (isFront) {
        ClozeParser.renderFrontSegments(studyCard.note.front, studyCard.clozeNumber)
    } else {
        ClozeParser.renderBackSegments(studyCard.note.front, studyCard.clozeNumber)
    }
    segments.forEach { seg ->
        if (seg.isHighlighted) {
            withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) {
                append(seg.text)
            }
        } else {
            append(seg.text)
        }
    }
    if (!isFront && studyCard.note.back.isNotBlank()) {
        append("\n\n")
        append(studyCard.note.back)
    }
}

@Composable
private fun FlashcardFace(
    badge: String,
    badgeColor: Color,
    styledText: AnnotatedString,
    imageModel: Any?,
    tags: List<String>,
    footerHint: String
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            color = badgeColor.copy(alpha = 0.12f),
            shape = RoundedCornerShape(50)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeColor,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (imageModel != null) {
                AsyncImage(
                    model = imageModel,
                    contentDescription = badge,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            Text(
                text = styledText,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            if (tags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = tags.joinToString("  •  ") { "#$it" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (footerHint.isNotEmpty()) {
            Text(
                text = footerHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun DueCounter(count: Int, color: Color, isCurrent: Boolean) {
    Text(
        text = count.toString(),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = color,
        textDecoration = if (isCurrent) TextDecoration.Underline else TextDecoration.None
    )
}

@Composable
private fun RatingButton(
    label: String,
    interval: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(58.dp),
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = interval,
                style = MaterialTheme.typography.labelSmall,
                color = color.copy(alpha = 0.9f)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
private fun CongratsView(
    reviewedCount: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = FlipMeColors.ReviewGreen,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Hoàn thành phiên học!",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (reviewedCount > 0) {
                "Bạn vừa ôn xong $reviewedCount thẻ. Hẹn gặp lại ở lượt ôn tiếp theo theo lịch FSRS!"
            } else {
                "Hiện tại không còn thẻ nào đến hạn trong bộ thẻ này."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onBack) {
            Text("Quay về danh sách bộ thẻ")
        }
    }
}
