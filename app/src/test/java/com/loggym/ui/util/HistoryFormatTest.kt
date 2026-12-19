package com.loggym.ui.util

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class HistoryFormatTest {
    @Test fun dateUsesSpecifiedLocalZoneAcrossMidnight() {
        assertEquals("23/10/2026 23:30", Instant.parse("2026-10-24T02:30:00Z").formatSessionDate(ZoneId.of("America/Sao_Paulo")))
    }
    @Test fun durationPreservesZeroAndTreatsMissingOrInvalidEndAsUnavailable() {
        assertEquals(0L, sessionDurationSeconds(Instant.EPOCH, Instant.EPOCH))
        assertEquals(125L, sessionDurationSeconds(Instant.EPOCH, Instant.EPOCH.plusSeconds(125)))
        assertNull(sessionDurationSeconds(Instant.EPOCH, null))
        assertNull(sessionDurationSeconds(Instant.EPOCH, Instant.EPOCH.minusSeconds(1)))
    }

    /** S15: valores compactos das séries; ausente vira "—", nunca zero. */
    @Test fun setValueKeepsZeroDistinctFromMissing() {
        val weight = com.loggym.domain.model.TrackingType.WEIGHT_REPS
        val time = com.loggym.domain.model.TrackingType.TIME
        assertEquals("0 kg × 0", historySetValue(0.0, 0, null, weight))
        assertEquals("— × 8", historySetValue(null, 8, null, weight))
        assertEquals("22,5 kg × —", historySetValue(22.5, null, null, weight))
        assertEquals("0:45", historySetValue(null, null, 45, time))
        assertEquals("1:30 · 20 kg", historySetValue(20.0, null, 90, time))
        assertEquals("—", historySetValue(null, null, null, time))
    }

    @Test fun sessionWhenShowsWeekdayDateAndTimeRangeInLocalZone() {
        val zone = java.time.ZoneId.of("America/Sao_Paulo")
        val start = Instant.parse("2026-12-15T21:02:00Z")
        assertEquals("Ter, 15 dez 2026 · 18:02–18:54", sessionWhen(start, start.plusSeconds(52 * 60), zone))
        assertEquals("Ter, 15 dez 2026 · 18:02", sessionWhen(start, null, zone))
    }
}
