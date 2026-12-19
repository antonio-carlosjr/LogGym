package com.loggym.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.loggym.R
import com.loggym.domain.model.InputRules

/** 0.6.1: anotação do exercício no treino, exibida discreta abaixo da prescrição. */
@Composable
internal fun ExerciseNoteText(note: String?, modifier: Modifier = Modifier) {
    if (note.isNullOrBlank()) return
    val description = stringResource(R.string.exercise_note_a11y, note)
    Row(modifier.fillMaxWidth().padding(top = 2.dp).clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Filled.Edit, null, Modifier.padding(top = 2.dp).size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(note, style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 0.6.1: edita a anotação; texto em branco apaga. */
@Composable
internal fun ExerciseNoteDialog(exerciseName: String, initial: String?, busy: Boolean, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable(exerciseName, initial) { mutableStateOf(initial.orEmpty()) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.exercise_note_title, exerciseName)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(InputRules.SESSION_NOTE_MAX_LENGTH) },
                label = { Text(stringResource(R.string.exercise_note_label)) },
                placeholder = { Text(stringResource(R.string.exercise_note_placeholder)) },
                supportingText = { Text("${text.length}/${InputRules.SESSION_NOTE_MAX_LENGTH}") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("exercise-note-field"),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }, enabled = !busy && text.trim() != initial.orEmpty(),
                modifier = Modifier.testTag("exercise-note-save")) { Text(stringResource(R.string.exercise_note_save)) }
        },
        dismissButton = {
            if (!initial.isNullOrBlank()) TextButton(onClick = { onSave("") }, enabled = !busy) {
                Text(stringResource(R.string.exercise_note_remove))
            } else TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.ui_cancelar)) }
        },
    )
}
