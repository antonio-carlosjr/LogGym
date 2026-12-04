package com.loggym.ui.session

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.loggym.R
import com.loggym.domain.logic.SetValues
import com.loggym.domain.model.*
import com.loggym.ui.theme.LogGymSpacing

internal val TileWidth = 76.dp
private val TileShape = RoundedCornerShape(14.dp)

/** Meta curta exibida após a barra: "8", "8–12" ou "30 s". */
internal fun ExerciseTarget.tileGoal(): String = when (this) {
    is ExerciseTarget.Repetitions -> if (repMin == repMax) "$repMax" else "$repMin–$repMax"
    is ExerciseTarget.Timed -> "$durationSeconds"
}

/**
 * S11: séries como blocos tocáveis. A parte superior conclui a série em um toque quando os valores
 * estão completos (senão abre a folha de edição), e pressionar e segurar sempre abre a folha sem
 * concluir; a inferior sempre abre a folha. Conclusão e escrita continuam no ViewModel.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SetTilesRow(exercise: SessionExercise, entries: Map<Long, SetEntry>, busy: Boolean,
    completing: Set<Long>, onPrimary: (SessionSet) -> Unit, onEdit: (SessionSet) -> Unit,
    onRemove: (SessionSet) -> Unit, onAdd: () -> Unit) {
    val nextId = exercise.sets.firstOrNull { !it.isCompleted }?.id
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LogGymSpacing.small),
        verticalArrangement = Arrangement.spacedBy(LogGymSpacing.small)) {
        exercise.sets.forEachIndexed { position, set ->
            SetTile(exercise, set, position + 1, entries[set.id] ?: SetEntry.from(set), set.id == nextId,
                busy || set.id in completing, { onPrimary(set) }, { onEdit(set) }, { onRemove(set) })
        }
        val addLabel = stringResource(R.string.ui_adicionar_serie)
        OutlinedCard(onClick = onAdd, enabled = !busy, shape = TileShape,
            modifier = Modifier.width(TileWidth).heightIn(min = 112.dp).testTag("exercise-add-${exercise.id}")
                .semantics { contentDescription = addLabel }) {
            Box(Modifier.fillMaxWidth().heightIn(min = 112.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    // Avisos continuam textuais, fora dos blocos, para não depender só de cor.
    exercise.sets.forEachIndexed { position, set ->
        val entry = entries[set.id] ?: SetEntry.from(set)
        val warning = entry.error ?: if (set.isCompleted &&
            SetValues(set.weightKg, set.reps, set.durationSeconds).isIncomplete(exercise.trackingType))
            R.string.ui_serie_marcada_com_campos_incompletos else null
        if (warning != null) Text(stringResource(R.string.set_warning, position + 1, stringResource(warning)),
            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = LogGymSpacing.extraSmall))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SetTile(exercise: SessionExercise, set: SessionSet, index: Int, entry: SetEntry, current: Boolean,
    busy: Boolean, onPrimary: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val timed = exercise.trackingType == TrackingType.TIME
    val topColor by animateColorAsState(when {
        set.isCompleted -> scheme.primary
        current -> scheme.primaryContainer
        else -> scheme.surfaceContainerHigh
    }, tween(150), label = "set-top")
    val topContent = when {
        set.isCompleted -> scheme.onPrimary
        current -> scheme.onPrimaryContainer
        else -> scheme.onSurfaceVariant
    }
    val bottomColor = if (set.isCompleted || current) scheme.secondaryContainer else scheme.surfaceContainer
    val bottomContent = if (set.isCompleted || current) scheme.onSecondaryContainer else scheme.onSurfaceVariant
    val value = if (timed) entry.duration else entry.reps
    val primaryLabel = stringResource(if (set.isCompleted) R.string.set_edit else R.string.ui_concluir_serie_1_s_de_2_s,
        index, exercise.name)
    val editLabel = stringResource(R.string.set_edit, index, exercise.name)
    val removeLabel = stringResource(R.string.ui_remover_serie_1_s, index)
    val state = stringResource(if (set.isCompleted) R.string.set_completed else R.string.set_pending)
    val summary = if (timed) stringResource(R.string.set_tile_summary_time, index, value.ifBlank { "–" }, exercise.target.tileGoal())
        else stringResource(R.string.set_tile_summary, index, value.ifBlank { "–" }, exercise.target.tileGoal(),
            entry.weight.ifBlank { "–" })
    Column(Modifier.width(TileWidth).testTag("set-row-${set.id}").semantics {
        isTraversalGroup = true
        if (!set.isCompleted && !busy) customActions = listOf(CustomAccessibilityAction(removeLabel) { onRemove(); true })
    }) {
        Surface(color = topColor, contentColor = topContent,
            shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
            border = if (current && !set.isCompleted) BorderStroke(2.dp, scheme.primary) else null,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
                .combinedClickable(
                    enabled = !busy,
                    role = Role.Button,
                    onClickLabel = primaryLabel,
                    onClick = onPrimary,
                    onLongClickLabel = editLabel,
                    onLongClick = onEdit,
                )
                .testTag("set-${set.id}-primary")
                .semantics(mergeDescendants = true) {
                    contentDescription = primaryLabel
                    stateDescription = "$state. $summary"
                    selected = set.isCompleted
                }) {
            Box(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(value.ifBlank { "–" }) }
                    withStyle(SpanStyle(fontSize = MaterialTheme.typography.bodyMedium.fontSize)) {
                        append("/" + exercise.target.tileGoal() + if (timed) " s" else "")
                    }
                }, style = MaterialTheme.typography.titleLarge, maxLines = 2)
                if (set.isCompleted) Icon(Icons.Filled.Check, null, Modifier.align(Alignment.TopEnd).size(14.dp))
            }
        }
        run {
            Spacer(Modifier.height(2.dp))
            Surface(color = bottomColor, contentColor = bottomContent,
                shape = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(enabled = !busy, role = Role.Button, onClickLabel = editLabel, onClick = onEdit)
                    .testTag("set-${set.id}-edit")
                    .semantics(mergeDescendants = true) { contentDescription = editLabel }) {
                Box(Modifier.padding(horizontal = 4.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Text(if (timed) stringResource(R.string.set_tile_edit_short)
                        else stringResource(R.string.set_tile_weight, entry.weight.ifBlank { "–" }),
                        style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                }
            }
        }
    }
}

/** Valores válidos e completos permitem concluir com um toque. */
internal fun SetEntry.readyToComplete(type: TrackingType): Boolean = try {
    !values(type).isIncomplete(type)
} catch (_: IllegalArgumentException) { false }
