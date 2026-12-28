package com.dinam.app.ui.guide

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dinam.app.R
import com.dinam.app.ui.Vm
import com.dinam.app.ui.design.*
import com.dinam.app.ui.screens.Emoji
import com.dinam.app.widget.MomentsReceiver
import com.dinam.app.widget.TodayReceiver
import com.dinam.app.widget.WaterReceiver

private val WIDGETS = listOf(WaterReceiver::class.java, TodayReceiver::class.java, MomentsReceiver::class.java)

/** Can this phone's home screen add a widget when an app asks? Not all can. */
fun canAddWidgets(ctx: Context): Boolean = AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported

/** Is a Dinam widget on the home screen? Android doesn't say how adding one went, so this is asked instead. */
fun widgetPlaced(ctx: Context): Boolean =
    AppWidgetManager.getInstance(ctx).let { m -> WIDGETS.any { m.getAppWidgetIds(ComponentName(ctx, it)).isNotEmpty() } }

/** Add a widget: from the Get started card. Android then asks where to put the one picked. */
@Composable
fun AddWidgetSheet(vm: Vm, close: () -> Unit) {
    val ctx = LocalContext.current; val byHand = stringResource(R.string.aw_by_hand)
    val rows = listOf(Triple("💧", R.string.water, R.string.aw_water), Triple("☀️", R.string.tab_today, R.string.aw_today),
        Triple("⚡", R.string.tab_routines, R.string.aw_routines))
    DfBottomSheet(close, title = stringResource(R.string.aw_title)) {
        rows.forEachIndexed { i, (icon, name, sub) ->
            DfListRow(stringResource(name), subtitle = stringResource(sub), divider = i < rows.lastIndex, leading = { Emoji(icon) }, trailing = {
                DfButton(stringResource(R.string.aw_add), {
                    val asked = runCatching { AppWidgetManager.getInstance(ctx).requestPinAppWidget(ComponentName(ctx, WIDGETS[i]), null, null) }
                    if (asked.getOrDefault(false) != true) vm.say(byHand)
                    close()
                }, kind = if (i == 0) DfButtonKind.Primary else DfButtonKind.Secondary)
            })
        }
        Text(stringResource(R.string.aw_hint), style = Df.type.caption, color = Df.colors.mut, modifier = Modifier.padding(top = Space.m))
    }
}
