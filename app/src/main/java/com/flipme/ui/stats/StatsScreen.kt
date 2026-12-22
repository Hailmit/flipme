package com.flipme.ui.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flipme.domain.model.DailyReviewStat
import com.flipme.ui.theme.FlipMeBrandIcon
import com.flipme.ui.theme.FlipMeColors

private enum class StatsRange(val label: String, val periodTitle: String) {
    WEEK("7 ngày", "7 ngày qua"),
    MONTH("1 tháng", "30 ngày qua"),
    YEAR("1 năm", "12 tháng qua")
}

private val TOPIC_BAR_COLORS = listOf(
    FlipMeColors.ReviewGreen,
    FlipMeColors.NewBlue,
    FlipMeColors.LearningOrange,
    FlipMeColors.EasyCyan,
    Color(0xFFA855F7)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    viewModel: StatsViewModel = hiltViewModel()
) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    var selectedRange by remember { mutableStateOf(StatsRange.WEEK) }

    val activeSeries = when (selectedRange) {
        StatsRange.WEEK -> stats.last7Days
        StatsRange.MONTH -> stats.last30Days
        StatsRange.YEAR -> stats.last12Months
    }
    val periodReviews = activeSeries.sumOf { it.reviewCount }
    val periodMinutes = activeSeries.sumOf { it.studyMinutes }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlipMeBrandIcon(size = 28.dp)
                        Text("Thống kê học tập", fontWeight = FontWeight.Bold)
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
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Forest-style Period Switcher: 7 ngày | 1 tháng | 1 năm
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                StatsRange.entries.forEachIndexed { idx, range ->
                    SegmentedButton(
                        selected = selectedRange == range,
                        onClick = { selectedRange = range },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = StatsRange.entries.size),
                        icon = {}
                    ) {
                        Text(range.label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Forest-style Hero Summary Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = selectedRange.periodTitle,
                    value = "$periodReviews thẻ",
                    subtitle = "Tập trung: ${formatMinutes(periodMinutes)}",
                    accent = FlipMeColors.ReviewGreen,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Chuỗi & Trí nhớ",
                    value = "${stats.currentStreakDays} ngày",
                    subtitle = "Tỷ lệ nhớ: ${stats.retentionPercent}%",
                    accent = FlipMeColors.LearningOrange,
                    modifier = Modifier.weight(1f)
                )
            }

            // Main Chart Card (Bar chart for Week/Year, Heatmap + Bar for Month)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (selectedRange) {
                                StatsRange.WEEK -> "Nhịp độ học 7 ngày"
                                StatsRange.MONTH -> "Lịch nhiệt & nhịp độ 30 ngày"
                                StatsRange.YEAR -> "Tổng quan 12 tháng"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Hôm nay: ${stats.reviewedToday}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    when (selectedRange) {
                        StatsRange.MONTH -> {
                            ForestHeatmapGrid(series = activeSeries)
                            Spacer(modifier = Modifier.height(14.dp))
                            CompactBarChart(series = activeSeries, showValues = false, labelStep = 5)
                        }
                        StatsRange.WEEK -> {
                            CompactBarChart(series = activeSeries, showValues = true, labelStep = 1)
                        }
                        StatsRange.YEAR -> {
                            CompactBarChart(series = activeSeries, showValues = true, labelStep = 1)
                        }
                    }
                }
            }

            // Forest-style Topic / Deck Distribution
            if (stats.topDeckShares.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Phân bố theo chủ đề",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        stats.topDeckShares.forEachIndexed { index, share ->
                            val barColor = TOPIC_BAR_COLORS[index % TOPIC_BAR_COLORS.size]
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = share.deckName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${share.reviewCount} lượt (${share.percent}%)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = barColor,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((share.percent / 100f).coerceIn(0.04f, 1f))
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(50))
                                            .background(barColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Card Maturity Breakdown
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Phân bố trạng thái thẻ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val totalCards = (stats.newCardsTotal + stats.learningCardsTotal + stats.youngCardsTotal + stats.matureCardsTotal).coerceAtLeast(1)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        if (stats.newCardsTotal > 0) {
                            Box(Modifier.weight(stats.newCardsTotal.toFloat() / totalCards).fillMaxSize().background(FlipMeColors.NewBlue))
                        }
                        if (stats.learningCardsTotal > 0) {
                            Box(Modifier.weight(stats.learningCardsTotal.toFloat() / totalCards).fillMaxSize().background(FlipMeColors.LearningOrange))
                        }
                        if (stats.youngCardsTotal > 0) {
                            Box(Modifier.weight(stats.youngCardsTotal.toFloat() / totalCards).fillMaxSize().background(FlipMeColors.EasyCyan))
                        }
                        if (stats.matureCardsTotal > 0) {
                            Box(Modifier.weight(stats.matureCardsTotal.toFloat() / totalCards).fillMaxSize().background(FlipMeColors.ReviewGreen))
                        }
                    }
                    DistributionRow("Thẻ mới (New)", stats.newCardsTotal, FlipMeColors.NewBlue)
                    DistributionRow("Đang học (Learning)", stats.learningCardsTotal, FlipMeColors.LearningOrange)
                    DistributionRow("Thẻ non (Young < 21d)", stats.youngCardsTotal, FlipMeColors.EasyCyan)
                    DistributionRow("Thẻ vững (Mature ≥ 21d)", stats.matureCardsTotal, FlipMeColors.ReviewGreen)
                }
            }
        }
    }
}

@Composable
private fun ForestHeatmapGrid(series: List<DailyReviewStat>) {
    val maxCount = (series.maxOfOrNull { it.reviewCount } ?: 1).coerceAtLeast(1)
    val rows = series.chunked(10)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { day ->
                    val intensity = if (day.reviewCount == 0) 0f else (day.reviewCount.toFloat() / maxCount).coerceIn(0.22f, 1f)
                    val cellColor = if (day.reviewCount == 0) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        FlipMeColors.ReviewGreen.copy(alpha = intensity)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(cellColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = day.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (intensity > 0.55f) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactBarChart(
    series: List<DailyReviewStat>,
    showValues: Boolean,
    labelStep: Int
) {
    val maxCount = (series.maxOfOrNull { it.reviewCount } ?: 1).coerceAtLeast(1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp),
        horizontalArrangement = Arrangement.spacedBy(if (series.size > 15) 2.dp else 4.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        series.forEachIndexed { idx, item ->
            val fraction = (item.reviewCount.toFloat() / maxCount).coerceIn(0.06f, 1f)
            val isLast = idx == series.lastIndex
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier.weight(1f)
            ) {
                if (showValues) {
                    Text(
                        text = if (item.reviewCount > 0) "${item.reviewCount}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (series.size > 15) 0.85f else 0.58f)
                        .height((84 * fraction).dp)
                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                        .background(
                            when {
                                item.reviewCount == 0 -> MaterialTheme.colorScheme.surfaceVariant
                                isLast -> FlipMeColors.ReviewGreen
                                else -> MaterialTheme.colorScheme.primary
                            }
                        )
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = if (idx % labelStep == 0 || isLast) item.label else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

private fun formatMinutes(minutes: Int): String = when {
    minutes < 60 -> "$minutes phút"
    else -> "${minutes / 60}g ${minutes % 60}p"
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DistributionRow(label: String, count: Int, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            text = "$count thẻ",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = color
        )
    }
}
