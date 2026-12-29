package com.dinam.app.rules

import com.dinam.app.NOON
import java.time.LocalDate

/*
 * The guide for people new to Dinam (docs/plans/new-user-guide/ONBOARDING_GUIDE.md): after the welcome comes the Quick tour, then the Get
 * started card, then the tips. What shows and when is decided here; ui/guide only draws it.
 */

/** The guide lasts this many days, counted from the first one. */
const val GUIDE_DAYS = 14L
/** What Prefs.guideSeen can hold, besides the ids of finished steps and closed tips. */
const val SEEN_TOUR = "tour"
const val SEEN_HIDDEN = "hidden"
/** After Erase everything: the person knows Dinam, so the guide never starts again on this phone. */
const val GUIDE_OFF = "off"

/** A new user in their first days. [from] is their first day; it's missing for everyone else, so they never see the guide. */
fun isNew(from: LocalDate?, today: LocalDate): Boolean = from != null && today.isBefore(from.plusDays(GUIDE_DAYS))

/** The tour opens by itself once, after the welcome. */
fun tourDue(from: LocalDate?, today: LocalDate, seen: Set<String>): Boolean = isNew(from, today) && SEEN_TOUR !in seen

/** The stops of the Quick tour, in order: the parts of Today it explains. */
enum class TourStop { Arc, UpNext, Water, Tabs }

/** The stops to show: a part that isn't on Today now (no routine left, no water) is left out. */
fun tourStops(upNext: Boolean, water: Boolean): List<TourStop> =
    TourStop.entries.filter { (it != TourStop.UpNext || upNext) && (it != TourStop.Water || water) }

/**
 * On the first day, a routine whose time was more than an hour ago isn't counted: the day would start with things
 * already missed. "I woke up" stays until noon, because it can still be run.
 */
fun pastOnFirstDay(key: String?, time: Int, now: Int): Boolean = time < now - 60 && !(key == "wake" && now < NOON)

/** The steps of the Get started card, in the order they're suggested. [id] is what Prefs.guideSeen keeps. */
enum class GuideStep(val id: String) {
    Tick("s-tick"), Routine("s-routine"), Reminders("s-reminders"), Task("s-task"), Widget("s-widget")
}

/** The card: its [steps], the [done] ones, and the [next] one to suggest (null: nothing can be done now, or all is done). */
data class GuideCard(val steps: List<GuideStep>, val done: Set<GuideStep>, val next: GuideStep?) {
    val allDone: Boolean get() = done.size == steps.size
}

/**
 * The Get started card, or null when it isn't shown: only for new users, after the tour, until it's hidden. [doneNow] is
 * what the data says; a step once done stays done ([seen]). [available] leaves out steps that can't be done on this
 * phone. A routine is passed over while none can be started ([routineNow]).
 */
fun guideCard(from: LocalDate?, today: LocalDate, seen: Set<String>, doneNow: Set<GuideStep>, available: Set<GuideStep>,
              routineNow: Boolean): GuideCard? {
    if (!isNew(from, today) || SEEN_TOUR !in seen || SEEN_HIDDEN in seen) return null
    val steps = GuideStep.entries.filter { it in available }
    val done = steps.filter { it in doneNow || it.id in seen }.toSet()
    return GuideCard(steps, done, steps.firstOrNull { it !in done && (it != GuideStep.Routine || routineNow) })
}

/** Can this routine sensibly be started at [now]? Within an hour of its time; "I woke up" until noon. */
fun startableNow(key: String?, time: Int?, now: Int): Boolean =
    time != null && now >= time - 60 && (now <= time + 60 || key == "wake" && now < NOON)

/** The one-time tips, each shown on its own screen. [id] is what Prefs.guideSeen keeps. */
enum class Tip(val id: String) {
    Runner("t-runner"), Habit("t-habit"), Plan("t-plan"), Routines("t-routines"), Progress("t-progress"), Yesterday("t-yesterday")
}

/** The first of [tips] to show now, or null: only for new users, after the tour, until Got it. Yesterday only from day 2. */
fun tipShown(tips: List<Tip>, from: LocalDate?, today: LocalDate, seen: Set<String>): Tip? =
    if (!isNew(from, today) || SEEN_TOUR !in seen) null
    else tips.firstOrNull { it.id !in seen && (it != Tip.Yesterday || from != today) }
