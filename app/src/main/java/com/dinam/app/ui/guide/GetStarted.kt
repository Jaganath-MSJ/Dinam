package com.dinam.app.ui.guide

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.dinam.app.R
import com.dinam.app.data.Routine
import com.dinam.app.data.SettingsRepo
import com.dinam.app.rules.*
import com.dinam.app.ui.*
import com.dinam.app.ui.design.*
import com.dinam.app.ui.nav.Route
import com.dinam.app.ui.nav.SettingsSection
import com.dinam.app.ui.nav.UiSheet
import com.dinam.app.ui.screens.DfBar
import com.dinam.app.ui.screens.Emoji
import com.dinam.app.ui.screens.fmtMinute

/** One step as the card shows it. No [button]: it's done on Today itself, or can't be done yet. */
private class StepView(val step: GuideStep, val icon: String, val title: String, val sub: String?, val button: String?, val action: () -> Unit)

/**
 * Get started (Today, under the day arc): for new users, after the tour. One next step at a time; each ticks itself from
 * what's in the app (rules.guideCard).
 */
@Composable
fun GetStartedCard(vm: Vm) {
    val p = vm.prefs.value; val date = vm.appDate()
    if (p.guideFrom == null || !vm.habitsLoaded || !vm.tasksLoaded) return
    val ctx = LocalContext.current
    // Android's side can change while the app is in the background: read again each time it comes back
    var allowed by remember { mutableStateOf(NotificationManagerCompat.from(ctx).areNotificationsEnabled()) }
    var canAdd by remember { mutableStateOf(canAddWidgets(ctx)) }; var placed by remember { mutableStateOf(widgetPlaced(ctx)) }
    LifecycleResumeEffect(Unit) {
        allowed = NotificationManagerCompat.from(ctx).areNotificationsEnabled(); canAdd = canAddWidgets(ctx); placed = widgetPlaced(ctx)
        onPauseOrDispose { }
    }

    val running = vm.routine(vm.active.value?.momentId)
    val startable = running ?: vm.routinesOn(date).firstOrNull { !vm.routineDone(it.id, date) && startableNow(it.mkey, it.usualTime, vm.minute) }
    val doneNow = setOfNotNull(
        GuideStep.Tick.takeIf { vm.logs.value.any { it.value > 0 } },
        GuideStep.Routine.takeIf { vm.runs.value.isNotEmpty() },
        GuideStep.Reminders.takeIf { p.notifications && allowed },
        GuideStep.Task.takeIf { vm.tasks.value.isNotEmpty() },
        GuideStep.Widget.takeIf { placed })
    val available = GuideStep.entries.toSet() - setOfNotNull(GuideStep.Widget.takeIf { !canAdd }, GuideStep.Routine.takeIf { vm.routines.value.isEmpty() })
    val card = guideCard(p.guideFrom, date, p.guideSeen, doneNow, available, startable != null) ?: return
    // done once is done for good, also if the task is deleted later
    LaunchedEffect(card.done) {
        val new = card.done.map { it.id }.filter { it !in p.guideSeen }
        if (new.isNotEmpty()) vm.act { SettingsRepo.store.guideSeen(*new.toTypedArray()) }
    }

    var all by rememberSaveable { mutableStateOf(false) }
    val views = card.steps.map { viewOf(it, vm, startable, running != null) }
    DfCard(Modifier.padding(top = Space.m).border(1.5.dp, Df.colors.acc, RoundedCornerShape(Radius.card)),
        padding = PaddingValues(start = Space.l, end = Space.l, top = 14.dp, bottom = Space.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.gs_title), style = Df.type.bodyStrong, color = Df.colors.ink, modifier = Modifier.weight(1f).semantics { heading() })
            Text(stringResource(R.string.gs_count, card.done.size, card.steps.size), style = Df.type.caption, color = Df.colors.mut)
        }
        DfBar(card.done.size.toFloat() / card.steps.size, Df.colors.acc, Modifier.padding(vertical = Space.s))
        if (card.allDone) FitRow(minLead = 120.dp, lead = {
            Text(stringResource(R.string.gs_all_done), style = Df.type.title, color = Df.colors.ink)
        }, trailing = { DfButton(stringResource(R.string.close), { vm.act { SettingsRepo.store.guideSeen(SEEN_HIDDEN) } }) })
        else {
            if (all) views.forEachIndexed { i, v ->
                if (i > 0) HorizontalDivider(thickness = 1.dp, color = Df.colors.line)
                if (v.step in card.done) DoneRow(v) else StepRow(v, primary = v.step == card.next, icon = true)
            // nothing can be done now: the routine that comes next, with its time and no button
            } else views.firstOrNull { it.step == (card.next ?: GuideStep.Routine) }?.let { StepRow(it, primary = true, icon = false) }
            Links(vm, all) { all = !all }
        }
        if (card.allDone) Spacer(Modifier.height(Space.s))
    }
}

@Composable
private fun viewOf(s: GuideStep, vm: Vm, startable: Routine?, running: Boolean): StepView = when (s) {
    GuideStep.Tick -> StepView(s, "💧", stringResource(R.string.gs_tick),
        stringResource(if (vm.habitsOn(vm.appDate()).isEmpty()) R.string.gs_tick_sub_none else R.string.gs_tick_sub), null) {}
    GuideStep.Routine -> {
        val r = startable ?: vm.upNext() ?: vm.routines.value.minByOrNull { it.usualTime ?: Int.MAX_VALUE }
        val sub = r?.let { if (startable != null || it.usualTime == null) "${it.icon} ${it.name}"
            else stringResource(R.string.gs_routine_at, "${it.icon} ${it.name}", fmtMinute(it.usualTime)) }
        StepView(s, "✅", stringResource(R.string.gs_routine), sub,
            startable?.let { stringResource(if (running) R.string.up_continue else R.string.up_start) }) { startable?.let { vm.startRoutine(it.id) } }
    }
    GuideStep.Reminders -> StepView(s, "🔔", stringResource(R.string.gs_reminders), null, stringResource(R.string.gs_turn_on)) {
        vm.nav.open(Route.SettingsPage(SettingsSection.Reminders)) }
    // dated today, so it's there on Today after Save
    GuideStep.Task -> StepView(s, "📝", stringResource(R.string.gs_task), null, stringResource(R.string.gs_add_task)) {
        vm.nav.open(Route.TaskEdit(null, vm.appDate().toString())) }
    GuideStep.Widget -> StepView(s, "📱", stringResource(R.string.gs_widget), null, stringResource(R.string.gs_add_widget)) {
        vm.uiSheet = UiSheet.AddWidget }
}

/** A step still to do. The button goes below the text when there's no room beside it. */
@Composable
private fun StepRow(v: StepView, primary: Boolean, icon: Boolean) {
    FitRow(Modifier.heightIn(min = Size.touch).padding(vertical = Space.xs), minLead = 150.dp, lead = {
        if (icon) { Emoji(v.icon); Spacer(Modifier.width(Space.m)) }
        Column {
            Text(v.title, style = Df.type.bodyStrong, color = Df.colors.ink)
            if (v.sub != null) Text(v.sub, style = Df.type.caption, color = Df.colors.mut)
        }
    }, trailing = { if (v.button != null) DfButton(v.button, v.action, kind = if (primary) DfButtonKind.Primary else DfButtonKind.Secondary) })
}

@Composable
private fun DoneRow(v: StepView) {
    val done = stringResource(R.string.gs_state_done)
    Row(Modifier.fillMaxWidth().heightIn(min = Size.touch).semantics(mergeDescendants = true) { stateDescription = done },
        verticalAlignment = Alignment.CenterVertically) {
        Emoji(v.icon); Spacer(Modifier.width(Space.m))
        Text(v.title, style = Df.type.body, color = Df.colors.mut, textDecoration = TextDecoration.LineThrough, modifier = Modifier.weight(1f))
        Icon(Icons.Filled.Check, null, tint = Df.colors.done)
    }
}

@Composable
private fun Links(vm: Vm, all: Boolean, toggle: () -> Unit) {
    val hidden = stringResource(R.string.gs_hidden)
    // lined up with the text above: a text button has its own side padding
    FlowRow(Modifier.fillMaxWidth()) {
        DfTextButton(stringResource(if (all) R.string.gs_show_less else R.string.see_all), toggle)
        DfTextButton(stringResource(R.string.gs_tour_again), { vm.startTour() })
        Spacer(Modifier.weight(1f))
        DfTextButton(stringResource(R.string.gs_hide), { vm.undoable(hidden) {
            SettingsRepo.store.guideSeen(SEEN_HIDDEN); suspend { SettingsRepo.store.guideUnsee(SEEN_HIDDEN) } } }, color = Df.colors.mut)
    }
}
