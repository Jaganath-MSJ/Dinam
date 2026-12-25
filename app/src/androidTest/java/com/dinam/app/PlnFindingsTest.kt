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
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith

/** The Plan and routine findings decided on 22 Dec 2026 (F-PLN-05, 07, 08, 16). */
@RunWith(AndroidJUnit4::class)
class PlnFindingsTest {
    @get:Rule val perm: TestRule = if (android.os.Build.VERSION.SDK_INT >= 33)
        GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else TestRule { base, _ -> base }
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dao get() = Repo.dao
    private val nm get() = ctx.getSystemService(NotificationManager::class.java)
    private fun task(id: String, kind: TaskKind = TaskKind.Note) = Task(id, id, kind, null, null, null, Repeat.None, false, false, null, nowMs(), 0)

    @Before fun reset() = runBlocking { Repo.init(ctx); Repo.resetAll(); Repo.settle(); dao.wipeNotified(); nm.cancelAll() }

    /** F-PLN-07: bulk Done ticks a checklist's items; ticking can't reopen it, only unticking; Undo puts the ticks back. */
    @Test fun bulkDoneOnAChecklistTicksItsItems() = runBlocking {
        dao.putTask(task("c", TaskKind.Checklist))
        dao.putItem(TaskItem("i1", "c", "Shoes", false, 0)); dao.putItem(TaskItem("i2", "c", "Towel", true, 1))
        val undo = TaskRepo.complete(listOf("c"))
        assertTrue(dao.task("c")!!.done); assertTrue("every item ticked", dao.itemsOf("c").all { it.done })
        TaskRepo.toggleItem("i1")
        assertFalse("unticking an item reopens it", dao.task("c")!!.done)
        TaskRepo.toggleItem("i1"); assertTrue("ticked again: done", dao.task("c")!!.done)
        undo()
        assertFalse(dao.task("c")!!.done)
        assertEquals("ticks as before", listOf(false, true), dao.itemsOf("c").sortedBy { it.sortOrder }.map { it.done })
    }

    /** F-PLN-07: saving a done checklist with a new item reopens it; removing the last open item finishes it. */
    @Test fun savingAChecklistFollowsItsTicks() = runBlocking {
        dao.putTask(task("c", TaskKind.Checklist)); dao.putItem(TaskItem("i1", "c", "Shoes", false, 0))
        TaskRepo.toggleItem("i1"); assertTrue(dao.task("c")!!.done)
        TaskRepo.save(dao.task("c")!!, listOf(TaskItem("i1", "c", "Shoes", true, 0), TaskItem("i2", "c", "Towel", false, 1)))
        assertFalse("a new item reopens it", dao.task("c")!!.done)
        TaskRepo.save(dao.task("c")!!, listOf(TaskItem("i1", "c", "Shoes", true, 0)))
        assertTrue("only ticked items left: done", dao.task("c")!!.done)
    }

    /** F-PLN-16: deleting a task removes its reminder. */
    @Test fun deletingATaskRemovesItsReminder() = runBlocking {
        val d = routineDay(); dao.putTask(task("t1").copy(date = d, time = "10:00", notify = true))
        val n = Notice("t:t1:$d:10:00", Kind.Task, 600, d, "⏰ t1", "", "t1")
        Notifier.post(ctx, n); dao.putNotified(Notified(n.key, nowMs()))
        assertTrue(eventually { nm.activeNotifications.any { it.id == nid(n.key) } })
        TaskRepo.delete(listOf("t1"))
        assertTrue("gone", eventually { nm.activeNotifications.none { it.id == nid(n.key) } })
    }

    /** F-PLN-05: removing ticked steps while the routine runs drops their ticks (no "5 of 4"). */
    @Test fun editingARunningRoutineDropsTicksOfRemovedSteps() = runBlocking {
        val m = dao.routinesOnce().first { dao.stepsOnce().count { s -> s.momentId == it.id } >= 3 }
        val steps = dao.stepsOnce().filter { it.momentId == m.id }.sortedBy { it.sortOrder }
        RoutineRepo.startRoutine(m.id); steps.forEach { RoutineRepo.toggleStep(it.id) }
        RoutineRepo.save(m, steps.drop(2))
        val ck = uncsv(dao.activeOnce()!!.checked)
        assertEquals(steps.drop(2).map { it.id }.toSet(), ck.toSet())
    }

    /** F-PLN-08: a routine done after "Not today" counts, and "Not today" can be taken back. */
    @Test fun doingASkippedRoutineTakesTheSkipAway() = runBlocking {
        val m = dao.routinesOnce().first { it.mkey != "wake" && it.mkey != "sleep" }
        val d = routineDay()
        RoutineRepo.notToday(m.id, true, d); assertTrue(dao.skipsOn(d).any { it.momentId == m.id })
        RoutineRepo.startRoutine(m.id); RoutineRepo.finishRoutine()
        assertTrue("skip gone once done", dao.skipsOn(d).none { it.momentId == m.id })
        RoutineRepo.notToday(m.id, true, d); RoutineRepo.notToday(m.id, false, d)
        assertTrue("Undo skip", dao.skipsOn(d).none { it.momentId == m.id })
    }
}
