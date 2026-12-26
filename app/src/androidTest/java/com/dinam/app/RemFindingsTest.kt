package com.dinam.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.dinam.app.data.*
import com.dinam.app.notify.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** The reminder findings decided on 22 Dec 2026 (F-REM-01, 06, 10, 11, 17, 19). */
@RunWith(AndroidJUnit4::class)
class RemFindingsTest {
    @get:Rule val perm: TestRule = if (android.os.Build.VERSION.SDK_INT >= 33)
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else TestRule { base, _ -> base }
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dao get() = Repo.dao
    private val nm get() = ctx.getSystemService(NotificationManager::class.java)
    /** A calendar day well clear of today, so the real "today" never gets in the way. */
    private val day1: LocalDate = LocalDate.now().plusDays(3); private val day2: LocalDate = day1.plusDays(1)
    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    /** Sets the app clock to [t] and runs a reminder pass there. */
    private suspend fun passAt(t: LocalDateTime) { val m = ms(t); AppClock.now = { m }; runReminders(ctx, t) }
    private fun keys() = runBlocking { dao.notified().map { it.key }.toSet() }

    @Before fun reset() = runBlocking { Repo.init(ctx); Repo.resetAll(); Repo.settle(); dao.wipeNotified(); nm.cancelAll() }
    @After fun realClock() { TestClock.reset() }

    /** F-REM-01: a dose held by quiet hours (sleep 23:00, wake 6:30) comes when they end, the next morning. */
    @Test fun aDoseHeldByQuietHoursComesInTheMorning() = runBlocking {
        MedicineRepo.save(Medicine("m2", "Vit", "", 10, overrideQuiet = false, enabled = true, createdAt = 0), listOf("23:30"))
        val k = MedicineRepo.medNotifKey("m2", day1.toString(), "23:30")
        passAt(day1.atTime(23, 35))
        assertFalse("quiet: held", k in keys())
        passAt(day2.atTime(5, 0))
        assertFalse("still quiet at 5:00", k in keys())
        passAt(day2.atTime(6, 40))
        assertTrue("shown once quiet hours end", k in keys())
        // its Taken button marks the dose's own day
        handleAction(ctx, A.MED, k, day1.toString(), MedicineRepo.doseKey("m2", "23:30"))
        assertTrue(MedicineRepo.doseTaken("m2", "23:30", day1.toString()))
    }

    /** F-REM-01: a dose snoozed at 23:50 for 30 minutes comes back at 00:20, after midnight. */
    @Test fun aDoseSnoozedPastMidnightComesBack() = runBlocking {
        MedicineRepo.save(Medicine("m1", "BP", "5 mg", 30, overrideQuiet = true, enabled = true, createdAt = 0), listOf("23:50"))
        val k = MedicineRepo.medNotifKey("m1", day1.toString(), "23:50")
        passAt(day1.atTime(23, 50))
        assertTrue("rings through quiet hours", k in keys())
        MedicineRepo.snooze(k, 30)
        assertFalse(k in keys())
        passAt(day2.atTime(0, 10))
        assertFalse("not before the snooze ends", k in keys())
        passAt(day2.atTime(0, 21))
        assertTrue("back after the snooze, after midnight", k in keys())
    }

    /**
     * No pass ran between the dose and midnight (the phone was off, or a battery saver held the background jobs back):
     * nothing marked the dose as held, and it was lost without a word (Dec 2026 pre-release check).
     */
    @Test fun aDoseWithNoPassBeforeMidnightStillComes() = runBlocking {
        MedicineRepo.save(Medicine("quiet", "Vit", "", 10, overrideQuiet = false, enabled = true, createdAt = 0), listOf("23:30"))
        MedicineRepo.save(Medicine("rings", "BP", "", 10, overrideQuiet = true, enabled = true, createdAt = 0), listOf("23:50"))
        val quiet = MedicineRepo.medNotifKey("quiet", day1.toString(), "23:30"); val rings = MedicineRepo.medNotifKey("rings", day1.toString(), "23:50")
        passAt(day1.atTime(23, 20))
        passAt(day2.atTime(0, 5))
        assertTrue("rings through quiet hours", rings in keys())
        assertFalse("quiet: held", quiet in keys())
        passAt(day2.atTime(6, 40))
        assertTrue("shown once quiet hours end", quiet in keys())
    }

    /** Yesterday's dose comes late only while it can still matter, and never when it was taken. */
    @Test fun aMissedDoseFromYesterdayHasALimit() = runBlocking {
        MedicineRepo.save(Medicine("m1", "BP", "", 10, overrideQuiet = true, enabled = true, createdAt = 0), listOf("09:00", "20:00", "21:00"))
        fun k(t: String) = MedicineRepo.medNotifKey("m1", day1.toString(), t)
        dao.putMedLog(MedLog(day1.toString(), MedicineRepo.doseKey("m1", "21:00"), 1L, null))
        passAt(day2.atTime(7, 0))   // the phone was off all of yesterday
        assertTrue("11 hours late", k("20:00") in keys())
        assertFalse("22 hours late: today's dose is next", k("09:00") in keys())
        assertFalse("taken", k("21:00") in keys())
    }

    /** A medicine or a dose time that wasn't there yesterday has no dose from yesterday. */
    @Test fun aDoseThatDidNotExistYesterdayIsNotReminded() = runBlocking {
        MedicineRepo.save(Medicine("moved", "BP", "", 10, overrideQuiet = true, enabled = true, createdAt = 0), listOf("08:00"))
        MedicineRepo.save(Medicine("off", "Iron", "", 10, overrideQuiet = true, enabled = false, createdAt = 0), listOf("22:00"))
        val now = ms(day2.atTime(7, 0)); AppClock.now = { now }
        MedicineRepo.save(Medicine("moved", "BP", "", 10, overrideQuiet = true, enabled = true, createdAt = 0), listOf("22:00"))
        MedicineRepo.setEnabled(dao.medsOnce().first { it.id == "off" }, true)
        MedicineRepo.save(Medicine("new", "Vit", "", 10, overrideQuiet = true, enabled = true, createdAt = now), listOf("22:00"))
        passAt(day2.atTime(7, 5))
        assertEquals("no dose from yesterday", emptyList<String>(), keys().filter { it.startsWith("med:") && day1.toString() in it })
    }

    /** F-REM-11: a habit first shown late and snoozed past its 3-hour limit still comes back. */
    @Test fun aHabitSnoozedPastItsLimitComesBack() = runBlocking {
        dao.putHabit(Habit("h1", "Stretch", "✨", "#fff", HabitType.Tick, 1, "", ALL_DAYS, "10:00", true, 1))
        val k = "h:h1:$day1:10:00"
        passAt(day1.atTime(12, 50))
        assertTrue(k in keys())
        handleAction(ctx, A.SNOOZE, k, day1.toString(), "h1", 15)
        passAt(day1.atTime(13, 6))   // 186 minutes after 10:00
        assertTrue("back after the snooze", k in keys())
    }

    /** F-REM-17: a wrap-up set later than Before bed doesn't replace "Not done today". */
    @Test fun aLaterWrapUpDoesNotReplaceBeforeBed() = runBlocking {
        dao.putHabit(Habit("h1", "Read", "📖", "#fff", HabitType.Tick, 1, "", ALL_DAYS, null, false, 1))
        SettingsRepo.store.wrapUp(true, "22:45"); SettingsRepo.store.beforeBed(true, 30)   // before bed 22:30
        passAt(day1.atTime(22, 35))
        assertTrue("bed:$day1" in keys())
        passAt(day1.atTime(22, 50))
        assertTrue("Before bed still shown", eventually { nm.activeNotifications.firstOrNull { it.id == SUMMARY_NOTIF_ID }
            ?.notification?.extras?.getString("android.title") == ctx.getString(R.string.n_bed_title) })
        assertTrue("the wrap-up is done for the day", "wrap:$day1" in keys())
    }

    /** F-REM-10: "Done for today" removes the wrap-up notification. */
    @Test fun doneForTodayRemovesTheWrapUp() = runBlocking {
        val d = routineDay(); val t = LocalDate.parse(d).atTime(22, 5)
        SettingsRepo.store.beforeBed(false, 30)
        runReminders(ctx, t)
        assertTrue("wrap:$d" in keys())
        assertTrue(eventually { nm.activeNotifications.any { it.id == SUMMARY_NOTIF_ID } })
        DayRepo.wrapUp(d)
        assertTrue("gone", eventually { nm.activeNotifications.none { it.id == SUMMARY_NOTIF_ID } })
    }

    /** F-REM-19: "Tomorrow" on an old reminder moves the task to tomorrow, not to a day that has passed. */
    @Test fun tomorrowOnAnOldReminderIsTomorrow() = runBlocking {
        val old = LocalDate.parse(routineDay()).minusDays(3).toString()
        dao.putTask(Task("t1", "Call bank", TaskKind.Note, old, "10:00", null, Repeat.None, true, false, null, nowMs(), 0))
        handleAction(ctx, A.TASK_TOMORROW, "t:t1:$old:10:00", old, "t1")
        assertEquals(LocalDate.parse(routineDay()).plusDays(1).toString(), dao.task("t1")!!.date)
    }

    /** F-REM-06: the exact alarm also covers tomorrow's first dose and a snoozed dose. */
    @Test fun theExactAlarmCoversTomorrowAndSnoozes() = runBlocking {
        MedicineRepo.save(Medicine("m1", "BP", "", 10, overrideQuiet = true, enabled = true, createdAt = 0), listOf("08:00"))
        val evening = day1.atTime(20, 0); AppClock.now = { ms(evening) }
        assertEquals("tomorrow's first dose", ms(day2.atTime(8, 0)), nextMedicineAt(planDay(ctx, evening), emptySet(), evening))
        val k = MedicineRepo.medNotifKey("m1", day1.toString(), "08:00")
        val morning = day1.atTime(8, 5); AppClock.now = { ms(morning) }
        dao.putSnooze(Snooze(k, ms(day1.atTime(8, 15))))
        assertEquals("the snooze", ms(day1.atTime(8, 15)), nextMedicineAt(planDay(ctx, morning), emptySet(), morning))
    }

    /** The exact alarm is at the dose's clock time on the days the clocks change too (it was an hour off, Dec 2026). */
    @Test fun theExactAlarmFollowsAClockChange() = runBlocking {
        val zone = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/New_York"))
            MedicineRepo.save(Medicine("m1", "BP", "", 10, overrideQuiet = true, enabled = true, createdAt = 0), listOf("08:00"))
            for (d in listOf(LocalDate.of(2027, 3, 14), LocalDate.of(2027, 11, 7))) {
                val eve = d.minusDays(1).atTime(20, 0); AppClock.now = { ms(eve) }
                assertEquals("the evening before $d", ms(d.atTime(8, 0)), nextMedicineAt(planDay(ctx, eve), emptySet(), eve))
                val night = d.atTime(0, 30); AppClock.now = { ms(night) }
                assertEquals("that night, $d", ms(d.atTime(8, 0)), nextMedicineAt(planDay(ctx, night), emptySet(), night))
            }
        } finally { java.util.TimeZone.setDefault(zone) }
    }

    /**
     * Android can stop the app after a reminder is recorded as shown but before it is posted: the next pass posts it,
     * and doesn't ring again when it did get through (Dec 2026 pre-release check).
     */
    @Test fun aReminderCutOffBeforePostingComesAtTheNextPass() = runBlocking {
        MedicineRepo.save(Medicine("m1", "BP", "", 10, overrideQuiet = true, enabled = true, createdAt = 0), listOf("10:00"))
        val k = MedicineRepo.medNotifKey("m1", day1.toString(), "10:00")
        fun showing() = nm.activeNotifications.firstOrNull { it.id == nid(k) }
        // as the stopped pass left it
        val then = ms(day1.atTime(10, 0)); dao.putNotified(Notified(k, then)); dao.putNotified(Notified("posting:$k", then))
        passAt(day1.atTime(10, 15))
        assertTrue("posted", eventually { showing() != null })
        assertTrue("recorded", k in keys()); assertFalse("nothing left over", "posting:$k" in keys())
        // stopped just after posting: it's showing, so it isn't posted again
        val at = showing()!!.postTime; Thread.sleep(50)
        dao.putNotified(Notified("posting:$k", then))
        passAt(day1.atTime(10, 30)); Thread.sleep(300)
        assertEquals("not again", at, showing()!!.postTime)
        assertTrue(k in keys()); assertFalse("posting:$k" in keys())
    }

    /** F-REM-14 / F-WID-16: notification times follow the phone's 24-hour setting. */
    @Test fun notificationTimesFollowThe24HourSetting() = runBlocking {
        val ui = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        fun shell(c: String) = ui.executeShellCommand(c).close()
        dao.putHabit(Habit("h1", "Stretch", "✨", "#fff", HabitType.Tick, 1, "", ALL_DAYS, "19:00", true, 1))
        val t = day1.atTime(19, 5); AppClock.now = { ms(t) }
        try {
            shell("settings put system time_12_24 24"); Thread.sleep(500)
            val body24 = planDay(ctx, t).first { it.ref == "h1" }.body
            assertTrue(body24, body24.contains("19:00") && !body24.contains("PM"))
            shell("settings put system time_12_24 12"); Thread.sleep(500)
            val body12 = planDay(ctx, t).first { it.ref == "h1" }.body
            assertTrue(body12, body12.contains("7:00") && body12.contains("PM", ignoreCase = true))
        } finally { shell("settings delete system time_12_24") }
    }

    /** F-REM-25: the water button adds what it shows, and a showing reminder follows a new glass size. */
    @Test fun theWaterButtonAddsWhatItShows() = runBlocking {
        val d = routineDay()
        SettingsRepo.store.glassMl(250)
        Notifier.post(ctx, Notice("w:$d:600", Kind.Water, 600, d, "Water", "", WATER_ID))
        assertTrue(eventually { nm.activeNotifications.any { it.id == WATER_NOTIF_ID } })
        SettingsRepo.store.glassMl(500); Notifier.relabelWater(ctx)
        val label = nm.activeNotifications.first { it.id == WATER_NOTIF_ID }.notification.actions[0].title.toString()
        assertTrue(label, label.contains("500"))
        val before = WaterRepo.ml(d)
        handleAction(ctx, A.WATER, "w:$d:600", d, WATER_ID, 200)   // a button that showed 200 ml
        assertEquals(before + 200, WaterRepo.ml(d))
    }

    /** F-REM-12: Android settings decide whether medicine can show; nothing is blocked on the test phone. */
    @Test fun blockedFollowsAndroid() {
        Notifier.init(ctx)
        assertFalse(Notifier.blocked(ctx)); assertFalse(Notifier.blocked(ctx, CH_MEDICINE))
    }
}
