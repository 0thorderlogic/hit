package com.local.habitgrid.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.local.habitgrid.MainActivity
import com.local.habitgrid.R
import com.local.habitgrid.art.isLetterIcon
import com.local.habitgrid.data.AppData
import com.local.habitgrid.data.HabitType
import com.local.habitgrid.data.Reminder
import com.local.habitgrid.data.Repo
import com.local.habitgrid.data.TrackKind
import com.local.habitgrid.data.entryKey
import com.local.habitgrid.data.maskHas
import com.local.habitgrid.logic.Logic
import com.local.habitgrid.widgets.Widgets
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object ReminderScheduler {
    const val CHANNEL_ID = "reminders"
    private const val PREFS = "reminder_scheduler"
    private const val KEY_SCHEDULED = "scheduled_ids"
    const val EXTRA_REMINDER_ID = "reminderId"
    const val EXTRA_HABIT_ID = "habitId"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Habit reminders", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    /** Schedules one alarm per active reminder and cancels alarms for reminders that are gone. */
    fun rescheduleAll(context: Context, data: AppData) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previously = prefs.getStringSet(KEY_SCHEDULED, emptySet()) ?: emptySet()
        val active = data.reminders.values.filter { r ->
            val h = data.habits[r.habitId]
            h != null && !h.archived && r.weekdaysMask != 0
        }
        val activeIds = active.map { it.id }.toSet()
        (previously - activeIds).forEach { cancel(context, it) }
        active.forEach { schedule(context, it, System.currentTimeMillis()) }
        prefs.edit().putStringSet(KEY_SCHEDULED, activeIds).apply()
        DailyCheckIn.update(context, data)
    }

    fun schedule(context: Context, r: Reminder, afterMillis: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val trigger = nextTrigger(r, afterMillis) ?: return
        // Inexact-but-doze-safe; no exact-alarm permission needed. Usually within a few minutes.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pendingIntent(context, r.id))
    }

    fun cancel(context: Context, reminderId: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pendingIntent(context, reminderId))
    }

    private fun pendingIntent(context: Context, reminderId: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction("com.local.habitgrid.REMINDER.$reminderId")
            .putExtra(EXTRA_REMINDER_ID, reminderId)
        return PendingIntent.getBroadcast(
            context, reminderId.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun nextTrigger(r: Reminder, afterMillis: Long): Long? {
        val zone = ZoneId.systemDefault()
        val after = java.time.Instant.ofEpochMilli(afterMillis).atZone(zone).toLocalDateTime()
        for (i in 0..7) {
            val date = after.toLocalDate().plusDays(i.toLong())
            if (!maskHas(r.weekdaysMask, date.dayOfWeek)) continue
            val at: LocalDateTime = date.atTime(r.hour, r.minute)
            if (at.isAfter(after)) return at.atZone(zone).toInstant().toEpochMilli()
        }
        return null
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
}

/** One optional nudge a day, and only when something is still left to do. */
object DailyCheckIn {
    private const val ID = 7001

    /** Books or cancels the alarm, and takes the notification away once everything is done. */
    fun update(context: Context, data: AppData, after: LocalDateTime = LocalDateTime.now()) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val alarm = PendingIntent.getBroadcast(
            context, ID, Intent(context, DailyCheckInReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val minutes = data.settings.checkInAt
        if (minutes == null || left(data).isEmpty()) NotificationManagerCompat.from(context).cancel(ID)
        if (minutes == null) return am.cancel(alarm)
        val today = after.toLocalDate().atTime(minutes / 60, minutes % 60)
        val at = if (today.isAfter(after)) today else today.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), alarm)
    }

    private fun left(data: AppData) = Logic.leftToday(data.activeHabits(), data.entriesByHabit(), LocalDate.now())

    fun show(context: Context, data: AppData) {
        val left = left(data)
        if (left.isEmpty() || !ReminderScheduler.canNotify(context)) return
        ReminderScheduler.ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, ID, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val names = left.joinToString(", ") { it.name }
        val note = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (left.size == 1) "1 habit left today" else "${left.size} habits left today")
            .setContentText(names)
            .setStyle(NotificationCompat.BigTextStyle().bigText(names))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(ID, note)
        } catch (_: SecurityException) {
        }
    }
}

class DailyCheckInReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Repo.init(context)
        val data = Repo.state.value
        if (data.settings.checkInAt == null) return
        // Look a minute ahead so an early wake-up can't book today again.
        DailyCheckIn.update(context, data, LocalDateTime.now().plusMinutes(1))
        DailyCheckIn.show(context, data)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Repo.init(context)
        val id = intent.getStringExtra(ReminderScheduler.EXTRA_REMINDER_ID) ?: return
        val data = Repo.state.value
        val reminder = data.reminders[id] ?: return
        // Book the next one first, starting a minute out so an early wake-up can't repeat this one.
        ReminderScheduler.schedule(context, reminder, System.currentTimeMillis() + 60_000)

        val habit = data.habits[reminder.habitId] ?: return
        if (habit.archived) return
        val today = LocalDate.now()
        if (!maskHas(reminder.weekdaysMask, today.dayOfWeek)) return
        val amount = data.entries[entryKey(habit.id, today)]?.amount ?: 0.0
        // Stay quiet once today's goal is met (for quit habits: remind as a nudge to stay clean).
        if (habit.type == HabitType.BUILD && Logic.isDone(habit, amount)) return
        if (!ReminderScheduler.canNotify(context)) return
        ReminderScheduler.ensureChannel(context)

        val open = PendingIntent.getActivity(
            context, habit.id.hashCode(),
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = when {
            habit.type == HabitType.QUIT -> "Stay on track today."
            habit.kind == TrackKind.YES_NO -> "Time for this one."
            else -> "${Logic.fmt(amount)} of ${Logic.fmt(Logic.goal(habit))}${Logic.unitSuffix(habit)} so far today."
        }
        val builder = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (isLetterIcon(habit.emoji)) habit.name else "${habit.emoji} ${habit.name}")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
        if (habit.type == HabitType.BUILD && habit.kind == TrackKind.YES_NO && !Logic.isLocked(habit, amount, LocalTime.now())) {
            val done = PendingIntent.getBroadcast(
                context, habit.id.hashCode(),
                Intent(context, MarkDoneReceiver::class.java)
                    .setAction("com.local.habitgrid.DONE.${habit.id}")
                    .putExtra(ReminderScheduler.EXTRA_HABIT_ID, habit.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, "Mark done", done)
        }
        try {
            NotificationManagerCompat.from(context).notify(habit.id.hashCode(), builder.build())
        } catch (_: SecurityException) {
        }
    }
}

class MarkDoneReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Repo.init(context)
        val habitId = intent.getStringExtra(ReminderScheduler.EXTRA_HABIT_ID) ?: return
        val habit = Repo.state.value.habits[habitId] ?: return
        val today = LocalDate.now()
        val old = Repo.state.value.entries[entryKey(habitId, today)]
        if (Logic.isLocked(habit, old?.amount ?: 0.0, LocalTime.now())) return
        val note = old?.note ?: ""
        val pending = goAsync()
        Repo.setEntry(habitId, today, Logic.goal(habit), note)
        NotificationManagerCompat.from(context).cancel(habitId.hashCode())
        Repo.afterPendingWrites { pending.finish() }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Repo.init(context)
        ReminderScheduler.rescheduleAll(context, Repo.state.value)
        Widgets.refreshAll(context)
    }
}
