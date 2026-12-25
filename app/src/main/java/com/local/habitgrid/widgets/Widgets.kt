package com.local.habitgrid.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import com.local.habitgrid.data.HabitType
import com.local.habitgrid.art.Sfx
import com.local.habitgrid.MainActivity
import com.local.habitgrid.R
import com.local.habitgrid.art.BlackSkin
import com.local.habitgrid.art.DarkSkin
import com.local.habitgrid.art.LightSkin
import com.local.habitgrid.art.Skin
import com.local.habitgrid.data.AppData
import com.local.habitgrid.data.Habit
import com.local.habitgrid.data.Repo
import com.local.habitgrid.data.TapMode
import com.local.habitgrid.data.TrackKind
import com.local.habitgrid.data.entryKey
import com.local.habitgrid.logic.Logic
import java.util.concurrent.atomic.AtomicInteger
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

enum class WidgetTheme { SYSTEM, LIGHT, DARK, BLACK }

/** How much wallpaper shows through. Android doesn't let widgets blur what's behind them. */
enum class WidgetBack(val alpha: Int) { SOLID(255), SEE_THROUGH(165), CLEAR(0) }

/** Which habits each placed widget shows, plus how widgets look. Per device, never synced. */
object WidgetPrefs {
    private fun prefs(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    fun habits(c: Context, widgetId: Int): List<String>? =
        prefs(c).getString("habits_$widgetId", null)?.split(',')?.filter { it.isNotEmpty() }

    fun setHabits(c: Context, widgetId: Int, ids: List<String>) {
        prefs(c).edit().putString("habits_$widgetId", ids.joinToString(",")).apply()
    }

    fun remove(c: Context, widgetId: Int) {
        prefs(c).edit().remove("habits_$widgetId").apply()
    }

    fun theme(c: Context): WidgetTheme =
        runCatching { WidgetTheme.valueOf(prefs(c).getString("theme", null) ?: "SYSTEM") }.getOrDefault(WidgetTheme.SYSTEM)

    fun back(c: Context): WidgetBack =
        runCatching { WidgetBack.valueOf(prefs(c).getString("back", null) ?: "SOLID") }.getOrDefault(WidgetBack.SOLID)

    fun setBack(c: Context, b: WidgetBack) {
        prefs(c).edit().putString("back", b.name).apply()
    }

    fun setTheme(c: Context, t: WidgetTheme) {
        prefs(c).edit().putString("theme", t.name).apply()
    }
}

private enum class Kind { SINGLE, SMALL, MULTI }

object Widgets {
    const val ACTION_TAP = "com.local.habitgrid.widget.TAP"
    const val ACTION_PINNED = "com.local.habitgrid.widget.PINNED"
    const val ACTION_MIDNIGHT = "com.local.habitgrid.widget.MIDNIGHT"
    const val EXTRA_HABIT = "habitId"
    const val EXTRA_DATE = "date"
    const val MAX_MULTI = 8

    private val providers = listOf(
        HabitWidgetProvider::class.java,
        SmallHabitWidgetProvider::class.java,
        MultiHabitWidgetProvider::class.java,
    )

    fun isMulti(c: Context, widgetId: Int): Boolean =
        AppWidgetManager.getInstance(c).getAppWidgetInfo(widgetId)?.provider?.className == MultiHabitWidgetProvider::class.java.name

    /** Redraws every placed widget. Safe to call from any thread. */
    fun refreshAll(c: Context) {
        val m = AppWidgetManager.getInstance(c) ?: return
        var any = false
        for (cls in providers) {
            val ids = runCatching { m.getAppWidgetIds(ComponentName(c, cls)) }.getOrNull() ?: continue
            if (ids.isNotEmpty()) any = true
            ids.forEach { update(c, m, it) }
        }
        if (any) scheduleMidnight(c)
    }

    fun update(c: Context, m: AppWidgetManager, widgetId: Int) {
        Repo.init(c)
        val className = m.getAppWidgetInfo(widgetId)?.provider?.className ?: return
        val kind = when (className) {
            SmallHabitWidgetProvider::class.java.name -> Kind.SMALL
            MultiHabitWidgetProvider::class.java.name -> Kind.MULTI
            else -> Kind.SINGLE
        }
        val views = try {
            if (kind == Kind.MULTI) renderMulti(c, m, widgetId) else renderSingle(c, m, widgetId, kind == Kind.SMALL)
        } catch (e: Exception) {
            message(c, "Couldn't draw this widget. Open the app to refresh.", openApp(c, null))
        }
        m.updateAppWidget(widgetId, views)
    }

    /** Asks the launcher to place a single-habit widget already set to [habitId]. */
    fun requestPin(c: Context, habitId: String): Boolean {
        val m = AppWidgetManager.getInstance(c)
        if (!m.isRequestPinAppWidgetSupported) return false
        val callback = PendingIntent.getBroadcast(
            c, habitId.hashCode(),
            Intent(c, WidgetActionReceiver::class.java).setAction(ACTION_PINNED).putExtra(EXTRA_HABIT, habitId),
            // Mutable so the launcher can add the new widget's id; the intent is explicit.
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        return m.requestPinAppWidget(ComponentName(c, HabitWidgetProvider::class.java), null, callback)
    }

    /** Redraw just after midnight, and whenever a time lock opens, even if nothing is tapped. */
    fun scheduleMidnight(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val now = LocalDateTime.now()
        val nextLock = Repo.state.value.activeHabits().mapNotNull { h -> h.opensAt?.let { now.toLocalDate().atTime(it / 60, it % 60) } }.filter { it.isAfter(now) }.minOrNull()
        val at = minOf(nextLock ?: LocalDateTime.MAX, now.toLocalDate().plusDays(1).atStartOfDay()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() + 2_000
        val pi = PendingIntent.getBroadcast(
            c, 4242, Intent(c, WidgetActionReceiver::class.java).setAction(ACTION_MIDNIGHT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC, at, pi)
    }

    // ---- Rendering ----------------------------------------------------------------------------
    // Each widget is one picture drawn with the app's own fonts and colours, with see-through
    // buttons laid over it. That is the only way to use the app's look on every launcher.

    private fun skin(c: Context): Skin {
        val night = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return when (WidgetPrefs.theme(c)) {
            WidgetTheme.LIGHT -> LightSkin
            WidgetTheme.DARK -> DarkSkin
            WidgetTheme.BLACK -> BlackSkin
            WidgetTheme.SYSTEM -> if (night) DarkSkin else LightSkin
        }
    }

    /** Draws once for portrait and once for landscape; the launcher picks. */
    private fun sized(m: AppWidgetManager, widgetId: Int, defW: Int, draw: (Int, Int) -> RemoteViews): RemoteViews {
        val o = m.getAppWidgetOptions(widgetId)
        fun get(key: String, def: Int) = o.getInt(key).let { if (it > 0) it else def }
        val tall = draw(get(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, defW), get(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160))
        val wide = draw(get(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, defW), get(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 130))
        return RemoteViews(wide, tall)
    }

    private fun message(c: Context, text: String, click: PendingIntent?): RemoteViews {
        val s = skin(c)
        return RemoteViews(c.packageName, R.layout.widget_message).apply {
            setInt(R.id.root, "setBackgroundResource", if (s === BlackSkin) R.drawable.widget_bg_black else if (s.dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light)
            setTextViewText(R.id.message, text)
            setTextColor(R.id.message, s.muted)
            if (click != null) setOnClickPendingIntent(R.id.root, click)
        }
    }

    private fun renderSingle(c: Context, m: AppWidgetManager, widgetId: Int, small: Boolean): RemoteViews {
        val data = Repo.state.value
        val ids = WidgetPrefs.habits(c, widgetId) ?: return message(c, "Tap to choose a habit", configIntent(c, widgetId))
        val habit = ids.firstOrNull()?.let { data.habits[it] } ?: return message(c, "This habit is gone. Tap to pick another.", configIntent(c, widgetId))
        val today = LocalDate.now()
        val days = data.entriesByHabit()[habit.id] ?: emptyMap()
        return sized(m, widgetId, if (small) 160 else 330) { w, h ->
            RemoteViews(c.packageName, R.layout.widget_card).apply {
                setImageViewBitmap(R.id.art, WidgetArt(c, w, h, skin(c), data.settings, WidgetPrefs.back(c)).card(habit, days, today, small))
                setContentDescription(R.id.art, "${habit.name}. Open")
                setContentDescription(R.id.check, "Check in ${habit.name}")
                setOnClickPendingIntent(R.id.check, tapIntent(c, habit, today, today, days[today]?.amount ?: 0.0))
                setOnClickPendingIntent(R.id.root, openApp(c, habit.id))
            }
        }
    }

    private fun renderMulti(c: Context, m: AppWidgetManager, widgetId: Int): RemoteViews {
        val data = Repo.state.value
        val ids = WidgetPrefs.habits(c, widgetId) ?: return message(c, "Tap to choose habits", configIntent(c, widgetId))
        val habits = ids.mapNotNull { data.habits[it] }.filter { !it.archived }.take(MAX_MULTI)
        if (habits.isEmpty()) return message(c, "No habits picked. Tap to choose.", configIntent(c, widgetId))
        val today = LocalDate.now()
        val by = data.entriesByHabit()
        return sized(m, widgetId, 330) { w, h ->
            val dates = WidgetArt.multiDates(w, today)
            RemoteViews(c.packageName, R.layout.widget_multi).apply {
                setImageViewBitmap(R.id.art, WidgetArt(c, w, h, skin(c), data.settings, WidgetPrefs.back(c)).multi(habits, by, dates, today))
                removeAllViews(R.id.rows)
                for (habit in habits) {
                    val row = RemoteViews(c.packageName, R.layout.widget_multi_row)
                    row.setContentDescription(R.id.open, "Open ${habit.name}")
                    row.setOnClickPendingIntent(R.id.open, openApp(c, habit.id))
                    for (d in dates) row.addView(R.id.cells, RemoteViews(c.packageName, R.layout.widget_multi_cell).apply {
                        setContentDescription(R.id.cell, "${habit.name}, $d")
                        setOnClickPendingIntent(R.id.cell, tapIntent(c, habit, d, today, by[habit.id]?.get(d)?.amount ?: 0.0))
                    })
                    addView(R.id.rows, row)
                }
                setOnClickPendingIntent(R.id.root, openApp(c, null))
            }
        }
    }

    // ---- Intents ------------------------------------------------------------------------------

    private fun tapIntent(c: Context, habit: Habit, date: LocalDate, today: LocalDate, amount: Double): PendingIntent {
        // Widgets can't take typing, so amounts, the phrase for past days and time locks carry on in the app.
        val next = Logic.nextAmount(habit, amount)
        val ask = (habit.kind != TrackKind.YES_NO && habit.tapMode == TapMode.MANUAL) ||
            (next != null && Logic.needsPhrase(habit, date, today, amount, next)) || (date == today && Logic.isLocked(habit, amount, LocalTime.now()))
        if (ask) return openApp(c, habit.id, date)
        val intent = Intent(c, WidgetActionReceiver::class.java)
            .setAction(ACTION_TAP)
            .setData(Uri.parse("habitgrid://tap/${habit.id}/$date"))
            .putExtra(EXTRA_HABIT, habit.id)
            .putExtra(EXTRA_DATE, date.toString())
        return PendingIntent.getBroadcast(c, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun openApp(c: Context, habitId: String?, date: LocalDate? = null): PendingIntent {
        val intent = Intent(c, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN_HABIT)
            .setData(Uri.parse("habitgrid://open/${habitId ?: ""}/${date ?: ""}"))
            .putExtra(EXTRA_HABIT, habitId ?: "")
            .putExtra(EXTRA_DATE, date?.toString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(c, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun configIntent(c: Context, widgetId: Int): PendingIntent {
        val intent = Intent(c, WidgetConfigActivity::class.java)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
            .setData(Uri.parse("habitgrid://config/$widgetId"))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(c, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Default habits for a widget placed without the picker. */
    fun defaultHabits(data: AppData, multi: Boolean): List<String> =
        data.activeHabits().map { it.id }.take(if (multi) MAX_MULTI else 1)
}

open class BaseHabitWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { Widgets.update(context, manager, it) }
        Widgets.scheduleMidnight(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        Widgets.update(context, manager, appWidgetId)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetPrefs.remove(context, it) }
    }
}

class HabitWidgetProvider : BaseHabitWidgetProvider()
class SmallHabitWidgetProvider : BaseHabitWidgetProvider()
class MultiHabitWidgetProvider : BaseHabitWidgetProvider()

class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Repo.init(context)
        when (intent.action) {
            Widgets.ACTION_TAP -> {
                val habit = Repo.state.value.habits[intent.getStringExtra(Widgets.EXTRA_HABIT) ?: return] ?: return
                val date = runCatching { LocalDate.parse(intent.getStringExtra(Widgets.EXTRA_DATE)) }.getOrNull() ?: return
                if (date.isAfter(LocalDate.now())) return
                val today = LocalDate.now()
                val old = Repo.state.value.entries[entryKey(habit.id, date)]
                val amount = old?.amount ?: 0.0
                // A count habit at its goal (or limit) goes back to zero, so a widget tap always does something.
                val next = Logic.nextAmount(habit, amount) ?: 0.0
                // The picture may be older than the rules it was drawn under: check them again.
                if (Logic.needsPhrase(habit, date, today, amount, next) || (date == today && Logic.isLocked(habit, amount, LocalTime.now()))) return Widgets.refreshAll(context)
                val pending = goAsync()
                // Android may stop the app once this finishes, so wait for both the save and the sound.
                val left = AtomicInteger(2)
                val finish = { if (left.decrementAndGet() == 0) pending.finish() }
                Repo.setEntry(habit.id, date, next, old?.note ?: "")
                Repo.afterPendingWrites(finish)
                Sfx.playFromWidget(context, if (habit.type == HabitType.BUILD && next > amount) habit.emoji else "", finish)
            }
            Widgets.ACTION_PINNED -> {
                val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                val habitId = intent.getStringExtra(Widgets.EXTRA_HABIT) ?: return
                if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
                WidgetPrefs.setHabits(context, widgetId, listOf(habitId))
                Widgets.update(context, AppWidgetManager.getInstance(context), widgetId)
            }
            Widgets.ACTION_MIDNIGHT -> Widgets.refreshAll(context)
        }
    }
}
