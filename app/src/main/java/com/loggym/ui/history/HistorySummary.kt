package com.loggym.ui.history

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.loggym.R
import com.loggym.domain.model.ExerciseHistoryStats
import com.loggym.domain.model.HistoryOverview
import com.loggym.ui.components.LogGymCardDefaults
import com.loggym.ui.theme.LogGymSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dayFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

internal fun Instant.formatDay(zone: ZoneId = ZoneId.systemDefault()): String = dayFormatter.withZone(zone).format(this)

/** RF-169: resumo fixo e compacto, primeiro item da lista do histórico. */
@Composable
fun HistorySummary(overview: HistoryOverview, modifier: Modifier = Modifier) {
    OutlinedCard(modifier.fillMaxWidth().testTag("history-summary"), colors = LogGymCardDefaults.colors()) {
        Column(Modifier.padding(LogGymSpacing.screen), verticalArrangement = Arrangement.spacedBy(LogGymSpacing.small)) {
            Text(stringResource(R.string.history_summary_title), Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(LogGymSpacing.medium)) {
                SummaryValue(overview.completedCount.toString(), stringResource(R.string.history_summary_total), "history-summary-total", Modifier.weight(1f))
                SummaryValue(averageText(overview.averageDurationSeconds), stringResource(R.string.history_summary_average), "history-summary-average", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(LogGymSpacing.medium)) {
                SummaryValue(overview.lastSevenDays.toString(), stringResource(R.string.history_summary_last_7), "history-summary-7", Modifier.weight(1f))
                SummaryValue(overview.lastThirtyDays.toString(), stringResource(R.string.history_summary_last_30), "history-summary-30", Modifier.weight(1f))
            }
            overview.lastSession?.let { last ->
                Text(stringResource(R.string.history_summary_last, last.workoutName.trim(), last.startedAt.formatDay()),
                    Modifier.testTag("history-summary-last"), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SummaryValue(value: String, label: String, tag: String, modifier: Modifier) {
    // Rótulo e valor são lidos juntos pelo TalkBack; nenhuma informação depende apenas de cor.
    Column(modifier.testTag(tag).semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun averageText(seconds: Long?): String = when {
    seconds == null -> stringResource(R.string.history_summary_unavailable)
    seconds < 60 -> stringResource(R.string.history_summary_seconds, seconds.toInt())
    else -> stringResource(R.string.history_summary_minutes, ((seconds + 30) / 60).toInt())
}

/** RF-170: linha de resumo do painel individual; omitida sem série concluída. */
@Composable
fun ExerciseHistoryStatsLine(stats: ExerciseHistoryStats?, modifier: Modifier = Modifier) {
    val last = stats?.lastStartedAt ?: return
    if (stats.sessionCount <= 0) return
    Text(pluralStringResource(R.plurals.exercise_history_stats, stats.sessionCount, stats.sessionCount, last.formatDay()),
        modifier.testTag("exercise-history-stats"), style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
