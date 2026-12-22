package com.flipme.ui.quiz

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flipme.ui.reviewer.detectTtsLocale
import com.flipme.ui.theme.FlipMeColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizScreen(
    onBack: () -> Unit,
    viewModel: QuizViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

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

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        tts?.let {
            it.language = detectTtsLocale(clean)
            it.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "flipme_quiz_tts")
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
                    Text(
                        text = if (state.questions.isNotEmpty() && !state.isFinished) {
                            "Trắc nghiệm • ${state.currentIndex + 1}/${state.questions.size}"
                        } else {
                            "Trắc nghiệm nhanh"
                        },
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    state.currentQuestion?.let { q ->
                        if (!state.isFinished) {
                            IconButton(onClick = { speak(q.card.question) }) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Đọc câu hỏi")
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            state.questions.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Bộ thẻ chưa có đủ thẻ để tạo trắc nghiệm.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(onClick = onBack) { Text("Quay lại") }
                }
            }

            state.isFinished -> {
                val pct = ((state.correctCount * 100.0) / state.questions.size.coerceAtLeast(1)).toInt()
                Column(
                    modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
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
                        text = "Kết quả: $pct%",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = FlipMeColors.ReviewGreen
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Đúng ${state.correctCount} / ${state.questions.size} câu (${state.deckName})",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    if (state.wrongQuestions.isNotEmpty()) {
                        Button(
                            onClick = { viewModel.retryWrongQuestions() },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = "Ôn lại ${state.wrongQuestions.size} câu vừa sai",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = onBack) { Text("Quay về") }
                        if (state.wrongQuestions.isNotEmpty()) {
                            OutlinedButton(onClick = { viewModel.startNewQuiz() }) { Text("Làm đề mới") }
                        } else {
                            Button(onClick = { viewModel.startNewQuiz() }) { Text("Làm lại") }
                        }
                    }
                }
            }

            else -> {
                val q = state.currentQuestion!!
                val progress = (state.currentIndex + 1).toFloat() / state.questions.size.coerceAtLeast(1)
                val letters = listOf("A", "B", "C", "D")

                Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = state.deckName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Đúng: ${state.correctCount}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = FlipMeColors.ReviewGreen
                            )
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = q.card.question,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        q.options.forEachIndexed { idx, optionText ->
                            val selected = state.selectedOptionIndex
                            val isAnswered = selected != null
                            val isCorrect = idx == q.correctIndex
                            val isChosenWrong = selected == idx && !isCorrect

                            val bgColor = when {
                                !isAnswered -> MaterialTheme.colorScheme.surface
                                isCorrect -> FlipMeColors.ReviewGreen.copy(alpha = 0.16f)
                                isChosenWrong -> FlipMeColors.AgainRed.copy(alpha = 0.16f)
                                else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                            }
                            val borderColor = when {
                                !isAnswered -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                                isCorrect -> FlipMeColors.ReviewGreen
                                isChosenWrong -> FlipMeColors.AgainRed
                                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            }

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isAnswered) { viewModel.selectOption(idx) },
                                shape = RoundedCornerShape(14.dp),
                                color = bgColor,
                                border = BorderStroke(1.dp, borderColor)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isAnswered && isCorrect) FlipMeColors.ReviewGreen else MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = letters.getOrElse(idx) { "${idx + 1}" },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isAnswered && isCorrect) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = optionText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    if (state.selectedOptionIndex != null) {
                        Button(
                            onClick = {
                                tts?.stop()
                                viewModel.nextQuestion()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .height(54.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = if (state.currentIndex + 1 < state.questions.size) "Câu tiếp theo" else "Xem kết quả",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
