package com.nexora.jarvis.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.*

@Composable
fun HologramMentor(modifier: Modifier = Modifier, state: String) {
    val transition = rememberInfiniteTransition(label = "hologram")
    val pulse by transition.animateFloat(
        initialValue = 0.92f, targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    val sweep by transition.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "sweep"
    )
    Canvas(modifier = modifier.fillMaxWidth().height(390.dp)) {
        val cx = size.width / 2f
        val cy = size.height * .48f
        val unit = min(size.width, size.height) / 390f
        val cyan = Color(0xFF62E8FF)
        val blue = Color(0xFF2688C9)
        val orange = Color(0xFFFFB45F)
        // Orbital HUD rings
        drawCircle(cyan.copy(alpha = .20f), 150f * unit * pulse, Offset(cx, cy), style = Stroke(2f * unit))
        drawCircle(orange.copy(alpha = .45f), 174f * unit, Offset(cx, cy), style = Stroke(1.5f * unit))
        drawArc(cyan.copy(alpha = .9f), sweep * 120f + 20f, 105f, false,
            topLeft = Offset(cx - 168f * unit, cy - 168f * unit),
            size = Size(336f * unit, 336f * unit), style = Stroke(3f * unit))
        // Shoulder / torso silhouette
        val body = Path().apply {
            moveTo(cx - 122f * unit, cy + 180f * unit)
            cubicTo(cx - 116f * unit, cy + 90f * unit, cx - 65f * unit, cy + 78f * unit, cx, cy + 82f * unit)
            cubicTo(cx + 65f * unit, cy + 78f * unit, cx + 116f * unit, cy + 90f * unit, cx + 122f * unit, cy + 180f * unit)
            close()
        }
        drawPath(body, Brush.verticalGradient(listOf(Color(0x8834C5E8), Color(0x22235A9A))), style = Stroke(2.2f * unit))
        // Neck
        drawRoundRect(Brush.verticalGradient(listOf(cyan.copy(alpha=.55f), blue.copy(alpha=.12f))),
            Offset(cx - 24f*unit, cy + 44f*unit), Size(48f*unit, 64f*unit), cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f*unit))
        // Head contour
        val head = Path().apply {
            moveTo(cx, cy - 142f*unit)
            cubicTo(cx - 72f*unit, cy - 145f*unit, cx - 76f*unit, cy - 70f*unit, cx - 61f*unit, cy + 20f*unit)
            cubicTo(cx - 48f*unit, cy + 75f*unit, cx - 22f*unit, cy + 91f*unit, cx, cy + 91f*unit)
            cubicTo(cx + 22f*unit, cy + 91f*unit, cx + 48f*unit, cy + 75f*unit, cx + 61f*unit, cy + 20f*unit)
            cubicTo(cx + 76f*unit, cy - 70f*unit, cx + 72f*unit, cy - 145f*unit, cx, cy - 142f*unit)
            close()
        }
        drawPath(head, Brush.radialGradient(listOf(Color(0xBB8AF5FF), Color(0x5543B5DC), Color(0x22245A9A)), Offset(cx, cy), 155f*unit))
        drawPath(head, cyan.copy(alpha=.9f), style = Stroke(2.4f*unit))
        // Eyes and brows
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * 29f * unit
            drawLine(blue, Offset(ex - 14f*unit, cy - 42f*unit), Offset(ex + 13f*unit, cy - 46f*unit), 3f*unit)
            drawCircle(Color(0xFFB8FAFF), 7f*unit, Offset(ex, cy - 20f*unit))
            drawCircle(cyan, 13f*unit, Offset(ex, cy - 20f*unit), style = Stroke(1.2f*unit))
        }
        // Nose and mouth
        drawLine(blue.copy(alpha=.9f), Offset(cx, cy - 9f*unit), Offset(cx - 7f*unit, cy + 21f*unit), 2f*unit)
        drawLine(Color(0xFFB8FAFF), Offset(cx - 17f*unit, cy + 48f*unit), Offset(cx + 17f*unit, cy + 48f*unit), 2f*unit)
        // Scan line
        val scanY = cy + sweep * 120f * unit
        drawLine(cyan.copy(alpha=.35f), Offset(cx - 180f*unit, scanY), Offset(cx + 180f*unit, scanY), 1f*unit)
        // Data particles
        for (i in 0 until 28) {
            val angle = i * (PI * 2 / 28)
            val radius = (168 + 8 * sin(angle * 3 + sweep * 2)) * unit
            drawCircle(if (i % 4 == 0) orange else cyan, (1.5f + (i % 3)) * unit,
                Offset(cx + cos(angle).toFloat()*radius, cy + sin(angle).toFloat()*radius))
        }
    }
}
