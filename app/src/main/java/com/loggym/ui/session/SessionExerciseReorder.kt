package com.loggym.ui.session

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.loggym.domain.model.SessionExercise
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Controla o gesto de arraste iniciado exclusivamente pela alça do exercício na LazyColumn.
 * Durante o arraste mantém a ordem visual local compensando a altura real de cada bloco;
 * ao soltar delega a persistência ao ViewModel sem interferir nas séries nem nos campos.
 */
@Stable
internal class SessionExerciseReorderState(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val haptic: HapticFeedback,
    private val onCommitOrder: (List<Long>) -> Unit,
) {
    var draggedId by mutableStateOf<Long?>(null)
        private set
    var dragOffsetY by mutableFloatStateOf(0f)
        private set
    private var localOrder by mutableStateOf<List<Long>?>(null)
    private var pendingCommitOrder by mutableStateOf<List<Long>?>(null)

    fun displayedExercises(source: List<SessionExercise>): List<SessionExercise> {
        val sourceIds = source.map { it.id }
        if (pendingCommitOrder != null && pendingCommitOrder == sourceIds) {
            pendingCommitOrder = null
        }
        val activeOrder = localOrder ?: pendingCommitOrder
        if (activeOrder == null || activeOrder.size != source.size) return source
        val byId = source.associateBy { it.id }
        if (activeOrder.any { it !in byId }) return source
        return activeOrder.map { byId.getValue(it) }
    }

    fun startDrag(exerciseId: Long, currentIds: List<Long>) {
        if (currentIds.size < 2 || exerciseId !in currentIds) return
        draggedId = exerciseId
        dragOffsetY = 0f
        localOrder = currentIds
        pendingCommitOrder = null
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun dragBy(deltaY: Float) {
        val activeId = draggedId ?: return
        val order = localOrder ?: return
        dragOffsetY += deltaY

        val layoutInfo = listState.layoutInfo
        val exerciseItems = layoutInfo.visibleItemsInfo.filter {
            (it.key as? String)?.startsWith(EXERCISE_KEY_PREFIX) == true
        }
        val draggedInfo = exerciseItems.firstOrNull { it.key == exerciseKey(activeId) } ?: return
        val currentIndex = order.indexOf(activeId)
        if (currentIndex < 0) return

        val draggedTop = draggedInfo.offset + dragOffsetY
        val draggedBottom = draggedTop + draggedInfo.size
        val draggedCenter = (draggedTop + draggedBottom) / 2f

        val swap: Pair<Int, Float>? = when {
            dragOffsetY > 0f && currentIndex < order.lastIndex -> {
                val nextInfo = exerciseItems.firstOrNull { it.key == exerciseKey(order[currentIndex + 1]) }
                // Só compara quando o LazyColumn já refletiu a ordem local atual no layout.
                if (nextInfo != null && nextInfo.offset > draggedInfo.offset && draggedCenter > nextInfo.offset + nextInfo.size / 2f) {
                    (currentIndex + 1) to -nextInfo.size.toFloat()
                } else null
            }
            dragOffsetY < 0f && currentIndex > 0 -> {
                val prevInfo = exerciseItems.firstOrNull { it.key == exerciseKey(order[currentIndex - 1]) }
                if (prevInfo != null && prevInfo.offset < draggedInfo.offset && draggedCenter < prevInfo.offset + prevInfo.size / 2f) {
                    (currentIndex - 1) to prevInfo.size.toFloat()
                } else null
            }
            else -> null
        }

        if (swap != null) {
            val (newIndex, compensation) = swap
            val updated = order.toMutableList().apply { add(newIndex, removeAt(currentIndex)) }
            localOrder = updated
            dragOffsetY += compensation
            if (currentIndex == 0 || newIndex == 0) {
                scope.launch {
                    listState.scrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                }
            }
        }

        val edgeMargin = 96f
        val scrollDelta = when {
            draggedBottom > layoutInfo.viewportEndOffset - edgeMargin && listState.canScrollForward -> 20f
            draggedTop < layoutInfo.viewportStartOffset + edgeMargin && listState.canScrollBackward -> -20f
            else -> 0f
        }
        if (scrollDelta != 0f) {
            scope.launch { listState.scrollBy(scrollDelta) }
        }
    }

    fun endDrag(originalIds: List<Long>) {
        val finalOrder = localOrder
        draggedId = null
        dragOffsetY = 0f
        localOrder = null
        if (finalOrder != null && finalOrder != originalIds) {
            pendingCommitOrder = finalOrder
            onCommitOrder(finalOrder)
        }
    }

    fun cancelDrag() {
        draggedId = null
        dragOffsetY = 0f
        localOrder = null
    }

    fun clearPendingCommit() {
        pendingCommitOrder = null
    }

    companion object {
        private const val EXERCISE_KEY_PREFIX = "exercise-"
        fun exerciseKey(id: Long): String = "$EXERCISE_KEY_PREFIX$id"
    }
}
