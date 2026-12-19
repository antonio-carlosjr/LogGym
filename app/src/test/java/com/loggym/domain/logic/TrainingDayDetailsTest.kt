package com.loggym.domain.logic

import com.loggym.domain.model.SessionSummary
import com.loggym.domain.model.WorkoutColors
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class TrainingDayDetailsTest {
    private val zone = ZoneOffset.UTC
    private fun day(n: Int) = LocalDate.of(2026, 12, n)
    private fun session(id: Long, d: Int, name: String, volume: Double?, sets: Int = 10, partial: Boolean = false, color: Int? = null) =
        SessionSummary(id, "Plano", name, Instant.parse("2026-12-%02dT10:%02d:00Z".format(d, id % 60)), null, partial,
            completedSetCount = sets, volumeKg = volume, workoutColor = WorkoutColors.resolve(color, name))

    @Test fun mainWorkoutIsTheHighestVolumeOfTheDay() {
        val details = TrainingDays.details(listOf(session(1, 1, "Push", 3000.0, color = 2), session(2, 1, "Core", null, 20)), zone)
        assertEquals("Push", details.getValue(day(1)).workoutName)
        assertEquals(2, details.getValue(day(1)).color)
    }

    @Test fun levelsFollowQuartilesAndHandleTiesSingleDayAndTimeOnlyDays() {
        val load = (1..8).associate { day(it) to TrainingDays.DayLoad(it * 1000.0, 10) } +
            mapOf(day(20) to TrainingDays.DayLoad(null, 4))
        val levels = TrainingDays.levels(load)
        assertEquals(1, levels.getValue(day(1)))
        assertEquals(4, levels.getValue(day(8)))
        assertTrue(levels.getValue(day(4)) in 2..3)
        assertEquals(4, levels.getValue(day(20))) // único dia sem volume: comparado só com dias sem volume
        val tied = TrainingDays.levels(mapOf(day(1) to TrainingDays.DayLoad(500.0, 1), day(2) to TrainingDays.DayLoad(500.0, 1)))
        assertEquals(setOf(4), tied.values.toSet())
        assertTrue(TrainingDays.levels(emptyMap()).isEmpty())
    }

    @Test fun partialDayStaysAtMinimumLevel() {
        val details = TrainingDays.details(listOf(session(1, 1, "Push", 100.0), session(2, 2, "Pull", 9000.0, partial = true)), zone)
        assertEquals(1, details.getValue(day(2)).level)
        assertEquals(TrainingDayStatus.PARTIAL, details.getValue(day(2)).status)
    }

    @Test fun automaticColorIsStableByNameAndExplicitColorWins() {
        assertEquals(WorkoutColors.resolve(null, "Push"), WorkoutColors.resolve(null, "  push "))
        assertEquals(5, WorkoutColors.resolve(5, "Push"))
        assertTrue(WorkoutColors.resolve(99, "Push") in 0 until WorkoutColors.COUNT)
        // 0.6.1: automática pela posição no plano — divisões vizinhas nunca repetem cor.
        assertEquals(listOf(0, 1, 2), (0..2).map { WorkoutColors.resolve(null, it, "x") })
        assertEquals(7, WorkoutColors.resolve(7, 0, "x"))
        assertEquals(WorkoutColors.resolve(null, "Push"), WorkoutColors.resolve(null, null, "Push"))
    }
}
