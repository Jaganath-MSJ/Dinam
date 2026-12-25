package com.dinam.app.data

import android.content.Context
import com.dinam.app.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Habits and their daily logs: values, done, streaks, schedules. */
object HabitRepo {
    private val dao get() = Repo.dao

    val habits get() = dao.habits()
    val logs get() = dao.logs()
    suspend fun logVal(d: String, h: String) = dao.log(d, h)?.value ?: 0
    suspend fun setLog(d: String, h: String, v: Int) {
        val old = logVal(d, h)
        dao.putLog(HabitLog(d, h, v))
        afterLog(d, h, v > old)
    }
    /**
     * Adds [delta] to a day's value in one SQL statement, kept between 0 and [max], so two quick taps (or a tap and a
     * widget tap) can't both read 250 and both write 500 (B7).
     */
    suspend fun addLog(d: String, h: String, delta: Int, max: Int) {
        Repo.tx { dao.ensureLog(d, h); dao.addToLog(d, h, delta, max) }
        afterLog(d, h, delta > 0)
    }
    /** Done in the app, a widget or a notification → its reminder is no longer needed (#11). */
    private suspend fun afterLog(d: String, h: String, up: Boolean) {
        if (h == WATER_ID) { if (up) Repo.clearReminders("w:$d:") }
        else dao.habit(h)?.let { if (doneHabit(it, d)) { Repo.clearReminders("h:$h:$d")
            // "Habits left before bed" goes once the last habit planned today (weekday and kind of day) is done (B6)
            val day = java.time.LocalDate.parse(d); val kind = com.dinam.app.rules.kindOf(day, DayRepo.kindSetup())
            if (dao.habitsOnce().none { x -> x.id != WATER_ID && com.dinam.app.rules.habitPlanned(x, com.dinam.app.rules.dowOf(day),
                kind) && !doneHabit(x, d) })
                Repo.clearReminders("bed:$d") } }
        Repo.touch()
    }
    // habits are ticked on the app day, the day Today shows (it ends at midnight; B1, F-DAT-14)
    suspend fun tickHabit(id: String) {
        val h = dao.habit(id) ?: return; val t = routineDay(); val cur = logVal(t, id)
        setLog(t, id, if (cur > 0) 0 else if (h.type == HabitType.Count) h.goal else 1)
    }
    /**
     * Sets a tick habit to [done] today. A widget sends what its tap means (tick or untick), not "toggle": one showing
     * an old state flipped a done habit back (F-WID-12). Already so: nothing changes.
     */
    suspend fun setHabitDone(id: String, done: Boolean) {
        val h = dao.habit(id) ?: return; val t = routineDay()
        if ((logVal(t, id) > 0) != done) setLog(t, id, if (!done) 0 else if (h.type == HabitType.Count) h.goal else 1)
    }
    suspend fun bumpHabit(id: String, d: Int) {
        val h = dao.habit(id) ?: return; val t = routineDay()
        // the goal caps "+", but never lowers a value already above it (the goal was lowered: 8 of 5 stays 8, "+" made
        // it 5); "−" goes one step down, 8 → 7 (F-TOD-06). The 10 L water cap stays a hard limit (WaterRepo).
        addLog(t, id, d, maxOf(h.goal, logVal(t, id)))
    }
    /** Adds or updates a habit. */
    suspend fun save(h: Habit) { dao.putHabit(h); Repo.touch() }
    /**
     * Deletes a habit; returns what Undo needs. Its logs stay, so its past days don't change (plan history keeps
     * the habit as it was).
     */
    suspend fun delete(id: String): (suspend () -> Unit)? {
        val h = dao.habit(id) ?: return null
        dao.delHabit(id); Repo.touch()
        return { dao.putHabit(h); Repo.touch() }
    }
    suspend fun doneHabit(h: Habit, d: String): Boolean {
        val v = logVal(d, h.id); return if (h.type == HabitType.Count) v >= h.goal else v > 0
    }
}
