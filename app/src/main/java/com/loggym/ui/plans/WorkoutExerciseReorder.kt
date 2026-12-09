package com.loggym.ui.plans

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Arraste dos exercícios dentro de uma divisão no editor de plano. As linhas ficam numa Column
 * (não preguiçosa) dentro do card da divisão, então a troca usa as alturas medidas de cada linha:
 * o item troca de lugar com o vizinho quando o deslocamento ultrapassa metade da altura dele.
 * A ordem local fica visível até o repositório devolver a mesma ordem, evitando o "salto" de volta.
 */
@Stable
internal class WorkoutExerciseReorderState(private val onCommit: (List<Long>) -> Unit) {
    var draggedId by mutableStateOf<Long?>(null)
        private set
    var dragOffsetY by mutableFloatStateOf(0f)
        private set

    private val heights = mutableStateMapOf<Long, Int>()
    private var localOrder by mutableStateOf<List<Long>?>(null)
    private var pendingOrder by mutableStateOf<List<Long>?>(null)

    fun onMeasured(id: Long, height: Int) {
        heights[id] = height
    }

    fun <T> displayed(source: List<T>, idOf: (T) -> Long): List<T> {
        val sourceIds = source.map(idOf)
        if (pendingOrder == sourceIds) pendingOrder = null
        val order = localOrder ?: pendingOrder ?: return source
        val byId = source.associateBy(idOf)
        if (order.size != source.size || order.any { it !in byId }) return source
        return order.map { byId.getValue(it) }
    }

    fun start(id: Long, currentIds: List<Long>) {
        if (currentIds.size < 2 || id !in currentIds) return
        draggedId = id
        dragOffsetY = 0f
        localOrder = currentIds
        pendingOrder = null
    }

    fun dragBy(delta: Float) {
        val id = draggedId ?: return
        val order = localOrder ?: return
        dragOffsetY += delta
        var current = order
        // Permite várias trocas num único movimento rápido.
        while (true) {
            val index = current.indexOf(id)
            val next = current.getOrNull(index + 1)
            val previous = current.getOrNull(index - 1)
            val nextHeight = next?.let { heights[it] }
            val previousHeight = previous?.let { heights[it] }
            current = when {
                dragOffsetY > 0f && nextHeight != null && dragOffsetY > nextHeight / 2f -> {
                    dragOffsetY -= nextHeight
                    current.swap(index, index + 1)
                }
                dragOffsetY < 0f && previousHeight != null && -dragOffsetY > previousHeight / 2f -> {
                    dragOffsetY += previousHeight
                    current.swap(index, index - 1)
                }
                else -> break
            }
        }
        localOrder = current
    }

    /** Encerra o arraste e retorna true quando a ordem mudou e foi enviada para persistência. */
    fun end(originalIds: List<Long>): Boolean {
        val finalOrder = localOrder
        reset()
        if (finalOrder == null || finalOrder == originalIds) return false
        pendingOrder = finalOrder
        onCommit(finalOrder)
        return true
    }

    fun cancel() = reset()

    /** Descarta a ordem otimista, por exemplo quando a gravação falhou. */
    fun clearPending() {
        pendingOrder = null
    }

    private fun reset() {
        draggedId = null
        dragOffsetY = 0f
        localOrder = null
    }

    private fun List<Long>.swap(a: Int, b: Int): List<Long> =
        toMutableList().also { val tmp = it[a]; it[a] = it[b]; it[b] = tmp }
}
