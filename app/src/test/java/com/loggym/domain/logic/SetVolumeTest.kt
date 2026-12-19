package com.loggym.domain.logic

import com.loggym.domain.model.SessionSet
import com.loggym.domain.model.TrackingType.TIME
import com.loggym.domain.model.TrackingType.WEIGHT_REPS
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

class SetVolumeTest {
    private fun set(w: Double?, r: Int?, split: Boolean = false, wR: Double? = null, rR: Int? = null, done: Boolean = true) =
        SessionSet(id = 1, position = 0, weightKg = w, reps = r, durationSeconds = null, isCompleted = done,
            sidesSplit = split, weightKgRight = wR, repsRight = rR)
    private fun v(value: BigDecimal?) = value?.toDouble()

    @Test fun bilateralUnilateralAndSplitFollowTheTable() {
        assertEquals(600.0, v(SetVolume.of(set(60.0, 10), WEIGHT_REPS, false))!!, 0.0)
        assertEquals(400.0, v(SetVolume.of(set(20.0, 10), WEIGHT_REPS, true))!!, 0.0)
        assertEquals(360.0, v(SetVolume.of(set(20.0, 10, true, 20.0, 8), WEIGHT_REPS, true))!!, 0.0)
    }

    @Test fun nullIsNotZeroAndTimedOrPendingNeverCount() {
        assertEquals(0.0, v(SetVolume.of(set(0.0, 10), WEIGHT_REPS, true))!!, 0.0)
        assertNull(SetVolume.of(set(null, 10), WEIGHT_REPS, false))
        assertNull(SetVolume.of(set(20.0, 10, true, 20.0, null), WEIGHT_REPS, true))
        assertNull(SetVolume.of(set(20.0, 10, done = false), WEIGHT_REPS, false))
        assertNull(SetVolume.of(set(20.0, null), TIME, false))
    }
}
