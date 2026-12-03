package com.stopscroll.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/** Logo StopScroll : un scroll (chevron) qui s'arrête sur une barre, dans un anneau. */
@Composable
fun StopScrollLogo(logoSize: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(logoSize)) {
        val s = this.size.minDimension
        val u = s / 108f
        drawRoundRect(
            brush = Brush.linearGradient(
                listOf(Color(0xFF4DA3FF), Color(0xFF0A4A9E)),
                start = Offset.Zero,
                end = Offset(s, s)
            ),
            cornerRadius = CornerRadius(24f * u, 24f * u)
        )
        val c = Offset(s / 2f, s / 2f)
        val k = 1.5f * u
        drawCircle(Color.White, radius = 26f * k, center = c, style = Stroke(5f * k))
        val chevron = Path().apply {
            moveTo(c.x - 12f * k, c.y - 11f * k)
            lineTo(c.x, c.y + 1f * k)
            lineTo(c.x + 12f * k, c.y - 11f * k)
        }
        drawPath(
            chevron,
            Color.White,
            style = Stroke(6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawLine(
            color = GlassGold,
            start = Offset(c.x - 12f * k, c.y + 12f * k),
            end = Offset(c.x + 12f * k, c.y + 12f * k),
            strokeWidth = 6f * k,
            cap = StrokeCap.Round
        )
    }
}
