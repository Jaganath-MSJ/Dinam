package com.dinam.app.rules

import org.junit.Assert.assertEquals
import org.junit.Test

class FixDayTest {
    /** F-TOD-02: an unchanged, partly done count habit keeps its value, so the score doesn't drop. */
    @Test fun partlyDoneCountHabitKeepsItsValue() {
        assertEquals(3, fixedHabitValue(on = false, value = 3, goal = 8))
        assertEquals("ticked → the goal", 8, fixedHabitValue(on = true, value = 3, goal = 8))
        assertEquals("unticked when done → 0", 0, fixedHabitValue(on = false, value = 8, goal = 8))
        assertEquals("done above the goal stays", 10, fixedHabitValue(on = true, value = 10, goal = 8))
        assertEquals("tick habit", 1, fixedHabitValue(on = true, value = 0, goal = 1))
    }
}
