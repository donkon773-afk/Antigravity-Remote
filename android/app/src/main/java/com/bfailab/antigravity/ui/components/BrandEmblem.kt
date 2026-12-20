package com.bfailab.antigravity.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bfailab.antigravity.ui.theme.AgyColors

@Composable
fun AntigravityBrandMark(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val corner = (size.value * 0.28f).dp
    Box(
        modifier = modifier
            .size(size)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(AgyColors.OrbitalIndigoContainer, AgyColors.CardSurface),
                ),
                shape = RoundedCornerShape(corner),
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        AgyColors.OrbitalIndigo.copy(alpha = 0.8f),
                        AgyColors.PlasmaCyan.copy(alpha = 0.6f),
                    ),
                ),
                shape = RoundedCornerShape(corner),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size * 0.68f)) {
            val w = this.size.width
            val h = this.size.height

            // Delta A silhouette
            val delta = Path().apply {
                moveTo(w * 0.50f, h * 0.12f)
                lineTo(w * 0.86f, h * 0.86f)
                lineTo(w * 0.69f, h * 0.86f)
                lineTo(w * 0.50f, h * 0.45f)
                lineTo(w * 0.31f, h * 0.86f)
                lineTo(w * 0.14f, h * 0.86f)
                close()
            }
            drawPath(
                path = delta,
                brush = Brush.verticalGradient(
                    colors = listOf(AgyColors.PlasmaCyan, AgyColors.OrbitalIndigo),
                ),
            )

            // Orbital arc across delta
            val orbit = Path().apply {
                moveTo(w * 0.06f, h * 0.68f)
                cubicTo(
                    w * 0.30f, h * 0.46f,
                    w * 0.72f, h * 0.42f,
                    w * 0.94f, h * 0.58f,
                )
            }
            drawPath(
                path = orbit,
                color = AgyColors.PlasmaCyan,
                style = Stroke(width = w * 0.075f, cap = StrokeCap.Round),
            )

            // Orbital node spark
            drawCircle(
                color = AgyColors.TextPrimary,
                radius = w * 0.055f,
                center = Offset(w * 0.84f, h * 0.52f),
            )
        }
    }
}
