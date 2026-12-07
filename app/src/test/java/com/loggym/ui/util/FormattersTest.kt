package com.loggym.ui.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class FormattersTest {

    private val saoPaulo: ZoneId = ZoneId.of("America/Sao_Paulo")
    private val tokyo: ZoneId = ZoneId.of("Asia/Tokyo")

    private fun instant(year: Int, month: Int, day: Int, hour: Int, minute: Int, zone: ZoneId = saoPaulo): Instant =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant()

    @Test
    fun sameLocalDayShowsOnlyTimeEvenAcrossUtcDateBoundary() {
        // 22:30 em São Paulo (UTC-3) já é 01:30 do dia seguinte em UTC, mas no fuso local continua hoje.
        val started = instant(2026, 12, 7, 18, 30)
        val now = instant(2026, 12, 7, 22, 30)

        assertEquals(DraftStartDisplay.Today("18:30"), started.draftStartDisplay(now, saoPaulo))
    }

    @Test
    fun previousCalendarDayShowsYesterdayEvenAcrossMidnight() {
        val started = instant(2026, 12, 6, 23, 55)
        val now = instant(2026, 12, 7, 0, 5)

        assertEquals(DraftStartDisplay.Yesterday("23:55"), started.draftStartDisplay(now, saoPaulo))
    }

    @Test
    fun olderDayInSameYearShowsDayAndMonth() {
        val started = instant(2026, 12, 5, 7, 15)
        val now = instant(2026, 12, 7, 13, 0)

        assertEquals(DraftStartDisplay.OnDate("05/12", "07:15"), started.draftStartDisplay(now, saoPaulo))
    }

    @Test
    fun olderDayInPreviousYearIncludesYear() {
        val started = instant(2025, 12, 30, 19, 45)
        val now = instant(2026, 1, 2, 10, 0)

        assertEquals(DraftStartDisplay.OnDate("30/12/2025", "19:45"), started.draftStartDisplay(now, saoPaulo))
    }

    @Test
    fun futureClockSkewFallsBackToExplicitDate() {
        val started = instant(2026, 12, 8, 9, 0)
        val now = instant(2026, 12, 7, 13, 0)

        assertEquals(DraftStartDisplay.OnDate("08/12", "09:00"), started.draftStartDisplay(now, saoPaulo))
    }

    @Test
    fun formatDayRespectsRequestedZoneAcrossUtcMidnightAndYearBoundary() {
        // 2026-01-01T01:30:00Z é 31/12/2025 em São Paulo (UTC-3) e 01/01/2026 em UTC e Tóquio (UTC+9).
        val boundary = Instant.parse("2026-01-01T01:30:00Z")

        assertEquals("31/12/2025", boundary.formatDay(saoPaulo))
        assertEquals("01/01/2026", boundary.formatDay(ZoneOffset.UTC))
        assertEquals("01/01/2026", boundary.formatDay(tokyo))
    }

    @Test
    fun formatSessionDateFormatsEpochMillisWithLeadingZerosAndZoneOffset() {
        // 2026-05-09T02:05:00Z -> 08/05/2026 23:05 em São Paulo (UTC-3), 09/05/2026 02:05 em UTC, 09/05/2026 11:05 em Tóquio.
        val epochMillis = Instant.parse("2026-05-09T02:05:00Z").toEpochMilli()
        val parsed = Instant.ofEpochMilli(epochMillis)

        assertEquals("08/05/2026 23:05", parsed.formatSessionDate(saoPaulo))
        assertEquals("09/05/2026 02:05", parsed.formatSessionDate(ZoneOffset.UTC))
        assertEquals("09/05/2026 11:05", parsed.formatSessionDate(tokyo))
    }

    @Test
    fun sessionDurationSecondsHandlesNullZeroPositiveAndNegativeSkew() {
        val start = Instant.parse("2026-12-07T10:00:00Z")

        assertNull(sessionDurationSeconds(start, null))
        assertEquals(0L, sessionDurationSeconds(start, start))
        assertEquals(3_661L, sessionDurationSeconds(start, start.plusSeconds(3_661)))
        assertNull(sessionDurationSeconds(start, start.minusSeconds(1)))
    }
}
