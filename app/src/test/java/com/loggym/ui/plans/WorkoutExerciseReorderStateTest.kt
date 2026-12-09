package com.loggym.ui.plans

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutExerciseReorderStateTest {
    private val committed = mutableListOf<List<Long>>()
    private val state = WorkoutExerciseReorderState { committed += it }.apply {
        onMeasured(1, 100); onMeasured(2, 60); onMeasured(3, 140)
    }
    private val source = listOf(1L, 2L, 3L)

    @Test fun `troca so depois de metade da altura do vizinho`() {
        state.start(1, source)
        state.dragBy(29f)
        assertEquals(source, state.displayed(source) { it })
        state.dragBy(2f)
        assertEquals(listOf(2L, 1L, 3L), state.displayed(source) { it })
        assertEquals(-29f, state.dragOffsetY, 0.01f)
    }

    @Test fun `movimento rapido atravessa varios itens e confirma a ordem ao soltar`() {
        state.start(1, source)
        state.dragBy(140f)
        assertEquals(listOf(2L, 3L, 1L), state.displayed(source) { it })
        assertTrue(state.end(source))
        assertEquals(listOf(listOf(2L, 3L, 1L)), committed)
        assertNull(state.draggedId)
        // Mantém a ordem otimista até o repositório devolver a nova ordem.
        assertEquals(listOf(2L, 3L, 1L), state.displayed(source) { it })
        assertEquals(listOf(2L, 3L, 1L), state.displayed(listOf(2L, 3L, 1L)) { it })
        assertEquals(source, state.displayed(source) { it })
    }

    @Test fun `subir troca com o anterior e cancelar descarta a ordem`() {
        state.start(3, source)
        state.dragBy(-31f)
        assertEquals(listOf(1L, 3L, 2L), state.displayed(source) { it })
        state.cancel()
        assertEquals(source, state.displayed(source) { it })
        assertTrue(committed.isEmpty())
    }

    @Test fun `soltar na mesma posicao nao grava e lista unica nao arrasta`() {
        state.start(2, source)
        state.dragBy(10f)
        assertFalse(state.end(source))
        state.start(1, listOf(1L))
        assertNull(state.draggedId)
        assertTrue(committed.isEmpty())
    }

    @Test fun `falha na gravacao volta para a ordem persistida`() {
        state.start(1, source)
        state.dragBy(60f)
        state.end(source)
        state.clearPending()
        assertEquals(source, state.displayed(source) { it })
    }
}
