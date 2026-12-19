package com.myremotecon.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun AppBrandIcon(appId: String, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(36.dp)) {
        val w = size.width
        val h = size.height
        when (appId) {
            "youtube" -> {
                drawRoundRect(
                    color = Color(0xFFFF0033),
                    cornerRadius = CornerRadius(w * 0.22f, h * 0.22f),
                )
                val play = Path().apply {
                    moveTo(w * 0.40f, h * 0.30f)
                    lineTo(w * 0.40f, h * 0.70f)
                    lineTo(w * 0.72f, h * 0.50f)
                    close()
                }
                drawPath(play, Color.White)
            }
            "netflix" -> {
                drawRoundRect(Color(0xFF141414), cornerRadius = CornerRadius(10f, 10f))
                drawRect(Color(0xFFE50914), topLeft = Offset(w * 0.28f, h * 0.16f), size = Size(w * 0.14f, h * 0.68f))
                drawRect(Color(0xFFE50914), topLeft = Offset(w * 0.58f, h * 0.16f), size = Size(w * 0.14f, h * 0.68f))
                val n = Path().apply {
                    moveTo(w * 0.28f, h * 0.16f)
                    lineTo(w * 0.42f, h * 0.16f)
                    lineTo(w * 0.72f, h * 0.84f)
                    lineTo(w * 0.58f, h * 0.84f)
                    close()
                }
                drawPath(n, Color(0xFFB20710))
            }
            "tving" -> {
                drawRoundRect(Color(0xFFFF153C), cornerRadius = CornerRadius(10f, 10f))
                drawRect(Color.White, topLeft = Offset(w * 0.22f, h * 0.24f), size = Size(w * 0.56f, h * 0.12f))
                drawRect(Color.White, topLeft = Offset(w * 0.44f, h * 0.24f), size = Size(w * 0.12f, h * 0.52f))
            }
            "wavve" -> {
                drawRoundRect(Color(0xFF1B4DFF), cornerRadius = CornerRadius(10f, 10f))
                val wave = Path().apply {
                    moveTo(w * 0.16f, h * 0.38f)
                    cubicTo(w * 0.30f, h * 0.18f, w * 0.38f, h * 0.78f, w * 0.50f, h * 0.52f)
                    cubicTo(w * 0.62f, h * 0.26f, w * 0.70f, h * 0.82f, w * 0.84f, h * 0.58f)
                }
                drawPath(wave, Color.White, style = Stroke(width = w * 0.10f, cap = StrokeCap.Round))
            }
            "disney" -> {
                drawRoundRect(Color(0xFF0B1C4D), cornerRadius = CornerRadius(10f, 10f))
                drawArc(
                    color = Color(0xFF7EB6FF),
                    startAngle = 200f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.16f, h * 0.18f),
                    size = Size(w * 0.68f, h * 0.52f),
                    style = Stroke(width = w * 0.08f, cap = StrokeCap.Round),
                )
                drawLine(Color.White, Offset(w * 0.50f, h * 0.58f), Offset(w * 0.50f, h * 0.82f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
                drawLine(Color.White, Offset(w * 0.38f, h * 0.70f), Offset(w * 0.62f, h * 0.70f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
            }
            "prime" -> {
                drawRoundRect(Color(0xFF00A8E1), cornerRadius = CornerRadius(10f, 10f))
                drawArc(
                    color = Color.White,
                    startAngle = 20f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(w * 0.18f, h * 0.42f),
                    size = Size(w * 0.64f, h * 0.36f),
                    style = Stroke(width = w * 0.08f, cap = StrokeCap.Round),
                )
                val arrow = Path().apply {
                    moveTo(w * 0.70f, h * 0.58f)
                    lineTo(w * 0.84f, h * 0.70f)
                    lineTo(w * 0.66f, h * 0.74f)
                    close()
                }
                drawPath(arrow, Color.White)
            }
            else -> drawRoundRect(Color(0xFF2A3140), cornerRadius = CornerRadius(10f, 10f))
        }
    }
}
