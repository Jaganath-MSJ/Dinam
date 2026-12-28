package com.dinam.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dinam.app.data.*
import com.dinam.app.rules.welcomePlan
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

/** The new-user guide's saved state: who counts as new, and the first day's skipped routines. */
@RunWith(AndroidJUnit4::class)
class GuideDataTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dao get() = Repo.dao
    private val store get() = SettingsRepo.store

    @Before fun reset() = runBlocking { Repo.init(ctx); Repo.resetAll() }
    @After fun clock() = TestClock.reset()

    private fun at(h: Int, m: Int) {
        val t = LocalDate.now().atTime(h, m).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); AppClock.now = { t }
    }
    /** Finishes the welcome with the Work answer. */
    private suspend fun work() {
        val p = welcomePlan(listOf("work"))
        WelcomeRepo.apply(listOf("work"), p.routines.map { WelcomeRepo.Row(it.key, it.time, true) }, p.habits, medicineOn = false,
            trackSleepWork = true, name = "", wake = p.wake, sleep = p.sleep, dayTypes = false, reminders = false)
    }
    private suspend fun skipped() = dao.skipsOn(routineDay()).map { dao.routine(it.momentId)!!.mkey }.toSet()

    @Test fun aFirstWelcomeStartsTheGuide() = runBlocking {
        store.welcome(false, emptyList()); at(10, 49); work()
        assertEquals(LocalDate.parse(routineDay()), SettingsRepo.current().guideFrom)
        assertEquals("already past at 10:49, so not counted", setOf("office"), skipped())
    }

    @Test fun theWelcomeOpenedAgainChangesNothing() = runBlocking {
        at(10, 49); work()   // resetAll left the welcome marked done
        assertNull(SettingsRepo.current().guideFrom); assertEquals(emptySet<String>(), skipped())
    }

    @Test fun afterEraseEverythingThereIsNoGuide() = runBlocking {
        store.guideStart(routineDay()); store.guideOff(); store.welcome(false, emptyList()); at(10, 49); work()
        assertNull(SettingsRepo.current().guideFrom); assertEquals("a first day again", setOf("office"), skipped())
    }

    /** Another phone's guide in a backup file changes nothing here. */
    @Test fun anImportDoesntBringAGuide() = runBlocking {
        store.guideStart("2027-01-10"); store.guideSeen("tour"); val file = store.toJson()
        store.clear(); store.fromJson(file, store.phoneOnly)
        assertNull(SettingsRepo.current().guideFrom); assertEquals(emptySet<String>(), SettingsRepo.current().guideSeen)
    }

    @Test fun anImportKeepsThisPhonesOwnGuide() = runBlocking {
        val file = store.toJson(); store.guideStart("2027-01-10"); store.guideSeen("tour", "t-plan")
        store.fromJson(file, store.phoneOnly)
        assertEquals(LocalDate.parse("2027-01-10"), SettingsRepo.current().guideFrom)
        assertEquals(setOf("tour", "t-plan"), SettingsRepo.current().guideSeen)
        store.guideUnsee("tour"); assertEquals(setOf("t-plan"), SettingsRepo.current().guideSeen)
    }

    @Test fun aBadDateMeansNoGuide() = runBlocking {
        store.fromJson(JSONObject("""{"guide_from":{"t":"s","v":"soon"}}"""))
        assertNull(SettingsRepo.current().guideFrom)
    }
}
