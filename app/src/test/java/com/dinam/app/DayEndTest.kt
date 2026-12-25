package com.dinam.app

import com.dinam.app.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Test

/** F-DAT-14: the day ends at midnight, so reminders about the day's leftovers come before it. */
class DayEndTest {
    @Test fun wrapUpIsAnHourBeforeSleep() = assertEquals(22 * 60, Prefs(sleep = "23:00").wrapUpMin)

    @Test fun aSleepTimeAfterMidnightWrapsUpAt2330() {
        assertEquals(23 * 60 + 30, Prefs(sleep = "00:30").wrapUpMin)
        assertEquals(23 * 60 + 30, Prefs(sleep = "02:00").wrapUpMin)
    }

    @Test fun aWrapUpTimeAfterMidnightFallsBack() {
        assertEquals("an old 01:00 from the 4 am days", 22 * 60, Prefs(sleep = "23:00", wrapUpAt = "01:00").wrapUpMin)
        assertEquals(21 * 60, Prefs(sleep = "23:00", wrapUpAt = "21:00").wrapUpMin)
    }

    @Test fun beforeBedComesBeforeMidnight() {
        assertEquals(22 * 60 + 30, Prefs(sleep = "23:00", beforeBedMin = 30).beforeBedAt)
        assertEquals(23 * 60 + 30, Prefs(sleep = "00:30", beforeBedMin = 30).beforeBedAt)
    }
}
