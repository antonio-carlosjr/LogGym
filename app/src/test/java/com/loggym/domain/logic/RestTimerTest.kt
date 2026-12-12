package com.loggym.domain.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class RestTimerTest {

    private val start = Instant.parse("2026-01-01T10:00:00Z")

    @Test
    fun `descanso zero nao inicia cronometro - RF-89`() {
        assertNull(RestTimer.start(start, Duration.ZERO))
    }

    @Test
    fun `tempo restante e reconstruido a partir do instante final - RF-94`() {
        val timer = RestTimer.start(start, Duration.ofSeconds(180))!!

        assertEquals(Duration.ofSeconds(120), timer.remaining(start.plusSeconds(60)))
        assertFalse(timer.isFinished(start.plusSeconds(60)))
    }

    @Test
    fun `horario final ja passado conta como concluido - RF-95`() {
        val timer = RestTimer.start(start, Duration.ofSeconds(90))!!
        val later = start.plusSeconds(3_600)

        assertEquals(Duration.ZERO, timer.remaining(later))
        assertTrue(timer.isFinished(later))
    }

    @Test
    fun `inicio normaliza precisao submilissegundo para casar com persistencia`() {
        val subMillisStart = Instant.ofEpochSecond(1_700_000_000L, 123_456_789L)
        val timer = RestTimer.start(subMillisStart, Duration.ofSeconds(30))!!

        assertEquals(1_700_000_000_123L, timer.startedAt.toEpochMilli())
        assertEquals(0, timer.startedAt.nano % 1_000_000)
        assertEquals(1_700_000_030_123L, timer.endsAt.toEpochMilli())
        assertEquals(0, timer.endsAt.nano % 1_000_000)
    }

    @Test
    fun `politica de arredondamento por teto vale para 5, 10, 30, 60 e 180 segundos`() {
        val durations = listOf(5L, 10L, 30L, 60L, 180L)
        for (durationSeconds in durations) {
            val timer = RestTimer.start(start, Duration.ofSeconds(durationSeconds))!!

            // No início e durante todo o primeiro segundo, mantém N (nunca inicia em N-1 nem N+1).
            for (offsetMillis in listOf(0L, 1L, 50L, 500L, 998L, 999L)) {
                val now = start.plusMillis(offsetMillis)
                assertEquals(
                    "duration=${durationSeconds}s offset=${offsetMillis}ms",
                    durationSeconds,
                    timer.displayRemainingSeconds(now),
                )
                assertFalse(timer.isFinished(now))
            }

            // Após exatamente 1 segundo, exibe N-1.
            assertEquals(durationSeconds - 1L, timer.displayRemainingSeconds(start.plusMillis(1_000L)))

            // Após 10 segundos (quando aplicável), exibe N-10.
            if (durationSeconds >= 10L) {
                assertEquals(durationSeconds - 10L, timer.displayRemainingSeconds(start.plusMillis(10_000L)))
            }

            // No último segundo (de endsAt - 1000ms até endsAt - 1ms), exibe 1.
            assertEquals(1L, timer.displayRemainingSeconds(timer.endsAt.minusMillis(1_000L)))
            assertEquals(1L, timer.displayRemainingSeconds(timer.endsAt.minusMillis(1L)))
            assertFalse(timer.isFinished(timer.endsAt.minusMillis(1L)))

            // Exatamente em endsAt e depois dele, exibe 0 e marca concluído.
            assertEquals(0L, timer.displayRemainingSeconds(timer.endsAt))
            assertTrue(timer.isFinished(timer.endsAt))
            assertEquals(0L, timer.displayRemainingSeconds(timer.endsAt.plusMillis(500L)))
        }
    }

    @Test
    fun `proximo tick alinha exatamente com a fronteira do proximo segundo e banner final`() {
        val endsAtMillis = 100_000L

        assertEquals(1_000L, RestTimer.nextDisplayTickDelayMillis(endsAtMillis, 70_000L))
        assertEquals(950L, RestTimer.nextDisplayTickDelayMillis(endsAtMillis, 70_050L))
        assertEquals(1L, RestTimer.nextDisplayTickDelayMillis(endsAtMillis, 70_999L))
        assertEquals(500L, RestTimer.nextDisplayTickDelayMillis(endsAtMillis, 99_500L))

        // Janela do banner de conclusão (+5s).
        assertEquals(1_000L, RestTimer.nextDisplayTickDelayMillis(endsAtMillis, 100_000L))
        assertEquals(700L, RestTimer.nextDisplayTickDelayMillis(endsAtMillis, 104_300L))
        assertNull(RestTimer.nextDisplayTickDelayMillis(endsAtMillis, 105_000L))
    }
}
