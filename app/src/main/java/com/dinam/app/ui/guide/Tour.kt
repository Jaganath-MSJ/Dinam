package com.dinam.app.ui.guide

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.dinam.app.R
import com.dinam.app.data.SettingsRepo
import com.dinam.app.rules.SEEN_TOUR
import com.dinam.app.rules.TourStop
import com.dinam.app.rules.tourDue
import com.dinam.app.rules.tourStops
import com.dinam.app.ui.Vm
import com.dinam.app.ui.appDate
import com.dinam.app.ui.design.*
import com.dinam.app.ui.habitsOn
import com.dinam.app.ui.nav.Route
import com.dinam.app.ui.nav.reduceMotion
import com.dinam.app.ui.upNext
import com.dinam.app.ui.water
import kotlinx.coroutines.delay

/*
 * The Quick tour: Today dims, one part of it stays bright, and a small card explains that part. The parts mark
 * themselves with [tourTarget]; [TourLayer] draws over the whole screen.
 */

/** Where the tour is. In the ViewModel, so it survives rotation; closed by Android, the tour starts again. */
@Stable
class TourState {
    /** The stop showing now; null when the tour is off. */
    var stop by mutableStateOf<TourStop?>(null); internal set
    val on: Boolean by derivedStateOf { stop != null }
    /** Where each part is, in pixels on the screen: the layer is another window, so a place in this one isn't enough. */
    val places = mutableStateMapOf<TourStop, Rect>()
}

/** Marks a part of the screen the tour explains. Does nothing while the tour is off. */
fun Modifier.tourTarget(tour: TourState, stop: TourStop): Modifier =
    if (!tour.on) this else onGloballyPositioned { if (it.isAttached) tour.places[stop] = Rect(it.positionOnScreen(), it.size.toSize()) }

/** The stops that are on Today now. */
fun Vm.tourStopsNow(): List<TourStop> = tourStops(upNext() != null, water() != null)
fun Vm.startTour() { tour.places.clear(); tour.stop = tourStopsNow().first() }
/** The next stop still on Today, or the end after the last. */
fun Vm.tourNext() {
    val now = tour.stop ?: return
    tourStopsNow().firstOrNull { it > now }?.let { tour.stop = it } ?: endTour()
}
/** The stop before; Back on the first one ends the tour. */
fun Vm.tourBack() {
    val now = tour.stop ?: return
    tourStopsNow().lastOrNull { it < now }?.let { tour.stop = it } ?: endTour()
}
/** Done, skipped or left: it doesn't open by itself again. */
fun Vm.endTour() { tour.stop = null; act { SettingsRepo.store.guideSeen(SEEN_TOUR) } }

private class StopText(@StringRes val title: Int, @StringRes val text: Int)
/** [habits]: Today has some. After "Skip, I'll set it up myself" it has none, so the text says they can be added. */
private fun textOf(s: TourStop, habits: Boolean) = when (s) {
    TourStop.Arc -> StopText(R.string.tour_arc_title, R.string.tour_arc_text)
    TourStop.UpNext -> StopText(R.string.tour_next_title, R.string.tour_next_text)
    TourStop.Water -> StopText(R.string.tour_water_title, if (habits) R.string.tour_water_text else R.string.tour_water_text_none)
    TourStop.Tabs -> StopText(R.string.tour_tabs_title, R.string.tour_tabs_text)
}

/** How long the layer still takes touches after the tour: a quick second tap on Done must not press what's under it. */
private const val CLOSING_MS = 300
private const val SLIDE_MS = 250

/**
 * Opens the tour once for a new user, when Today is on the screen with its data; ends it when anything else opens over
 * Today (a notification, a widget or a shortcut).
 */
@Composable
private fun TourStart(vm: Vm) {
    val p = vm.prefs.value; val ctx = LocalContext.current
    val onToday = vm.nav.top == Route.Tab.Today && vm.uiSheet == null
    val due = onToday && vm.habitsLoaded && vm.tasksLoaded && tourDue(p.guideFrom, vm.appDate(), p.guideSeen)
    LaunchedEffect(due) {
        if (!due || vm.tour.on) return@LaunchedEffect
        if (!reduceMotion(ctx)) delay(WELCOME_CLOSES_MS)   // the welcome slides away first
        vm.startTour()
    }
    LaunchedEffect(onToday, vm.tour.on) { if (!onToday && vm.tour.on) vm.endTour() }
}
private const val WELCOME_CLOSES_MS = 400L

/** The tour over the whole screen: the dimmed page with its bright part, and the stop's card. */
@Composable
fun TourLayer(vm: Vm) {
    TourStart(vm)
    val tour = vm.tour; val now = tour.stop
    // the stop being drawn: kept a moment after the tour ends, while the layer closes
    var shown by remember { mutableStateOf(now) }
    if (now != null) shown = now
    LaunchedEffect(now) { if (now == null && shown != null) { delay(CLOSING_MS.toLong()); shown = null } }
    val stop = shown ?: return
    val stops = vm.tourStopsNow()
    // its part has just gone from Today (the last routine was finished from a notification): on to the next stop
    LaunchedEffect(now, stops) { if (now != null && now !in stops) vm.tourNext() }

    // its own window, so TalkBack and Back stay inside the tour
    Dialog(onDismissRequest = { vm.tourBack() },
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        // Android would dim the bright part as well, and slide the window in
        SideEffect { window?.setDimAmount(0f); window?.setWindowAnimations(0) }
        val ctx = LocalContext.current; val reduce = remember { reduceMotion(ctx) }
        val alpha = remember { Animatable(if (reduce) 1f else 0f) }
        LaunchedEffect(now == null) { val to = if (now == null) 0f else 1f; if (reduce) alpha.snapTo(to) else alpha.animateTo(to, tween(CLOSING_MS)) }
        var origin by remember { mutableStateOf(Offset.Zero) }
        var place by remember { mutableStateOf<Rect?>(null) }
        tour.places[stop]?.let { place = it }
        Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionOnScreen() }
            // not a clickable: TalkBack would read a button without a name; it uses Next
            .pointerInput(Unit) { detectTapGestures { vm.tourNext() } }
            .graphicsLayer { this.alpha = alpha.value }) {
            val target = with(LocalDensity.current) { outline(stop, place?.translate(-origin) ?: return@Box) }   // null: not measured yet
            val hole by animateRectAsState(target, if (reduce) snap() else tween(SLIDE_MS), label = "tour")
            Dimmed { hole }
            StopCard(vm, stop, stops, target)
        }
    }
}

/** The bright part around [place]: a little room around a card, but not over the greeting above the arc or the page above the tabs. */
private fun Density.outline(stop: TourStop, place: Rect): Rect { val s = Space.s.toPx()
    return when (stop) { TourStop.Arc -> Rect(place.left - s, place.top, place.right + s, place.bottom + s / 2); TourStop.Tabs -> place; else -> place.inflate(s) } }

/** The dim colour over everything except the bright part, which has the accent's outline. */
@Composable
private fun Dimmed(hole: () -> Rect) {
    val c = Df.colors
    Canvas(Modifier.fillMaxSize()) {
        val r = RoundRect(hole(), CornerRadius(Radius.card.toPx()))
        drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addRoundRect(r) }, c.scrim)
        drawPath(Path().apply { addRoundRect(r) }, c.acc, style = Stroke(2.dp.toPx()))
    }
}

/** What the bright part is, with Next and Skip. Below the bright part, above it when there's no room, else at the bottom. */
@Composable
private fun StopCard(vm: Vm, stop: TourStop, stops: List<TourStop>, r: Rect) {
    val c = Df.colors; val bars = WindowInsets.safeDrawing; val last = stop == stops.last()
    val t = textOf(stop, vm.habitsOn(vm.appDate()).isNotEmpty()); val title = stringResource(t.title); val text = stringResource(t.text)
    Column(Modifier.layout { m, k ->
        val gap = Space.m.roundToPx(); val side = Space.l.roundToPx()
        val top = bars.getTop(this) + gap; val bottom = k.maxHeight - bars.getBottom(this) - gap
        val w = (k.maxWidth - 2 * side).coerceAtMost(420.dp.roundToPx())
        val p = m.measure(k.copy(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = (bottom - top).coerceAtLeast(0)))
        val below = r.bottom.toInt() + gap; val above = r.top.toInt() - gap - p.height
        val y = when { below + p.height <= bottom -> below; above >= top -> above; else -> bottom - p.height }
        layout(k.maxWidth, k.maxHeight) { p.place((k.maxWidth - w) / 2, y) }
    }.clip(RoundedCornerShape(Radius.card)).background(c.surf)
        .pointerInput(Unit) { detectTapGestures { } }   // a tap on the card itself does nothing
        // read out when the stop opens; with the explanation, because after Next TalkBack stays on that button
        .semantics { paneTitle = "$title. $text" }
        .padding(start = Space.l, end = Space.l, top = 14.dp, bottom = Space.s)) {
        Text(stringResource(R.string.tour_count, stops.indexOf(stop) + 1, stops.size), style = Df.type.caption, color = c.mut)
        // with large text only this part scrolls: the buttons are always there
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(title, style = Df.type.title, color = c.ink, modifier = Modifier.semantics { heading() })
            Text(text, style = Df.type.body, color = c.ink, modifier = Modifier.padding(top = Space.xs))
        }
        Row(Modifier.fillMaxWidth().padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
            if (!last) DfTextButton(stringResource(R.string.tour_skip), { vm.endTour() }, color = c.mut)
            Spacer(Modifier.weight(1f))
            DfButton(stringResource(if (last) R.string.tour_done else R.string.tour_next), { vm.tourNext() })
        }
    }
}
