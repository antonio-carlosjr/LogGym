package com.loggym.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class Piece(
    val angle: Float, val speed: Float, val spin: Float, val color: Color,
    val width: Float, val height: Float, val drift: Float,
)

/**
 * S16: rajada curta de confete (≈1,8 s) a partir do topo-centro, com gravidade e giro.
 * Puramente decorativa: sem semântica para leitores de tela; com animações desativadas no sistema termina na hora.
 */
@Composable
fun ConfettiBurst(modifier: Modifier = Modifier, pieces: Int = 90, durationMillis: Int = 1_800) {
    val scheme = MaterialTheme.colorScheme
    val palette = listOf(scheme.primary, scheme.tertiary, scheme.secondary, Color(0xFFFFC857), Color(0xFFEF6F6C), Color(0xFF5BC0BE))
    val particles = remember {
        val random = Random(System.nanoTime())
        List(pieces) {
            Piece(
                // Leque para cima (−150° … −30°), em radianos.
                angle = Math.toRadians(-150.0 + random.nextDouble() * 120.0).toFloat(),
                speed = 0.55f + random.nextFloat() * 0.75f,
                spin = (random.nextFloat() - 0.5f) * 1_440f,
                color = palette[random.nextInt(palette.size)],
                width = 6f + random.nextFloat() * 6f,
                height = 10f + random.nextFloat() * 10f,
                drift = (random.nextFloat() - 0.5f) * 0.25f,
            )
        }
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(durationMillis, easing = LinearEasing)) }
    Canvas(modifier.testTag("confetti").clearAndSetSemantics {}) {
        val t = progress.value
        if (t >= 1f) return@Canvas
        val origin = Offset(size.width / 2f, size.height * 0.32f)
        val distance = size.height * 0.9f
        val gravity = size.height * 1.6f
        val alpha = if (t < 0.75f) 1f else (1f - t) / 0.25f
        particles.forEach { p ->
            val x = origin.x + cos(p.angle) * p.speed * distance * t + p.drift * size.width * t
            val y = origin.y + sin(p.angle) * p.speed * distance * t + gravity * t * t
            rotate(p.spin * t, Offset(x, y)) {
                drawRect(p.color.copy(alpha = alpha), Offset(x - p.width / 2f, y - p.height / 2f),
                    Size(p.width * density / 2.5f, p.height * density / 2.5f))
            }
        }
    }
}
