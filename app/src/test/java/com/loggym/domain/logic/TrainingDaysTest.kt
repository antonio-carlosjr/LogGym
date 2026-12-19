package com.loggym.domain.logic

import com.loggym.domain.model.SessionSummary
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class TrainingDaysTest {
    private val saoPaulo = ZoneId.of("America/Sao_Paulo")
    private fun session(id: Long, start: String, partial: Boolean = false) =
        SessionSummary(id, "P", "A", Instant.parse(start), null, isPartial = partial)

    @Test fun localDayDecidesGroupingAcrossUtcMidnight() {
        val late = session(1, "2026-12-01T02:00:00Z")
        assertEquals(LocalDate.of(2026, 11, 30), TrainingDays.dayOf(late.startedAt, saoPaulo))
        assertEquals(listOf(late), TrainingDays.inMonth(listOf(late), YearMonth.of(2026, 11), saoPaulo))
        assertTrue(TrainingDays.inMonth(listOf(late), YearMonth.of(2026, 12), saoPaulo).isEmpty())
    }

    @Test fun dayIsPartialOnlyWhenAllItsSessionsArePartial() {
        val statuses = TrainingDays.statuses(listOf(
            session(1, "2026-12-08T12:00:00Z", partial = true),
            session(2, "2026-12-08T20:00:00Z"),
            session(3, "2026-12-09T12:00:00Z", partial = true),
        ), saoPaulo)
        assertEquals(TrainingDayStatus.COMPLETE, statuses[LocalDate.of(2026, 12, 8)])
        assertEquals(TrainingDayStatus.PARTIAL, statuses[LocalDate.of(2026, 12, 9)])
        assertNull(statuses[LocalDate.of(2026, 12, 10)])
    }

    @Test fun monthRangeStartsAtOldestSessionAndNeverPassesToday() {
        val today = LocalDate.of(2026, 12, 18)
        assertEquals(YearMonth.of(2026, 12)..YearMonth.of(2026, 12), TrainingDays.monthRange(emptyList(), today, saoPaulo))
        val range = TrainingDays.monthRange(listOf(session(1, "2025-03-10T12:00:00Z"), session(2, "2027-01-10T12:00:00Z")), today, saoPaulo)
        assertEquals(YearMonth.of(2025, 3), range.start)
        assertEquals(YearMonth.of(2026, 12), range.endInclusive)
    }
}
