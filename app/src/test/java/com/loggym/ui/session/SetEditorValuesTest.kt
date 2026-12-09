package com.loggym.ui.session

import com.loggym.domain.model.TrackingType
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal

class SetEditorValuesTest {
    @Test fun targetRangeCoversRepetitionGoalOnly() {
        assertEquals(6..10, targetRange(6, 10))
        assertEquals(12..12, targetRange(12, 12))
        assertEquals(8..8, targetRange(null, 8))
        assertNull(targetRange(null, null))
    }

    @Test fun repShortcutsStartAtZeroForLowGoalsAndAlwaysIncludeCurrentValue() {
        assertEquals((0..13).toList(), repChoices(12, 8))
        assertEquals((0..13).toList(), repChoices(null, null))
        assertEquals((0..13).toList(), repChoices(22, 2))
        assertTrue(22 in repChoices(22, null)); assertTrue(30 in repChoices(22, 30))
    }

    @Test fun stepsNeverGoBelowMinimumAndStartFromEmpty() {
        assertEquals("1", step("", 1, 0)); assertEquals("0", step("", -1, 0)); assertEquals("0", step("0", -1, 0))
        assertEquals("5", step("", 5, 1)); assertEquals("1", step("3", -5, 1)); assertEquals("35", step("30", 5, 1))
    }

    @Test fun weightStepsUseDecimalCommaAndStopAtZero() {
        assertEquals("2,5", stepWeight("", BigDecimal("2.5")))
        assertEquals("25", stepWeight("22,5", BigDecimal("2.5")))
        assertEquals("0", stepWeight("1", BigDecimal("-2.5")))
    }

    @Test fun oneTapCompletionRequiresCompleteValidValues() {
        assertTrue(SetEntry(weight = "0", reps = "8").readyToComplete(TrackingType.WEIGHT_REPS))
        assertFalse(SetEntry(weight = "", reps = "8").readyToComplete(TrackingType.WEIGHT_REPS))
        assertFalse(SetEntry(weight = "-1", reps = "8").readyToComplete(TrackingType.WEIGHT_REPS))
        assertTrue(SetEntry(duration = "30").readyToComplete(TrackingType.TIME))
        assertFalse(SetEntry(duration = "0").readyToComplete(TrackingType.TIME))
    }
}
