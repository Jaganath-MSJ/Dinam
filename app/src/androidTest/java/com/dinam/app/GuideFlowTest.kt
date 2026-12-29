package com.dinam.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.Manifest
import android.content.Context
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.toOffset
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.dinam.app.data.*
import com.dinam.app.rules.*
import com.dinam.app.ui.Vm
import com.dinam.app.ui.appDate
import com.dinam.app.ui.habitsOn
import com.dinam.app.ui.guide.*
import com.dinam.app.ui.nav.Route
import com.dinam.app.ui.nav.SettingsSection
import com.dinam.app.ui.nav.UiSheet
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** The new-user guide through the screens: the Quick tour, the Get started card and the tips (docs/plans/new-user-guide/ONBOARDING_GUIDE.md). */
@RunWith(AndroidJUnit4::class)
class GuideFlowTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain
        .outerRule(if (android.os.Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
            else org.junit.rules.TestRule { base, _ -> base })
        .around(compose)

    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val vm: Vm get() = ViewModelProvider(compose.activity)[Vm::class.java]
    private val dao get() = Repo.dao
    private val store get() = SettingsRepo.store
    private val phone get() = InstrumentationRegistry.getInstrumentation().uiAutomation

    @Before fun reset() = runBlocking {
        Repo.init(ctx); Repo.resetAll()
        dao.putHabit(Habit("stretch", "Stretch", "✨", "#fff", HabitType.Tick, 1, "", ALL_DAYS, null, false, 1))
        Repo.touch()
    }

    private fun ui(f: Vm.() -> Unit) = compose.runOnUiThread { vm.f() }
    private fun until(cond: () -> Boolean) = compose.waitUntil(UI_WAIT_MS) { cond() }
    private fun waitText(t: String) = until { compose.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun click(t: String) {
        waitText(t); val n = compose.onAllNodesWithText(t, substring = true).onFirst()
        runCatching { n.performScrollTo() }   // only when it's inside a scrolling list
        n.performClick()
    }

    // ── the Quick tour ──

    private val titles = listOf("This is your day", "Routines are short checklists", "Water and habits", "Three more places")
    private fun shell(c: String) = android.os.ParcelFileDescriptor.AutoCloseInputStream(phone.executeShellCommand(c)).use { it.readBytes() }
    /** A finger's tap at [p] on the screen: it goes to whichever window is on top. */
    private fun tapScreen(p: Offset) {
        val t = SystemClock.uptimeMillis()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { a ->
            val e = MotionEvent.obtain(t, SystemClock.uptimeMillis(), a, p.x, p.y, 0); e.source = InputDevice.SOURCE_TOUCHSCREEN
            phone.injectInputEvent(e, true); e.recycle()
        }
    }

    @Test fun nextBackAndDone() {
        waitText("done today"); ui { startTour() }
        waitText(titles[0]); waitText("1 of 4"); click("Next"); waitText(titles[1]); Espresso.pressBack(); waitText(titles[0])
        click("Next"); waitText(titles[1]); click("Next"); waitText(titles[2]); click("Next"); waitText(titles[3])
        compose.onAllNodesWithText("Skip").assertCountEquals(0)
        click("Done"); until { vm.tour.stop == null && SEEN_TOUR in vm.prefs.value.guideSeen }
    }

    @Test fun backOnTheFirstStopEndsIt() {
        waitText("done today"); ui { startTour() }; waitText(titles[0]); Espresso.pressBack()
        until { vm.tour.stop == null }
    }

    /** The bright part is where the arc is on the screen, under the status bar too; the rest is dimmed. */
    @Test fun theBrightPartIsOverTheArc() {
        waitText("done today"); compose.waitForIdle(); Thread.sleep(500); val before = phone.takeScreenshot()
        ui { startTour() }; waitText(titles[0]); compose.waitForIdle(); Thread.sleep(700); val after = phone.takeScreenshot()
        val r = vm.tour.places.getValue(TourStop.Arc); val x = r.center.x.toInt(); val top = r.top.toInt() + 12
        val arc = compose.onNodeWithContentDescription("Your day from", substring = true).fetchSemanticsNode().boundsInWindow
        assertTrue("$r holds $arc", r.left <= arc.left && r.top <= arc.top && r.right >= arc.right && r.bottom >= arc.bottom)
        assertEquals("inside: not dimmed", before.getPixel(x, top), after.getPixel(x, top))
        val out = r.top.toInt() - (24 * compose.density.density).toInt()
        assertNotEquals("above it: dimmed", before.getPixel(4, out), after.getPixel(4, out))
        assertNotEquals("the status bar too", before.getPixel(before.width / 3, 2), after.getPixel(before.width / 3, 2))
    }

    private fun placeOf(t: String) = compose.onAllNodesWithText(t).onLast().fetchSemanticsNode().let { it.positionOnScreen + it.size.center.toOffset() }

    /** A quick second tap on Done must not reach what's under the layer: here a tab, a moment after the tour ended. */
    @Test fun aSecondTapAfterDoneDoesNothing() {
        waitText("done today"); val plan = placeOf("Plan")
        ui { startTour() }; titles.take(3).forEach { waitText(it); click("Next") }; waitText(titles[3]); compose.waitForIdle()
        val done = placeOf("Done")
        compose.mainClock.autoAdvance = false   // the clock moves only when told to, so the taps are exactly 100 ms apart
        tapScreen(done); compose.mainClock.advanceTimeBy(100); Thread.sleep(300); tapScreen(plan)
        compose.mainClock.advanceTimeBy(100); compose.mainClock.autoAdvance = true; compose.waitForIdle()
        assertNull(vm.tour.stop); assertEquals(Route.Tab.Today, vm.nav.top)
        // and once the layer is gone, the page works again. The clock is moved by hand: with animations off nothing else moves it
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle(); Thread.sleep(300); tapScreen(plan); until { vm.nav.top == Route.Tab.Plan }
    }

    /** After Next, TalkBack stays on the button and says only the pane's title: the explanation has to be in it. */
    @Test fun talkBackHearsTheExplanationToo() {
        waitText("done today"); ui { startTour() }; waitText(titles[0])
        fun said(t: String) = SemanticsMatcher("said when it opens: $t") { t in (it.config.getOrNull(SemanticsProperties.PaneTitle) ?: "") }
        compose.onAllNodes(said("The line runs from waking up")).assertCountEquals(1); click("Next"); waitText(titles[1])
        compose.onAllNodes(said("One for each part of your day")).assertCountEquals(1)
    }

    @Test fun rotatingKeepsTheStop() {
        waitText("done today"); ui { startTour() }; click("Next"); waitText(titles[1])
        val old = vm; compose.activityRule.scenario.recreate(); waitText(titles[1]); assertSame(old, vm)
        until { vm.tour.places[TourStop.UpNext] != null }
    }

    /** The app handles turning itself, without being opened again: the part has to be brought back into view. */
    @Test fun turningThePhoneMovesTheBrightPart() {
        waitText("done today"); ui { startTour() }; click("Next"); waitText(titles[1])
        val sideways = { compose.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE }
        try {
            compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE; until(sideways)
            until {
                val card = compose.onAllNodesWithText("Up next", substring = true).fetchSemanticsNodes().firstOrNull()
                card != null && vm.tour.places[TourStop.UpNext]?.contains(card.positionOnScreen + card.size.center.toOffset()) == true
            }
        } finally { compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED; until { !sideways() } }
    }

    @Test fun largeTextOnASmallScreenKeepsTheButtons() {
        shell("settings put system font_scale 2.0"); shell("wm size 320x640"); shell("wm density 160")
        try {
            waitText("done today"); ui { startTour() }
            titles.forEachIndexed { i, t ->
                waitText(t); val b = if (i < 3) "Next" else "Done"
                compose.onNodeWithText(b).assertIsDisplayed(); if (i < 3) compose.onNodeWithText("Skip").assertIsDisplayed()
                compose.onNodeWithText(b).performClick()
            }
        } finally { shell("settings put system font_scale 1.0"); shell("wm size reset"); shell("wm density reset") }
    }

    // ── the tour opens by itself, once ──

    private fun openWelcome() {
        waitText("done today"); runBlocking { store.welcome(false, emptyList()) }; ui { nav.open(Route.Welcome) }; click("Get started")
    }
    /** Time enough for a tour that shouldn't open to have opened. On the test's clock: a real wait doesn't move the app's. */
    private fun noTour() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle(); assertNull(vm.tour.stop) }

    @Test fun theTourFollowsTheWelcome() {
        openWelcome(); click("Work"); click("Continue"); waitText("Your starting plan"); click("Continue"); waitText("Your day")
        click("Continue"); waitText("Reminders"); click("Not now"); waitText(titles[0]); click("Skip")
        until { vm.tour.stop == null && SEEN_TOUR in vm.prefs.value.guideSeen }
    }

    @Test fun theTourFollowsSkipToo() { openWelcome(); click("Skip, I'll set it up myself"); waitText(titles[0]) }

    /** Skipping setup leaves Today without habits: the tour and the card must not say they're there. */
    @Test fun withoutHabitsTheTextsSayWhereToAddThem() {
        runBlocking { dao.delHabit("stretch"); Repo.touch() }
        openWelcome(); click("Skip, I'll set it up myself"); waitText(titles[0]); assertTrue(vm.habitsOn(vm.appDate()).isEmpty())
        ui { while (tour.stop != TourStop.Water) tourNext() }; waitText(titles[2])
        waitText("Just below, you can add habits"); none("Your habits are just below")
        click("Skip"); waitText("Tick a habit, or add a glass of water"); waitText("Water is below. You can add habits there too."); none("Both are below")
    }

    @Test fun withHabitsTheTextsPointToThem() {
        waitText("done today"); runBlocking { store.guideStart(today()) }; waitText(titles[0])
        ui { while (tour.stop != TourStop.Water) tourNext() }; waitText(titles[2]); waitText("Your habits are just below")
        click("Skip"); waitText("Both are below")
    }

    @Test fun theTourOpensOnlyOnce() {
        runBlocking { store.guideSeen(SEEN_TOUR); store.guideStart(today()) }; waitText("done today")
        until { vm.prefs.value.guideFrom != null }; noTour()
    }

    @Test fun peopleWhoKnowDinamSeeNoTour() { waitText("done today"); noTour() }

    /** A notification opens the wrap-up during the tour: the tour is over, not waiting underneath. */
    @Test fun anotherPageEndsTheTour() {
        waitText("done today"); runBlocking { store.guideStart(today()) }; waitText(titles[0]); ui { nav.openFromOutside(Route.WrapUp) }
        until { vm.tour.stop == null && SEEN_TOUR in vm.prefs.value.guideSeen }
    }

    /** The "Add a task" shortcut during the welcome: its page first, the tour when Today is back. */
    @Test fun aPageOpenedBeforeTheTourComesFirst() {
        waitText("done today"); ui { nav.open(Route.TaskEdit(null)) }; runBlocking { store.guideStart(today()) }
        until { vm.prefs.value.guideFrom != null }; noTour(); ui { nav.back() }; waitText(titles[0])
    }

    @Test fun eraseEverythingBringsTheWelcomeButNoTour() {
        runBlocking { store.guideSeen(SEEN_TOUR); store.guideStart(today()) }
        waitText("done today"); ui { nav.open(Route.SettingsPage(SettingsSection.Backup)) }; click("Erase everything"); waitText("Erase everything?")
        compose.onAllNodesWithText("Erase everything").onLast().performClick()
        click("Get started"); click("Skip, I'll set it up myself"); waitText("done today"); noTour()
        assertNull(vm.prefs.value.guideFrom)
    }

    // ── the Get started card ──

    /** A new user whose tour is over. */
    private fun afterTour() {
        runBlocking { store.guideSeen(SEEN_TOUR); store.guideStart(today()) }; waitText("done today"); waitText("Get started")
    }
    private fun none(t: String) = compose.onAllNodesWithText(t, substring = true).assertCountEquals(0)
    /** "2 of 5 done": [n] plus the widget step if this phone's home screen already has a Dinam widget; "of 4" if it can't add any. */
    private fun count(n: Int) = waitText(if (canAddWidgets(ctx)) "${n + if (widgetPlaced(ctx)) 1 else 0} of 5 done" else "$n of 4 done")

    @Test fun theCardAppearsWhenTheTourEnds() {
        waitText("done today"); runBlocking { store.guideStart(today()) }; waitText(titles[0])
        none("Get started"); click("Skip"); waitText("Get started")
    }

    @Test fun peopleWhoKnowDinamSeeNoCard() { waitText("done today"); compose.waitForIdle(); none("Get started") }

    @Test fun stepsTickThemselvesAndStayTicked() {
        runBlocking { store.notifications(false) }; afterTour(); count(0); waitText("Tick a habit, or add a glass of water")
        runBlocking { WaterRepo.addGlasses(1) }; count(1); until { "s-tick" in vm.prefs.value.guideSeen }
        runBlocking { WaterRepo.addGlasses(-1) }; until { vm.logs.value.none { it.value > 0 } }; compose.waitForIdle(); count(1)
    }

    @Test fun remindersAlreadyOnCountAtOnce() { runBlocking { store.notifications(true) }; afterTour(); count(1) }

    @Test fun hideAndUndo() {
        afterTour(); click("Hide"); until { SEEN_HIDDEN in vm.prefs.value.guideSeen }
        click("Undo"); waitText("Get started"); assertFalse(SEEN_HIDDEN in vm.prefs.value.guideSeen)
    }

    @Test fun tourAgain() { afterTour(); click("Tour again"); waitText(titles[0]) }

    @Test fun seeAllShowsEveryStep() {
        runBlocking { store.notifications(false) }; afterTour(); none("Add something you need to do"); click("See all")
        listOf("Run your first routine", "Turn on reminders", "Add something you need to do").forEach { waitText(it) }
        click("Show less"); compose.waitForIdle(); none("Add something you need to do")
    }

    @Test fun turnOnOpensReminders() {
        runBlocking { store.notifications(false); WaterRepo.addGlasses(1); dao.routinesOnce().forEach { dao.delRoutine(it.id) } }
        afterTour(); until { compose.onAllNodesWithText("Turn on").fetchSemanticsNodes().isNotEmpty() }   // exact: the button, not the title
        compose.onNodeWithText("Turn on").performClick(); until { vm.nav.top == Route.SettingsPage(SettingsSection.Reminders) }
    }

    @Test fun aTaskAddedFromTheCardIsForToday() {
        afterTour(); click("See all"); click("Add task"); until { vm.nav.top == Route.TaskEdit(null, today()) }
    }

    /** Only the widget is left. Coming back to Today, the card said "You're all set" until the page had settled. */
    @Test fun comingBackTheCardIsRightAtOnce() {
        assumeTrue(canAddWidgets(ctx) && !widgetPlaced(ctx)); runBlocking { store.guideSeen("s-tick", "s-routine", "s-reminders", "s-task") }
        afterTour(); count(4); tab("Plan"); compose.mainClock.autoAdvance = false
        compose.onAllNodesWithText("Today").onLast().performClick()
        repeat(40) { compose.mainClock.advanceTimeByFrame(); none("You're all set") }
        compose.mainClock.autoAdvance = true; count(4)
    }

    @Test fun theWidgetStepOpensTheSheet() {
        assumeTrue(canAddWidgets(ctx) && !widgetPlaced(ctx)); afterTour(); click("See all"); click("Add widget")
        until { vm.uiSheet == UiSheet.AddWidget }; waitText("Add a glass without opening Dinam"); waitText("Start a routine with one tap")
        waitText("Android will ask where to put it."); compose.onAllNodesWithText("Add").assertCountEquals(3)
    }

    @Test fun afterTheLastStepTheCardCloses() {
        runBlocking { store.guideSeen("s-tick", "s-routine", "s-reminders", "s-task", "s-widget") }
        afterTour(); waitText("You're all set"); click("Close"); until { SEEN_HIDDEN in vm.prefs.value.guideSeen }
        compose.waitForIdle(); none("Get started")
    }

    // ── tips ──

    private fun tab(t: String) { compose.onAllNodesWithText(t).onLast().performClick(); compose.waitForIdle() }

    @Test fun aTipStaysUntilGotIt() {
        afterTour(); tab("Plan"); waitText("Your tasks are here."); tab("Today"); tab("Plan"); waitText("Your tasks are here.")
        click("Got it"); until { "t-plan" in vm.prefs.value.guideSeen }
        tab("Today"); tab("Plan"); none("Got it")
    }

    @Test fun theHabitTipComesAfterTheFirstTick() {
        val tip = "Tap a habit's name"
        afterTour(); compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Add habit")); none(tip)
        runBlocking { HabitRepo.setLog(today(), "stretch", 1) }; until { vm.logs.value.any { it.habitId == "stretch" } }
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(tip, substring = true)); waitText(tip)
    }

    @Test fun eachScreenHasItsTip() {
        afterTour(); tab("Routines"); waitText("All your checklists are here."); tab("Progress"); waitText("The score is how much")
        ui { startRoutine("m-wake") }; waitText("Tick each thing as you do it.")
    }

    /** For everyone, not only new users: the tip above the search must not take the keyboard away. */
    @Test fun typingInTheRoutinesSearchKeepsTheKeyboard() {
        waitText("done today"); tab("Routines"); val field = compose.onNode(hasSetTextAction())
        field.performClick(); field.performTextInput("m"); compose.waitForIdle(); field.assertIsFocused()
        field.performTextClearance(); compose.waitForIdle(); field.assertIsFocused()
    }

    @Test fun peopleWhoKnowDinamSeeNoTips() { waitText("done today"); tab("Plan"); waitText("Select"); none("Got it") }
}
