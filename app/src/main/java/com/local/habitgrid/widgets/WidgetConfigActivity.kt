package com.local.habitgrid.widgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.habitgrid.data.AppData
import com.local.habitgrid.data.Repo
import com.local.habitgrid.ui.G
import com.local.habitgrid.ui.Glyphs
import com.local.habitgrid.ui.HabitGridTheme
import com.local.habitgrid.ui.IconTile
import com.local.habitgrid.ui.LocalLook
import com.local.habitgrid.ui.MainButton
import com.local.habitgrid.ui.Page
import com.local.habitgrid.ui.Rule
import com.local.habitgrid.ui.SystemBars
import com.local.habitgrid.ui.T
import com.local.habitgrid.ui.motionAwareComposer

/** Opened by the launcher when a widget is placed (or reconfigured), and by tapping an unset widget. */
class WidgetConfigActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        Repo.init(this)
        val multi = Widgets.isMulti(this, widgetId)
        val current = WidgetPrefs.habits(this, widgetId)
        enableEdgeToEdge()
        setContent(window.decorView.motionAwareComposer(lifecycle)) {
            val data by Repo.state.collectAsStateWithLifecycle()
            HabitGridTheme(data.settings) {
                SystemBars(darkBehindClock = LocalLook.current.dark)
                Box(Modifier.fillMaxSize().background(LocalLook.current.bg)) {
                    ChooseHabits(data, multi, current ?: Widgets.defaultHabits(data, multi), ::save, ::finish)
                }
            }
        }
    }

    private fun save(ids: List<String>) {
        WidgetPrefs.setHabits(this, widgetId, ids)
        Widgets.update(this, AppWidgetManager.getInstance(this), widgetId)
        Widgets.scheduleMidnight(this)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}

@Composable
private fun ChooseHabits(data: AppData, multi: Boolean, initial: List<String>, onSave: (List<String>) -> Unit, onCancel: () -> Unit) {
    val look = LocalLook.current
    val habits = data.activeHabits()
    var picked by remember { mutableStateOf(initial.toSet()) }
    val save: @Composable () -> Unit = {
        Text("${picked.size} of up to ${Widgets.MAX_MULTI} picked", Modifier.padding(bottom = 8.dp), style = T.small, color = look.muted)
        MainButton("Save widget", quiet = picked.isEmpty()) { if (picked.isNotEmpty()) onSave(habits.map { it.id }.filter { it in picked }) }
    }
    Page(if (multi) "Choose habits" else "Choose a habit", onCancel, if (multi && habits.isNotEmpty()) save else null) {
        if (habits.isEmpty()) Text("Add a habit in hit first, then place the widget again.", Modifier.padding(top = 8.dp), color = look.muted)
        habits.forEach { habit ->
            val on = habit.id in picked
            Rule()
            Row(
                Modifier.fillMaxWidth().clickable {
                    when {
                        !multi -> onSave(listOf(habit.id))
                        on -> picked = picked - habit.id
                        picked.size < Widgets.MAX_MULTI -> picked = picked + habit.id
                    }
                }.semantics { if (multi) stateDescription = if (on) "Picked" else "Not picked" }.padding(vertical = 12.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                IconTile(habit.emoji, habit.color, 44.dp)
                Text(habit.name, Modifier.weight(1f), style = T.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (multi && on) G(Glyphs.Check, 24.dp, look.accent)
            }
        }
    }
}
