package com.dinam.app

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dinam.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The widget findings decided on 22 Dec 2026 (F-WID-12, 14). */
@RunWith(AndroidJUnit4::class)
class WidFindingsTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dao get() = Repo.dao

    @Before fun reset() = runBlocking { Repo.init(ctx); Repo.resetAll(); Repo.settle() }

    /** F-WID-12: a tap from a widget showing an old state sets what it meant, so a second "tick" doesn't untick. */
    @Test fun aStaleWidgetTapDoesNotFlipBack() = runBlocking<Unit> {
        dao.putHabit(Habit("h1", "Stretch", "✨", "#fff", HabitType.Tick, 1, "", ALL_DAYS, null, false, 1))
        HabitRepo.setHabitDone("h1", true); HabitRepo.setHabitDone("h1", true)
        assertEquals("ticked twice: still done", 1, HabitRepo.logVal(routineDay(), "h1"))
        HabitRepo.setHabitDone("h1", false); assertEquals(0, HabitRepo.logVal(routineDay(), "h1"))
        dao.putTask(Task("t1", "Call", TaskKind.Note, routineDay(), null, null, Repeat.None, false, false, null, nowMs(), 0))
        TaskRepo.setTaskDone("t1", true); TaskRepo.setTaskDone("t1", true)
        assertTrue("still done", dao.task("t1")!!.done)
        TaskRepo.setTaskDone("t1", false); assertFalse(dao.task("t1")!!.done)
    }

    /** F-WID-14: Android restores widgets with new ids and each keeps its setup; an import keeps this phone's setups. */
    @Test fun widgetSetupsFollowTheirWidgets() = runBlocking<Unit> {
        val mine = WidgetSetup(show = setOf("tasks"), doneRoutines = "dim")
        SettingsRepo.store.widgetSetup(7, mine)
        SettingsRepo.store.moveWidgets(intArrayOf(7), intArrayOf(42))
        assertEquals(mine, SettingsRepo.store.widgetSetup(42)); assertEquals(WidgetSetup(), SettingsRepo.store.widgetSetup(7))
        // a backup from another phone with its own widget 42
        SettingsRepo.store.widgetSetup(42, WidgetSetup(show = setOf("water")))
        val zip = File(ctx.cacheDir, "wid.zip").apply { delete() }; BackupRepo.export(ctx, Uri.fromFile(zip))
        SettingsRepo.store.widgetSetup(42, mine)
        assertTrue(BackupRepo.inspect(ctx, Uri.fromFile(zip)) is BackupRepo.Check.Ok); assertTrue(BackupRepo.import(ctx))
        assertEquals("this phone's widget keeps its setup", mine, SettingsRepo.store.widgetSetup(42))
        zip.delete()
    }
}
