package com.loggym.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.loggym.R
import com.loggym.domain.model.Exercise

/** Linha de apoio das listagens de exercício: grupos musculares e, discreto, "Unilateral" (0.6.1). */
@Composable
internal fun ExerciseSubtitle(exercise: Exercise, style: TextStyle = MaterialTheme.typography.bodyMedium) {
    val groups = exercise.muscleGroups.labels()
    if (groups.isEmpty() && !exercise.isUnilateral) return
    val badge = stringResource(R.string.exercise_unilateral_badge)
    val accent = MaterialTheme.colorScheme.primary
    Text(
        buildAnnotatedString {
            append(groups)
            if (exercise.isUnilateral) {
                if (groups.isNotEmpty()) append(" · ")
                withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Medium)) { append(badge) }
            }
        },
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
