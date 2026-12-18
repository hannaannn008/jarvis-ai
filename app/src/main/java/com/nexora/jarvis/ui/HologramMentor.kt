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
    val transition = rememberInfiniteTransition(label = "jarvis_hologram")
    val breath by transition.animateFloat(
        initialValue = .97f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(tween(2100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathing"
    )
    val drift by transition.animateFloat(
        initialValue = -3.5f,
        targetValue = 3.5f,
        animationSpec = infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "head_drift"
    )
    val sweep by transition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Reverse),
        label = "scan"
    )
    val blink by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 3600
                1f at 0
                1f at 1650
                .12f at 1710
                1f at 1790
                1f at 3600
            }
        ),
        label = "blink"
    )
    val speaking = state.contains("SPEAK", ignoreCase = true) || state.contains("GUARD", ignoreCase = true)

    Canvas(modifier = modifier.fillMaxWidth().height(410.dp)) {
        val cx = size.width / 2f
        val cy = size.height * .47f
        val unit = min(size.width, size.height) / 410f
        val cyan = Color(0xFF62E8FF)
        val blue = Color(0xFF2688C9)
        val orange = Color(0xFFFFB45F)
        val headY = cy - 8f * unit + drift * unit
        val glow = if (state.contains("GUARD", true)) 1f else .78f

        // Layered holographic rings and rotating scan arcs.
        drawCircle(cyan.copy(alpha = .13f), 164f * unit * breath, Offset(cx, cy), style = Stroke(2f * unit))
        drawCircle(orange.copy(alpha = .35f), 185f * unit, Offset(cx, cy), style = Stroke(1.4f * unit))
        drawArc(cyan.copy(alpha = .9f), sweep * 145f + 15f, 92f, false,
            topLeft = Offset(cx - 180f * unit, cy - 180f * unit),
            size = Size(360f * unit, 360f * unit), style = Stroke(3f * unit))
        drawArc(orange.copy(alpha = .8f), -sweep * 105f + 190f, 48f, false,
            topLeft = Offset(cx - 195f * unit, cy - 195f * unit),
            size = Size(390f * unit, 390f * unit), style = Stroke(2f * unit))

        // Torso, shoulders and luminous chest core.
        val torso = Path().apply {
            moveTo(cx - 132f * unit, cy + 188f * unit)
            cubicTo(cx - 126f * unit, cy + 100f * unit, cx - 82f * unit, cy + 74f * unit, cx, cy + 82f * unit)
            cubicTo(cx + 82f * unit, cy + 74f * unit, cx + 126f * unit, cy + 100f * unit, cx + 132f * unit, cy + 188f * unit)
        }
        drawPath(torso, Brush.verticalGradient(listOf(Color(0x8847DDF5), Color(0x22235A9A))),
            style = Stroke(3f * unit, cap = StrokeCap.Round))
        drawLine(cyan.copy(alpha = .5f), Offset(cx - 74f * unit, cy + 116f * unit),
            Offset(cx + 74f * unit, cy + 116f * unit), 1.5f * unit)
        drawCircle(cyan.copy(alpha = .8f), 13f * unit * breath, Offset(cx, cy + 137f * unit),
            style = Stroke(2f * unit))
        drawCircle(orange.copy(alpha = .75f), 4f * unit, Offset(cx, cy + 137f * unit))

        // Animated arms: one raised in a mentor gesture, the other relaxed at the side.
        val armMotion = sin(sweep * PI).toFloat() * 5f * unit
        val leftArm = Path().apply {
            moveTo(cx - 91f * unit, cy + 93f * unit)
            cubicTo(cx - 151f * unit, cy + 72f * unit, cx - 164f * unit, cy + 12f * unit, cx - 154f * unit, cy - 26f * unit + armMotion)
            cubicTo(cx - 150f * unit, cy - 47f * unit, cx - 132f * unit, cy - 43f * unit, cx - 128f * unit, cy - 20f * unit)
        }
        drawPath(leftArm, cyan.copy(alpha = .82f), style = Stroke(7f * unit, cap = StrokeCap.Round))
        drawCircle(Color(0x553FC9F4), 22f * unit, Offset(cx - 132f * unit, cy - 16f * unit + armMotion))
        drawCircle(cyan.copy(alpha = .8f), 9f * unit, Offset(cx - 132f * unit, cy - 16f * unit + armMotion),
            style = Stroke(2f * unit))
        for (finger in 0..3) {
            val fx = cx - (148f - finger * 10f) * unit
            drawLine(cyan.copy(alpha = .72f), Offset(fx, cy - 25f * unit + armMotion),
                Offset(fx - 3f * unit, cy - (63f - finger * 3f) * unit + armMotion),
                3f * unit, cap = StrokeCap.Round)
        }
        val rightArm = Path().apply {
            moveTo(cx + 91f * unit, cy + 93f * unit)
            cubicTo(cx + 145f * unit, cy + 111f * unit, cx + 151f * unit, cy + 163f * unit, cx + 142f * unit, cy + 190f * unit)
        }
        drawPath(rightArm, blue.copy(alpha = .85f), style = Stroke(7f * unit, cap = StrokeCap.Round))
        drawCircle(cyan.copy(alpha = .7f), 7f * unit, Offset(cx + 142f * unit, cy + 190f * unit))

        // Neck and head silhouette.
        drawRoundRect(Brush.verticalGradient(listOf(cyan.copy(alpha = .55f), blue.copy(alpha = .12f))),
            Offset(cx - 25f * unit, cy + 43f * unit), Size(50f * unit, 66f * unit),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(13f * unit))
        val head = Path().apply {
            moveTo(cx, headY - 146f * unit)
            cubicTo(cx - 73f * unit, headY - 150f * unit, cx - 78f * unit, headY - 70f * unit, cx - 63f * unit, headY + 20f * unit)
            cubicTo(cx - 50f * unit, headY + 78f * unit, cx - 23f * unit, headY + 91f * unit, cx, headY + 91f * unit)
            cubicTo(cx + 23f * unit, headY + 91f * unit, cx + 50f * unit, headY + 78f * unit, cx + 63f * unit, headY + 20f * unit)
            cubicTo(cx + 78f * unit, headY - 70f * unit, cx + 73f * unit, headY - 150f * unit, cx, headY - 146f * unit)
            close()
        }
        drawPath(head, Brush.radialGradient(
            listOf(Color(0xCC9AF7FF), Color(0x6643B5DC), Color(0x22245A9A)),
            Offset(cx, headY), 165f * unit
        ))
        drawPath(head, cyan.copy(alpha = .95f), style = Stroke(2.5f * unit))

        // Ear-side holographic modules.
        for (side in listOf(-1f, 1f)) {
            val earX = cx + side * 68f * unit
            drawRoundRect(cyan.copy(alpha = .55f), Offset(earX - 5f * unit, headY - 20f * unit),
                Size(10f * unit, 44f * unit), cornerRadius = androidx.compose.ui.geometry.CornerRadius(5f * unit))
            drawCircle(orange.copy(alpha = .8f), 3f * unit, Offset(earX, headY + 2f * unit))
        }

        // Eyes blink together; pupil glow intensifies while the guardian is active.
        for (side in listOf(-1f, 1f)) {
            val ex = cx + side * 29f * unit
            drawLine(blue, Offset(ex - 15f * unit, headY - 43f * unit),
                Offset(ex + 14f * unit, headY - 46f * unit), 3f * unit)
            drawOval(cyan.copy(alpha = .25f), Offset(ex - 10f * unit, headY - 25f * unit),
                Size(20f * unit, max(2f, 13f * unit * blink)))
            drawCircle(Color(0xFFB8FAFF).copy(alpha = glow), 5.5f * unit * blink,
                Offset(ex, headY - 19f * unit))
            drawCircle(cyan.copy(alpha = .9f), 12f * unit, Offset(ex, headY - 19f * unit),
                style = Stroke(1.2f * unit))
        }

        // Nose and a subtly moving speech line.
        drawLine(blue.copy(alpha = .9f), Offset(cx, headY - 8f * unit),
            Offset(cx - 7f * unit, headY + 22f * unit), 2f * unit)
        val mouthWidth = if (speaking) 16f + abs(sin(sweep * PI * 2)).toFloat() * 9f else 16f
        drawLine(Color(0xFFB8FAFF), Offset(cx - mouthWidth * unit, headY + 49f * unit),
            Offset(cx + mouthWidth * unit, headY + 49f * unit), 2.2f * unit, cap = StrokeCap.Round)

        // Moving scan line and data particles.
        val scanY = cy + sweep * 130f * unit
        drawLine(cyan.copy(alpha = .32f), Offset(cx - 195f * unit, scanY),
            Offset(cx + 195f * unit, scanY), 1f * unit)
        for (i in 0 until 32) {
            val angle = i * (PI * 2 / 32)
            val radius = ((178.0 + 7.0 * sin(angle * 3 + sweep * 2)) * unit).toFloat()
            val px = cx + cos(angle).toFloat() * radius
            val py = cy + sin(angle).toFloat() * radius
            drawCircle(if (i % 4 == 0) orange else cyan, (1.5f + (i % 3)) * unit, Offset(px, py))
        }
    }
}
