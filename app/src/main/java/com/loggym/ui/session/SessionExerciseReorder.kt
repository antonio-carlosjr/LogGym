package com.loggym.ui.session

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.loggym.domain.model.SessionExercise
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Controla o gesto de arraste iniciado imediatamente pela alça dedicada do exercício na LazyColumn.
 * Mantém um único Job de autoscroll contínuo sincronizado por frame (`withFrameNanos`) com velocidade
 * progressiva nas bordas, compensação estável para alturas diferentes, feedback háptico em cada
 * troca efetiva e acomodação animada ao soltar, preservando a persistência via ViewModel.
 */
@Stable
internal class SessionExerciseReorderState(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val haptic: HapticFeedback,
    private val density: Density,
    private val onCommitOrder: (List<Long>) -> Unit,
) {
    var draggedId by mutableStateOf<Long?>(null)
        private set
    var dragOffsetY by mutableFloatStateOf(0f)
        private set
    var settlingId by mutableStateOf<Long?>(null)
        private set
    private val settlingOffset = Animatable(0f)
    val settlingOffsetY: Float
        get() = settlingOffset.value

    private var localOrder by mutableStateOf<List<Long>?>(null)
    private var pendingCommitOrder by mutableStateOf<List<Long>?>(null)
    private var autoscrollJob: Job? = null
    private var settleJob: Job? = null
    private var lastDragDirection: Int = 0
    private var cumulativeDragY: Float = 0f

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
        stopAutoscroll()
        settleJob?.cancel()
        settleJob = null
        settlingId = null
        draggedId = exerciseId
        dragOffsetY = 0f
        localOrder = currentIds
        pendingCommitOrder = null
        lastDragDirection = 0
        cumulativeDragY = 0f
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun dragBy(deltaY: Float) {
        if (draggedId == null || localOrder == null) return
        dragOffsetY += deltaY
        cumulativeDragY += deltaY
        if (deltaY > 0.5f) {
            lastDragDirection = 1
        } else if (deltaY < -0.5f) {
            lastDragDirection = -1
        }
        val preferredDirection = when {
            deltaY > 0f -> 1
            deltaY < 0f -> -1
            else -> lastDragDirection
        }
        val swapped = evaluateSwap(preferredDirection)
        updateAutoscrollState(keepAliveForFollowUpSwap = swapped)
    }

    fun endDrag(originalIds: List<Long>) {
        stopAutoscroll()
        val activeId = draggedId
        val residualOffset = dragOffsetY
        val finalOrder = localOrder
        draggedId = null
        dragOffsetY = 0f
        localOrder = null
        lastDragDirection = 0
        cumulativeDragY = 0f
        if (finalOrder != null && finalOrder != originalIds) {
            pendingCommitOrder = finalOrder
            onCommitOrder(finalOrder)
        }
        if (activeId != null && abs(residualOffset) > 0.5f) {
            animateSettle(activeId, residualOffset)
        }
    }

    fun cancelDrag() {
        stopAutoscroll()
        val activeId = draggedId
        val residualOffset = dragOffsetY
        draggedId = null
        dragOffsetY = 0f
        localOrder = null
        lastDragDirection = 0
        cumulativeDragY = 0f
        if (activeId != null && abs(residualOffset) > 0.5f) {
            animateSettle(activeId, residualOffset)
        }
    }

    fun dispose() {
        stopAutoscroll()
        settleJob?.cancel()
        settleJob = null
        draggedId = null
        dragOffsetY = 0f
        settlingId = null
        localOrder = null
        lastDragDirection = 0
        cumulativeDragY = 0f
    }

    fun clearPendingCommit() {
        pendingCommitOrder = null
    }

    private fun stopAutoscroll() {
        autoscrollJob?.cancel()
        autoscrollJob = null
    }

    private fun isLayoutSyncedWithLocalOrder(layoutInfo: LazyListLayoutInfo): Boolean {
        val order = localOrder ?: return true
        val visibleExerciseIds = layoutInfo.visibleItemsInfo.mapNotNull { info ->
            val key = info.key as? String ?: return@mapNotNull null
            if (!key.startsWith(EXERCISE_KEY_PREFIX)) return@mapNotNull null
            key.removePrefix(EXERCISE_KEY_PREFIX).toLongOrNull()
        }
        if (visibleExerciseIds.isEmpty()) return true
        var prevOrderIndex = -1
        for (id in visibleExerciseIds) {
            val idx = order.indexOf(id)
            if (idx < 0 || idx <= prevOrderIndex) return false
            prevOrderIndex = idx
        }
        return true
    }

    private fun updateAutoscrollState(keepAliveForFollowUpSwap: Boolean = false) {
        val layoutPending = !isLayoutSyncedWithLocalOrder(listState.layoutInfo)
        val velocity = if (layoutPending) 0f else computeAutoscrollVelocityPxPerSec()
        if (draggedId != null && (velocity != 0f || keepAliveForFollowUpSwap || layoutPending)) {
            if (autoscrollJob?.isActive != true) {
                startAutoscrollLoop()
            }
        } else if (autoscrollJob?.isActive == true && velocity == 0f) {
            stopAutoscroll()
        }
    }

    private fun startAutoscrollLoop() {
        stopAutoscroll()
        autoscrollJob = scope.launch {
            var lastFrameNanos = 0L
            var idleFramesAfterSwap = 0
            var pendingLayoutFrames = 0
            try {
                while (isActive && draggedId != null) {
                    val frameNanos = withFrameNanos { it }
                    val dtSeconds = if (lastFrameNanos == 0L) {
                        0f
                    } else {
                        ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, MAX_FRAME_DT_SECONDS)
                    }
                    lastFrameNanos = frameNanos
                    if (dtSeconds <= 0f) continue

                    if (!isLayoutSyncedWithLocalOrder(listState.layoutInfo)) {
                        // Aguarda o LazyColumn refletir a troca recente antes de medir a borda/próxima troca.
                        pendingLayoutFrames++
                        if (pendingLayoutFrames >= MAX_PENDING_LAYOUT_FRAMES) break
                        continue
                    }
                    pendingLayoutFrames = 0

                    val speedPxPerSec = computeAutoscrollVelocityPxPerSec()
                    val consumed = if (speedPxPerSec != 0f) {
                        listState.scrollBy(speedPxPerSec * dtSeconds)
                    } else {
                        0f
                    }
                    if (consumed != 0f) {
                        // Mantém o item visualmente sob o dedo enquanto a lista rola por baixo
                        // e continua reavaliando trocas mesmo com o dedo parado na borda.
                        dragOffsetY += consumed
                    }
                    val preferredDirection = when {
                        consumed > 0f -> 1
                        consumed < 0f -> -1
                        else -> lastDragDirection
                    }
                    val swapped = evaluateSwap(preferredDirection)
                    if (consumed != 0f || swapped) {
                        idleFramesAfterSwap = 0
                    } else {
                        // Aguarda até 2 quadros após a última troca para permitir o re-layout do LazyColumn
                        // antes de encerrar o loop sem manter o Choreographer desperto em repouso.
                        idleFramesAfterSwap++
                        if (idleFramesAfterSwap >= 2) break
                    }
                }
            } finally {
                autoscrollJob = null
            }
        }
    }

    private fun computeAutoscrollVelocityPxPerSec(): Float {
        val activeId = draggedId ?: return 0f
        val layoutInfo = listState.layoutInfo
        if (!isLayoutSyncedWithLocalOrder(layoutInfo)) return 0f
        val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == exerciseKey(activeId) } ?: return 0f
        val viewportStart = layoutInfo.viewportStartOffset.toFloat()
        val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
        val viewportHeight = (viewportEnd - viewportStart).coerceAtLeast(1f)
        val edgeZone = minOf(with(density) { EDGE_ZONE_DP.dp.toPx() }, viewportHeight * EDGE_ZONE_VIEWPORT_FRACTION)
        if (edgeZone <= 0f) return 0f

        val draggedTop = draggedInfo.offset + dragOffsetY
        val draggedBottom = draggedTop + draggedInfo.size
        val handleCenterY = draggedTop + with(density) { HANDLE_CENTER_OFFSET_DP.dp.toPx() }
        val bottomProbeY = minOf(draggedBottom, handleCenterY + with(density) { BOTTOM_PROBE_EXTRA_DP.dp.toPx() })

        val minSpeed = with(density) { MIN_AUTOSCROLL_DP_PER_SEC.dp.toPx() }
        val maxSpeed = with(density) { MAX_AUTOSCROLL_DP_PER_SEC.dp.toPx() }

        val allowDown = lastDragDirection > 0 || (lastDragDirection == 0 && cumulativeDragY > 0f)
        val allowUp = lastDragDirection < 0 || (lastDragDirection == 0 && cumulativeDragY < 0f)

        if (allowDown && listState.canScrollForward) {
            val penetration = (bottomProbeY - (viewportEnd - edgeZone)).coerceAtLeast(0f)
            if (penetration > 0f) {
                val fraction = (penetration / edgeZone).coerceIn(0f, 1f)
                return minSpeed + (maxSpeed - minSpeed) * (fraction * fraction)
            }
        }
        if (allowUp && listState.canScrollBackward) {
            val penetration = ((viewportStart + edgeZone) - draggedTop).coerceAtLeast(0f)
            if (penetration > 0f) {
                val fraction = (penetration / edgeZone).coerceIn(0f, 1f)
                return -(minSpeed + (maxSpeed - minSpeed) * (fraction * fraction))
            }
        }
        return 0f
    }

    private fun evaluateSwap(preferredDirection: Int): Boolean {
        val activeId = draggedId ?: return false
        val order = localOrder ?: return false
        val layoutInfo = listState.layoutInfo
        if (!isLayoutSyncedWithLocalOrder(layoutInfo)) return false
        val exerciseItems = layoutInfo.visibleItemsInfo.filter {
            (it.key as? String)?.startsWith(EXERCISE_KEY_PREFIX) == true
        }
        val draggedInfo = exerciseItems.firstOrNull { it.key == exerciseKey(activeId) } ?: return false
        val currentIndex = order.indexOf(activeId)
        if (currentIndex < 0) return false

        val spacing = layoutInfo.mainAxisItemSpacing.toFloat()
        val hysteresisPx = with(density) { SWAP_HYSTERESIS_DP.dp.toPx() }
        val minVisibleSlotPx = with(density) { MIN_DRAGGED_SLOT_VISIBLE_DP.dp.toPx() }
        val draggedTop = draggedInfo.offset + dragOffsetY
        val draggedCenter = draggedTop + draggedInfo.size / 2f

        val swap: Pair<Int, Float>? = when {
            (dragOffsetY > 0f || preferredDirection > 0) && currentIndex < order.lastIndex -> {
                val nextInfo = exerciseItems.firstOrNull { it.key == exerciseKey(order[currentIndex + 1]) }
                // Só compara quando o LazyColumn já refletiu a ordem local atual no layout e
                // garante que o novo slot do item arrastado permaneça visível para não ser despejado.
                if (nextInfo != null && nextInfo.offset > draggedInfo.offset) {
                    val newSlotTop = draggedInfo.offset + nextInfo.size + spacing
                    val keepsDraggedVisible =
                        newSlotTop <= layoutInfo.viewportEndOffset - minVisibleSlotPx || !listState.canScrollForward
                    val hysteresis = minOf(hysteresisPx, nextInfo.size * SWAP_HYSTERESIS_FRACTION)
                    val threshold = nextInfo.offset + nextInfo.size / 2f + hysteresis
                    if (keepsDraggedVisible && draggedCenter > threshold) {
                        (currentIndex + 1) to -(nextInfo.size + spacing)
                    } else null
                } else null
            }
            (dragOffsetY < 0f || preferredDirection < 0) && currentIndex > 0 -> {
                val prevInfo = exerciseItems.firstOrNull { it.key == exerciseKey(order[currentIndex - 1]) }
                if (prevInfo != null && prevInfo.offset < draggedInfo.offset) {
                    val newSlotBottom = prevInfo.offset + draggedInfo.size
                    val keepsDraggedVisible =
                        newSlotBottom >= layoutInfo.viewportStartOffset + minVisibleSlotPx || !listState.canScrollBackward
                    val hysteresis = minOf(hysteresisPx, prevInfo.size * SWAP_HYSTERESIS_FRACTION)
                    val threshold = prevInfo.offset + prevInfo.size / 2f - hysteresis
                    if (keepsDraggedVisible && draggedCenter < threshold) {
                        (currentIndex - 1) to (prevInfo.size + spacing)
                    } else null
                } else null
            }
            else -> null
        }

        if (swap != null) {
            val (newIndex, compensation) = swap
            val anchorIndex = listState.firstVisibleItemIndex
            val anchorOffset = listState.firstVisibleItemScrollOffset
            val updated = order.toMutableList().apply { add(newIndex, removeAt(currentIndex)) }
            localOrder = updated
            dragOffsetY += compensation
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (currentIndex == 0 || newIndex == 0) {
                listState.requestScrollToItem(anchorIndex, anchorOffset)
            }
            return true
        }
        return false
    }

    private fun animateSettle(exerciseId: Long, startOffset: Float) {
        settleJob?.cancel()
        settlingId = exerciseId
        settleJob = scope.launch {
            try {
                settlingOffset.snapTo(startOffset)
                settlingOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            } finally {
                if (settlingId == exerciseId) {
                    settlingId = null
                }
            }
        }
    }

    companion object {
        private const val EXERCISE_KEY_PREFIX = "exercise-"
        private const val EDGE_ZONE_DP = 80f
        private const val EDGE_ZONE_VIEWPORT_FRACTION = 0.20f
        private const val HANDLE_CENTER_OFFSET_DP = 36f
        private const val BOTTOM_PROBE_EXTRA_DP = 24f
        private const val MIN_AUTOSCROLL_DP_PER_SEC = 220f
        private const val MAX_AUTOSCROLL_DP_PER_SEC = 1050f
        private const val SWAP_HYSTERESIS_DP = 8f
        private const val SWAP_HYSTERESIS_FRACTION = 0.15f
        private const val MIN_DRAGGED_SLOT_VISIBLE_DP = 24f
        private const val MAX_PENDING_LAYOUT_FRAMES = 10
        private const val MAX_FRAME_DT_SECONDS = 0.05f

        fun exerciseKey(id: Long): String = "$EXERCISE_KEY_PREFIX$id"
    }
}
