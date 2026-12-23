package com.dinam.app

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dinam.app.data.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** The data findings decided on 22 Dec 2026 (F-DAT-07, 16, 17). */
@RunWith(AndroidJUnit4::class)
class DatFindingsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dao get() = Repo.dao
    private val today get() = routineDay()
    private val yesterday get() = LocalDate.parse(today).minusDays(1).toString()
    private val cache get() = File(ctx.cacheDir, "import").listFiles().orEmpty().map { it.name }
    private suspend fun plans() = dao.medsOnce().map { MedPlan(it, dao.timesOf(it.id)) }
    private suspend fun history() = PlanHistory(dao.versionsOnce())

    @Before fun reset() = runBlocking {
        Repo.init(ctx); Repo.resetAll(); Repo.settle(); dao.wipeNotified()
        SettingsRepo.store.historyFrom("2000-01-01")   // plan history is kept (a new install keeps none for its first day)
    }

    /** F-DAT-07: a past day shows the medicine times it had; a medicine added today isn't on it; a deleted one still is. */
    @Test fun pastDaysKeepTheirMedicines() = runBlocking<Unit> {
        // two medicines from before today: written straight to the database, as before medicine had history
        val iron = Medicine("m1", "Iron", "", 10, false, true, 0); val b12 = Medicine("m3", "B12", "", 10, false, true, 0)
        Repo.db.dao().run { putMed(iron); putMedTime(MedTime("m1", "09:00")); putMed(b12); putMedTime(MedTime("m3", "07:00")) }
        MedicineRepo.save(iron, listOf("21:00"))   // changed today
        assertEquals(listOf("09:00"), history().medsOn(yesterday, plans()).single { it.med.id == "m1" }.times)
        assertEquals(listOf("21:00"), plans().single { it.med.id == "m1" }.times)
        MedicineRepo.save(Medicine("m2", "Vit D", "", 10, false, true, nowMs()), listOf("08:00"))
        assertEquals("added today: not on yesterday", setOf("m1", "m3"), history().medsOn(yesterday, plans()).map { it.med.id }.toSet())
        MedicineRepo.delete("m1")
        assertTrue("deleted today: still on yesterday", history().medsOn(yesterday, plans()).any { it.med.id == "m1" })
        MedicineRepo.setEnabled(b12, false)
        assertTrue("turned off today: on yesterday", history().medsOn(yesterday, plans()).single { it.med.id == "m3" }.med.enabled)
    }

    /** F-DAT-16: no backup copy is left in the cache after a failed check, a cancel, or at start. */
    @Test fun noBackupCopyIsLeftInTheCache() = runBlocking<Unit> {
        val zip = File(ctx.cacheDir, "dat.zip").apply { delete() }; BackupRepo.export(ctx, Uri.fromFile(zip))
        assertTrue(BackupRepo.inspect(ctx, Uri.fromFile(zip)) is BackupRepo.Check.Ok)
        assertTrue("checked copy waits", cache.isNotEmpty())
        BackupRepo.discard(ctx); assertTrue("cancelled: gone", cache.isEmpty())
        assertTrue(BackupRepo.inspect(ctx, Uri.fromFile(zip)) is BackupRepo.Check.Ok)
        BackupRepo.finishImport(ctx); assertTrue("next start with no import under way: gone", cache.isEmpty())
        val bad = File(ctx.cacheDir, "bad.zip").apply { writeBytes(zip.readBytes().copyOf(zip.length().toInt() / 2)) }
        BackupRepo.inspect(ctx, Uri.fromFile(bad)); assertTrue("failed check: gone", cache.isEmpty())
        zip.delete(); bad.delete()
    }

    /** F-DAT-17: an import keeps this phone's reminder bookkeeping and sleep state. */
    @Test fun importKeepsThisPhonesBookkeeping() = runBlocking<Unit> {
        dao.putNotified(Notified("w:old-phone", nowMs())); SettingsRepo.store.sleeping(false, 0L)
        val zip = File(ctx.cacheDir, "dat.zip").apply { delete() }; BackupRepo.export(ctx, Uri.fromFile(zip))
        dao.wipeNotified(); dao.putNotified(Notified("w:this-phone", nowMs())); SettingsRepo.store.sleeping(true, 1234L)
        SettingsRepo.store.name("Before")
        assertTrue(BackupRepo.inspect(ctx, Uri.fromFile(zip)) is BackupRepo.Check.Ok)
        assertTrue(BackupRepo.import(ctx))
        val keys = dao.notified().map { it.key }
        assertTrue("this phone's shown reminders kept: $keys", "w:this-phone" in keys)
        assertFalse("not the old phone's: $keys", "w:old-phone" in keys)
        val p = SettingsRepo.store.flow.first()
        assertTrue("still asleep", p.sleeping); assertEquals(1234L, p.sleepStart)
        assertEquals("other settings come from the backup", "", p.name)
        zip.delete()
    }
}
