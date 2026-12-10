package com.loggym.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Constantes, cálculo de autoscroll nas bordas e feedback visual compartilhados
 * entre a reordenação de exercícios na sessão e nas divisões do editor de plano.
 */
internal object ExerciseReorderDefaults {
    const val EDGE_ZONE_DP = 80f
    const val EDGE_ZONE_VIEWPORT_FRACTION = 0.20f
    const val HANDLE_CENTER_OFFSET_DP = 36f
    const val BOTTOM_PROBE_EXTRA_DP = 24f
    const val MIN_AUTOSCROLL_DP_PER_SEC = 220f
    const val MAX_AUTOSCROLL_DP_PER_SEC = 1050f
    const val SWAP_HYSTERESIS_DP = 8f
    const val SWAP_HYSTERESIS_FRACTION = 0.15f
    const val MAX_FRAME_DT_SECONDS = 0.05f

    val DragElevation = 6.dp
    const val DRAG_SCALE = 1.015f
    const val INACTIVE_ITEM_ALPHA = 0.58f
    val DragShape = RoundedCornerShape(12.dp)

    val SettleSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    fun swapHysteresisPx(neighborSizePx: Float, baseHysteresisPx: Float): Float =
        minOf(baseHysteresisPx, neighborSizePx * SWAP_HYSTERESIS_FRACTION)

    fun computeEdgeAutoscrollSpeed(
        draggedTop: Float,
        bottomProbeY: Float,
        viewportStart: Float,
        viewportEnd: Float,
        edgeZone: Float,
        minSpeed: Float,
        maxSpeed: Float,
        allowDown: Boolean,
        allowUp: Boolean,
        canScrollForward: Boolean,
        canScrollBackward: Boolean,
    ): Float {
        if (edgeZone <= 0f) return 0f
        if (allowDown && canScrollForward) {
            val penetration = (bottomProbeY - (viewportEnd - edgeZone)).coerceAtLeast(0f)
            if (penetration > 0f) {
                val fraction = (penetration / edgeZone).coerceIn(0f, 1f)
                return minSpeed + (maxSpeed - minSpeed) * (fraction * fraction)
            }
        }
        if (allowUp && canScrollBackward) {
            val penetration = ((viewportStart + edgeZone) - draggedTop).coerceAtLeast(0f)
            if (penetration > 0f) {
                val fraction = (penetration / edgeZone).coerceIn(0f, 1f)
                return -(minSpeed + (maxSpeed - minSpeed) * (fraction * fraction))
            }
        }
        return 0f
    }

    @Composable
    fun draggedBorder(): BorderStroke = BorderStroke(
        1.5.dp,
        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
    )
}

/** Indicador discreto da posição de destino onde o exercício será acomodado ao soltar. */
@Composable
internal fun ExerciseDragPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                ExerciseReorderDefaults.DragShape,
            )
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
                ExerciseReorderDefaults.DragShape,
            ),
    )
}
