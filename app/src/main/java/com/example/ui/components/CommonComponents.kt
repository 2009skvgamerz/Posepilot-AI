package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.AlignmentStage
import com.example.ui.theme.AlignmentAlmost
import com.example.ui.theme.AlignmentGood
import com.example.ui.theme.AlignmentReady
import com.example.ui.theme.AlignmentWarning

/**
 * Crisp geometric PosePilot brand mark mirroring the adaptive launcher icon:
 * four viewfinder corner brackets framing a minimal figure dot & arc.
 */
@Composable
fun PosePilotLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(size * 0.28f),
        color = Color(0xFF0E1319)
    ) {
        Canvas(modifier = Modifier.padding(size * 0.16f)) {
            val w = this.size.width
            val h = this.size.height
            val corner = w * 0.28f
            val stroke = w * 0.10f
            val bracketColor = Color(0xFFF5F7FA)

            // Top-left
            drawLine(bracketColor, Offset(0f, 0f), Offset(corner, 0f), stroke, StrokeCap.Square)
            drawLine(bracketColor, Offset(0f, 0f), Offset(0f, corner), stroke, StrokeCap.Square)
            // Top-right
            drawLine(bracketColor, Offset(w, 0f), Offset(w - corner, 0f), stroke, StrokeCap.Square)
            drawLine(bracketColor, Offset(w, 0f), Offset(w, corner), stroke, StrokeCap.Square)
            // Bottom-left
            drawLine(bracketColor, Offset(0f, h), Offset(corner, h), stroke, StrokeCap.Square)
            drawLine(bracketColor, Offset(0f, h), Offset(0f, h - corner), stroke, StrokeCap.Square)
            // Bottom-right
            drawLine(bracketColor, Offset(w, h), Offset(w - corner, h), stroke, StrokeCap.Square)
            drawLine(bracketColor, Offset(w, h), Offset(w, h - corner), stroke, StrokeCap.Square)

            // Inner stylized pose cue
            drawCircle(accent, radius = w * 0.13f, center = Offset(w * 0.50f, h * 0.30f))
            drawLine(accent, Offset(w * 0.50f, h * 0.45f), Offset(w * 0.50f, h * 0.66f), stroke * 1.15f, StrokeCap.Round)
            drawLine(accent, Offset(w * 0.31f, h * 0.52f), Offset(w * 0.69f, h * 0.48f), stroke * 0.95f, StrokeCap.Round)
            drawLine(accent, Offset(w * 0.50f, h * 0.66f), Offset(w * 0.36f, h * 0.84f), stroke * 0.95f, StrokeCap.Round)
            drawLine(accent, Offset(w * 0.50f, h * 0.66f), Offset(w * 0.66f, h * 0.82f), stroke * 0.95f, StrokeCap.Round)
        }
    }
}

fun alignmentColor(stage: AlignmentStage): Color = when (stage) {
    AlignmentStage.READY_TO_CAPTURE -> AlignmentReady
    AlignmentStage.GOOD_ALIGNMENT -> AlignmentGood
    AlignmentStage.ALMOST_ALIGNED -> AlignmentAlmost
    AlignmentStage.GETTING_STARTED -> AlignmentAlmost
    AlignmentStage.LOW_CONFIDENCE -> AlignmentWarning
    AlignmentStage.NO_SUBJECT -> Color(0xFF98A2B3)
}

@Composable
fun AlignmentPill(
    stage: AlignmentStage,
    percent: Int? = null,
    showPercent: Boolean = true,
    modifier: Modifier = Modifier
) {
    val dot = alignmentColor(stage)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.70f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Text(
                text = stage.label,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White
            )
            if (showPercent && percent != null && percent > 0 &&
                stage != AlignmentStage.NO_SUBJECT
            ) {
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = dot
                )
            }
        }
    }
}

@Composable
fun ReadinessRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 6.dp
) {
    Canvas(modifier = modifier) {
        val px = strokeWidth.toPx()
        drawCircle(
            color = Color.White.copy(alpha = 0.16f),
            style = Stroke(width = px)
        )
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            style = Stroke(width = px, cap = StrokeCap.Round)
        )
    }
}
