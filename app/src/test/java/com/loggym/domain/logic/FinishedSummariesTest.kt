package com.loggym.domain.logic

import com.loggym.domain.model.SessionSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class FinishedSummariesTest {
    private fun s(id: Long, name: String, day: Int, volume: Double?, partial: Boolean = false) = SessionSummary(
        id = id, planName = "P", workoutName = name, startedAt = Instant.parse("2026-12-%02dT12:00:00Z".format(day)),
        finishedAt = Instant.parse("2026-12-%02dT13:00:00Z".format(day)), isPartial = partial, volumeKg = volume)

    @Test fun comparesWithLatestNonPartialSameWorkout() {
        val history = listOf(s(5, "Push", 10, 5300.0), s(4, "Pull", 9, 9000.0), s(3, "Push", 8, 4000.0, partial = true),
            s(2, "push ", 6, 5000.0), s(1, "Push", 2, 100.0))
        assertEquals(6, FinishedSummaries.of(history, 5)!!.volumeDeltaPercent)
    }

    @Test fun noDeltaWithoutBaseOrWhenPartialOrMissingVolume() {
        assertNull(FinishedSummaries.of(listOf(s(1, "Push", 2, 100.0)), 1)!!.volumeDeltaPercent)
        assertNull(FinishedSummaries.of(listOf(s(2, "Push", 3, 120.0, partial = true), s(1, "Push", 2, 100.0)), 2)!!.volumeDeltaPercent)
        assertNull(FinishedSummaries.of(listOf(s(2, "Push", 3, null), s(1, "Push", 2, 100.0)), 2)!!.volumeDeltaPercent)
        assertNull(FinishedSummaries.of(emptyList(), 9))
    }
}
