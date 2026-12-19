package com.loggym.domain.logic

import com.loggym.domain.model.TrackingType
import org.junit.Assert.*
import org.junit.Test

class SetValuesTest {
    @Test fun timedSetAcceptsOptionalWeightButNotReps() {
        SetValues(weightKg = 20.0, durationSeconds = 45).validate(TrackingType.TIME)
        assertFalse(SetValues(weightKg = 20.0, durationSeconds = 45).isIncomplete(TrackingType.TIME))
        assertThrows(IllegalArgumentException::class.java) { SetValues(reps = 8, durationSeconds = 45).validate(TrackingType.TIME) }
        assertThrows(IllegalArgumentException::class.java) { SetValues(10.0, 8, 30).validate(TrackingType.WEIGHT_REPS) }
    }

    @Test fun sideSplitOnlyForUnilateralAndRequiresBothSides() {
        val split = SetValues(20.0, 10, sidesSplit = true, weightKgRight = 20.0, repsRight = 8)
        split.validate(TrackingType.WEIGHT_REPS, unilateral = true)
        assertThrows(IllegalArgumentException::class.java) { split.validate(TrackingType.WEIGHT_REPS, unilateral = false) }
        assertThrows(IllegalArgumentException::class.java) { SetValues(20.0, 10, repsRight = 8).validate(TrackingType.WEIGHT_REPS, true) }
        assertTrue(split.copy(repsRight = null).isIncomplete(TrackingType.WEIGHT_REPS))
        assertFalse(split.isIncomplete(TrackingType.WEIGHT_REPS))
        val timed = SetValues(durationSeconds = 30, sidesSplit = true, durationSecondsRight = 25)
        timed.validate(TrackingType.TIME, unilateral = true)
        assertTrue(timed.copy(durationSecondsRight = null).isIncomplete(TrackingType.TIME))
    }

    @Test fun fitToDropsSidesWhenExerciseIsNotUnilateral() {
        val split = SetValues(20.0, 10, sidesSplit = true, weightKgRight = 18.0, repsRight = 8)
        assertEquals(SetValues(20.0, 10), split.fitTo(unilateral = false))
        assertEquals(split, split.fitTo(unilateral = true))
    }
}
