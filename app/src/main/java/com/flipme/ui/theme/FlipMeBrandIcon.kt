package com.flipme.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Theme-adaptive FlipMe brand logo (two symmetric flip triangles, center bar, curved flip arrow).
 */
@Composable
fun FlipMeBrandIcon(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    val fillColor = MaterialTheme.colorScheme.primary
    val strokeColor = MaterialTheme.colorScheme.onSurface
    val accentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)

    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 32f
        val stroke = Stroke(width = 2.0f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val thinStroke = Stroke(width = 1.7f * s, cap = StrokeCap.Round)

        // Top triangle
        val topTri = Path().apply {
            moveTo(12.2f * s, 5.2f * s)
            lineTo(24.6f * s, 5.2f * s)
            lineTo(18.4f * s, 13.0f * s)
            close()
        }
        drawPath(topTri, color = fillColor)
        drawPath(topTri, color = strokeColor, style = stroke)

        // Bottom triangle
        val botTri = Path().apply {
            moveTo(12.2f * s, 26.8f * s)
            lineTo(24.6f * s, 26.8f * s)
            lineTo(18.4f * s, 19.0f * s)
            close()
        }
        drawPath(botTri, color = fillColor)
        drawPath(botTri, color = strokeColor, style = stroke)

        // Center divider bar
        drawLine(
            color = strokeColor,
            start = Offset(12.5f * s, 16f * s),
            end = Offset(24.3f * s, 16f * s),
            strokeWidth = 2.2f * s,
            cap = StrokeCap.Round
        )

        // Curved flip arrow on left
        drawArc(
            color = strokeColor,
            startAngle = 122f,
            sweepAngle = 116f,
            useCenter = false,
            topLeft = Offset(5.2f * s, 8.2f * s),
            size = androidx.compose.ui.geometry.Size(12.5f * s, 15.6f * s),
            style = stroke
        )
        val arrowHead = Path().apply {
            moveTo(6.2f * s, 24.0f * s)
            lineTo(10.5f * s, 24.0f * s)
            lineTo(10.5f * s, 19.8f * s)
        }
        drawPath(arrowHead, color = strokeColor, style = stroke)

        // Right accent dashes
        drawLine(accentColor, Offset(27.2f * s, 12.8f * s), Offset(27.2f * s, 14.5f * s), strokeWidth = thinStroke.width, cap = StrokeCap.Round)
        drawLine(accentColor, Offset(27.2f * s, 17.5f * s), Offset(27.2f * s, 19.2f * s), strokeWidth = thinStroke.width, cap = StrokeCap.Round)
        drawLine(accentColor, Offset(28.8f * s, 16.0f * s), Offset(30.3f * s, 16.0f * s), strokeWidth = thinStroke.width, cap = StrokeCap.Round)
    }
}
