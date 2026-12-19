package com.loggym.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.loggym.domain.model.WorkoutColors

/**
 * S16: paleta das divisões (índice gravado em `workouts.color`). Tons médios no claro e claros no escuro,
 * todos com contraste ≥ 3:1 contra a superfície do respectivo tema para as células do mapa.
 */
object WorkoutPalette {
    private val light = listOf(
        Color(0xFF3F51B5), // índigo
        Color(0xFFE65100), // laranja
        Color(0xFF2E7D32), // verde
        Color(0xFFC2185B), // magenta
        Color(0xFF00838F), // ciano
        Color(0xFF6A1B9A), // roxo
        Color(0xFF8D6E00), // ocre
        Color(0xFFC62828), // vermelho
    )
    private val dark = listOf(
        Color(0xFF9FA8DA),
        Color(0xFFFFB74D),
        Color(0xFF81C784),
        Color(0xFFF48FB1),
        Color(0xFF4DD0E1),
        Color(0xFFCE93D8),
        Color(0xFFFFD54F),
        Color(0xFFEF9A9A),
    )

    init { check(light.size == WorkoutColors.COUNT && dark.size == WorkoutColors.COUNT) }

    @Composable @ReadOnlyComposable
    fun color(index: Int): Color {
        val darkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
        return (if (darkTheme) dark else light)[Math.floorMod(index, WorkoutColors.COUNT)]
    }

    /** Opacidade da célula por nível de intensidade (1–4). */
    fun levelAlpha(level: Int): Float = when (level) { 1 -> 0.35f; 2 -> 0.55f; 3 -> 0.75f; else -> 1f }
}
