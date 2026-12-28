package com.dinam.app.ui.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import com.dinam.app.R
import com.dinam.app.data.SettingsRepo
import com.dinam.app.rules.Tip
import com.dinam.app.rules.tipShown
import com.dinam.app.ui.Vm
import com.dinam.app.ui.appDate
import com.dinam.app.ui.design.*
import com.dinam.app.ui.screens.Emoji

/** A tip for new users, inside the page: the first of [tips] that's due (rules.tipShown), until Got it. */
@Composable
fun TipCard(vm: Vm, vararg tips: Tip, modifier: Modifier = Modifier) {
    val p = vm.prefs.value; val tip = tipShown(tips.toList(), p.guideFrom, vm.appDate(), p.guideSeen) ?: return
    val text = stringResource(when (tip) {
        Tip.Runner -> R.string.tip_runner; Tip.Habit -> R.string.tip_habit; Tip.Plan -> R.string.tip_plan
        Tip.Routines -> R.string.tip_routines; Tip.Progress -> R.string.tip_progress; Tip.Yesterday -> R.string.tip_yesterday
    })
    Column(modifier.padding(vertical = Space.s).fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(Df.colors.acc.copy(alpha = .14f))
        .padding(start = Space.l, end = Space.s, top = Space.m, bottom = Space.xs)) {
        Row(Modifier.padding(end = Space.s)) {
            Emoji("💡"); Spacer(Modifier.width(Space.m))
            Text(text, style = Df.type.body, color = Df.colors.ink, modifier = Modifier.weight(1f))
        }
        DfTextButton(stringResource(R.string.tip_got_it), { vm.act { SettingsRepo.store.guideSeen(tip.id) } }, Modifier.align(Alignment.End))
    }
}
