package com.loggym.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class FormattersTest {

    private val saoPaulo: ZoneId = ZoneId.of("America/Sao_Paulo")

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
}
