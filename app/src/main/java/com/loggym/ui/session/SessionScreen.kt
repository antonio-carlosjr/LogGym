package com.loggym.ui.session

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.loggym.R
import com.loggym.domain.logic.SessionMetrics
import com.loggym.domain.logic.SessionSummaryMetrics
import com.loggym.domain.model.*
import com.loggym.ui.components.ExerciseDragPlaceholder
import com.loggym.ui.components.ExerciseReorderDefaults
import com.loggym.ui.components.ExerciseTargetDialog
import com.loggym.ui.components.LogGymCardDefaults
import com.loggym.ui.components.PickExerciseDialog
import com.loggym.ui.exercises.filterExercises
import com.loggym.ui.history.ExerciseHistorySheet
import com.loggym.ui.history.ExerciseHistoryViewModel
import com.loggym.ui.theme.LogGymSpacing
import com.loggym.ui.util.formatRest
import java.time.Duration
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    onBack: () -> Unit,
    onCreateExercise: (() -> Unit)? = null,
    onExitOutcome: (SessionExitOutcome) -> Unit = { onBack() },
    viewModel: SessionViewModel = hiltViewModel(),
    historyViewModel: ExerciseHistoryViewModel = hiltViewModel(),
) {
    val resources = LocalResources.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val addExerciseDialog by viewModel.addExerciseDialog.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val libraryFailed by viewModel.libraryFailed.collectAsStateWithLifecycle()
    val history by historyViewModel.uiState.collectAsStateWithLifecycle()
    var historyId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val selectedHistory = state.session?.exercises?.firstOrNull { it.id == historyId }
    val closeHistory = {
        viewModel.setHistoryOpen(false); historyViewModel.close(); historyId = null
    }
    LaunchedEffect(historyId, selectedHistory?.exerciseId, selectedHistory?.trackingType) {
        if (historyId != null && !state.isLoading && selectedHistory == null) { closeHistory(); return@LaunchedEffect }
        viewModel.setHistoryOpen(historyId != null)
        selectedHistory?.exerciseId?.let { historyViewModel.open(it, selectedHistory.trackingType) }
    }
    val snackbar = remember { SnackbarHostState() }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) viewModel.setActive(true)
            if (event == Lifecycle.Event.ON_STOP) viewModel.setActive(false)
        }
        owner.lifecycle.addObserver(observer)
        viewModel.setActive(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        onDispose { owner.lifecycle.removeObserver(observer); viewModel.setActive(false) }
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Permissão opcional: temporizador e som continuam operando normalmente. */ }
    LaunchedEffect(state.requestNotificationPermission) {
        if (state.requestNotificationPermission) {
            viewModel.notificationPermissionPromptHandled()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    var exitHandled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.exitReady, state.exitOutcome) {
        if (state.exitReady && !exitHandled) {
            exitHandled = true
            onExitOutcome(state.exitOutcome ?: SessionExitOutcome.BACK)
        }
    }
    LaunchedEffect(state.message) {
        val messageRes = state.message ?: return@LaunchedEffect
        try {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(resources.getString(messageRes))
        } finally {
            viewModel.messageShown(messageRes)
        }
    }
    BackHandler(enabled = !state.exitReady) { viewModel.back() }
    var sessionMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val reorder = remember(listState, viewModel, density) {
        SessionExerciseReorderState(listState, scope, haptic, density, viewModel::reorderExercises)
    }
    DisposableEffect(reorder) {
        onDispose { reorder.dispose() }
    }
    LaunchedEffect(state.busy, editingId, historyId, state.dialog, addExerciseDialog) {
        if (state.busy || editingId != null || historyId != null || state.dialog != null || addExerciseDialog != null) {
            reorder.cancelDrag()
        }
    }
    LaunchedEffect(state.error) {
        if (state.error != null) reorder.clearPendingCommit()
    }
    val displayedExercises = state.session?.let { reorder.displayedExercises(it.exercises) }.orEmpty()
    val currentDisplayedIds by rememberUpdatedState(displayedExercises.map { it.id })
    val persistedIds by rememberUpdatedState(state.session?.exercises?.map { it.id }.orEmpty())

    /** Leva os valores da folha ao ViewModel pelo mesmo caminho da digitação (debounce/protocolo S6). */
    fun applyDraft(exercise: SessionExercise, set: SessionSet, draft: SetDraft) {
        if (set.isCompleted) return
        viewModel.edit(set.id) { it.copy(weight = draft.weight, reps = draft.reps, duration = draft.duration) }
        if (draft.applyWeightToNext && exercise.trackingType == TrackingType.WEIGHT_REPS) {
            exercise.sets.dropWhile { it.id != set.id }.drop(1).filter { !it.isCompleted }.forEach { next ->
                viewModel.edit(next.id) { it.copy(weight = draft.weight) }
            }
        }
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(title = {
                    Text(
                        state.session?.workoutName ?: resources.getString(R.string.ui_treino),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }, navigationIcon = {
                    IconButton(onClick = viewModel::back, enabled = !state.busy) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = resources.getString(R.string.ui_voltar_e_salvar))
                    }
                }, actions = {
                    if (state.session != null) {
                        // Desabilitado com diálogo aberto ou sem exercícios: o botão de confirmação é o único "Finalizar" ativo.
                        TextButton(
                            onClick = viewModel::requestFinish,
                            enabled = !state.busy && state.dialog == null && state.session?.exercises?.isNotEmpty() == true,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(resources.getString(R.string.ui_finalizar), style = MaterialTheme.typography.titleMedium)
                        }
                        Box {
                            IconButton(onClick = { sessionMenu = true }, enabled = !state.busy) {
                                Icon(Icons.Filled.MoreVert, resources.getString(R.string.session_options))
                            }
                            DropdownMenu(expanded = sessionMenu, onDismissRequest = { sessionMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(resources.getString(R.string.ui_adicionar_exercicio)) },
                                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                    onClick = {
                                        sessionMenu = false
                                        focus.clearFocus()
                                        keyboard?.hide()
                                        viewModel.openAddExercise()
                                    },
                                )
                                DropdownMenuItem(text = { Text(resources.getString(R.string.discard_session_menu)) },
                                    onClick = { sessionMenu = false; viewModel.requestDiscard() })
                            }
                        }
                    }
                })
                state.session?.let { session ->
                    val total = session.completedSetCount + session.pendingSetCount
                    if (total > 0) {
                        val progressDescription = pluralStringResource(
                            R.plurals.session_progress_cd,
                            total,
                            session.completedSetCount,
                            total,
                        )
                        LinearProgressIndicator(
                            progress = { session.completedSetCount.toFloat() / total },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("session-progress-bar")
                                .semantics { contentDescription = progressDescription },
                            drawStopIndicator = {},
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (state.session != null) Column(Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = LogGymSpacing.medium, vertical = LogGymSpacing.small),
                verticalArrangement = Arrangement.spacedBy(LogGymSpacing.extraSmall)) {
                // Estado só aparece quando exige atenção; o salvamento normal é silencioso.
                when {
                    state.error != null -> TextButton(onClick = viewModel::retry, enabled = !state.busy,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Text(resources.getString(R.string.session_save_retry))
                    }
                    state.saving -> Text(resources.getString(R.string.ui_salvando), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.remainingSeconds?.let { seconds ->
                    val total = state.session?.restTimer?.let { Duration.between(it.startedAt, it.endsAt).seconds } ?: 0L
                    RestCard(seconds, total, !state.busy, viewModel::skipRest)
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            state = listState,
            contentPadding = PaddingValues(
                start = LogGymSpacing.screen,
                end = LogGymSpacing.screen,
                top = LogGymSpacing.extraSmall,
                bottom = LogGymSpacing.section,
            ),
        ) {
            if (state.isLoading) item { CircularProgressIndicator() }
            state.error?.let { error -> item {
                Text(resources.getString(error), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::retry, enabled = !state.busy) { Text(resources.getString(R.string.retry)) }
            } }
            state.preferenceError?.let { error -> item {
                Text(stringResource(error), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::retryPreference) { Text(stringResource(R.string.retry)) }
            } }
            val session = state.session
            if (!state.isLoading && session == null) item {
                Text(resources.getString(R.string.ui_nenhum_treino_em_andamento))
                TextButton(onClick = viewModel::back, enabled = !state.busy) { Text(resources.getString(R.string.ui_voltar_a_home)) }
            }
            if (session != null) {
                displayedExercises.forEachIndexed { exerciseIndex, exercise ->
                    item(key = SessionExerciseReorderState.exerciseKey(exercise.id)) {
                        var exerciseMenu by remember { mutableStateOf(false) }
                        val isDragging = reorder.draggedId == exercise.id
                        val isSettling = reorder.settlingId == exercise.id
                        val isAnyDragging = reorder.draggedId != null
                        val canReorder = displayedExercises.size > 1 && !state.busy
                        val elevation by animateDpAsState(
                            if (isDragging) ExerciseReorderDefaults.DragElevation else 0.dp,
                            label = "exercise-drag-elevation",
                        )
                        val itemAlpha by animateFloatAsState(
                            if (isAnyDragging && !isDragging) ExerciseReorderDefaults.INACTIVE_ITEM_ALPHA else 1f,
                            label = "exercise-drag-dim",
                        )
                        val itemScale by animateFloatAsState(
                            if (isDragging) ExerciseReorderDefaults.DRAG_SCALE else 1f,
                            label = "exercise-drag-scale",
                        )
                        val dividerColor = MaterialTheme.colorScheme.outlineVariant
                        val dragHandleDescription = stringResource(R.string.exercise_drag_handle, exercise.name)
                        val moveUpLabel = stringResource(R.string.ui_mover_1_s_para_cima, exercise.name)
                        val moveDownLabel = stringResource(R.string.ui_mover_1_s_para_baixo, exercise.name)
                        val reorderActions = buildList {
                            if (canReorder && exerciseIndex > 0) {
                                add(CustomAccessibilityAction(moveUpLabel) { viewModel.moveExercise(exercise.id, -1); true })
                            }
                            if (canReorder && exerciseIndex < displayedExercises.lastIndex) {
                                add(CustomAccessibilityAction(moveDownLabel) { viewModel.moveExercise(exercise.id, 1); true })
                            }
                        }
                        // Padding vertical uniforme e divisor desenhado via drawBehind preservam altura
                        // idêntica ao cruzar o índice 0, evitando saltos durante o arraste.
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isDragging || isSettling) Modifier
                                    else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                                )
                                .zIndex(when {
                                    isDragging -> 2f
                                    isSettling -> 1f
                                    else -> 0f
                                })
                                .drawBehind {
                                    if (exerciseIndex > 0 && !isDragging && !isSettling) {
                                        val stroke = 1.dp.toPx()
                                        drawLine(
                                            color = dividerColor,
                                            start = Offset(0f, stroke / 2f),
                                            end = Offset(size.width, stroke / 2f),
                                            strokeWidth = stroke,
                                        )
                                    }
                                }
                                .padding(vertical = LogGymSpacing.medium),
                        ) {
                            if (isDragging) {
                                ExerciseDragPlaceholder(
                                    Modifier
                                        .matchParentSize()
                                        .testTag("exercise-drag-placeholder-${exercise.id}"),
                                )
                            }
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        translationY = when {
                                            isDragging -> reorder.dragOffsetY
                                            isSettling -> reorder.settlingOffsetY
                                            else -> 0f
                                        }
                                        scaleX = itemScale
                                        scaleY = itemScale
                                        alpha = itemAlpha
                                    },
                                shape = ExerciseReorderDefaults.DragShape,
                                color = if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                                shadowElevation = elevation,
                                border = if (isDragging) ExerciseReorderDefaults.draggedBorder() else null,
                            ) {
                                Column(Modifier.fillMaxWidth()) {
                                    Row(
                                        Modifier.fillMaxWidth().testTag("exercise-header-${exercise.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("exercise-drag-${exercise.id}")
                                                .semantics {
                                                    contentDescription = dragHandleDescription
                                                    if (reorderActions.isNotEmpty()) customActions = reorderActions
                                                }
                                                .pointerInput(exercise.id, canReorder) {
                                                    if (!canReorder) return@pointerInput
                                                    detectVerticalDragGestures(
                                                        onDragStart = {
                                                            focus.clearFocus()
                                                            keyboard?.hide()
                                                            reorder.startDrag(exercise.id, currentDisplayedIds)
                                                        },
                                                        onVerticalDrag = { change, dragAmount ->
                                                            change.consume()
                                                            reorder.dragBy(dragAmount)
                                                        },
                                                        onDragEnd = { reorder.endDrag(persistedIds) },
                                                        onDragCancel = { reorder.cancelDrag() },
                                                    )
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_drag_handle),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                                    alpha = if (canReorder) 1f else 0.38f,
                                                ),
                                            )
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                exercise.name,
                                                Modifier.semantics { heading() },
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontSize = 18.sp,
                                                    lineHeight = 24.sp,
                                                ),
                                                fontWeight = FontWeight.Medium,
                                            )
                                            Text(
                                                resources.getString(
                                                    R.string.session_prescription,
                                                    exercise.target.summary(),
                                                    formatRest(exercise.target.rest.seconds),
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (exercise.exerciseId != null) IconButton(onClick = {
                                            viewModel.setHistoryOpen(true)
                                            focus.clearFocus(); keyboard?.hide(); historyId = exercise.id
                                        }, enabled = !state.busy) {
                                            Icon(
                                                painterResource(R.drawable.ic_history),
                                                stringResource(R.string.exercise_history_open, exercise.name),
                                            )
                                        }
                                        Box {
                                            IconButton(onClick = { exerciseMenu = true }, enabled = !state.busy) {
                                                Icon(Icons.Filled.MoreVert, stringResource(R.string.exercise_options, exercise.name))
                                            }
                                            DropdownMenu(expanded = exerciseMenu, onDismissRequest = { exerciseMenu = false }) {
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(R.string.clear_exercise_menu)) },
                                                    leadingIcon = { Icon(painterResource(R.drawable.ic_eraser), null) },
                                                    onClick = { exerciseMenu = false; viewModel.requestClearExercise(exercise.id) },
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(stringResource(R.string.remove_exercise_menu)) },
                                                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                                                    onClick = { exerciseMenu = false; viewModel.requestRemoveExercise(exercise.id) },
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(LogGymSpacing.small))
                                    Column(Modifier.testTag("exercise-footer-${exercise.id}")) {
                                        SetTilesRow(exercise, state.entries, state.busy, state.autoCompleting,
                                            onPrimary = { set ->
                                                val entry = state.entries[set.id] ?: SetEntry.from(set)
                                                if (!set.isCompleted && entry.readyToComplete(exercise.trackingType)) viewModel.toggle(set.id)
                                                else editingId = set.id
                                            },
                                            onEdit = { set -> editingId = set.id },
                                            onRemove = { set -> viewModel.remove(set.id) },
                                            onAdd = { viewModel.add(exercise.id) })
                                    }
                                }
                            }
                        }
                    }
                }
                if (displayedExercises.isEmpty()) {
                    item(key = "session-empty-exercises") {
                        SessionEmptyExercisesCard(
                            enabled = !state.busy,
                            onAddExercise = {
                                focus.clearFocus()
                                keyboard?.hide()
                                viewModel.openAddExercise()
                            },
                            onDiscard = viewModel::requestDiscard,
                            modifier = Modifier.padding(top = LogGymSpacing.small),
                        )
                    }
                } else {
                    item(key = "session-add-exercise") {
                        OutlinedButton(
                            onClick = {
                                focus.clearFocus()
                                keyboard?.hide()
                                viewModel.openAddExercise()
                            },
                            enabled = !state.busy && reorder.draggedId == null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = LogGymSpacing.small)
                                .testTag("session-add-exercise"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text(
                                resources.getString(R.string.ui_adicionar_exercicio),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
                item(key = "session-summary") {
                    val summaryMetrics = remember(session) { SessionMetrics.summarize(session) }
                    SessionSummaryCard(
                        elapsedSeconds = state.elapsedSeconds,
                        metrics = summaryMetrics,
                        modifier = Modifier.padding(top = LogGymSpacing.medium),
                    )
                }
            }
        }
    }
    val editing = state.session?.exercises?.firstNotNullOfOrNull { exercise ->
        exercise.sets.indexOfFirst { it.id == editingId }.takeIf { it >= 0 }?.let { Triple(exercise, exercise.sets[it], it + 1) }
    }
    LaunchedEffect(editingId, editing == null, state.isLoading) {
        if (editingId != null && editing == null && !state.isLoading) editingId = null
    }
    if (editing != null) {
        val (exercise, set, index) = editing
        val entry = state.entries[set.id] ?: SetEntry.from(set)
        val following = exercise.sets.dropWhile { it.id != set.id }.drop(1).filter { !it.isCompleted }
        // Propaga a carga por padrão só quando as próximas séries ainda não têm carga própria.
        val applyDefault = following.all { next -> (state.entries[next.id] ?: SetEntry.from(next)).weight.let { it.isBlank() || it == entry.weight } }
        key(set.id) {
            SetEditorSheet(exercise, set, index, entry, state.busy, applyDefault,
                onDismiss = { draft -> applyDraft(exercise, set, draft); editingId = null },
                onSave = { draft -> applyDraft(exercise, set, draft); viewModel.finishEditing(set.id); editingId = null },
                onComplete = { draft -> applyDraft(exercise, set, draft); viewModel.toggle(set.id); editingId = null },
                onUncomplete = { viewModel.toggle(set.id) },
                onRemove = { viewModel.remove(set.id); editingId = null })
        }
    }
    if (historyId != null && selectedHistory != null) {
        key(selectedHistory.id) { ExerciseHistorySheet(selectedHistory.name, history, closeHistory, historyViewModel::more, historyViewModel::retry) }
    }
    state.dialog?.let { dialog ->
        val removeTarget = state.session?.exercises?.firstOrNull { it.id == state.removeExerciseId }
        AlertDialog(
            onDismissRequest = viewModel::dismissDialog,
            title = { Text(when (dialog) {
                SessionDialog.CLEAR_EXERCISE -> resources.getString(R.string.clear_exercise_named,
                    state.session?.exercises?.firstOrNull { it.id == state.clearExerciseId }?.name.orEmpty())
                SessionDialog.REMOVE_EXERCISE -> resources.getString(R.string.remove_exercise_named,
                    removeTarget?.name.orEmpty())
                SessionDialog.DISCARD -> resources.getString(R.string.ui_descartar_treino)
                SessionDialog.FINISH -> resources.getString(R.string.ui_finalizar_treino_2)
            }) },
            text = {
                when (dialog) {
                    SessionDialog.CLEAR_EXERCISE -> Column(verticalArrangement = Arrangement.spacedBy(LogGymSpacing.small)) {
                        Text(stringResource(R.string.clear_exercise_help))
                        state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                    }
                    SessionDialog.REMOVE_EXERCISE -> Column(verticalArrangement = Arrangement.spacedBy(LogGymSpacing.small)) {
                        Text(stringResource(R.string.remove_exercise_help))
                        val completedCount = removeTarget?.sets?.count { it.isCompleted } ?: 0
                        if (completedCount > 0) {
                            Text(
                                pluralStringResource(R.plurals.remove_exercise_completed_warning, completedCount, completedCount),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                    }
                    SessionDialog.DISCARD -> Text(
                        resources.getString(R.string.ui_o_treino_em_andamento_sera_apagado_e_nao_aparecera_no_historico),
                    )
                    SessionDialog.FINISH -> Column(verticalArrangement = Arrangement.spacedBy(LogGymSpacing.small)) {
                        val pending = state.session?.pendingSetCount ?: 0
                        if (pending > 0) Text(resources.getQuantityString(R.plurals.pending_sets, pending, pending))
                        if (state.incompleteCount > 0) Text(resources.getQuantityString(R.plurals.incomplete_sets, state.incompleteCount, state.incompleteCount))
                        // S15: registro parcial — conta presença, fica fora das métricas; pode ser alterado no histórico.
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("finish-partial")
                                .toggleable(value = state.finishAsPartial, enabled = !state.busy, role = Role.Switch,
                                    onValueChange = viewModel::setFinishAsPartial),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.partial_record), style = MaterialTheme.typography.bodyLarge)
                                Text(stringResource(R.string.partial_record_hint), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = state.finishAsPartial, onCheckedChange = null)
                        }
                    }
                }
            },
            confirmButton = { TextButton(enabled = !state.busy, onClick = {
                when (dialog) {
                    SessionDialog.CLEAR_EXERCISE -> viewModel.confirmClearExercise()
                    SessionDialog.REMOVE_EXERCISE -> viewModel.confirmRemoveExercise()
                    SessionDialog.DISCARD -> viewModel.confirmDiscard()
                    SessionDialog.FINISH -> viewModel.confirmFinish()
                }
            }) { Text(resources.getString(when (dialog) {
                SessionDialog.CLEAR_EXERCISE -> R.string.clear_action
                SessionDialog.REMOVE_EXERCISE -> R.string.remove_action
                SessionDialog.DISCARD -> R.string.ui_descartar
                SessionDialog.FINISH -> R.string.ui_finalizar
            })) } },
            dismissButton = { TextButton(onClick = viewModel::dismissDialog, enabled = !state.busy) { Text(resources.getString(R.string.ui_cancelar)) } },
        )
    }
    when (val current = addExerciseDialog) {
        is SessionAddExerciseDialog.PickExercise -> {
            val alreadyInSession = state.session?.exercises?.mapNotNull { it.exerciseId }?.toSet().orEmpty()
            PickExerciseDialog(
                query = current.query,
                exercises = filterExercises(library, current.query, group = null).filterNot { it.id in alreadyInSession },
                onQueryChange = viewModel::onAddExerciseQueryChange,
                onPick = viewModel::pickExerciseToAdd,
                onDismiss = viewModel::dismissAddExerciseDialog,
                failed = libraryFailed,
                onRetry = viewModel::retryLibrary,
                initialIndex = viewModel.pickerIndex,
                initialOffset = viewModel.pickerOffset,
                onPosition = viewModel::rememberPickerPosition,
                onCreate = onCreateExercise,
            )
        }
        is SessionAddExerciseDialog.Target -> ExerciseTargetDialog(
            exerciseName = current.exerciseName,
            form = current.form,
            error = current.error,
            confirmEnabled = !state.busy,
            onChange = viewModel::updateAddExerciseForm,
            onSave = viewModel::saveAddedExercise,
            onDismiss = viewModel::dismissAddExerciseDialog,
        )
        null -> Unit
    }
}

/** Descanso em cartão flutuante com progresso; derivado do instante persistido (RF-87 a RF-95). */
@Composable
private fun RestCard(seconds: Long, totalSeconds: Long, enabled: Boolean, onSkip: () -> Unit) {
    val description = stringResource(R.string.rest_remaining, seconds / 60, seconds % 60)
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface, shadowElevation = 6.dp, tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth().testTag("rest-banner")) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Polite
                    if (seconds > 0) contentDescription = description
                }, verticalAlignment = Alignment.CenterVertically) {
                    if (seconds == 0L) Text(stringResource(R.string.rest_finished), style = MaterialTheme.typography.titleLarge)
                    else {
                        Text(String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60),
                            style = MaterialTheme.typography.displaySmall)
                        Spacer(Modifier.width(LogGymSpacing.medium))
                        Text(stringResource(R.string.rest_title).uppercase(), style = MaterialTheme.typography.labelLarge,
                            letterSpacing = 1.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                TextButton(onClick = onSkip, enabled = enabled, modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)) {
                    Text(stringResource(R.string.rest_skip))
                }
            }
            if (seconds > 0 && totalSeconds > 0) LinearProgressIndicator(
                progress = { (1f - seconds.toFloat() / totalSeconds).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp).height(6.dp).clearAndSetSemantics {},
                drawStopIndicator = {})
        }
    }
}

/** Resumo compacto ao final da sessão: tempo ativo decorrido, séries concluídas e Volume Load (Etapa C). */
@Composable
private fun SessionSummaryCard(
    elapsedSeconds: Long,
    metrics: SessionSummaryMetrics,
    modifier: Modifier = Modifier,
) {
    val elapsedText = SessionMetrics.formatElapsedDuration(elapsedSeconds)
    val setsText = stringResource(R.string.session_summary_sets_value, metrics.completedSets, metrics.totalSets)
    val volumeText = SessionMetrics.formatVolumeKg(metrics.totalVolumeKg)
    val elapsedLabel = stringResource(R.string.session_summary_elapsed_label)
    val setsLabel = stringResource(R.string.session_summary_sets_label)
    val volumeLabel = stringResource(R.string.session_summary_volume_label)
    val setsDescription = pluralStringResource(
        R.plurals.session_summary_sets_cd,
        metrics.totalSets,
        metrics.completedSets,
        metrics.totalSets,
    )
    val volumeDescription = if (metrics.totalVolumeKg == null) {
        stringResource(R.string.session_summary_volume_unavailable_cd)
    } else null
    val fontScale = LocalDensity.current.fontScale

    OutlinedCard(
        modifier = modifier.fillMaxWidth().testTag("session-summary-card"),
        colors = LogGymCardDefaults.colors(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(LogGymSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(LogGymSpacing.medium),
        ) {
            Text(
                text = stringResource(R.string.session_summary_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                when {
                    maxWidth >= 280.dp && fontScale <= 1.25f -> Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(LogGymSpacing.medium),
                    ) {
                        SessionMetricItem(
                            value = elapsedText,
                            label = elapsedLabel,
                            tag = "session-summary-elapsed",
                            modifier = Modifier.weight(1f),
                        )
                        SessionMetricItem(
                            value = setsText,
                            label = setsLabel,
                            tag = "session-summary-sets",
                            description = setsDescription,
                            modifier = Modifier.weight(1f),
                        )
                        SessionMetricItem(
                            value = volumeText,
                            label = volumeLabel,
                            tag = "session-summary-volume",
                            description = volumeDescription,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    maxWidth >= 240.dp && fontScale <= 1.5f -> Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(LogGymSpacing.medium),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(LogGymSpacing.medium),
                        ) {
                            SessionMetricItem(
                                value = elapsedText,
                                label = elapsedLabel,
                                tag = "session-summary-elapsed",
                                modifier = Modifier.weight(1f),
                            )
                            SessionMetricItem(
                                value = setsText,
                                label = setsLabel,
                                tag = "session-summary-sets",
                                description = setsDescription,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        SessionMetricItem(
                            value = volumeText,
                            label = volumeLabel,
                            tag = "session-summary-volume",
                            description = volumeDescription,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    else -> Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(LogGymSpacing.small),
                    ) {
                        SessionMetricItem(
                            value = elapsedText,
                            label = elapsedLabel,
                            tag = "session-summary-elapsed",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SessionMetricItem(
                            value = setsText,
                            label = setsLabel,
                            tag = "session-summary-sets",
                            description = setsDescription,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SessionMetricItem(
                            value = volumeText,
                            label = volumeLabel,
                            tag = "session-summary-volume",
                            description = volumeDescription,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionMetricItem(
    value: String,
    label: String,
    tag: String,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    Column(
        modifier = modifier
            .testTag(tag)
            .semantics(mergeDescendants = true) {
                if (description != null) contentDescription = description
            },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Estado informativo exibido quando todos os exercícios do treino em andamento foram removidos. */
@Composable
private fun SessionEmptyExercisesCard(
    enabled: Boolean,
    onAddExercise: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("session-empty-exercises-card"),
        colors = LogGymCardDefaults.colors(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(LogGymSpacing.screen),
            verticalArrangement = Arrangement.spacedBy(LogGymSpacing.medium),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LogGymSpacing.small),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = stringResource(R.string.session_empty_exercises_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() },
                )
            }
            Text(
                text = stringResource(R.string.session_empty_exercises_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(LogGymSpacing.small),
            ) {
                Button(
                    onClick = onAddExercise,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("session-empty-add-exercise"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(
                        text = stringResource(R.string.ui_adicionar_exercicio),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                OutlinedButton(
                    onClick = onDiscard,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("session-empty-discard"),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null)
                    Text(
                        text = stringResource(R.string.discard_session_menu),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}
