package com.loggym.ui.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.loggym.R
import com.loggym.domain.logic.ActivityCell
import com.loggym.domain.logic.ActivitySummary
import com.loggym.domain.logic.TrainingDayStatus
import com.loggym.ui.components.LogGymCardDefaults
import com.loggym.ui.components.monthTitle
import com.loggym.ui.theme.LogGymSpacing
import com.loggym.ui.theme.WorkoutPalette
import java.time.YearMonth
import java.util.Locale

/**
 * Frequência: três números (semana atual, sequência, média) e o mapa das últimas semanas.
 * Colunas = semanas (segunda no topo). Completo = cor cheia; parcial = cor suave com contorno;
 * nenhum = superfície neutra. O TalkBack lê um resumo em texto em vez de 119 células.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ActivityCard(activity: ActivitySummary, modifier: Modifier = Modifier) {
    OutlinedCard(modifier.fillMaxWidth().testTag("activity-card"), colors = LogGymCardDefaults.colors()) {
        Column(Modifier.padding(LogGymSpacing.screen), verticalArrangement = Arrangement.spacedBy(LogGymSpacing.medium)) {
            Text(stringResource(R.string.activity_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(LogGymSpacing.medium)) {
                Metric(activity.thisWeekDays.toString(), stringResource(R.string.activity_this_week), "activity-week", Modifier.weight(1f))
                Metric(activity.weekStreak.toString(),
                    pluralStringResource(R.plurals.activity_streak_weeks, activity.weekStreak), "activity-streak", Modifier.weight(1f))
                Metric(String.format(Locale.forLanguageTag("pt-BR"), "%.1f", activity.averageDaysPerWeek),
                    stringResource(R.string.activity_average), "activity-average", Modifier.weight(1f))
            }
            val first = YearMonth.from(activity.weeks.first().first().date)
            val last = YearMonth.from(activity.weeks.last().last().date)
            val description = pluralStringResource(R.plurals.activity_grid_description, activity.trainedDaysInGrid,
                activity.trainedDaysInGrid, activity.weeks.size) +
                (activity.workouts.firstOrNull()?.let { ". " + stringResource(R.string.activity_top_workout, it.second) } ?: "")
            Column(Modifier.fillMaxWidth().testTag("activity-grid").clearAndSetSemantics { contentDescription = description },
                verticalArrangement = Arrangement.spacedBy(LogGymSpacing.extraSmall)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    activity.weeks.forEach { week ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            week.forEach { cell -> Cell(cell) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(first.monthTitle(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    // S16: escala de intensidade (menos → mais) e parcial com contorno.
                    Text(stringResource(R.string.activity_legend_less), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                    (1..4).forEach { level ->
                        Box(Modifier.padding(horizontal = 1.dp).size(10.dp).background(
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = WorkoutPalette.levelAlpha(level)), RoundedCornerShape(2.dp)))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.activity_legend_more), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(LogGymSpacing.small))
                    Legend(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f), stringResource(R.string.activity_legend_partial), outlined = true)
                    Spacer(Modifier.width(LogGymSpacing.small))
                    Text(last.monthTitle(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (activity.workouts.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().testTag("activity-workouts"),
                    horizontalArrangement = Arrangement.spacedBy(LogGymSpacing.medium),
                    verticalArrangement = Arrangement.spacedBy(LogGymSpacing.extraSmall)) {
                    activity.workouts.forEach { (color, name) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(10.dp).background(WorkoutPalette.color(color), CircleShape))
                            Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Cell(cell: ActivityCell) {
    // S16: cor da divisão principal do dia; o tom acompanha o trabalho (nível 1–4).
    val color = cell.day?.let { WorkoutPalette.color(it.color) } ?: MaterialTheme.colorScheme.primary
    val alpha = WorkoutPalette.levelAlpha(cell.day?.level ?: 4)
    val shape = RoundedCornerShape(3.dp)
    val base = Modifier.fillMaxWidth().aspectRatio(1f).testTag("activity-cell-${cell.date}")
    when {
        cell.future -> Spacer(base)
        cell.status == TrainingDayStatus.COMPLETE -> Box(base.background(MaterialTheme.colorScheme.surfaceVariant, shape)
            .background(color.copy(alpha = alpha), shape))
        cell.status == TrainingDayStatus.PARTIAL -> Box(base.background(color.copy(alpha = 0.35f), shape).border(1.dp, color, shape))
        else -> Box(base.background(MaterialTheme.colorScheme.surfaceVariant, shape))
    }
}

@Composable
private fun Legend(color: Color, label: String, outlined: Boolean = false) {
    val shape = RoundedCornerShape(2.dp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(10.dp).background(color, shape).then(
            if (outlined) Modifier.border(1.dp, MaterialTheme.colorScheme.onSurfaceVariant, shape) else Modifier))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Metric(value: String, label: String, tag: String, modifier: Modifier) {
    Column(modifier.testTag(tag).semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
